package io.github.gmazzo.android.livewallpaper.weather.engine

import android.opengl.GLES20
import android.opengl.Matrix
import java.io.Closeable

/** How the second texture (if any) is combined with the first one. */
enum class SecondTexture { NONE, MODULATE, ADD }

/** A light, with its [position] already in eye space (see [setPosition]). */
class Light(diffuse: Float) {
    var enabled = false
    val ambient = floatArrayOf(0f, 0f, 0f, 1f)
    val diffuse = floatArrayOf(diffuse, diffuse, diffuse, 1f)
    val position = floatArrayOf(0f, 0f, 1f, 0f)

    /** Sets the position as seen through the current model-view matrix; `w = 0` means a directional light. */
    fun setPosition(modelView: MatrixStack, x: Float, y: Float, z: Float, w: Float) {
        Matrix.multiplyMV(position, 0, modelView.top, 0, floatArrayOf(x, y, z, w), 0)
    }
}

/** Linear fog, whose distance is measured along the Z axis of the model-view space. */
class Fog {
    var enabled = false
    var start = 0f
    var end = 1f
    val color = floatArrayOf(0f, 0f, 0f, 1f)
}

/**
 * The only shader program of the engine: draws a textured (optionally lit and fogged) triangles
 * mesh, with a [tint] and up to two textures.
 *
 * All the rendering state is exposed as plain properties and uploaded on each [drawTriangles].
 * Must be created, used and [closed][close] on the GL thread.
 */
class WeatherShader : Closeable {

    /** Projection (and camera) matrix */
    val projection = FloatArray(16).also { Matrix.setIdentityM(it, 0) }

    /** Transforms the geometry of the mesh to the eye space */
    val modelView = MatrixStack()

    /** Transforms the UV coordinates of the first texture */
    val uv = MatrixStack()

    /** Multiplies the vertex colors (which are white) */
    val tint = floatArrayOf(1f, 1f, 1f, 1f)

    var secondTexture = SecondTexture.NONE

    var lighting = false

    val lights = arrayOf(Light(diffuse = 1f), Light(diffuse = 0f))

    val fog = Fog()

    private val program = GLES20.glCreateProgram()
    private val scratch = FloatArray(16)
    private val normalMatrix = FloatArray(9)
    private val lightOn = FloatArray(lights.size)
    private val lightAmbient = FloatArray(lights.size * 4)
    private val lightDiffuse = FloatArray(lights.size * 4)
    private val lightPosition = FloatArray(lights.size * 4)

