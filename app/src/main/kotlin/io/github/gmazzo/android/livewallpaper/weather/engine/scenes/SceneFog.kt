package io.github.gmazzo.android.livewallpaper.weather.engine.scenes

import androidx.compose.ui.graphics.Color
import io.github.gmazzo.android.livewallpaper.weather.R
import io.github.gmazzo.android.livewallpaper.weather.engine.toArray
import io.github.gmazzo.android.livewallpaper.weather.engine.withFog
import javax.inject.Inject

@SceneScoped
class SceneFog @Inject constructor(
    dependencies: SceneDependencies,
) : Scene(
    dependencies,
    background = R.drawable.bg1,
) {

    override val backgroundTint = Color.White

    override fun draw() = shader.withFog {
        with(shader.fog) {
            timeOfDayTint.color.toArray(color)
            start = -10f
            end = 190f
        }

        super.draw()
    }

}
