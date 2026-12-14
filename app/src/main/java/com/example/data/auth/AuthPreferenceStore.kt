package com.example.data.auth

import android.content.Context
import android.content.SharedPreferences

/**
 * Stores local-only authentication behavior flags in a non-backed-up SharedPreferences file
 * (`overtime_auth_prefs`).
 *
 * Intentionally excluded from `backup_rules.xml` and `data_extraction_rules.xml` allowlists so:
 * - Explicit Sign-Out persists across normal app restarts (`auto_sign_in_suppressed = true`), preventing
 *   auto-login loops.
 * - App uninstall clears the file completely, so reinstalling starts cleanly with
 *   `auto_sign_in_suppressed = false` and allows Silent Auto Sign-In for returning users.
 */
object AuthPreferenceStore {

    internal const val PREF_NAME = "overtime_auth_prefs"
    internal const val KEY_AUTO_SIGN_IN_SUPPRESSED = "auto_sign_in_suppressed"
    internal const val KEY_LAST_SYNCED_UID = "last_synced_uid"

    private val lock = Any()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun isAutoSignInSuppressed(context: Context): Boolean = synchronized(lock) {
        prefs(context).getBoolean(KEY_AUTO_SIGN_IN_SUPPRESSED, false)
    }

    fun setAutoSignInSuppressed(
        context: Context,
        suppressed: Boolean,
        commitSync: Boolean = false
    ) {
        synchronized(lock) {
            val editor = prefs(context).edit().putBoolean(KEY_AUTO_SIGN_IN_SUPPRESSED, suppressed)
            if (commitSync) {
                editor.commit()
            } else {
                editor.apply()
            }
        }
    }

    fun getLastSyncedUid(context: Context): String = synchronized(lock) {
        prefs(context).getString(KEY_LAST_SYNCED_UID, "").orEmpty()
    }

    fun setLastSyncedUid(
        context: Context,
        uid: String,
        commitSync: Boolean = false
    ) {
        synchronized(lock) {
            val sanitized = uid.trim()
            val editor = if (sanitized.isBlank()) {
                prefs(context).edit().remove(KEY_LAST_SYNCED_UID)
            } else {
                prefs(context).edit().putString(KEY_LAST_SYNCED_UID, sanitized)
            }
            if (commitSync) {
                editor.commit()
            } else {
                editor.apply()
            }
        }
    }

    fun clearAll(context: Context, commitSync: Boolean = true) {
        synchronized(lock) {
            val editor = prefs(context).edit().clear()
            if (commitSync) {
                editor.commit()
            } else {
                editor.apply()
            }
        }
    }
}