    init {
        val vs = compile(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)

        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)

        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        check(status[0] == GLES20.GL_TRUE) { "Failed to link program: ${GLES20.glGetProgramInfoLog(program)}" }
    }

    private fun uniform(name: String) = GLES20.glGetUniformLocation(program, name)

    private fun attribute(name: String) = GLES20.glGetAttribLocation(program, name)

    private val uProjection = uniform("uProjection")
    private val uModelView = uniform("uModelView")
    private val uNormalMatrix = uniform("uNormalMatrix")
    private val uUvMatrix = uniform("uUvMatrix")
    private val uTexture1 = uniform("uTexture1")
    private val uTexture2 = uniform("uTexture2")
    private val uSecondTexture = uniform("uSecondTexture")
    private val uTint = uniform("uTint")
    private val uLighting = uniform("uLighting")
    private val uLightOn = uniform("uLightOn")
    private val uLightAmbient = uniform("uLightAmbient")
    private val uLightDiffuse = uniform("uLightDiffuse")
    private val uLightPosition = uniform("uLightPosition")
    private val uFogOn = uniform("uFogOn")
    private val uFogRange = uniform("uFogRange")
    private val uFogColor = uniform("uFogColor")

    private val aPosition = attribute("aPosition")
    private val aNormal = attribute("aNormal")
    private val aUv1 = attribute("aUv1")
    private val aUv2 = attribute("aUv2")

    /** Sets [projection] as a perspective one, looking from `eye` towards `center` */
    fun setCamera(
        fovY: Float, aspect: Float, near: Float, far: Float,
        eyeX: Float, eyeY: Float, eyeZ: Float,
        centerX: Float, centerY: Float, centerZ: Float,
        upX: Float, upY: Float, upZ: Float,
    ) {
        val lookAt = FloatArray(16)
        Matrix.perspectiveM(scratch, 0, fovY, aspect, near, far)
        Matrix.setLookAtM(lookAt, 0, eyeX, eyeY, eyeZ, centerX, centerY, centerZ, upX, upY, upZ)
        Matrix.multiplyMM(projection, 0, scratch, 0, lookAt, 0)
    }

    /**
     * Draws a mesh with the current state, using the currently bound textures
     * (`GL_TEXTURE0`, and `GL_TEXTURE1` if [secondTexture] is not [SecondTexture.NONE]).
     */
    fun drawTriangles(
        vertexBuffer: Int,
        normalBuffer: Int,
        uvBuffer: Int,
        indexBuffer: Int,
        indicesCount: Int,
    ) {
        GLES20.glUseProgram(program)

        GLES20.glUniformMatrix4fv(uProjection, 1, false, projection, 0)
        GLES20.glUniformMatrix4fv(uModelView, 1, false, modelView.top, 0)
        GLES20.glUniformMatrix3fv(uNormalMatrix, 1, false, normalMatrix(modelView.top), 0)
        GLES20.glUniformMatrix4fv(uUvMatrix, 1, false, uv.top, 0)
        GLES20.glUniform1i(uTexture1, 0)
        GLES20.glUniform1i(uTexture2, 1)
        GLES20.glUniform1i(uSecondTexture, secondTexture.ordinal)
        GLES20.glUniform4fv(uTint, 1, tint, 0)

        GLES20.glUniform1i(uLighting, if (lighting) 1 else 0)
        lights.forEachIndexed { i, light ->
            lightOn[i] = if (light.enabled) 1f else 0f
            light.ambient.copyInto(lightAmbient, i * 4)
            light.diffuse.copyInto(lightDiffuse, i * 4)
            light.position.copyInto(lightPosition, i * 4)
        }
        GLES20.glUniform1fv(uLightOn, lights.size, lightOn, 0)
        GLES20.glUniform4fv(uLightAmbient, lights.size, lightAmbient, 0)
        GLES20.glUniform4fv(uLightDiffuse, lights.size, lightDiffuse, 0)
        GLES20.glUniform4fv(uLightPosition, lights.size, lightPosition, 0)

        GLES20.glUniform1i(uFogOn, if (fog.enabled) 1 else 0)
        GLES20.glUniform2f(uFogRange, fog.start, fog.end)
        GLES20.glUniform4fv(uFogColor, 1, fog.color, 0)

        attribute(aPosition, 3, vertexBuffer)
        attribute(aNormal, 3, normalBuffer)
        attribute(aUv1, 2, uvBuffer)
        attribute(aUv2, 2, uvBuffer)

        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, indexBuffer)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indicesCount, GLES20.GL_UNSIGNED_SHORT, 0)

        intArrayOf(aPosition, aNormal, aUv1, aUv2).forEach(GLES20::glDisableVertexAttribArray)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun attribute(location: Int, size: Int, buffer: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffer)
        GLES20.glEnableVertexAttribArray(location)
        GLES20.glVertexAttribPointer(location, size, GLES20.GL_FLOAT, false, 0, 0)
    }

    /** The inverse transpose of the upper 3x3 of the model-view (not normalized, on purpose). */
    private fun normalMatrix(modelView: FloatArray): FloatArray {
        if (!Matrix.invertM(scratch, 0, modelView, 0)) {
            Matrix.setIdentityM(scratch, 0)
        }
        for (col in 0..2) for (row in 0..2) {
            normalMatrix[col * 3 + row] = scratch[row * 4 + col]
        }
        return normalMatrix
    }

    override fun close() {
        GLES20.glDeleteProgram(program)
    }

    private companion object {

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
            uniform mat4 uProjection;
            uniform mat4 uModelView;
            uniform mat3 uNormalMatrix;
            uniform mat4 uUvMatrix;
            uniform vec4 uTint;
            uniform int uLighting;
            uniform float uLightOn[2];
            uniform vec4 uLightAmbient[2];
            uniform vec4 uLightDiffuse[2];
            uniform vec4 uLightPosition[2];
            uniform int uFogOn;
            uniform vec2 uFogRange;

            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec2 aUv1;
            attribute vec2 aUv2;

            varying vec4 vColor;
            varying vec2 vUv1;
            varying vec2 vUv2;
            varying float vFog;

            void main() {
                vec4 eye = uModelView * vec4(aPosition, 1.0);
                gl_Position = uProjection * eye;
                vUv1 = (uUvMatrix * vec4(aUv1, 0.0, 1.0)).xy;
                vUv2 = aUv2;

                vColor = uTint;
                if (uLighting == 1) {
                    vec3 normal = uNormalMatrix * aNormal;
                    vec3 lit = vec3(0.2) * uTint.rgb;
                    for (int i = 0; i < 2; i++) {
                        if (uLightOn[i] > 0.5) {
                            vec3 toLight = uLightPosition[i].w == 0.0
                                ? normalize(uLightPosition[i].xyz)
                                : normalize(uLightPosition[i].xyz - eye.xyz);
                            lit += uTint.rgb * uLightAmbient[i].rgb
                                + max(dot(normal, toLight), 0.0) * uTint.rgb * uLightDiffuse[i].rgb;
                        }
                    }
                    vColor = vec4(clamp(lit, 0.0, 1.0), uTint.a);
                }

                // the camera lives in the projection matrix, so the depth is the Z axis of the model-view
                vFog = uFogOn == 1
                    ? clamp((uFogRange.y - abs(eye.z)) / (uFogRange.y - uFogRange.x), 0.0, 1.0)
                    : 1.0;
            }
        """

        const val FRAGMENT_SHADER = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif

            uniform sampler2D uTexture1;
            uniform sampler2D uTexture2;
            uniform int uSecondTexture; // 0: none, 1: modulate, 2: add
            uniform vec4 uFogColor;

            varying vec4 vColor;
            varying vec2 vUv1;
            varying vec2 vUv2;
            varying float vFog;

            void main() {
                vec4 color = vColor * texture2D(uTexture1, vUv1);
                if (uSecondTexture == 1) {
                    color *= texture2D(uTexture2, vUv2);
                } else if (uSecondTexture == 2) {
                    vec4 second = texture2D(uTexture2, vUv2);
                    color = vec4(color.rgb + second.rgb, color.a * second.a);
                }
                color.rgb = mix(uFogColor.rgb, color.rgb, vFog); // vFog is 1.0 when there is no fog
                gl_FragColor = color;
            }
        """
    }

}
