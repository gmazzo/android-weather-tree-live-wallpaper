package io.github.gmazzo.android.livewallpaper.weather.engine.things

import android.opengl.GLES20
import android.opengl.GLES20.GL_ONE
import android.opengl.GLES20.GL_ONE_MINUS_SRC_COLOR
import androidx.compose.ui.graphics.Color
import io.github.gmazzo.android.livewallpaper.weather.R
import io.github.gmazzo.android.livewallpaper.weather.engine.SecondTexture
import io.github.gmazzo.android.livewallpaper.weather.engine.Vector
import io.github.gmazzo.android.livewallpaper.weather.engine.WeatherShader
import io.github.gmazzo.android.livewallpaper.weather.engine.models.Models
import io.github.gmazzo.android.livewallpaper.weather.engine.textures.Textures
import io.github.gmazzo.android.livewallpaper.weather.engine.time.Clock
import io.github.gmazzo.android.livewallpaper.weather.engine.timeofday.TimeOfDay
import io.github.gmazzo.android.livewallpaper.weather.engine.withTint
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject
import javax.inject.Named
import kotlin.math.min

class ThingSun @Inject constructor(
    shader: WeatherShader,
    models: Models,
    textures: Textures,
    @param:Named("real") private val clock: MutableStateFlow<Clock>,
    private val timeOfDay: TimeOfDay,
) : Thing(
    shader,
    model = models[R.raw.plane_16x16],
    texture = textures[R.raw.sun]
) {

    private val sunBlend = textures[R.raw.sun_blend]

    init {
        scale = Vector(2f)
        color = Color(1f, 1f, .95f, 1f)
    }

    override fun render() = shader.modelView.push {
        val timeElapsed = clock.value.elapsedSeconds

        GLES20.glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_COLOR)
        translate(origin.x, origin.y, origin.z)
        scaleBy(scale.x, scale.y, scale.z)
        rotate((timeElapsed * 12f) % 360f, 0f, 1f, 0f)

        shader.uv.push {
            val angle = (timeElapsed * 18f) % 360f

            translate(.5f, .5f, 0f)
            rotate(angle, 0f, 0f, 1f)
            translate(-.5f, -.5f, 0f)

            shader.withTint(color) {
                model.render(sunBlend, texture, SecondTexture.MODULATE)
            }
        }
    }

    override fun update() {
        val altitude = 215f * timeOfDay.sunPosition

        origin = origin.copy(z = min(altitude - 90f, 0f))
        super.update()
    }

}
