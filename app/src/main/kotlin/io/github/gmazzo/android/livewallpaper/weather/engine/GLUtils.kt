package io.github.gmazzo.android.livewallpaper.weather.engine

import androidx.annotation.FloatRange
import androidx.annotation.IntDef
import androidx.compose.ui.graphics.Color
import javax.microedition.khronos.opengles.GL10.GL_COLOR_BUFFER_BIT
import javax.microedition.khronos.opengles.GL10.GL_FOG
import javax.microedition.khronos.opengles.GL10.GL_LIGHT1
import javax.microedition.khronos.opengles.GL10.GL_LIGHTING
import javax.microedition.khronos.opengles.GL10.GL_MODELVIEW
import javax.microedition.khronos.opengles.GL10.GL_ONE
import javax.microedition.khronos.opengles.GL10.GL_ONE_MINUS_SRC_ALPHA
import javax.microedition.khronos.opengles.GL10.GL_PROJECTION
import javax.microedition.khronos.opengles.GL10.GL_SRC_ALPHA
import javax.microedition.khronos.opengles.GL10.GL_TEXTURE
import javax.microedition.khronos.opengles.GL10.GL_TEXTURE_2D
import javax.microedition.khronos.opengles.GL10.GL_ZERO

@Retention(AnnotationRetention.SOURCE)
@IntDef(GL_MODELVIEW, GL_PROJECTION, GL_TEXTURE)
annotation class GLMatrixMode

@Retention(AnnotationRetention.SOURCE)
@IntDef(GL_TEXTURE_2D, GL_FOG, GL_LIGHTING, GL_LIGHT1, GL_COLOR_BUFFER_BIT)
annotation class GLFlags

@Retention(AnnotationRetention.SOURCE)
@IntDef(GL_ZERO, GL_ONE, GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
annotation class GLBlendFactor

fun <R> FixedPipeline.withFlags(@GLFlags vararg flags: Int, block: FixedPipeline.() -> R): R {
    flags.forEach(::glEnable)
    try {
        return block()

    } finally {
        flags.forEach(::glDisable)
    }
}

fun <R> FixedPipeline.withColor(color: Color, alpha: Float = color.alpha, block: FixedPipeline.() -> R) =
    withColor(color.red, color.green, color.blue, alpha, block)

fun <R> FixedPipeline.withColor(
    @FloatRange(from = 0.0, to = 1.0) r: Float,
    @FloatRange(from = 0.0, to = 1.0) g: Float,
    @FloatRange(from = 0.0, to = 1.0) b: Float,
    @FloatRange(from = 0.0, to = 1.0) a: Float,
    block: FixedPipeline.() -> R
): R {
    val current = currentColor.copyOf()
    glColor4f(r, g, b, a)
    try {
        return block()

    } finally {
        glColor4f(current[0], current[1], current[2], current[3])
    }
}

fun <R> FixedPipeline.pushMatrix(@GLMatrixMode mode: Int, block: FixedPipeline.() -> R): R {
    glMatrixMode(mode)
    glPushMatrix()
    try {
        return block()

    } finally {
        glMatrixMode(mode)
        glPopMatrix()
    }
}
