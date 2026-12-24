package com.example.platform.files

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import android.media.ExifInterface
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class)
class AttachedPhotoTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun largeSidewaysPhotoIsShrunkAndTurnedUpright() {
        val file = File(context.cacheDir, "receipt_preview/p.jpg").apply { parentFile!!.mkdirs() }
        file.outputStream().use { Bitmap.createBitmap(4000, 2000, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(file.path).apply { setAttribute(ExifInterface.TAG_ORIENTATION, "6"); saveAttributes() } // rotate 90
        val jpeg = AttachedPhoto.read(context, Uri.fromFile(file)).imageJpeg!!
        val out = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
        assertEquals(800 to 1600, out.width to out.height)
        // The camera app gets a content link to this folder, so the provider must cover it.
        assertEquals("content", FileProvider.getUriForFile(context, "${context.packageName}.updates", file).scheme)
    }

    @Test
    fun nonPhotoGivesReadableError() {
        val file = File(context.cacheDir, "x.jpg").apply { writeText("not a photo") }
        assertThrows(IllegalStateException::class.java) { AttachedPhoto.read(context, Uri.fromFile(file)) }
    }
}
