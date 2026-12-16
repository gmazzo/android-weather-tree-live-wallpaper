package io.github.gmazzo.android.livewallpaper.weather.engine.scenes

import androidx.compose.ui.graphics.Color
import io.github.gmazzo.android.livewallpaper.weather.R
import io.github.gmazzo.android.livewallpaper.weather.engine.Vector
import io.github.gmazzo.android.livewallpaper.weather.engine.particles.ParticlesRain
import io.github.gmazzo.android.livewallpaper.weather.engine.toArray
import io.github.gmazzo.android.livewallpaper.weather.engine.withLights
import javax.inject.Inject

@SceneScoped
class SceneRain @Inject constructor(
    dependencies: SceneDependencies,
    private val particles: ParticlesRain,
) : Scene(
    dependencies,
    background = R.drawable.storm_bg,
) {

    private val particleRainOrigin = Vector(0f, 25f, 10f)

    override val backgroundTint = Color.White

    override val cloudsColor = Color.White

    override fun draw() = shader.withLights(shader.lights[0]) {
        super.draw()

        val light = shader.lights[0]
        timeOfDayTint.color.toArray(light.diffuse)
        light.diffuse.copyInto(light.ambient)
        Unit
    }

    override fun drawBackground() {
        super.drawBackground()

        renderRain()
    }

    private fun renderRain() = shader.modelView.push {
        translate(0f, 0f, -5f)

        particles.update(clock.value.deltaSeconds)
        particles.render(particleRainOrigin)
    }

}
