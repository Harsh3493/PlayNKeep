package app.tubenest.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import app.tubenest.App
import app.tubenest.MainActivity
import app.tubenest.R
import app.tubenest.core.LiveProgress
import app.tubenest.core.Release
import app.tubenest.core.formatBytes
import app.tubenest.core.formatEta
import app.tubenest.data.DownloadItem
import kotlinx.coroutines.launch

/** How a download stopped running. */
sealed interface Outcome {
    data class Done(val item: DownloadItem) : Outcome
    data class Failed(val item: DownloadItem) : Outcome
    data class Paused(val items: List<DownloadItem>) : Outcome
    data class Cancelled(val items: List<DownloadItem>) : Outcome
    /** Started again or taken off the list: whatever was said about it no longer holds. */
    data class Cleared(val ids: List<Long>) : Outcome
}

/**
 * Everything PlayNKeep puts in the notification shade. Progress belongs to [DownloadService] and lives only as long as
 * something runs. How a download ended is reported from here, so it still arrives when the service is already gone.
 */
class Notices(private val context: Context) {
    private val nm = context.getSystemService(NotificationManager::class.java)

    init {
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(PROGRESS, "Download progress", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
                NotificationChannel(FINISHED, "Finished and failed downloads", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(UPDATES, "New versions of PlayNKeep", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(STOPPED, "Paused and cancelled downloads", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
            ),
        )
    }

    /** When Android kills the app, its progress notifications stay behind with nothing updating them. */
    fun clearStale() = nm.activeNotifications.filter { it.notification.channelId == PROGRESS }.forEach { nm.cancel(it.tag, it.id) }

    /** [left] and [failed] count the rest of the same playlist. */
    fun show(o: Outcome, left: Int = 0, failed: Int = 0) {
        when (o) {
            is Outcome.Done -> if (o.item.folder != null) playlist(o.item, o.item.folder, left, failed) else nm.notify(
                o.item.outcomeId,
                base(FINISHED).setContentTitle(o.item.title).setContentText("Download complete, ${o.item.tag}, ${formatBytes(o.item.fileBytes)}")
                    .setContentIntent(openApp(context, o.item.id)).build(),
            )
            is Outcome.Failed -> if (o.item.folder != null) playlist(o.item, o.item.folder, left, failed) else {
                val why = o.item.error ?: "Something went wrong."
                nm.notify(
                    o.item.outcomeId,
                    base(FINISHED).setContentTitle("Download failed").setContentText(o.item.title)
                        .setStyle(NotificationCompat.BigTextStyle().bigText("${o.item.title}\n$why"))
                        .addAction(0, "Try again", resume(o.item.id)).addAction(0, "Cancel", send(CANCEL, o.item.id)).build(),
                )
            }
            is Outcome.Paused -> stopped(o.items, "paused") { item ->
                setContentText("Download paused at ${(item.savedFraction * 100).toInt()}%").addAction(0, "Resume", resume(item.id)).addAction(0, "Cancel", send(CANCEL, item.id))
            }
            is Outcome.Cancelled -> {
                o.items.forEach { it.folder?.let { f -> nm.cancel("$f/${it.kind}", SUMMARY) } }
                stopped(o.items, "cancelled") { setContentText("Download cancelled").setTimeoutAfter(CANCELLED_MS) }
            }
            is Outcome.Cleared -> clear(o.ids)
        }
    }

    /** The file is gone, so "Download complete" would lead nowhere. */
    fun forget(id: Long) = nm.cancel(id.outcomeId)

    private fun clear(ids: List<Long>) {
        ids.forEach { nm.cancel(it.outcomeId); nm.cancel(it.progressId) }
        nm.cancel(SEVERAL)
        nm.cancel(INTERRUPTED)
    }

    private fun stopped(items: List<DownloadItem>, word: String, one: NotificationCompat.Builder.(DownloadItem) -> Unit) {
        if (items.isEmpty()) return
        clear(items.map { it.id })
        val single = items.singleOrNull()
        if (single != null) nm.notify(single.outcomeId, base(STOPPED).setContentTitle(single.title).apply { one(single) }.build())
        else nm.notify(SEVERAL, base(STOPPED).setContentTitle("${items.size} downloads $word").apply { if (word == "cancelled") setTimeoutAfter(CANCELLED_MS) else setContentText("Open PlayNKeep to resume them") }.build())
    }

    /** One notification for the whole playlist, silent until the last file. Android allows only 50 per app. */
    private fun playlist(item: DownloadItem, folder: String, left: Int, failed: Int) {
        nm.notify(
            "$folder/${item.kind}", SUMMARY,
            base(FINISHED).setContentTitle(folder)
                .setContentText(
                    listOfNotNull(
                        if (left > 0) "Downloading, $left to go" else if (failed > 0) "Playlist finished" else "Playlist complete",
                        if (failed > 0) "$failed failed" else null,
                    ).joinToString(", "),
                )
                .setSilent(left > 0).setOnlyAlertOnce(false).build(),
        )
    }

    /** The app was closed by the system. Android only lets downloads continue once the app is open again. */
    fun interrupted(count: Int) = nm.notify(
        INTERRUPTED,
        base(FINISHED).setContentTitle(if (count == 1) "Download interrupted" else "$count downloads interrupted").setContentText("Tap to continue where it stopped").build(),
    )

    fun continued() = nm.cancel(INTERRUPTED)

    fun update(release: Release) = nm.notify(
        UPDATE,
        base(UPDATES).setContentTitle("PlayNKeep ${release.version} is ready").setContentText("Tap to update, ${formatBytes(release.size)}")
            .setContentIntent(openApp(context, code = UPDATE) { putExtra(MainActivity.UPDATE, true) }).build(),
    )

    fun updated() = nm.cancel(UPDATE)

    fun summary(running: Int, waiting: Int): Notification = base(PROGRESS)
        .setContentTitle(
            when {
                running + waiting == 0 -> "Checking downloads"
                running == 0 -> "Starting download"
                waiting == 0 -> if (running == 1) "Downloading 1 file" else "Downloading $running files"
                else -> "Downloading $running, $waiting waiting"
            },
        )
        .setGroup(GROUP).setGroupSummary(true).setOngoing(true).setAutoCancel(false)
        // With nothing to download the service ends within seconds. Android then usually never shows the notification at all.
        .setForegroundServiceBehavior(if (running + waiting > 0) NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE else NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
        .build()

    fun progress(item: DownloadItem, p: LiveProgress): Notification = base(PROGRESS)
        .setContentTitle(item.title)
        .setContentText(
            when {
                p.finishing -> "Finishing up"
                p.speed <= 0 -> "Starting"
                else -> "${formatBytes(p.doneBytes)} of ${formatBytes(p.totalBytes)}, ${formatBytes(p.speed)}/s"
            },
        )
        .setSubText(if (p.finishing || p.speed <= 0) item.tag else "${(p.fraction * 100).toInt()}%, ${formatEta(p.etaSec)}")
        .setProgress(1000, (p.fraction * 1000).toInt(), p.finishing || (p.speed <= 0 && p.doneBytes == 0L))
        .setGroup(GROUP).setOngoing(true).setAutoCancel(false).setSortKey(item.id.toString().padStart(12, '0'))
        .addAction(0, "Pause", send(PAUSE, item.id))
        .addAction(0, "Cancel", send(CANCEL, item.id))
        .build()

    private fun base(channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat).setColor(0xFFFF5A3D.toInt()).setOnlyAlertOnce(true).setAutoCancel(true).setContentIntent(openApp(context))

    private fun send(name: String, id: Long): PendingIntent = PendingIntent.getBroadcast(
        context, id.toInt(), Intent(context, NoticeReceiver::class.java).setAction(name).putExtra(ID, id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Goes to the service, because a tap here is what allows it to start from the background. */
    private fun resume(id: Long): PendingIntent = PendingIntent.getForegroundService(
        context, id.toInt(), Intent(context, DownloadService::class.java).setAction(RESUME).putExtra(ID, id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val PROGRESS = "progress"
        private const val FINISHED = "finished"
        private const val STOPPED = "stopped"
        private const val UPDATES = "updates"
        private const val GROUP = "downloads"
        const val SUMMARY = 1
        private const val SEVERAL = 2
        private const val INTERRUPTED = 3
        private const val UPDATE = 4
        private const val CANCELLED_MS = 10_000L
        const val PAUSE = "pause"
        const val CANCEL = "cancel"
        const val RESUME = "resume"
        const val ID = "id"

        val Long.progressId get() = toInt() + 100
        private val Long.outcomeId get() = toInt() + 1_000_100
        private val DownloadItem.outcomeId get() = id.outcomeId

        private fun openApp(context: Context, playId: Long = -1, code: Int = playId.toInt(), more: Intent.() -> Unit = {}): PendingIntent = PendingIntent.getActivity(
            context, code,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.PLAY, playId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).apply(more),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/** Pause and Cancel in a notification. */
class NoticeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = App.of(context)
        val id = intent.getLongExtra(Notices.ID, -1)
        val work = when (intent.action) {
            Notices.PAUSE -> app.queue.pause(id)
            Notices.CANCEL -> app.queue.remove(id, deleteFile = false)
            else -> return
        }
        val pending = goAsync()
        app.scope.launch { try { work.join() } finally { pending.finish() } }
    }
}
