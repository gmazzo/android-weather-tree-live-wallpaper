package io.github.gmazzo.android.livewallpaper.weather.engine.things

import androidx.compose.ui.graphics.Color
import io.github.gmazzo.android.livewallpaper.weather.R
import io.github.gmazzo.android.livewallpaper.weather.engine.FixedPipeline
import io.github.gmazzo.android.livewallpaper.weather.engine.Vector
import io.github.gmazzo.android.livewallpaper.weather.engine.models.Models
import io.github.gmazzo.android.livewallpaper.weather.engine.pushMatrix
import io.github.gmazzo.android.livewallpaper.weather.engine.textures.Textures
import io.github.gmazzo.android.livewallpaper.weather.engine.time.Clock
import io.github.gmazzo.android.livewallpaper.weather.engine.timeofday.TimeOfDay
import io.github.gmazzo.android.livewallpaper.weather.engine.withColor
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject
import javax.inject.Named
import javax.microedition.khronos.opengles.GL10.GL_MODELVIEW
import javax.microedition.khronos.opengles.GL10.GL_MODULATE
import javax.microedition.khronos.opengles.GL10.GL_ONE
import javax.microedition.khronos.opengles.GL10.GL_ONE_MINUS_SRC_COLOR
import javax.microedition.khronos.opengles.GL10.GL_TEXTURE
import kotlin.math.min

class ThingSun @Inject constructor(
    gl: FixedPipeline,
    models: Models,
    textures: Textures,
    @param:Named("real") private val clock: MutableStateFlow<Clock>,
    private val timeOfDay: TimeOfDay,
) : Thing(
    gl,
    model = models[R.raw.plane_16x16],
    texture = textures[R.raw.sun]
) {

    private val sunBlend = textures[R.raw.sun_blend]

    init {
        scale = Vector(2f)
        color = Color(1f, 1f, .95f, 1f)
    }

    override fun render() = gl.pushMatrix(GL_MODELVIEW) {
        val timeElapsed = clock.value.elapsedSeconds

        gl.glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_COLOR)
        gl.glTranslatef(origin.x, origin.y, origin.z)
        gl.glScalef(scale.x, scale.y, scale.z)
        gl.glRotatef((timeElapsed * 12f) % 360f, 0f, 1f, 0f)

        pushMatrix(GL_TEXTURE) {
            val angle = (timeElapsed * 18f) % 360f

            gl.glTranslatef(.5f, .5f, 0f)
            gl.glRotatef(angle, 0f, 0f, 1f)
            gl.glTranslatef(-.5f, -.5f, 0f)

            withColor(color) {
                model.render(sunBlend, texture, GL_MODULATE)
            }
        }
    }

    override fun update() {
        val altitude = 215f * timeOfDay.sunPosition

        origin = origin.copy(z = min(altitude - 90f, 0f))
        super.update()
    }

}
