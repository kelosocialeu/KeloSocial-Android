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
    private val http = OkHttpClient()

    override suspend fun doWork(): Result {
        val session = SecureSessionStore.read(applicationContext) ?: return Result.success()
        return try {
            var status = sync(session)
            if (status == 401) {
                val renewed = refreshSession(session) ?: return Result.success()
                SecureSessionStore.save(applicationContext, renewed)
                status = sync(renewed)
            }

            when {
                status in 200..299 -> Result.success()
                status == 401 || status == 403 -> Result.success()
                status == 429 || status >= 500 -> Result.retry()
                else -> Result.failure()
            }
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun sync(session: KeloSession): Int {
        val payload = JSONObject().put("session", session.toJson())
        val request = Request.Builder()
            .url("${KeloPush.SITE_URL}/api/push/sync")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Accept", "application/json")
            .build()
        return http.newCall(request).execute().use { it.code }
    }

    private fun refreshSession(session: KeloSession): KeloSession? {
        val base = session.pdsUrl.trimEnd('/')
        if (!base.startsWith("https://")) return null
        val request = Request.Builder()
            .url("$base/xrpc/com.atproto.server.refreshSession")
            .post(ByteArray(0).toRequestBody(null))
            .header("Authorization", "Bearer ${session.refreshJwt}")
            .header("Accept", "application/json")
            .build()

        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val data = JSONObject(response.body?.string().orEmpty())
            val did = data.optString("did")
            val accessJwt = data.optString("accessJwt")
            val refreshJwt = data.optString("refreshJwt")
            val handle = data.optString("handle", session.handle)
            if (did != session.did || accessJwt.isBlank() || refreshJwt.isBlank()) return@use null
            KeloSession(did, handle, accessJwt, refreshJwt, session.pdsUrl)
        }
    }

    private fun KeloSession.toJson() = JSONObject()
        .put("did", did)
        .put("handle", handle)
        .put("accessJwt", accessJwt)
        .put("refreshJwt", refreshJwt)
        .put("pdsUrl", pdsUrl)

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
