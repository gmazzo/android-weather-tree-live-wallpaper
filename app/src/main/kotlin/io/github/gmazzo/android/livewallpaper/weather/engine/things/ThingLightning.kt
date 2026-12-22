package io.github.gmazzo.android.livewallpaper.weather.engine.things

import android.opengl.GLES20
import android.opengl.GLES20.GL_ONE
import android.opengl.GLES20.GL_SRC_ALPHA
import io.github.gmazzo.android.livewallpaper.weather.R
import io.github.gmazzo.android.livewallpaper.weather.engine.SecondTexture
import io.github.gmazzo.android.livewallpaper.weather.engine.Vector
import io.github.gmazzo.android.livewallpaper.weather.engine.WeatherShader
import io.github.gmazzo.android.livewallpaper.weather.engine.models.Models
import io.github.gmazzo.android.livewallpaper.weather.engine.nextFloat
import io.github.gmazzo.android.livewallpaper.weather.engine.textures.Textures
import io.github.gmazzo.android.livewallpaper.weather.engine.time.Clock
import io.github.gmazzo.android.livewallpaper.weather.engine.withLights
import io.github.gmazzo.android.livewallpaper.weather.engine.withTint
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject
import javax.inject.Named
import kotlin.random.Random

class ThingLightning @Inject constructor(
    random: Random,
    shader: WeatherShader,
    private val resources: Resources,
    @Named("real") private val clock: MutableStateFlow<Clock>,
) : Thing(
    shader,
    model = resources.models[random.nextInt(resources.models.size)],
    texture = resources.lightningPiecesCore,
) {

    init {
        origin = Vector(
            random.nextFloat(-25f, 25f),
            random.nextFloat(95f, 168f),
            20f
        )
        if (random.nextInt(2) == 0) {
            scale = scale.let { it.copy(z = it.z * -1f) }
        }
    }

    override fun render() = shader.modelView.push {
        shader.withLights(shader.lights[0]) {
            GLES20.glBlendFunc(GL_SRC_ALPHA, GL_ONE)
            translate(origin.x, origin.y, origin.z)
            scaleBy(scale.x, scale.x, scale.x)

            shader.withTint(color) {
                model.render(resources.lightningPiecesGlow, texture, SecondTexture.ADD)
            }
        }
    }

    override fun update() {
        super.update()

        color = color.copy(alpha = color.alpha - 2f * clock.value.deltaSeconds)
        if (color.alpha <= 0f) {
            delete()
        }
    }

    class Resources @Inject constructor(
        models: Models,
        textures: Textures,
    ) {
        val lightning1 = models[R.raw.lightning1]
        val lightning2 = models[R.raw.lightning2]
        val lightning3 = models[R.raw.lightning3]
        val lightningPiecesCore = textures[R.raw.lightning_pieces_core]
        val lightningPiecesGlow = textures[R.raw.lightning_pieces_glow]

        val models = arrayOf(lightning1, lightning2, lightning3)
    }

}
