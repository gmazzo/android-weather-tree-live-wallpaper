package io.github.gmazzo.android.livewallpaper.weather.engine.scenes

import androidx.compose.ui.graphics.Color
import io.github.gmazzo.android.livewallpaper.weather.R
import io.github.gmazzo.android.livewallpaper.weather.engine.Vector
import io.github.gmazzo.android.livewallpaper.weather.engine.Wave
import io.github.gmazzo.android.livewallpaper.weather.engine.nextFloat
import io.github.gmazzo.android.livewallpaper.weather.engine.particles.ParticlesRain
import io.github.gmazzo.android.livewallpaper.weather.engine.things.ThingLightning
import io.github.gmazzo.android.livewallpaper.weather.engine.time.Clock
import io.github.gmazzo.android.livewallpaper.weather.engine.toArray
import io.github.gmazzo.android.livewallpaper.weather.engine.withLights
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Provider
import kotlin.time.Duration.Companion.milliseconds

@SceneScoped
class SceneStorm @Inject constructor(
    dependencies: SceneDependencies,
    private val particles: ParticlesRain,
    private val lightningProvider: Provider<ThingLightning>,
    @Named("real") private val realClock: MutableStateFlow<Clock>,
) : Scene(
    dependencies,
    background = R.drawable.storm_bg,
) {

    private val lightAmbientLight = FloatArray(4)
    private var lightFlashTime = 0f
    private var lightFlashX = 0f
    private val ambientLight = floatArrayOf(1f, 1f, 1f, 1f)
    private val position = floatArrayOf(0f, 0f, 0f, 1f)
    private val particleRainOrigin = Vector(0f, 25f, 10f)
    private val boltFrequency = 5f
    private val diffuseLight = floatArrayOf(1.5f, 1.5f, 1.5f, 1f)
    private val wave = Wave(0.0, 500.0, 0.0, .005)

    override val backgroundTint = Color.White

    override val cloudsColor = Color(.2f, .2f, .2f)

    override fun draw() {
        super.draw()

        timeOfDayTint.color.toArray(lightAmbientLight)
        if (random.nextFloat(0f, boltFrequency * .75f) < realClock.value.deltaSeconds) {
            spawnLightning()
        }
    }

    override fun drawBackground() {
        updateLightValues()

        if (lightFlashTime <= 0f) {
            shader.withLights(shader.lights[1]) {
                lightAmbientLight.copyInto(shader.lights[1].ambient)
                super.drawBackground()
            }

        } else {
            super.drawBackground()
        }

        renderRain()
    }

    private fun renderRain() = shader.modelView.push {
        translate(0f, 0f, -5f)

        particles.update(clock.value.deltaSeconds)
        particles.render(particleRainOrigin)
    }

    private fun spawnLightning() {
        val lightning = lightningProvider.get()

        lightning.origin = Vector(
            random.nextFloat(-25f, 25f),
            random.nextFloat(95f, 168f),
            20f
        )
        if (random.nextInt(2) == 0) {
            lightning.scale = lightning.scale.let { it.copy(z = it.z * -1f) }
        }
        things.add(lightning)
        lightFlashTime = .25f
        lightFlashX = lightning.origin.x
    }

    private fun updateLightValues() {
        val timeDelta = realClock.value.deltaSeconds

        wave.timeElapsed += (timeDelta * 1000).toInt().milliseconds

        val lightPosX = wave.cos.toFloat()

        if (lightFlashTime <= 0f) {
            position[0] = lightPosX

        } else {
            val flashRemaining = lightFlashTime / .25f
            position[0] =
                (lightFlashX * flashRemaining) + ((1f - flashRemaining) * lightPosX)

            lightFlashTime -= timeDelta
        }

        position[1] = 50f
        position[2] = wave.sin.toFloat()

        // this is the light used by the lightning bolts
        with(shader.lights[0]) {
            ambientLight.copyInto(ambient)
            diffuseLight.copyInto(diffuse)
            setPosition(shader.modelView, position[0], position[1], position[2], position[3])
        }
    }

}
