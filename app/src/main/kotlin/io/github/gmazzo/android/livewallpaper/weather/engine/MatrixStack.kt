package io.github.gmazzo.android.livewallpaper.weather.engine

import android.opengl.Matrix

/** A stack of column-major 4x4 matrices, where [top] is the current one. */
class MatrixStack {

    private val stack = ArrayList<FloatArray>().apply { add(FloatArray(16).also { Matrix.setIdentityM(it, 0) }) }

    val top: FloatArray get() = stack.last()

    fun translate(x: Float, y: Float, z: Float) = Matrix.translateM(top, 0, x, y, z)

    fun scaleBy(x: Float, y: Float, z: Float) = Matrix.scaleM(top, 0, x, y, z)

    fun rotate(angle: Float, x: Float, y: Float, z: Float) = Matrix.rotateM(top, 0, angle, x, y, z)

    /** Runs [block] on a copy of the current matrix, which is discarded afterwards. */
    inline fun <R> push(block: MatrixStack.() -> R): R {
        pushCopy()
        try {
            return block()

        } finally {
            pop()
        }
    }

    @PublishedApi
    internal fun pushCopy() {
        stack.add(top.copyOf())
    }

    @PublishedApi
    internal fun pop() {
        stack.removeAt(stack.lastIndex)
    }

}
