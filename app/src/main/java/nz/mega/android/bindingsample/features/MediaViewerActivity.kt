package nz.mega.android.bindingsample.features

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.TextView
import android.widget.VideoView
import androidx.exifinterface.media.ExifInterface
import java.io.File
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
                player.setOnErrorListener { _, what, extra ->
                    status.text = "Unable to play this video (code $what/$extra) or transfer quota was reached."
                    true
                }
                player.setVideoPath(url)
            }
        } else {
            val image = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
            root.addView(image, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            worker.execute {
                val temp = File.createTempFile("preview-", ".img", cacheDir)
                try {
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15000
                        readTimeout = 30000
                    }
                    try {
                        val code = conn.responseCode
                        if (code == 507) error("MEGA transfer quota reached.")
                        if (code !in 200..299) error("Unable to load image (HTTP $code).")
                        conn.inputStream.use { input ->
                            temp.outputStream().use { output -> input.copyTo(output) }
                        }
                    } finally {
                        conn.disconnect()
                    }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(temp.absolutePath, bounds)
                    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Unsupported image format." }
                    var sample = 1
                    while (bounds.outWidth / sample > 4096 || bounds.outHeight / sample > 4096) sample *= 2
                    val decoded = BitmapFactory.decodeFile(
                        temp.absolutePath,
                        BitmapFactory.Options().apply { inSampleSize = sample }
                    ) ?: error("Unable to display image.")
                    val bitmap = applyExifOrientation(temp.absolutePath, decoded)
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            image.setImageBitmap(bitmap)
                            status.text = ""
                        }
                    }
                } catch (e: Exception) {
                    val msg = e.message?.takeIf { it.isNotBlank() } ?: "Unable to load image or transfer quota was reached."
                    runOnUiThread { if (!isFinishing && !isDestroyed) status.text = msg }
                } finally {
                    temp.delete()
                }
            }
        }
    }

    private fun applyExifOrientation(path: String, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.preScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.preScale(-1f, 1f) }
            else -> return bitmap
        }
        val transformed = runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrNull() ?: return bitmap
        if (transformed !== bitmap) bitmap.recycle()
        return transformed
    }

    override fun onDestroy() { video?.stopPlayback(); worker.shutdownNow(); super.onDestroy() }
}
