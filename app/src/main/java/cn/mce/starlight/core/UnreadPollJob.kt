package cn.mce.starlight.core

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import cn.mce.starlight.data.PersonalClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * v0.4.4：后台每 15 分钟检查一次未读私信，有未读就发系统通知。
 * 只在已登录时发；读取时套用本地已读账本（避免已读会话又提醒）。
 *
 * v0.4.8：增加「提醒通知」（@ / 回复 / 系统），与私信通知分开开关；
 * 用最近一条提醒的内容+作者做去重键，避免同一提醒反复通知。
 *
 * v0.4.23：改为 Job 生命周期内协程（可取消），修复关闭通知时 jobFinished 被调用两次的问题。
 */
class UnreadPollJob : JobService() {
    private var job: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val ctx = applicationContext
        job?.cancel()
        job = CoroutineScope(Dispatchers.IO).launch {
            try {
                poll(ctx)
            } catch (e: CancellationException) {
                // Job 被系统停止，下一次周期重试
            } catch (e: Exception) {
                // 网络/解析失败不打扰用户，等下一周期
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        job?.cancel()
        job = null
        // 系统停止任务后保留重调度，等下一次周期再试
        return true
    }

    private suspend fun poll(ctx: Context) {
        if (!SessionStore.isLoggedIn) return
        // 两个通知开关都关时不必联网轮询，省电（与原行为保持一致）
        if (!SettingsStore.notifyUnreadEnabled && !SettingsStore.notifyNoticeEnabled) return
        val quiet = SettingsStore.notifyQuietEnabled && notifyQuietNow()

        // 私信未读
        val items = PersonalClient.loadPm(1)
        currentCoroutineContext().ensureActive()
        val effective = PmReadStore.overlay(items)
        val unread = effective.sumOf { it.unread.coerceAtLeast(0) }
        MceWidgetProvider.updateUnread(ctx, unread)
        if (unread > 0 && SettingsStore.notifyUnreadEnabled && !quiet) {
            val first = effective.firstOrNull { it.unread > 0 }
            NotifyHelper.notifyUnread(ctx, unread, first?.touid)
        } else {
            NotifyHelper.cancel(ctx)
        }

        // 提醒通知（@ / 回复 / 系统）
        if (SettingsStore.notifyNoticeEnabled && !quiet) {
            val notices = runCatchingCancellable {
                PersonalClient.loadNotices(1)
            }.getOrNull()
            currentCoroutineContext().ensureActive()
            val top = notices?.firstOrNull()
            val key = top?.let { (it.note ?: "") + "|" + (it.author ?: "") }.orEmpty()
            val prefs = ctx.getSharedPreferences("mce_unread", Context.MODE_PRIVATE)
            val savedRaw = prefs.getString("notice_key", null)
            val saved = CryptoBox.decrypt(savedRaw) ?: savedRaw
            if (key.isNotBlank() && key != saved) {
                NotifyHelper.notifyNotice(ctx, 1, top?.note?.take(60))
                prefs.edit().putString("notice_key", CryptoBox.encrypt(key)).apply()
            }
        }
    }

    private fun notifyQuietNow(): Boolean {
        val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        return h >= 23 || h < 7
    }

    companion object {
        private const val JOB_ID = 4201

        fun schedule(context: Context) {
            runCatchingCancellable {
                val job = JobInfo.Builder(
                    JOB_ID,
                    ComponentName(context, UnreadPollJob::class.java),
                )
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(15 * 60 * 1000L)
                    .build()
                context.getSystemService(JobScheduler::class.java)?.schedule(job)
            }
        }
    }
}
