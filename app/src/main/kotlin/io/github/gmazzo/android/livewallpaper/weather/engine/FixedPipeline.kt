package io.github.gmazzo.android.livewallpaper.weather.engine

import android.opengl.GLES20
import android.opengl.Matrix
import java.io.Closeable
import javax.microedition.khronos.opengles.GL10.GL_ADD
import javax.microedition.khronos.opengles.GL10.GL_AMBIENT
import javax.microedition.khronos.opengles.GL10.GL_DIFFUSE
import javax.microedition.khronos.opengles.GL10.GL_FOG
import javax.microedition.khronos.opengles.GL10.GL_FOG_COLOR
import javax.microedition.khronos.opengles.GL10.GL_FOG_END
import javax.microedition.khronos.opengles.GL10.GL_FOG_START
import javax.microedition.khronos.opengles.GL10.GL_LIGHT0
import javax.microedition.khronos.opengles.GL10.GL_LIGHTING
import javax.microedition.khronos.opengles.GL10.GL_MODELVIEW
import javax.microedition.khronos.opengles.GL10.GL_POSITION
import javax.microedition.khronos.opengles.GL10.GL_PROJECTION
import javax.microedition.khronos.opengles.GL10.GL_TEXTURE
import javax.microedition.khronos.opengles.GL10.GL_TEXTURE_2D

/**
 * A tiny emulation of the OpenGL ES 1.x fixed-function pipeline on top of OpenGL ES 2.0 shaders.
 *
 * It supports just what the weather engine needs: matrix stacks (modelview, projection and the
 * texture matrix of two texture units), a current color, vertex lighting (2 lights), linear fog,
 * and `MODULATE`/`ADD` texture environments. The method names match the `GL11` ones on purpose,
 * so the rest of the engine reads as before.
 *
 * Must be created, used and [closed][close] on the GL thread.
 */
class FixedPipeline : Closeable {

    private val program: Int
    private val uProj: Int
    private val uMV: Int
    private val uNormalMat: Int
    private val uTexMat: IntArray
    private val uTex: IntArray
    private val uUseTex: Int
    private val uMode1: Int
    private val uColor: Int
    private val uLighting: Int
    private val uLightOn: Int
    private val uLightAmbient: Int
    private val uLightDiffuse: Int
    private val uLightPos: Int
    private val uFogOn: Int
    private val uFogRange: Int
    private val uFogColor: Int

    private val aPos: Int
    private val aNormal: Int
    private val aTC0: Int
    private val aTC1: Int

    private val stacks = mapOf(
        GL_MODELVIEW to MatrixStack(),
        GL_PROJECTION to MatrixStack(),
        TEXTURE_UNIT0 to MatrixStack(),
        TEXTURE_UNIT1 to MatrixStack(),
    )
    private var matrixMode = GL_MODELVIEW
    private var activeUnit = 0

    private val color = floatArrayOf(1f, 1f, 1f, 1f)
    private val texEnabled = booleanArrayOf(true, false)
    private val texAdd = booleanArrayOf(false, false)

    private var lighting = false
    private val lightOn = FloatArray(LIGHTS)
    private val lightAmbient = FloatArray(LIGHTS * 4) { if (it % 4 == 3) 1f else 0f }
    private val lightDiffuse = FloatArray(LIGHTS * 4) { if (it % 4 == 3 || it < 4) 1f else 0f }
    private val lightPos = FloatArray(LIGHTS * 4) { if (it % 4 == 2) 1f else 0f }

    private var fog = false
    private var fogStart = 0f
    private var fogEnd = 1f
    private val fogColor = floatArrayOf(0f, 0f, 0f, 0f)

    private val scratch = FloatArray(16)
    private val scratch2 = FloatArray(16)
    private val normalMat = FloatArray(9)

