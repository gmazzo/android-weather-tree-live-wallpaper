package io.github.gmazzo.android.livewallpaper.weather

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLSurfaceView.Renderer
import android.util.Log
import androidx.annotation.VisibleForTesting
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import io.github.gmazzo.android.livewallpaper.weather.engine.Vector
import io.github.gmazzo.android.livewallpaper.weather.engine.WeatherShader
import io.github.gmazzo.android.livewallpaper.weather.engine.scenes.SceneComponent
import io.github.gmazzo.android.livewallpaper.weather.engine.time.Clock
import io.github.gmazzo.android.livewallpaper.weather.engine.time.TimeManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentLinkedQueue
import javax.inject.Named
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

internal class WeatherRenderer @AssistedInject constructor(
    private val componentFactory: WeatherRendererComponent.Factory,
    private val weather: MutableStateFlow<WeatherType>,
    private val timeManager: TimeManager,
    @param:Named("real") private val clock: MutableStateFlow<Clock>,
    @param:Named("homeOffset") private val homeOffset: MutableStateFlow<Float>,
    @Assisted private val view: GLSurfaceView,
    @Assisted private val logTag: String,
    @Assisted private val demoMode: Boolean,
) : Renderer {

    var screenWidth = 0f
        private set

    var screenHeight = 0f
        private set

    @get:VisibleForTesting
    @get:KeepForUITests
    @field:Volatile
    var hasPendingActions: Boolean = false
        get() = field || postRenderActions.isNotEmpty()
        private set

    private val screenRatio get() = screenWidth / screenHeight
    private val landscape get() = screenRatio > 1
    private var cameraFOV = 65f
    private var cameraPos = Vector(0f, 0f, 0f)
    private val cameraSpeed: Float = 1f
    private val postRenderActions = ConcurrentLinkedQueue<Runnable>()
    private var component: WeatherRendererComponent? = null
    private var scene: SceneComponent? = null

    private fun log(message: String, logger: (String?, String) -> Unit = Log::d) {
        logger(
            logTag,
            "$message demoMode=$demoMode, shader=${System.identityHashCode(component?.shader)} thread=${Thread.currentThread().name}"
        )
    }

    private fun onSceneChanged(weather: WeatherType) {
        val mode = weather.scene

        log("onSceneChanged: scene=$mode,")

        if (scene?.mode != mode) {
            unloadScene()

            log("loadScene: scene=$mode,")
            scene = component?.sceneFactory?.create(mode, landscape)
        }
    }

    override fun onSurfaceCreated(unused: GL10, config: EGLConfig) {
        log("onSurfaceCreated:")
    }

    override fun onSurfaceChanged(unused: GL10, w: Int, h: Int) {
        log("onSurfaceChanged:")

        screenWidth = w.toFloat()
        screenHeight = h.toFloat()

        setRenderDefaults(w, h)

        onSurfaceDestroyed()
        component = componentFactory.create(view, WeatherShader(), demoMode).apply {
            updateCameraPosition(immediate = true)

            coroutineScope.launch { weather.collectLatest(::onSceneChanged) }
        }

        onSceneChanged(weather.value)
        scene?.scene?.value // early loads the scene
    }

    fun onSurfaceDestroyed() = component?.apply {
        coroutineScope.coroutineContext.job.cancel()
        unloadScene()
        models.close()
        textures.close()
        shader.close()
        component = null
    }

    private fun unloadScene() {
        log("unloadScene: scene=${scene?.mode},")
        val sceneLazy = scene?.scene ?: return

        this.scene = null
        if (sceneLazy.isInitialized()) sceneLazy.value.close()
    }

    private fun setRenderDefaults(w: Int, h: Int) {
        GLES20.glViewport(0, 0, w, h)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glDepthMask(false)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    override fun onDrawFrame(unused: GL10) {
        val scene = scene ?: return

        with(component!!) {
            timeManager.update()
            timeOfDay.update()
            updateCameraPosition(immediate = false)
            shader.updateProjection()
        }

        scene.scene.value.draw()

        runPostRenderActions()
    }

    private fun runPostRenderActions() {
        val count = postRenderActions.size
        if (count > 0) {
            view.queueEvent {
                Log.d(logTag, "Running ${postRenderActions.size} postRenderActions")

                // if an action post another action it will be run in the next frame
                val it = postRenderActions.iterator()
                var i = 0
                while (i < count) {
                    it.next().run()
                    it.remove()
                    i++
                }

                view.requestRender()
            }

        } else {
            hasPendingActions = false
        }
    }

    private fun WeatherShader.updateProjection() = setCamera(
        cameraFOV, screenRatio, 1f, 400f,
        cameraPos.x, cameraPos.y, cameraPos.z,
        cameraPos.x, 400f, cameraPos.z,
        0f, 0f, 1f,
    )

    private fun updateCameraPosition(immediate: Boolean) {
        val target = Vector(28 * homeOffset.value - 14, 0f, 0f)

        if (immediate) {
            cameraPos = target

        } else {
            val rate = 3.5f * clock.value.deltaSeconds * cameraSpeed
            val diff = (target - cameraPos) * rate

            cameraPos += diff
        }
        cameraFOV = if (landscape) 45f else 70f
    }

    @KeepForUITests
    fun postRender(action: Runnable) {
        hasPendingActions = true
        postRenderActions.add(action)
    }

    @AssistedFactory
    fun interface Factory {
        fun create(view: GLSurfaceView, logTag: String, demoMode: Boolean): WeatherRenderer
    }

}
