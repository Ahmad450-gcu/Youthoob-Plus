package youthoob.android

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Keeps the app alive while it downloads, and shows how far it is. The work itself is done by [AppState.downloads]. */
class DownloadService : Service() {
    private val scope = MainScope()
    private var job: Job? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW))
        val kind = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, ID, notification("Youthoob+", 0, "Working"), kind)
        if (job?.isActive != true) job = scope.launch {
            val state = (application as YouthoobApp).state
            val downloads = state.downloads
            while (true) {
                val waiting = downloads.items.filter { !it.done && it.error == null }
                val now = waiting.maxByOrNull { it.progress }
                val clip = state.clipProgress
                if (now != null) manager.notify(ID, notification(now.video.title, (now.progress * 100).toInt()))
                else if (clip != null) manager.notify(ID, notification("Clip", (clip * 100).toInt(), "Saving"))
                else break
                delay(1000)
            }
            stop()
        }
        return START_NOT_STICKY
    }

    private fun notification(title: String, percent: Int, what: String = "Downloading") = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.icon_one_color).setContentTitle(title).setContentText("$what: $percent%").setProgress(100, percent, percent == 0)
        .setOngoing(true).setOnlyAlertOnce(true)
        .setContentIntent(PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build()

    private fun stop() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Android 15 allows six hours a day. */
    override fun onTimeout(startId: Int, fgsType: Int) = stop()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val CHANNEL = "downloads"
        const val ID = 2
    }
}
