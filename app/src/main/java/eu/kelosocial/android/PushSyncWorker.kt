package eu.kelosocial.android

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class PushSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val session = SecureSessionStore.read(applicationContext) ?: return Result.success()
        return try {
            val payload = JSONObject()
                .put("session", JSONObject()
                    .put("did", session.did)
                    .put("handle", session.handle)
                    .put("accessJwt", session.accessJwt)
                    .put("refreshJwt", session.refreshJwt)
                    .put("pdsUrl", session.pdsUrl))
            val request = Request.Builder()
                .url("${KeloPush.SITE_URL}/api/push/sync")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Accept", "application/json")
                .build()
            val response = OkHttpClient().newCall(request).execute()
            response.use {
                when {
                    it.isSuccessful -> Result.success()
                    it.code == 401 || it.code == 403 -> Result.success()
                    it.code == 429 || it.code >= 500 -> Result.retry()
                    else -> Result.failure()
                }
            }
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_NAME = "kelo_push_background_sync"
        private const val IMMEDIATE_NAME = "kelo_push_sync_now"

        fun schedule(context: Context) {
            val manager = WorkManager.getInstance(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val periodic = PeriodicWorkRequestBuilder<PushSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setBackoffCriteria(
                    androidx.work.BackoffPolicy.EXPONENTIAL,
                    30,
                    TimeUnit.SECONDS
                )
                .build()
            manager.enqueueUniquePeriodicWork(
                PERIODIC_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                periodic
            )

            val immediate = OneTimeWorkRequestBuilder<PushSyncWorker>()
                .setConstraints(constraints)
                .build()
            manager.enqueueUniqueWork(IMMEDIATE_NAME, ExistingWorkPolicy.REPLACE, immediate)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_NAME)
            WorkManager.getInstance(context).cancelUniqueWork(IMMEDIATE_NAME)
        }
    }
}
