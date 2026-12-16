package io.github.gmazzo.android.livewallpaper.weather.engine.things

import android.opengl.GLES20
import android.opengl.GLES20.GL_ONE
import android.opengl.GLES20.GL_ONE_MINUS_SRC_ALPHA
import androidx.annotation.CallSuper
import androidx.compose.ui.graphics.Color
import io.github.gmazzo.android.livewallpaper.weather.engine.GLBlendFactor
import io.github.gmazzo.android.livewallpaper.weather.engine.Vector
import io.github.gmazzo.android.livewallpaper.weather.engine.WeatherShader
import io.github.gmazzo.android.livewallpaper.weather.engine.models.Model
import io.github.gmazzo.android.livewallpaper.weather.engine.textures.Texture
import io.github.gmazzo.android.livewallpaper.weather.engine.withTint

sealed class Thing(
    protected val shader: WeatherShader,
    protected val model: Model,
    protected open val texture: Texture,
) {

    var foreground: Boolean = false

    open var color = Color.White

    var deleted: Boolean = false
        private set

    var origin = Vector()

    var scale: Vector = Vector(1f)

    fun delete() {
        deleted = true
    }

    open fun render() =
        render(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)

    protected fun render(
        @GLBlendFactor sourceBlendFactor: Int,
        @GLBlendFactor destBlendFactor: Int,
    ) = shader.modelView.push {
        translate(origin.x, origin.y, origin.z)
        scaleBy(scale.x, scale.y, scale.z)

        GLES20.glBlendFunc(sourceBlendFactor, destBlendFactor)
        texture.bind()

        shader.withTint(color) {
            model.render()
        }
    }

    @CallSuper
    open fun update() {
    }

}
