package com.hanif.smartstudy.worker

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.hanif.smartstudy.data.repository.ContentRepository
import java.util.concurrent.TimeUnit

/**
 * "সব ডাউনলোড" — WorkManager ব্যাকগ্রাউন্ড ডাউনলোড।
 *
 * - অ্যাপ বন্ধ করে দিলেও ডাউনলোড চলতে থাকে (আগের viewModelScope-ভিত্তিক
 *   ডাউনলোড অ্যাপ বন্ধ হলেই মারা যেত)।
 * - ভেতরে ContentRepository.downloadAllContent()-ই চলে — hash-check আছে বলে
 *   আগের ডাউনলোড করা টপিক আবার নামে না; মাঝপথে থামলে আবার চাপলে শুধু
 *   বাকিগুলোই আসে (রিজিউম)।
 * - প্রগ্রেস WorkInfo.progress-এ (done/total) — Settings স্ক্রিন সেটা দেখায়।
 * - SyncWorker-এর মতোই plain CoroutineWorker — কোনো WorkerFactory লাগে না,
 *   ContentRepository(applicationContext) সরাসরি বানানো হয়।
 */
class ContentDownloadWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repo = ContentRepository(applicationContext)
        return try {
            val result = repo.downloadAllContent { done, total ->
                setProgress(workDataOf(KEY_DONE to done, KEY_TOTAL to total))
            }
            if (!result.startedOk) {
                // নেট নেই — constraint-ই সাধারণত আটকে দেয়, তবুও এখানে এলে retry
                Log.w(TAG, "downloadAllContent did not start (offline?)")
                return Result.retry()
            }
            setProgress(workDataOf(KEY_DONE to result.total, KEY_TOTAL to result.total))
            Result.success(
                workDataOf(
                    KEY_DOWNLOADED to (result.total - result.failed),
                    KEY_FAILED to result.failed,
                    KEY_TOTAL to result.total
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "ContentDownloadWorker failed: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        const val TAG = "ContentDownload"
        const val WORK_FULL = "content-download-all"
        const val WORK_AUTO_ONCE = "content-auto-update-once"
        const val WORK_AUTO_PERIODIC = "content-auto-update-periodic"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_DOWNLOADED = "downloaded"
        const val KEY_FAILED = "failed"

        /** হাতে "সব ডাউনলোড" চাপলে — Wi-Fi ছাড়া চলবে না, যদি না মোবাইল ডাটার অনুমতি দেওয়া থাকে। */
        fun enqueueFull(context: Context, allowMobileData: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (allowMobileData) NetworkType.CONNECTED else NetworkType.UNMETERED)
                .build()
            val req = OneTimeWorkRequestBuilder<ContentDownloadWorker>()
                .setConstraints(constraints)
                .addTag(TAG)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_FULL, ExistingWorkPolicy.REPLACE, req)
        }

        /** অ্যাপ খুললে একবার — শুধু বদলানো টপিক নামে (hash-check), Wi-Fi থাকলেই। */
        fun enqueueAutoUpdate(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .build()
            val req = OneTimeWorkRequestBuilder<ContentDownloadWorker>()
                .setConstraints(constraints)
                .addTag(TAG)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_AUTO_ONCE, ExistingWorkPolicy.KEEP, req)
        }

        /** ৬ ঘণ্টা পরপর ব্যাকগ্রাউন্ড চেক — শুধু বদলানো টপিক অটো নামবে। */
        fun schedulePeriodicAutoUpdate(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .build()
            val req = PeriodicWorkRequestBuilder<ContentDownloadWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .addTag(TAG)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_AUTO_PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, req
            )
        }

        /** "বিরতি দিন" — চলমান ফুল-ডাউনলোড বাতিল; আবার চাপলে hash-check দিয়ে বাকিটুকুই চলবে। */
        fun cancelFull(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_FULL)
        }
    }
}
