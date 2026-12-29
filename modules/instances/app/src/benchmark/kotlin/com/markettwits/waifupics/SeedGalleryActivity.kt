package com.markettwits.waifupics

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.TextView
import java.io.File

/** Shell-only fixture setup, outside measured launches. Never packaged in the public app. */
class SeedGalleryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        check(packageName == "com.markettwits.waifupics.benchmark")
        val dir = File(filesDir, "com.markettwits.waifupics").apply { mkdirs() }
        // Model a returning user. First-run hints otherwise intercept the benchmark's taps.
        File(dir, "nekoSettings").writeText(
            """{"theme":{"type":"com.markettwits.waifupics.settings.params.ColorTheme.System"},"guideMask":-1}"""
        )
        val bitmap = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888)
        val images = List(64) { index ->
            val file = File(dir, "sample-$index.png")
            bitmap.eraseColor(Color.HSVToColor(floatArrayOf(index * 47f % 360, 0.6f, 0.9f)))
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            Uri.fromFile(file)
        }
        bitmap.recycle()
        File(dir, "nekosApiImages").bufferedWriter().use { out ->
            out.write("[")
            for (id in 1..12_000) {
                if (id > 1) out.write(",")
                val time = 1767268800000L - id * 60000L
                val url = images[id % images.size].buildUpon().appendQueryParameter("id", id.toString()).build()
                out.write("""{"id":$id,"netUrl":"$url","width":400,"height":600,"created":$time,"protected":false}""")
            }
            out.write("]")
        }
        setContentView(TextView(this).apply { text = "Gallery ready" })
    }
}
