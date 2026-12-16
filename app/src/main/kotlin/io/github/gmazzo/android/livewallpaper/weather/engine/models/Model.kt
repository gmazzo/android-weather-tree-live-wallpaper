package io.github.gmazzo.android.livewallpaper.weather.engine.models

import android.opengl.GLES20
import android.opengl.GLES20.GL_ARRAY_BUFFER
import android.opengl.GLES20.GL_DYNAMIC_DRAW
import android.opengl.GLES20.GL_TEXTURE0
import android.opengl.GLES20.GL_TEXTURE1
import androidx.annotation.RawRes
import io.github.gmazzo.android.livewallpaper.weather.engine.AnimPlayer
import io.github.gmazzo.android.livewallpaper.weather.engine.SecondTexture
import io.github.gmazzo.android.livewallpaper.weather.engine.WeatherShader
import io.github.gmazzo.android.livewallpaper.weather.engine.textures.Texture
import io.github.gmazzo.android.livewallpaper.weather.engine.textures.asDirectFloatBuffer
import io.github.gmazzo.android.livewallpaper.weather.engine.textures.set
import io.github.gmazzo.android.livewallpaper.weather.engine.textures.sizeInBytes
import java.io.Closeable

class Model(
    val name: String,
    @param:RawRes val resId: Int,
    internal val shader: WeatherShader,
    private val indicesCount: Int,
    private val bufTCHandle: Int,
    private val bufIndexHandle: Int,
    private val elementsCount: Int,
    private val vertices: FloatArray,
    private val frames: List<Frame>,
) : Closeable {

    var animator: AnimPlayer? = null

    private val currentFrame get() = frames[animator?.currentFrame ?: 0]

    private val bufScratch by lazy { (elementsCount * 3).asDirectFloatBuffer() }

    /** A dynamic buffer where interpolated (between two frames) vertices are uploaded */
    private var bufBlendHandle = 0

    fun render(frame: Frame = currentFrame) {
        animator?.renderAnimated(frame) ?: renderStatic(frame)
    }

    private fun renderStatic(frame: Frame) = finishRender(frame, frame.bufVertexHandle)

    private fun AnimPlayer.renderAnimated(frame: Frame) {
        val firstFrameOffset = elementsCount * currentFrame * 3
        val blendFrameOffset = elementsCount * blendFrame * 3

        when {
            blendFrameAmount < .01 -> renderStatic(frame)
            blendFrameAmount > .99 -> renderStatic(frames[blendFrame])
            else -> {
                for (i in 0 until bufScratch.capacity()) {
                    bufScratch[i] = vertices[firstFrameOffset + i] * (1 - blendFrameAmount) +
                            vertices[blendFrameOffset + i] * blendFrameAmount
                }
                bufScratch.position(0)

                if (bufBlendHandle == 0) {
                    bufBlendHandle = IntArray(1).also { GLES20.glGenBuffers(1, it, 0) }[0]
                }
                GLES20.glBindBuffer(GL_ARRAY_BUFFER, bufBlendHandle)
                GLES20.glBufferData(GL_ARRAY_BUFFER, bufScratch.sizeInBytes, bufScratch, GL_DYNAMIC_DRAW)
                GLES20.glBindBuffer(GL_ARRAY_BUFFER, 0)

                finishRender(frame, bufBlendHandle)
            }
        }
    }

    private fun finishRender(frame: Frame, vertexHandle: Int) = shader.drawTriangles(
        vertexBuffer = vertexHandle,
        normalBuffer = frame.bufNormalHandle,
        uvBuffer = bufTCHandle,
        indexBuffer = bufIndexHandle,
        indicesCount = indicesCount,
    )

    /**
     * Renders with two textures: [texture1] on the first texture unit and [texture2] on the second one,
     * combined as [combine] says.
     */
    fun render(
        texture1: Texture,
        texture2: Texture,
        combine: SecondTexture,
        frame: Frame = currentFrame,
    ) {
        GLES20.glActiveTexture(GL_TEXTURE0)
        texture1.bind()
        GLES20.glActiveTexture(GL_TEXTURE1)
        texture2.bind()
        GLES20.glActiveTexture(GL_TEXTURE0)

        shader.secondTexture = combine
        try {
            finishRender(frame, frame.bufVertexHandle)

        } finally {
            shader.secondTexture = SecondTexture.NONE
        }
    }

    override fun close() {
        val ids = buildList {
            frames.forEach {
                add(it.bufNormalHandle)
                add(it.bufVertexHandle)
            }
            add(bufIndexHandle)
            add(bufTCHandle)
            if (bufBlendHandle != 0) add(bufBlendHandle)
        }.toIntArray()

        GLES20.glDeleteBuffers(ids.size, ids, 0)
    }

    data class Frame(
        val bufNormalHandle: Int,
        val bufVertexHandle: Int
    )

    override fun toString() = "$name (resId=$resId, frames=${frames.size})"

}
