package io.github.gmazzo.android.livewallpaper.weather.engine

import android.opengl.GLES20.GL_ONE
import android.opengl.GLES20.GL_ONE_MINUS_SRC_ALPHA
import android.opengl.GLES20.GL_ONE_MINUS_SRC_COLOR
import android.opengl.GLES20.GL_SRC_ALPHA
import android.opengl.GLES20.GL_ZERO
import androidx.annotation.FloatRange
import androidx.annotation.IntDef
import androidx.compose.ui.graphics.Color

@Retention(AnnotationRetention.SOURCE)
@IntDef(GL_ZERO, GL_ONE, GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE_MINUS_SRC_COLOR)
annotation class GLBlendFactor

inline fun <R> WeatherShader.withTint(color: Color, alpha: Float = color.alpha, block: () -> R) =
    withTint(color.red, color.green, color.blue, alpha, block)

inline fun <R> WeatherShader.withTint(
    @FloatRange(from = 0.0, to = 1.0) r: Float,
    @FloatRange(from = 0.0, to = 1.0) g: Float,
    @FloatRange(from = 0.0, to = 1.0) b: Float,
    @FloatRange(from = 0.0, to = 1.0) a: Float,
    block: () -> R
): R {
    val previous = tint.copyOf()

    tint[0] = r; tint[1] = g; tint[2] = b; tint[3] = a
    try {
        return block()

    } finally {
        previous.copyInto(tint)
    }
}

/** Runs [block] lighting the geometry with the given [lights] (and only them) */
inline fun <R> WeatherShader.withLights(vararg lights: Light, block: () -> R): R {
    val previous = this.lights.map { it.enabled }

    this.lights.forEach { it.enabled = it in lights }
    this.lighting = true
    try {
        return block()

    } finally {
        this.lighting = false
        this.lights.forEachIndexed { i, light -> light.enabled = previous[i] }
    }
}

inline fun <R> WeatherShader.withFog(block: () -> R): R {
    fog.enabled = true
    try {
        return block()

    } finally {
        fog.enabled = false
    }
}
