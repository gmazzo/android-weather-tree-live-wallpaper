package io.github.gmazzo.android.livewallpaper.weather.engine.scenes

import io.github.gmazzo.android.livewallpaper.weather.WeatherType
import io.github.gmazzo.android.livewallpaper.weather.engine.WeatherShader
import io.github.gmazzo.android.livewallpaper.weather.engine.models.Models
import io.github.gmazzo.android.livewallpaper.weather.engine.textures.Textures
import io.github.gmazzo.android.livewallpaper.weather.engine.things.Things
import io.github.gmazzo.android.livewallpaper.weather.engine.time.Clock
import io.github.gmazzo.android.livewallpaper.weather.engine.timeofday.TimeOfDay
import io.github.gmazzo.android.livewallpaper.weather.engine.timeofday.TimeOfDayTint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject
import javax.inject.Named
import kotlin.random.Random

/**
 * Helper class to reduce the boilerplate of passing dependencies to the scene hierarchy.
 */
interface SceneDependencies {
    val landscape: Boolean
    val random: Random
    val clock: MutableStateFlow<Clock>
    val shader: WeatherShader
    val coroutineScope: CoroutineScope
    val weather: MutableStateFlow<WeatherType>
    val models: Models
    val textures: Textures
    val things: Things
    val timeOfDay: TimeOfDay
    val timeOfDayTint: TimeOfDayTint

    class Impl @Inject constructor(
        @param:Named("landscape") override val landscape: Boolean,
        override val random: Random,
        @param:Named("real") override val clock: MutableStateFlow<Clock>,
        override val shader: WeatherShader,
        @param:Named("scene") override val coroutineScope: CoroutineScope,
        override val weather: MutableStateFlow<WeatherType>,
        override val models: Models,
        override val textures: Textures,
        override val things: Things,
        override val timeOfDay: TimeOfDay,
        override val timeOfDayTint: TimeOfDayTint
    ) : SceneDependencies

}