    init {
        val vs = compile(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)

        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)

        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        check(status[0] == GLES20.GL_TRUE) { "Failed to link program: ${GLES20.glGetProgramInfoLog(program)}" }

        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)

        fun uniform(name: String) = GLES20.glGetUniformLocation(program, name)
        fun attrib(name: String) = GLES20.glGetAttribLocation(program, name)

        uProj = uniform("uProj")
        uMV = uniform("uMV")
        uNormalMat = uniform("uNormalMat")
        uTexMat = intArrayOf(uniform("uTexMat0"), uniform("uTexMat1"))
        uTex = intArrayOf(uniform("uTex0"), uniform("uTex1"))
        uUseTex = uniform("uUseTex")
        uMode1 = uniform("uMode1")
        uColor = uniform("uColor")
        uLighting = uniform("uLighting")
        uLightOn = uniform("uLightOn")
        uLightAmbient = uniform("uLightAmbient")
        uLightDiffuse = uniform("uLightDiffuse")
        uLightPos = uniform("uLightPos")
        uFogOn = uniform("uFogOn")
        uFogRange = uniform("uFogRange")
        uFogColor = uniform("uFogColor")

        aPos = attrib("aPos")
        aNormal = attrib("aNormal")
        aTC0 = attrib("aTC0")
        aTC1 = attrib("aTC1")
    }

    // region matrices

    private val currentStack
        get() = stacks.getValue(if (matrixMode == GL_TEXTURE) TEXTURE_UNIT0 + activeUnit else matrixMode)

    fun glMatrixMode(mode: Int) {
        matrixMode = mode
    }

    fun glPushMatrix() = currentStack.push()

    fun glPopMatrix() = currentStack.pop()

    fun glLoadIdentity() = Matrix.setIdentityM(currentStack.top, 0)

    fun glTranslatef(x: Float, y: Float, z: Float) = with(currentStack) {
        Matrix.translateM(top, 0, x, y, z)
    }

    fun glScalef(x: Float, y: Float, z: Float) = with(currentStack) {
        Matrix.scaleM(top, 0, x, y, z)
    }

    fun glRotatef(angle: Float, x: Float, y: Float, z: Float) = with(currentStack) {
        Matrix.rotateM(top, 0, angle, x, y, z)
    }

    /** Sets the projection matrix to a perspective followed by a look-at (the same as `gluPerspective` + `gluLookAt`) */
    fun setPerspectiveLookAt(
        fovY: Float, aspect: Float, near: Float, far: Float,
        eyeX: Float, eyeY: Float, eyeZ: Float,
        centerX: Float, centerY: Float, centerZ: Float,
        upX: Float, upY: Float, upZ: Float,
    ) {
        val projection = stacks.getValue(GL_PROJECTION).top
        Matrix.perspectiveM(scratch, 0, fovY, aspect, near, far)
        Matrix.setLookAtM(scratch2, 0, eyeX, eyeY, eyeZ, centerX, centerY, centerZ, upX, upY, upZ)
        Matrix.multiplyMM(projection, 0, scratch, 0, scratch2, 0)
    }

    // endregion

    // region state

    fun glViewport(x: Int, y: Int, w: Int, h: Int) = GLES20.glViewport(x, y, w, h)

    fun glEnable(cap: Int) = setCapability(cap, true)

    fun glDisable(cap: Int) = setCapability(cap, false)

    private fun setCapability(cap: Int, enabled: Boolean) = when (cap) {
        GL_TEXTURE_2D -> texEnabled[activeUnit] = enabled
        GL_LIGHTING -> lighting = enabled
        GL_FOG -> fog = enabled
        in GL_LIGHT0 until GL_LIGHT0 + LIGHTS -> lightOn[cap - GL_LIGHT0] = if (enabled) 1f else 0f
        GLES20.GL_BLEND, GLES20.GL_CULL_FACE, GLES20.GL_DEPTH_TEST ->
            if (enabled) GLES20.glEnable(cap) else GLES20.glDisable(cap)

        else -> Unit // not supported/needed
    }

    fun glActiveTexture(unit: Int) {
        activeUnit = (unit - GLES20.GL_TEXTURE0).coerceIn(0, 1)
        GLES20.glActiveTexture(unit)
    }

    fun glBindTexture(target: Int, texture: Int) = GLES20.glBindTexture(target, texture)

    /** Only [GL_ADD] and `GL_MODULATE` are supported */
    fun glTexEnvi(target: Int, pname: Int, mode: Int) {
        texAdd[activeUnit] = mode == GL_ADD
    }

    fun glBlendFunc(src: Int, dst: Int) = GLES20.glBlendFunc(src, dst)

    fun glDepthMask(flag: Boolean) = GLES20.glDepthMask(flag)

    fun glColor4f(r: Float, g: Float, b: Float, a: Float) {
        color[0] = r; color[1] = g; color[2] = b; color[3] = a
    }

    fun glLightfv(light: Int, pname: Int, params: FloatArray, offset: Int) {
        val index = light - GL_LIGHT0
        if (index !in 0 until LIGHTS) return

        when (pname) {
            GL_AMBIENT -> params.copyInto(lightAmbient, index * 4, offset, offset + 4)
            GL_DIFFUSE -> params.copyInto(lightDiffuse, index * 4, offset, offset + 4)
            GL_POSITION -> {
                // the position is transformed by the modelview matrix at the time it's set
                System.arraycopy(params, offset, scratch, 0, 4)
                Matrix.multiplyMV(lightPos, index * 4, stacks.getValue(GL_MODELVIEW).top, 0, scratch, 0)
            }

            else -> Unit // specular is not supported (the material has no specular component)
        }
    }

    fun glFogf(pname: Int, param: Float) {
        when (pname) { // only linear fog is supported
            GL_FOG_START -> fogStart = param
            GL_FOG_END -> fogEnd = param
        }
    }

    fun glFogfv(pname: Int, params: FloatArray, offset: Int) {
        if (pname == GL_FOG_COLOR) params.copyInto(fogColor, 0, offset, offset + 4)
    }

    val currentColor: FloatArray get() = color

    // endregion

    // region draw

    /**
     * Draws a triangles list with the current state.
     *
     * @param tc1Buffer the texture coordinates buffer for texture unit 1, only required if enabled
     */
    fun drawElements(
        vertexBuffer: Int,
        normalBuffer: Int,
        tc0Buffer: Int,
        tc1Buffer: Int,
        indexBuffer: Int,
        indicesCount: Int,
    ) {
        GLES20.glUseProgram(program)

        val modelView = stacks.getValue(GL_MODELVIEW).top
        GLES20.glUniformMatrix4fv(uProj, 1, false, stacks.getValue(GL_PROJECTION).top, 0)
        GLES20.glUniformMatrix4fv(uMV, 1, false, modelView, 0)
        GLES20.glUniformMatrix3fv(uNormalMat, 1, false, computeNormalMatrix(modelView), 0)
        GLES20.glUniformMatrix4fv(uTexMat[0], 1, false, stacks.getValue(TEXTURE_UNIT0).top, 0)
        GLES20.glUniformMatrix4fv(uTexMat[1], 1, false, stacks.getValue(TEXTURE_UNIT1).top, 0)

        GLES20.glUniform1i(uTex[0], 0)
        GLES20.glUniform1i(uTex[1], 1)
        GLES20.glUniform2f(uUseTex, if (texEnabled[0]) 1f else 0f, if (texEnabled[1]) 1f else 0f)
        GLES20.glUniform1f(uMode1, if (texAdd[1]) 1f else 0f)
        GLES20.glUniform4fv(uColor, 1, color, 0)

        GLES20.glUniform1f(uLighting, if (lighting) 1f else 0f)
        GLES20.glUniform1fv(uLightOn, LIGHTS, lightOn, 0)
        GLES20.glUniform4fv(uLightAmbient, LIGHTS, lightAmbient, 0)
        GLES20.glUniform4fv(uLightDiffuse, LIGHTS, lightDiffuse, 0)
        GLES20.glUniform4fv(uLightPos, LIGHTS, lightPos, 0)

        GLES20.glUniform1f(uFogOn, if (fog) 1f else 0f)
        GLES20.glUniform2f(uFogRange, fogStart, fogEnd)
        GLES20.glUniform4fv(uFogColor, 1, fogColor, 0)

        bindAttribute(aPos, 3, vertexBuffer)
        bindAttribute(aNormal, 3, normalBuffer)
        bindAttribute(aTC0, 2, tc0Buffer)
        if (texEnabled[1]) bindAttribute(aTC1, 2, tc1Buffer)

        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, indexBuffer)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indicesCount, GLES20.GL_UNSIGNED_SHORT, 0)

        GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glDisableVertexAttribArray(aNormal)
        GLES20.glDisableVertexAttribArray(aTC0)
        GLES20.glDisableVertexAttribArray(aTC1)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun bindAttribute(location: Int, size: Int, buffer: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffer)
        GLES20.glEnableVertexAttribArray(location)
        GLES20.glVertexAttribPointer(location, size, GLES20.GL_FLOAT, false, 0, 0)
    }

    /** Same as the fixed pipeline: the inverse transpose of the modelview's upper 3x3 (no normalization). */
    private fun computeNormalMatrix(modelView: FloatArray): FloatArray {
        if (!Matrix.invertM(scratch, 0, modelView, 0)) {
            Matrix.setIdentityM(scratch, 0)
        }
        // transposes the inverse (column-major) while dropping the 4th row/column
        for (col in 0..2) for (row in 0..2) {
            normalMat[col * 3 + row] = scratch[row * 4 + col]
        }
        return normalMat
    }

    // endregion

    override fun close() {
        GLES20.glDeleteProgram(program)
    }

    private class MatrixStack {
        private val stack = ArrayList<FloatArray>().apply { add(identity()) }

        val top get() = stack.last()

        fun push() {
            stack.add(top.copyOf())
        }

        fun pop() {
            if (stack.size > 1) stack.removeAt(stack.lastIndex)
        }

        private fun identity() = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    }

    private companion object {
        const val LIGHTS = 2

        // internal keys for the texture matrices stacks
        const val TEXTURE_UNIT0 = -1000
        const val TEXTURE_UNIT1 = TEXTURE_UNIT0 + 1

        fun compile(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)

            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            check(status[0] == GLES20.GL_TRUE) { "Failed to compile shader: ${GLES20.glGetShaderInfoLog(shader)}" }
            return shader
        }

        const val VERTEX_SHADER = """
            uniform mat4 uProj;
            uniform mat4 uMV;
            uniform mat3 uNormalMat;
            uniform mat4 uTexMat0;
            uniform mat4 uTexMat1;
            uniform vec4 uColor;
            uniform float uLighting;
            uniform float uLightOn[2];
            uniform vec4 uLightAmbient[2];
            uniform vec4 uLightDiffuse[2];
            uniform vec4 uLightPos[2];
            uniform float uFogOn;
            uniform vec2 uFogRange;

            attribute vec3 aPos;
            attribute vec3 aNormal;
            attribute vec2 aTC0;
            attribute vec2 aTC1;

            varying vec4 vColor;
            varying vec2 vTC0;
            varying vec2 vTC1;
            varying float vFog;

            void main() {
                vec4 eye = uMV * vec4(aPos, 1.0);
                gl_Position = uProj * eye;
                vTC0 = (uTexMat0 * vec4(aTC0, 0.0, 1.0)).xy;
                vTC1 = (uTexMat1 * vec4(aTC1, 0.0, 1.0)).xy;

                vec4 color = uColor;
                if (uLighting > 0.5) {
                    // color material: the current color is both the ambient and diffuse material
                    vec3 n = uNormalMat * aNormal;
                    vec3 lit = vec3(0.2) * uColor.rgb;
                    for (int i = 0; i < 2; i++) {
                        if (uLightOn[i] > 0.5) {
                            vec3 vp = uLightPos[i].w == 0.0
                                ? normalize(uLightPos[i].xyz)
                                : normalize(uLightPos[i].xyz - eye.xyz);
                            lit += uColor.rgb * uLightAmbient[i].rgb
                                + max(dot(n, vp), 0.0) * uColor.rgb * uLightDiffuse[i].rgb;
                        }
                    }
                    color = vec4(clamp(lit, 0.0, 1.0), uColor.a);
                }
                vColor = color;

                // the camera lives in the projection matrix, so the eye "depth" is the Z axis
                vFog = uFogOn > 0.5
                    ? clamp((uFogRange.y - abs(eye.z)) / (uFogRange.y - uFogRange.x), 0.0, 1.0)
                    : 1.0;
            }
        """

        const val FRAGMENT_SHADER = """
            precision mediump float;

            uniform sampler2D uTex0;
            uniform sampler2D uTex1;
            uniform vec2 uUseTex;
            uniform float uMode1;
            uniform vec4 uFogColor;

            varying vec4 vColor;
            varying vec2 vTC0;
            varying vec2 vTC1;
            varying float vFog;

            void main() {
                vec4 c = vColor;
                if (uUseTex.x > 0.5) {
                    c *= texture2D(uTex0, vTC0);
                }
                if (uUseTex.y > 0.5) {
                    vec4 t = texture2D(uTex1, vTC1);
                    c = uMode1 > 0.5 ? vec4(c.rgb + t.rgb, c.a * t.a) : c * t;
                }
                // vFog is 1.0 when the fog is disabled
                c.rgb = mix(uFogColor.rgb, c.rgb, vFog);
                gl_FragColor = c;
            }
        """
    }

}
