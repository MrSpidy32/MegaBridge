package nz.mega.android.bindingsample.features

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import nz.mega.android.bindingsample.DemoAndroidApplication
import nz.mega.android.bindingsample.presentation.login.MainActivity
import nz.mega.sdk.LocalServerBridge
import nz.mega.sdk.MegaShare
import java.net.Inet4Address
import java.util.concurrent.Executors

data class ServerState(val webdav: String? = null, val ftp: String? = null, val webdavLan: Boolean = false, val ftpLan: Boolean = false, val error: String? = null)
object ServerStatus {
    internal val mutable = MutableStateFlow(ServerState())
    val state = mutable.asStateFlow()
}

class ServerService : Service() {
    private val worker = Executors.newSingleThreadExecutor()
    private val api get() = (application as DemoAndroidApplication).getMegaApi()

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("servers", "MEGA servers", NotificationManager.IMPORTANCE_LOW))
        startForeground(23, notification())
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 1, Intent(this, ServerService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, "servers").setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("MEGA server running").setContentText("Tap to open MegaBridge")
            .setContentIntent(open).setOngoing(true).addAction(0, "Stop", stop).build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val command = intent?.action ?: "stop"
        worker.execute {
            if (command == "stop") {
                LocalServerBridge.stopWebdav(api); LocalServerBridge.stopFtp(api)
                ServerStatus.mutable.value = ServerState()
                stopSelf(startId)
                return@execute
            }
            val node = api.getNodeByHandle(intent?.getLongExtra("handle", -1L) ?: -1L)
            if (api.isLoggedIn() == 0 || node == null || !node.isFolder || api.getAccess(node) != MegaShare.ACCESS_OWNER) {
                ServerStatus.mutable.value = ServerStatus.mutable.value.copy(error = "Sign in and select a folder first.")
                if (ServerStatus.mutable.value.webdav == null && ServerStatus.mutable.value.ftp == null) stopSelf(startId)
                return@execute
            }
            val lan = intent?.getBooleanExtra("lan", false) == true
            val url = try {
                if (command == "webdav") LocalServerBridge.webdav(api, node, !lan) else LocalServerBridge.ftp(api, node, !lan)
            } catch (_: Exception) { null }
            val display = if (lan && url != null) lanAddress()?.let { url.replace("127.0.0.1", it) } ?: url else url
            val state = ServerStatus.mutable.value
            ServerStatus.mutable.value = when (command) {
                "webdav" -> state.copy(webdav = display, webdavLan = lan && url != null, error = if (url == null) "Could not start WebDAV. Check whether port 8080 is in use." else if (lan && display == url) "Server is listening on all interfaces; no LAN address was found." else null)
                "ftp" -> state.copy(ftp = display, ftpLan = lan && url != null, error = if (url == null) "Could not start FTP. Check whether port 2121 is in use." else if (lan && display == url) "Server is listening on all interfaces; no LAN address was found." else null)
                else -> state.copy(error = "Unknown server command")
            }
            if (ServerStatus.mutable.value.webdav == null && ServerStatus.mutable.value.ftp == null) stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun lanAddress(): String? {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.getLinkProperties(cm.activeNetwork)?.linkAddresses?.map { it.address }
            ?.firstOrNull { it is Inet4Address && it.isSiteLocalAddress && !it.isLoopbackAddress }?.hostAddress
        if (active != null) return active
        return runCatching {
            java.net.NetworkInterface.getNetworkInterfaces()?.asSequence()
                ?.filter { it.isUp && !it.isLoopback }
                ?.flatMap { it.inetAddresses.asSequence() }
                ?.firstOrNull { it is Inet4Address && it.isSiteLocalAddress && !it.isLoopbackAddress }
                ?.hostAddress
        }.getOrNull()
    }

    override fun onDestroy() {
        LocalServerBridge.stopWebdav(api); LocalServerBridge.stopFtp(api)
        ServerStatus.mutable.value = ServerState()
        worker.shutdownNow()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
