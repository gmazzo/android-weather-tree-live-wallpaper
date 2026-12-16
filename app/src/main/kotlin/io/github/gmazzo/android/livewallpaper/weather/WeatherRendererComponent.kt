package io.github.gmazzo.android.livewallpaper.weather

import android.opengl.GLSurfaceView
import dagger.BindsInstance
import dagger.Subcomponent
import io.github.gmazzo.android.livewallpaper.weather.engine.WeatherShader
import io.github.gmazzo.android.livewallpaper.weather.engine.models.Models
import io.github.gmazzo.android.livewallpaper.weather.engine.scenes.SceneComponent
import io.github.gmazzo.android.livewallpaper.weather.engine.textures.Textures
import io.github.gmazzo.android.livewallpaper.weather.engine.timeofday.TimeOfDay
import kotlinx.coroutines.CoroutineScope
import javax.inject.Named

@WeatherRendererScoped
@Subcomponent(modules = [WeatherRendererModule::class])
interface WeatherRendererComponent {

    val shader: WeatherShader

    val timeOfDay: TimeOfDay

    val textures: Textures

    val models: Models

    @get:Named("renderer")
    val coroutineScope: CoroutineScope

    val sceneFactory: SceneComponent.Factory

    @Subcomponent.Factory
    fun interface Factory {
        fun create(
            @BindsInstance view: GLSurfaceView,
            @BindsInstance shader: WeatherShader,
            @BindsInstance @Named("fastTime") fastTime: Boolean,
        ): WeatherRendererComponent
    }

}
