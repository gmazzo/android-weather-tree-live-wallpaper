package io.github.gmazzo.android.livewallpaper.weather.actions

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.UiController
import io.github.gmazzo.android.livewallpaper.weather.WeatherView
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

class AdvanceTime(
    private val amount: Duration,
    private val step: Duration = 100.milliseconds,
    private val onTimeOffset: (Duration) -> Unit,
) : AwaitRenderer() {

    private val animationsDisabled
        get() = Settings.Global.getFloat(
            ApplicationProvider.getApplicationContext<Context>().contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        ) == 0f

    override fun getDescription() =
        "Advances the time by ${amount}ms"

    override fun perform(uiController: UiController, view: WeatherView) {
        advanceTime(view, amount)
    }

    private fun advanceTime(view: WeatherView, amount: Duration) {
        if (animationsDisabled) {
            onTimeOffset(amount)
            return
        }

        view.renderer.postRender {
            if (amount > Duration.ZERO) {
                onTimeOffset(if (amount > step) step else amount)
                advanceTime(view, amount - step)
            }
        }
        view.requestRender()
    }

}
