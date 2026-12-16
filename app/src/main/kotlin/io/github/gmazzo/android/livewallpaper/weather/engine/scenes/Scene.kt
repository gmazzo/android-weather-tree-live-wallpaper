@file:Suppress("LeakingThis")

package io.github.gmazzo.android.livewallpaper.weather.engine.scenes

import android.opengl.GLES20
import android.opengl.GLES20.GL_ONE
import android.opengl.GLES20.GL_ONE_MINUS_SRC_ALPHA
import android.opengl.GLES20.GL_SRC_ALPHA
import androidx.annotation.CallSuper
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import io.github.gmazzo.android.livewallpaper.weather.R
import io.github.gmazzo.android.livewallpaper.weather.engine.AnimPlayer
import io.github.gmazzo.android.livewallpaper.weather.engine.SecondTexture
import io.github.gmazzo.android.livewallpaper.weather.engine.things.Things.Companion.WIND_SPEED
import io.github.gmazzo.android.livewallpaper.weather.engine.timeofday.TimeOfDay.Companion.GOLDER_HOUR_FACTOR
import io.github.gmazzo.android.livewallpaper.weather.engine.withTint
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.Closeable
import javax.inject.Inject

@SceneScoped
sealed class Scene(
    dependencies: SceneDependencies,
    @DrawableRes background: Int,
    private val withSunAndMoon: Boolean = false,
    private val withStars: Boolean = false,
) : SceneDependencies by dependencies, Closeable {

    private val treesAnim = AnimPlayer(0, 19, 5f, false)
    private var treesAnimateDelay = 5f

    private val backgroundModel = models[R.raw.plane_16x16]
    private val backgroundTexture = textures[background]
    open val backgroundTint: Color get() = timeOfDayTint.color
    open val cloudsColor: Color get() = timeOfDayTint.color

    private val starModel = models[R.raw.stars]
    private val starTexture = textures[R.drawable.stars]
    private val starNoiseTexture = textures[R.drawable.noise]

    private val treesTerrainModel = models[R.raw.trees_overlay_terrain]
    private val treesGrassModel = models[R.raw.grass_overlay]
    private val treesTreeModel = models[R.raw.trees_overlay]
    private val treesTexture = textures[R.drawable.trees_overlay]

    @CallSuper
    open fun draw() = shader.modelView.push {
        timeOfDayTint.update()
        things.update()

        drawBackground()

        // TODO get rid of this and use a straight forward coordinates system
        translate(0f, 0f, 40f)
        drawForeground()
    }

    @CallSuper
    open fun drawForeground() {
        things.render(foreground = false)
        drawTrees()
        things.render(foreground = true)
    }

    @Inject
    fun load() {
        if (withSunAndMoon) {
            things.spawnSun()
            things.spawnMoon()
        }

        coroutineScope.launch {
            weather.collectLatest {
                things.spawnClouds(it.clouds)
                things.spawnWisps(it.wisps)
            }
        }
    }

    override fun close() {
        coroutineScope.cancel()
    }

    @CallSuper
    protected open fun drawBackground() = shader.modelView.push {
        translate(0f, 250f, 35f)
        scaleBy(40f, 20f, 20f)

        shader.uv.push {
            backgroundTexture.bind()
            GLES20.glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
            translate((WIND_SPEED * clock.value.elapsedSeconds * -.005f) % 1f, 0f, 0f)

            shader.withTint(backgroundTint, alpha = 1f) {
                backgroundModel.render()
            }

            if (withStars) {
                renderStars()
            }
        }
    }

    private fun renderStars() {
        val factor = GOLDER_HOUR_FACTOR / 2
        val alpha = ((-timeOfDay.sunPosition + factor) / factor).coerceIn(0f, 1f)

        if (alpha > 0) {
            GLES20.glBlendFunc(GL_SRC_ALPHA, GL_ONE)
            // the noise scrolls horizontally (the UVs wrap around, so no need to offset the other axes)
            shader.uv.translate((.1f * clock.value.elapsedSeconds) % 1f, 0f, 0f)

            shader.withTint(1f, 1f, 1f, alpha) {
                starModel.render(starNoiseTexture, starTexture, SecondTexture.MODULATE)
            }
        }
    }

    private fun drawTrees() = shader.modelView.push {
        if (treesAnim.count > 0) {
            treesAnimateDelay -= clock.value.deltaSeconds

            if (treesAnimateDelay <= 0f) {
                treesAnimateDelay = 3f + (7f * random.nextFloat())
                treesAnim.reset()
            }
        }

        treesTexture.bind()

        if (landscape) translate(2f, 70f, -65f)
        else translate(-8f, 70f, -70f)

        scaleBy(5f, 5f, 5f)
        GLES20.glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
        treesTerrainModel.render()

        treesGrassModel.animator = treesAnim
        treesTreeModel.animator = treesAnim
        treesAnim.update(clock.value.deltaSeconds)

        treesTreeModel.render()
        treesGrassModel.render()
    }

}
