package com.example.engine

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.view.Surface
import com.example.data.ContentProfile
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Engine 2 — Hardware OpenGL ES 3.0 (EGL14 + GLES30) GPU Fast-AI shader upscaler.
 * Applies multi-tap edge-aware sharpening, Contrast-Adaptive Sharpening (CAS), and
 * bilateral denoise tuned by [ContentProfile].
 *
 * Supports both:
 *  - Offscreen Pbuffer rendering returning a [Bitmap] (for Before/After frame preview)
 *  - Direct EGL rendering onto a MediaCodec input [Surface] (for fast full-length video export)
 */
class GpuShaderUpscaler : Closeable {

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglConfig: EGLConfig? = null
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var surfaceWidth: Int = 0
    private var surfaceHeight: Int = 0
    private var boundWindowSurface: Surface? = null

    private var program: Int = 0
    private var textureId: Int = 0
    private var posLoc: Int = 0
    private var texLoc: Int = 0
    private var uTexSizeLoc: Int = 0
    private var uSharpnessLoc: Int = 0
    private var uDenoiseLoc: Int = 0
    private var uEdgeBoostLoc: Int = 0

    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(QUAD_VERTICES.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply { put(QUAD_VERTICES); position(0) }

    private val texCoordBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(TEX_COORDS_NORMAL.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply { put(TEX_COORDS_NORMAL); position(0) }

    private fun ensureEglContext() {
        if (eglDisplay !== EGL14.EGL_NO_DISPLAY && eglContext !== EGL14.EGL_NO_CONTEXT) return

        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        require(display !== EGL14.EGL_NO_DISPLAY) { "Unable to acquire EGL display" }
        val version = IntArray(2)
        require(EGL14.eglInitialize(display, version, 0, version, 1)) {
            "Unable to initialize EGL14"
        }

        val attribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] == 0) {
            // Retry without recordable flag for software/emulator renderers
            val fallbackAttribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
                EGL14.EGL_NONE
            )
            require(EGL14.eglChooseConfig(display, fallbackAttribs, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0) {
                "No suitable EGL ES 3.0 config found"
            }
        }

        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 3,
            EGL14.EGL_NONE
        )
        val context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        require(context !== EGL14.EGL_NO_CONTEXT) { "Unable to create OpenGL ES 3.0 context" }

