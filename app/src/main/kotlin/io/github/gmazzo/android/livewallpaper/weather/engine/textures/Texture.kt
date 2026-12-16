package io.github.gmazzo.android.livewallpaper.weather.engine.textures

import android.opengl.GLES20
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes

class Texture(
    val name: String,
    @param:DrawableRes @param:RawRes val resId: Int,
    val glId: Int
) {
    /** Binds this texture to the active texture unit */
    fun bind() = GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, glId)

    override fun toString() = "$name (resId=$resId, glId=$glId)"
}
