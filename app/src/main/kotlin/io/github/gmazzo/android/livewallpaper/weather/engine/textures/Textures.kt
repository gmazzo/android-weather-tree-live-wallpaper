package io.github.gmazzo.android.livewallpaper.weather.engine.textures

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLException
import android.opengl.GLUtils
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import io.github.gmazzo.android.livewallpaper.weather.WeatherRendererScoped
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.microedition.khronos.opengles.GL10.GL_LINEAR
import javax.microedition.khronos.opengles.GL10.GL_LUMINANCE
import javax.microedition.khronos.opengles.GL10.GL_REPEAT
import javax.microedition.khronos.opengles.GL10.GL_RGB
import javax.microedition.khronos.opengles.GL10.GL_RGBA
import javax.microedition.khronos.opengles.GL10.GL_TEXTURE_2D
import javax.microedition.khronos.opengles.GL10.GL_TEXTURE_MAG_FILTER
import javax.microedition.khronos.opengles.GL10.GL_TEXTURE_MIN_FILTER
import javax.microedition.khronos.opengles.GL10.GL_TEXTURE_WRAP_S
import javax.microedition.khronos.opengles.GL10.GL_TEXTURE_WRAP_T
import javax.microedition.khronos.opengles.GL10.GL_UNSIGNED_BYTE
import kotlin.math.absoluteValue

@WeatherRendererScoped
class Textures @Inject constructor(
    private val resources: Resources,
) : Closeable {

    private val textures = mutableMapOf<Int, Texture>()

    operator fun get(@DrawableRes @RawRes resId: Int) = textures.getOrPut(resId) {
        val buffer = IntArray(1)
        GLES20.glGenTextures(1, buffer, 0)

        val glId = buffer[0]
        check(glId > 0) {
            "Failed to load texture ${resources.getResourceName(resId)} (resId=$resId, errorCode=${GLES20.glGetError()})"
        }

        GLES20.glBindTexture(GL_TEXTURE_2D, glId)
        GLES20.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
        GLES20.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        GLES20.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT)
        GLES20.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_REPEAT)

        when (val type = resources.getResourceTypeName(resId)) {
            "drawable" -> loadBitmap(resId)
            "raw" -> loadTGA(resId)
            else -> error("Unsupported resource '$type' for resId=$resId")
        }

        Texture(
            name = resources.getResourceName(resId),
            resId = resId,
            glId = glId
        )
    }

    private fun loadBitmap(@DrawableRes resId: Int) {
        val bitmap = BitmapFactory.decodeResource(resources, resId)
        try {
            GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0)

        } finally {
            bitmap.recycle()
        }
    }

    private fun loadTGA(@RawRes resId: Int) {
        resources.openRawResource(resId).use { input ->
            val header = ByteArray(18)
            input.read(header)

            val width = (header[13].unsigned shl 8) + header[12].unsigned
            val height = (header[15].unsigned shl 8) + header[14].unsigned
            val bpp = header[16].unsigned

            if (width <= 0 || height <= 0 || bpp !in arrayOf(24, 32, 8)) {
                throw IOException("Invalid header data for resId=$resId")
            }

            val bytesPerPixel = bpp / 8
            val imageSize = bytesPerPixel * width * height
            val imageData = ByteArray(imageSize)
            input.read(imageData)

            (0 until (imageSize - 2) step bytesPerPixel).forEach { i ->
                val tmp = imageData[i]
                imageData[i] = imageData[i + 2]
                imageData[i + 2] = tmp
            }

            val format = when (bpp) {
                8 -> GL_LUMINANCE
                24 -> GL_RGB
                32 -> GL_RGBA
                else -> throw IllegalArgumentException("Unknown format for resId=$resId; bpp=$bpp")
            }

            GLES20.glTexImage2D(
                GL_TEXTURE_2D,
                0,
                format,
                width,
                height,
                0,
                format,
                GL_UNSIGNED_BYTE,
                ByteBuffer.wrap(imageData)
            )
        }
    }

    override fun close() {
        val ids = textures.values.map(Texture::glId).toIntArray()
        textures.clear()

        try {
            GLES20.glDeleteTextures(ids.size, ids, 0)

        } catch (e: GLException) {
            Log.w("Textures","glDeleteTextures failed", e)
        }
    }

    private val Byte.unsigned get() = toInt().absoluteValue

}