        eglDisplay = display
        eglConfig = configs[0]
        eglContext = context
    }

    private fun ensurePbufferSurface(width: Int, height: Int) {
        ensureEglContext()
        if (boundWindowSurface == null && eglSurface !== EGL14.EGL_NO_SURFACE &&
            surfaceWidth == width && surfaceHeight == height
        ) {
            return
        }
        releaseSurface()
        val pbufferAttribs = intArrayOf(
            EGL14.EGL_WIDTH, width,
            EGL14.EGL_HEIGHT, height,
            EGL14.EGL_NONE
        )
        eglSurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, pbufferAttribs, 0)
        require(eglSurface !== EGL14.EGL_NO_SURFACE) { "Failed to create EGL Pbuffer surface" }
        require(EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            "eglMakeCurrent failed for Pbuffer surface"
        }
        surfaceWidth = width
        surfaceHeight = height
        boundWindowSurface = null
        ensureShaderProgram()
    }

    /**
     * Attaches the EGL ES 3.0 context directly to a hardware MediaCodec input [Surface].
     */
    fun attachWindowSurface(surface: Surface, width: Int, height: Int) {
        ensureEglContext()
        releaseSurface()
        val winAttribs = intArrayOf(EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surface, winAttribs, 0)
        require(eglSurface !== EGL14.EGL_NO_SURFACE) { "Failed to create EGL window surface" }
        require(EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            "eglMakeCurrent failed for encoder surface"
        }
        surfaceWidth = width
        surfaceHeight = height
        boundWindowSurface = surface
        ensureShaderProgram()
    }

    /**
     * Renders a single frame onto an offscreen EGL Pbuffer surface and returns the upscaled [Bitmap].
     */
    fun upscaleBitmap(
        source: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        profile: ContentProfile,
        usePassthroughOnly: Boolean = false
    ): Bitmap {
        val w = targetWidth.coerceAtLeast(16)
        val h = targetHeight.coerceAtLeast(16)
        ensurePbufferSurface(w, h)
        renderQuad(source, w, h, profile, flipVertical = false, usePassthroughOnly = usePassthroughOnly)

        val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(0, 0, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
        buf.rewind()

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.copyPixelsFromBuffer(buf)
        return out
    }

    /**
     * Renders an input frame directly to the currently attached encoder [Surface]
     * with the given presentation timestamp in nanoseconds.
     */
    fun renderToAttachedSurface(
        source: Bitmap,
        profile: ContentProfile,
        presentationTimeNs: Long,
        usePassthroughOnly: Boolean = false,
        rotateForPortrait: Boolean = false
    ) {
        require(boundWindowSurface != null && eglSurface !== EGL14.EGL_NO_SURFACE) {
            "No encoder window surface attached"
        }
        renderQuad(
            source = source,
            width = surfaceWidth,
            height = surfaceHeight,
            profile = profile,
            flipVertical = true,
            usePassthroughOnly = usePassthroughOnly,
            rotateForPortrait = rotateForPortrait
        )
        EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, presentationTimeNs)
        EGL14.eglSwapBuffers(eglDisplay, eglSurface)
    }

    private fun renderQuad(
        source: Bitmap,
        width: Int,
        height: Int,
        profile: ContentProfile,
        flipVertical: Boolean,
        usePassthroughOnly: Boolean,
        rotateForPortrait: Boolean = false
    ) {
        GLES30.glViewport(0, 0, width, height)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        // Upload source frame texture
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, source, 0)

        texCoordBuffer.clear()
        val coords = when {
            flipVertical && rotateForPortrait -> TEX_COORDS_ROTATE_270_FLIPPED
            flipVertical -> TEX_COORDS_FLIPPED
            else -> TEX_COORDS_NORMAL
        }
        texCoordBuffer.put(coords)
        texCoordBuffer.position(0)

        val (sharpness, denoise, edgeBoost) = if (usePassthroughOnly) {
            Triple(0.0f, 0.0f, 0.0f)
        } else {
            when (profile) {
                ContentProfile.LIVE_ACTION -> Triple(0.58f, 0.14f, 0.28f)
                ContentProfile.ANIME -> Triple(0.76f, 0.26f, 0.48f)
                ContentProfile.LOW_LIGHT_DENOISE -> Triple(0.36f, 0.62f, 0.16f)
            }
        }

        GLES30.glUseProgram(program)
        GLES30.glUniform2f(uTexSizeLoc, source.width.toFloat(), source.height.toFloat())
        GLES30.glUniform1f(uSharpnessLoc, sharpness)
        GLES30.glUniform1f(uDenoiseLoc, denoise)
        GLES30.glUniform1f(uEdgeBoostLoc, edgeBoost)

        vertexBuffer.position(0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 2, GLES30.GL_FLOAT, false, 0, vertexBuffer)

        texCoordBuffer.position(0)
        GLES30.glEnableVertexAttribArray(texLoc)
        GLES30.glVertexAttribPointer(texLoc, 2, GLES30.GL_FLOAT, false, 0, texCoordBuffer)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(texLoc)
    }

    private fun ensureShaderProgram() {
        if (program != 0) return
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        program = GLES30.glCreateProgram().also { prog ->
            GLES30.glAttachShader(prog, vs)
            GLES30.glAttachShader(prog, fs)
            GLES30.glLinkProgram(prog)
            val status = IntArray(1)
            GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
            if (status[0] == 0) {
                val log = GLES30.glGetProgramInfoLog(prog)
                GLES30.glDeleteProgram(prog)
                throw IllegalStateException("Shader link failed: $log")
            }
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)

        posLoc = GLES30.glGetAttribLocation(program, "aPosition")
        texLoc = GLES30.glGetAttribLocation(program, "aTexCoord")
        uTexSizeLoc = GLES30.glGetUniformLocation(program, "uTexSize")
        uSharpnessLoc = GLES30.glGetUniformLocation(program, "uSharpness")
        uDenoiseLoc = GLES30.glGetUniformLocation(program, "uDenoise")
        uEdgeBoostLoc = GLES30.glGetUniformLocation(program, "uEdgeBoost")

        val textures = IntArray(1)
        GLES30.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            throw IllegalStateException("Shader compile failed: $log")
        }
        return shader
    }

    private fun releaseSurface() {
        if (eglDisplay !== EGL14.EGL_NO_DISPLAY && eglSurface !== EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(
                eglDisplay,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_CONTEXT
            )
            EGL14.eglDestroySurface(eglDisplay, eglSurface)
        }
        eglSurface = EGL14.EGL_NO_SURFACE
        boundWindowSurface = null
        surfaceWidth = 0
        surfaceHeight = 0
    }

    override fun close() {
        if (eglDisplay !== EGL14.EGL_NO_DISPLAY) {
            runCatching {
                if (textureId != 0) {
                    GLES30.glDeleteTextures(1, intArrayOf(textureId), 0)
                    textureId = 0
                }
                if (program != 0) {
                    GLES30.glDeleteProgram(program)
                    program = 0
                }
            }
            releaseSurface()
            if (eglContext !== EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                eglContext = EGL14.EGL_NO_CONTEXT
            }
            EGL14.eglTerminate(eglDisplay)
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }
    }

    companion object {
        private const val EGL_OPENGL_ES3_BIT = 0x0040
        private const val EGL_RECORDABLE_ANDROID = 0x3142

        private val QUAD_VERTICES = floatArrayOf(
            -1f, -1f,
             1f, -1f,
            -1f,  1f,
             1f,  1f
        )

        private val TEX_COORDS_NORMAL = floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f
        )

        private val TEX_COORDS_FLIPPED = floatArrayOf(
            0f, 1f,
            1f, 1f,
            0f, 0f,
            1f, 0f
        )

        // Encodes frame rotated 90° CCW so MediaMuxer orientationHint=90 displays portrait upright
        private val TEX_COORDS_ROTATE_270_FLIPPED = floatArrayOf(
            0f, 0f,
            0f, 1f,
            1f, 0f,
            1f, 1f
        )

        private const val VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec2 aPosition;
            layout(location = 1) in vec2 aTexCoord;
            out vec2 vTexCoord;
            void main() {
                gl_Position = vec4(aPosition, 0.0, 1.0);
                vTexCoord = aTexCoord;
            }
        """

        // Multi-tap bilateral denoise + Contrast-Adaptive Sharpening (CAS) + edge-aware crispness
        private const val FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            uniform sampler2D uTexture;
            uniform vec2 uTexSize;
            uniform float uSharpness;
            uniform float uDenoise;
            uniform float uEdgeBoost;
            in vec2 vTexCoord;
            out vec4 fragColor;

            float luma(vec3 c) {
                return dot(c, vec3(0.2126, 0.7152, 0.0722));
            }

            void main() {
                vec2 inv = 1.0 / max(uTexSize, vec2(1.0));
                vec3 c = texture(uTexture, vTexCoord).rgb;

                if (uSharpness <= 0.001 && uDenoise <= 0.001) {
                    fragColor = vec4(c, 1.0);
                    return;
                }

                // 8-neighbor multi-tap sampling
                vec3 n  = texture(uTexture, vTexCoord + vec2( 0.0, -inv.y)).rgb;
                vec3 s  = texture(uTexture, vTexCoord + vec2( 0.0,  inv.y)).rgb;
                vec3 e  = texture(uTexture, vTexCoord + vec2( inv.x,  0.0)).rgb;
                vec3 w  = texture(uTexture, vTexCoord + vec2(-inv.x,  0.0)).rgb;
                vec3 nw = texture(uTexture, vTexCoord + vec2(-inv.x, -inv.y)).rgb;
                vec3 ne = texture(uTexture, vTexCoord + vec2( inv.x, -inv.y)).rgb;
                vec3 sw = texture(uTexture, vTexCoord + vec2(-inv.x,  inv.y)).rgb;
                vec3 se = texture(uTexture, vTexCoord + vec2( inv.x,  inv.y)).rgb;

                // Gentle edge-preserving bilateral denoise (zero color/saturation drift)
                vec3 baseColor = c;
                if (uDenoise > 0.001) {
                    float sigma = 0.06 + uDenoise * 0.10;
                    float invSigma2 = 1.0 / max(sigma * sigma, 0.0001);
                    vec3 sumC = c;
                    float sumW = 1.0;

                    float wN  = exp(-dot(n  - c, n  - c) * invSigma2) * 0.85;
                    float wS  = exp(-dot(s  - c, s  - c) * invSigma2) * 0.85;
                    float wE  = exp(-dot(e  - c, e  - c) * invSigma2) * 0.85;
                    float wW  = exp(-dot(w  - c, w  - c) * invSigma2) * 0.85;
                    float wNW = exp(-dot(nw - c, nw - c) * invSigma2) * 0.50;
                    float wNE = exp(-dot(ne - c, ne - c) * invSigma2) * 0.50;
                    float wSW = exp(-dot(sw - c, sw - c) * invSigma2) * 0.50;
                    float wSE = exp(-dot(se - c, se - c) * invSigma2) * 0.50;

                    sumC += n * wN + s * wS + e * wE + w * wW + nw * wNW + ne * wNE + sw * wSW + se * wSE;
                    sumW += wN + wS + wE + wW + wNW + wNE + wSW + wSE;
                    baseColor = mix(c, sumC / sumW, uDenoise * 0.65);
                }

                // Color-faithful luma-only Contrast-Adaptive Sharpening (CAS)
                // Preserves exact original hue, saturation, and gamma with zero color shift
                float lC = luma(baseColor);
                float lN = luma(n);
                float lS = luma(s);
                float lE = luma(e);
                float lW = luma(w);

                float lMin = min(min(min(lN, lS), min(lE, lW)), lC);
                float lMax = max(max(max(lN, lS), max(lE, lW)), lC);
                float amp = clamp(min(lMin, 1.0 - lMax) / max(lMax, 0.001), 0.0, 1.0);
                float casWeight = -sqrt(amp) * mix(0.04, 0.16, uSharpness);
                float lSharp = clamp(
                    (lC + (lN + lS + lE + lW) * casWeight) / (1.0 + 4.0 * casWeight),
                    0.0,
                    1.0
                );

                float gx = lE - lW;
                float gy = lS - lN;
                float edgeMag = clamp(sqrt(gx * gx + gy * gy) * 2.5, 0.0, 1.0);
                float lAvg = (lN + lS + lE + lW) * 0.25;
                float lDetail = (lSharp - lC) + (lC - lAvg) * (edgeMag * uEdgeBoost * 0.35);

                vec3 result = clamp(baseColor + vec3(clamp(lDetail, -0.14, 0.14)), 0.0, 1.0);
                fragColor = vec4(result, 1.0);
            }
        """
    }
}
