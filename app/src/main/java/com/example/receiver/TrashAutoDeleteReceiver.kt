package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.local.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TrashAutoDeleteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getDatabase(appContext)
                val repo = com.example.data.repository.OvertimeRepository(db, appContext)
                val purged = repo.purgeExpiredTrash()
                if (purged > 0) {
                    repo.awaitPendingCloudWrites(timeoutMs = 8_000L)
                }
            } catch (e: Exception) {
                Log.w("TrashAutoDeleteReceiver", "Repository purge failed, falling back to local DB purge: ${e.message}")
                try {
                    val db = AppDatabase.getDatabase(appContext)
                    val cutoff = System.currentTimeMillis() - TrashAutoDeleteScheduler.TWENTY_FOUR_HOURS_MILLIS
                    db.trashDao().purgeExpiredTrash(cutoff)
                    TrashAutoDeleteScheduler.scheduleNextAutoDeleteSuspend(appContext)
                } catch (fallbackErr: Exception) {
                    Log.w("TrashAutoDeleteReceiver", "Fallback purge failed: ${fallbackErr.message}")
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
