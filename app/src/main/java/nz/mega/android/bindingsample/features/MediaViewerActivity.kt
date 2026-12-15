package nz.mega.android.bindingsample.features

import android.app.Activity
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.TextView
import android.widget.VideoView
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Playback is served by the SDK's loopback HTTP server; MEGA's transfer quota applies. */
class MediaViewerActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private var video: VideoView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra("url") ?: run { finish(); return }
        if (!url.startsWith("http://127.0.0.1:")) { finish(); return }
        title = intent.getStringExtra("name") ?: "Viewer"
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xff111111.toInt()) }
        val status = TextView(this).apply { text = "Loading…"; setTextColor(-1); gravity = Gravity.CENTER }
        root.addView(status, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(root)
        if (intent.getBooleanExtra("video", false)) {
            video = VideoView(this).also { player ->
                root.addView(player, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
                player.setMediaController(MediaController(this).apply { setAnchorView(player) })
                player.setOnPreparedListener { status.text = ""; player.start() }
                player.setOnErrorListener { _, _, _ -> status.text = "Unable to play this video or transfer quota was reached."; true }
                player.setVideoPath(url)
            }
        } else {
            val image = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
            root.addView(image, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            worker.execute {
                try {
                    fun open(): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 15000; readTimeout = 30000 }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    open().let { c -> try { c.inputStream.use { BitmapFactory.decodeStream(it, null, bounds) } } finally { c.disconnect() } }
                    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Unsupported image" }
                    var sample = 1
                    while (bounds.outWidth / sample > 4096 || bounds.outHeight / sample > 4096) sample *= 2
                    val bitmap = open().let { c -> try { c.inputStream.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } } finally { c.disconnect() } }
                    runOnUiThread { if (!isFinishing && !isDestroyed) { image.setImageBitmap(bitmap); status.text = if (bitmap == null) "Unable to display image" else "" } }
                } catch (_: Exception) { runOnUiThread { if (!isFinishing && !isDestroyed) status.text = "Unable to load image or transfer quota was reached." } }
            }
        }
    }

    override fun onDestroy() { video?.stopPlayback(); worker.shutdownNow(); super.onDestroy() }
}
