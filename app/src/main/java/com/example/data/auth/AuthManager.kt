package com.example.data.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

sealed class SilentSignInOutcome {
    data class SignedIn(val user: FirebaseUser) : SilentSignInOutcome()
    data object NoCredential : SilentSignInOutcome()
    data object CancelledOrSkipped : SilentSignInOutcome()
    data class Failed(val reason: String) : SilentSignInOutcome()
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findActivity()
    else -> null
}

private suspend fun <T> Task<T>.awaitAuthTask(): T =
    suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result -> cont.resumeWith(Result.success(result)) }
        addOnFailureListener { exception -> cont.resumeWith(Result.failure(exception)) }
        addOnCanceledListener { cont.cancel() }
    }

object AuthManager {

    private const val TAG = "AuthManager"
    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()

    private val _currentUser = MutableStateFlow<FirebaseUser?>(null)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    @Volatile
    var wasSignedInAtProcessLaunch: Boolean = false
        private set

    init {
        try {
            val initialUser = auth.currentUser
            wasSignedInAtProcessLaunch = initialUser != null
            _currentUser.value = initialUser
            auth.addAuthStateListener { firebaseAuth ->
                _currentUser.value = firebaseAuth.currentUser
            }
        } catch (e: Exception) {
            Log.w(TAG, "Auth state listener setup failed: ${e.message}")
        }
    }

    fun getServerClientId(context: Context): String {
        val resolved = try {
            context.getString(com.example.R.string.default_web_client_id).trim()
        } catch (_: Exception) {
            ""
        }
        return resolved.ifBlank {
            "259151216518-9dc92cd0por9n5emi280be9enc5ki75v.apps.googleusercontent.com"
        }
    }

    /**
     * Request A (Silent Startup): ONLY uses [GetGoogleIdOption] with
     * `filterByAuthorizedAccounts = true` and `autoSelectEnabled = true`.
     * Never mixed with [GetSignInWithGoogleOption] to avoid API 34–36 bottom-sheet freezes.
     */
    internal fun buildSilentAutoSignInRequest(serverClientId: String): GetCredentialRequest {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setAutoSelectEnabled(true)
            .setServerClientId(serverClientId)
            .build()

        return GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .setPreferImmediatelyAvailableCredentials(true)
            .build()
    }

    /**
     * Request B (Interactive Button Tap): ONLY uses [GetSignInWithGoogleOption]
     * so users can choose any Google account on the device after Sign-Out.
     */
    internal fun buildInteractiveSignInRequest(serverClientId: String): GetCredentialRequest {
        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(serverClientId)
            .build()

        return GetCredentialRequest.Builder()
            .addCredentialOption(signInWithGoogleOption)
            .build()
    }

    /**
     * Attempts silent sign-in for returning users who already authorized this app before uninstalling.
     * Never throws to callers and never triggers UI errors on NoCredential / Cancel.
     */
    suspend fun attemptSilentAutoSignIn(
        context: Context,
        credentialFetchTimeoutMs: Long? = null
    ): SilentSignInOutcome = withContext(Dispatchers.Main) {
        val activity = context.findActivity()
            ?: return@withContext SilentSignInOutcome.Failed("Activity context unavailable")

        val serverClientId = getServerClientId(activity)
        val request = buildSilentAutoSignInRequest(serverClientId)

        executeSilentSignInWithFetcher(
            credentialFetchTimeoutMs = credentialFetchTimeoutMs,
            fetchCredential = {
                val credentialManager = CredentialManager.create(activity)
                credentialManager.getCredential(
                    request = request,
                    context = activity
                ).credential
            },
            exchangeIdTokenForUser = { idToken ->
                val authCredential = GoogleAuthProvider.getCredential(idToken, null)
                val authResult = withTimeout(15_000L) {
                    auth.signInWithCredential(authCredential).awaitAuthTask()
                }
                val user = authResult.user
                if (user != null) {
                    _currentUser.value = user
                }
                user
            }
        )
    }

    internal suspend fun executeSilentSignInWithFetcher(
        credentialFetchTimeoutMs: Long? = null,
        fetchCredential: suspend () -> Credential,
        exchangeIdTokenForUser: suspend (String) -> FirebaseUser?
    ): SilentSignInOutcome {
        return try {
            val credential = if (credentialFetchTimeoutMs != null && credentialFetchTimeoutMs > 0L) {
                withTimeout(credentialFetchTimeoutMs) {
                    fetchCredential()
                }
            } else {
                fetchCredential()
            }
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val user = exchangeIdTokenForUser(googleIdTokenCredential.idToken)
                if (user != null) {
                    SilentSignInOutcome.SignedIn(user)
                } else {
                    SilentSignInOutcome.Failed("Firebase user was null")
                }
            } else {
                SilentSignInOutcome.Failed("Unexpected credential type")
            }
        } catch (e: TimeoutCancellationException) {
            Log.d(TAG, "Silent auto sign-in timed out")
            SilentSignInOutcome.CancelledOrSkipped
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            SilentSignInOutcome.NoCredential
        } catch (_: GetCredentialCancellationException) {
            SilentSignInOutcome.CancelledOrSkipped
        } catch (e: GetCredentialException) {
            Log.d(TAG, "Silent auto sign-in skipped (${e.javaClass.simpleName}): ${e.message}")
            SilentSignInOutcome.Failed(e.message ?: "Credential unavailable")
        } catch (e: Exception) {
            Log.d(TAG, "Silent auto sign-in failed silently: ${e.message}")
            SilentSignInOutcome.Failed(e.message ?: "Silent sign-in failed")
        }
    }

    fun signInWithGoogle(
        activity: Context,
        scope: CoroutineScope,
        onSuccess: (FirebaseUser) -> Unit,
        onError: (String) -> Unit,
        onCancel: () -> Unit = {}
    ) {
        val resolvedActivity = activity.findActivity()
        if (resolvedActivity == null) {
            onError("Activity context unavailable")
            return
        }
        val serverClientId = getServerClientId(resolvedActivity)
        _isLoading.value = true

        scope.launch(Dispatchers.Main) {
            try {
                val credentialManager = CredentialManager.create(resolvedActivity)
                val request = buildInteractiveSignInRequest(serverClientId)

                val result = credentialManager.getCredential(
                    request = request,
                    context = resolvedActivity
                )

                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    val idToken = googleIdTokenCredential.idToken
                    val authCredential = GoogleAuthProvider.getCredential(idToken, null)

                    auth.signInWithCredential(authCredential)
                        .addOnSuccessListener { authResult ->
                            _isLoading.value = false
                            val user = authResult.user
                            if (user != null) {
                                _currentUser.value = user
                                onSuccess(user)
                            } else {
                                onError("Authentication failed")
                            }
                        }
                        .addOnFailureListener { e ->
                            _isLoading.value = false
                            onError(e.localizedMessage ?: "Sign-in failed")
                        }
                } else {
                    _isLoading.value = false
                    onError("Invalid credential format")
                }
            } catch (_: GetCredentialCancellationException) {
                _isLoading.value = false
                onCancel()
            } catch (e: CancellationException) {
                _isLoading.value = false
                throw e
            } catch (e: Exception) {
                _isLoading.value = false
                onError(e.localizedMessage ?: "Sign-in error")
            }
        }
    }

    fun verifyActiveGoogleAccount(
        activity: Context,
        scope: CoroutineScope,
        expectedUser: FirebaseUser,
        mismatchMessage: String,
        onVerified: () -> Unit,
        onError: (String) -> Unit,
        onCancel: () -> Unit = {}
    ) {
        val resolvedActivity = activity.findActivity()
        if (resolvedActivity == null) {
            onError("Activity context unavailable")
            return
        }
        val serverClientId = getServerClientId(resolvedActivity)
        scope.launch(Dispatchers.Main) {
            try {
                val credentialManager = CredentialManager.create(resolvedActivity)
                val request = buildInteractiveSignInRequest(serverClientId)

                val result = credentialManager.getCredential(
                    request = request,
                    context = resolvedActivity
                )

                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    val expectedEmail = expectedUser.email?.trim()?.lowercase(java.util.Locale.ROOT)
                    val selectedEmail = googleIdTokenCredential.id.trim().lowercase(java.util.Locale.ROOT)
                    if (!expectedEmail.isNullOrBlank() && selectedEmail.isNotBlank() && expectedEmail != selectedEmail) {
                        onError(mismatchMessage)
                        return@launch
                    }
                    val authCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                    expectedUser.reauthenticate(authCredential)
                        .addOnSuccessListener {
                            onVerified()
                        }
                        .addOnFailureListener { e ->
                            onError(e.localizedMessage ?: mismatchMessage)
                        }
                } else {
                    onError("Invalid credential format")
                }
            } catch (_: GetCredentialCancellationException) {
                onCancel()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Google verification failed")
            }
        }
    }

    suspend fun signOutSuspend(context: Context? = null) = withContext(NonCancellable) {
        try {
            auth.signOut()
            _currentUser.value = null
            context?.let { ctx ->
                withContext(Dispatchers.IO) {
                    try {
                        val credentialManager = CredentialManager.create(ctx)
                        credentialManager.clearCredentialState(ClearCredentialStateRequest())
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        Log.w(TAG, "Failed clearing credential state: ${e.message}")
                    }
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Sign-out failed: ${e.message}")
        }
    }

    fun signOut(context: Context? = null) {
        try {
            auth.signOut()
            _currentUser.value = null
            context?.let { ctx ->
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val credentialManager = CredentialManager.create(ctx)
                        credentialManager.clearCredentialState(ClearCredentialStateRequest())
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed clearing credential state: ${e.message}")
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Sign-out failed: ${e.message}")
        }
    }
}
