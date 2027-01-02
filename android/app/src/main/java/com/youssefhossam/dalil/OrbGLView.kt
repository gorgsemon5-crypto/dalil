package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.SystemClock
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * The Dalil Orb on the GPU.
 *
 * The Canvas orb can hold the shape but not the light. This draws the membrane the way a renderer does:
 *
 *  · the shell is drawn into a multisampled framebuffer, so a thread is a thread and not a staircase;
 *  · points are round and soft, sized in pixels and faded at the limb instead of being cut off;
 *  · the light is additive and premultiplied, so where threads cross they burn;
 *  · a bloom pass — downsample to a quarter, two separable blurs, composite — is what makes the thing
 *    glow instead of looking like a printed net;
 *  · the composite is tone mapped with ACES and gamma corrected, so the bright band rolls off to white
 *    instead of clipping;
 *  · the surface itself is transparent: the orb sits on the page, there is no rectangle behind it.
 *
 * The maths is the one the Canvas orb uses, so the two backends are the same object: a parametric grid,
 * one gentle fold across it, and a light that is mostly fresnel.
 */
class OrbGLView(context: Context) : GLSurfaceView(context) {

    private val renderer = OrbRenderer(context.applicationContext)

    /** The microphone level, the same 0..1 the Canvas orb and the wave use. */
    fun level(rms: Float) = renderer.pushLevel(rms)

    var live: Boolean
        get() = renderer.live
        set(value) { renderer.live = value }

    var thinking: Boolean
        get() = renderer.thinking
        set(value) { renderer.thinking = value }

    var acting: Boolean
        get() = renderer.acting
        set(value) { renderer.acting = value }

    var speaking: Boolean
        get() = renderer.speaking
        set(value) { renderer.speaking = value }

    var done: Boolean
        get() = renderer.done
        set(value) { renderer.done = value }

    var alert: Boolean
        get() = renderer.alert
        set(value) { renderer.alert = value }

    /** One flare of the whole shell, on a tap. */
    fun pulse() {
        renderer.pulse()
    }

    init {
        setEGLContextClientVersion(3)
        // An alpha channel in the surface, and a translucent window behind it: the page shows through.
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setZOrderMediaOverlay(false)
        setBackgroundColor(Color.TRANSPARENT)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onDetachedFromWindow() {
        renderMode = RENDERMODE_WHEN_DIRTY
        super.onDetachedFromWindow()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // The surface carries an alpha channel, so the page shows through instead of a black rectangle.
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setZOrderMediaOverlay(false)
        setBackgroundColor(Color.TRANSPARENT)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    private class OrbRenderer(private val appContext: Context) : Renderer {

        var live = false
        var thinking = false
        var acting = false
        var speaking = false
        var done = false
        var alert = false

        // Shell program
        private var shellProgram = 0
        private var aPos = 0
        private var uTime = 0
        private var uLevel = 0
        private var uFlare = 0
        private var uSize = 0
        private var uRadius = 0
        private var uResolution = 0
        private var uPoint = 0
        private var uInk = 0
        private var uSpin = 0

        // Full screen passes
        private var quadProgram = 0
        private var quadPos = 0
        private var uTex = 0
        private var uMode = 0
        private var uDir = 0
        private var uBloom = 0
        private var uExposure = 0
        private var uAlphaMul = 0

        private var shellBuffer: FloatBuffer? = null
        private var indexBuffer: java.nio.IntBuffer? = null
        private var indexCount = 0
        private var quadBuffer: FloatBuffer? = null

        private var viewW = 1
        private var viewH = 1

        // framebuffers
        private var msFbo = 0
        private var msColor = 0
        private var sceneFbo = 0
        private var sceneTex = 0
        private var bloomFboA = 0
        private var bloomTexA = 0
        private var bloomFboB = 0
        private var bloomTexB = 0
        private var bloomW = 1
        private var bloomH = 1

        private var level = 0f
        private var target = 0f
        private var lastFrame = 0L
        private var flareAt = -1L
        private val born = SystemClock.elapsedRealtime()

        fun pushLevel(rms: Float) {
            target = ((rms + 2f) / 12f).coerceIn(0f, 1f)
        }

        fun pulse() { flareAt = SystemClock.elapsedRealtime() }

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
            shellProgram = build(SHELL_VERTEX, SHELL_FRAGMENT)
            aPos = GLES30.glGetAttribLocation(shellProgram, "aPos")
            uTime = GLES30.glGetUniformLocation(shellProgram, "uTime")
            uLevel = GLES30.glGetUniformLocation(shellProgram, "uLevel")
            uFlare = GLES30.glGetUniformLocation(shellProgram, "uFlare")
            uSize = GLES30.glGetUniformLocation(shellProgram, "uSize")
            uRadius = GLES30.glGetUniformLocation(shellProgram, "uRadius")
            uResolution = GLES30.glGetUniformLocation(shellProgram, "uResolution")
            uPoint = GLES30.glGetUniformLocation(shellProgram, "uPoint")
            uInk = GLES30.glGetUniformLocation(shellProgram, "uInk")
            uSpin = GLES30.glGetUniformLocation(shellProgram, "uSpin")

            quadProgram = build(QUAD_VERTEX, QUAD_FRAGMENT)
            quadPos = GLES30.glGetAttribLocation(quadProgram, "aPos")
            uTex = GLES30.glGetUniformLocation(quadProgram, "uTex")
            uMode = GLES30.glGetUniformLocation(quadProgram, "uMode")
            uDir = GLES30.glGetUniformLocation(quadProgram, "uDir")
            uBloom = GLES30.glGetUniformLocation(quadProgram, "uBloom")
            uExposure = GLES30.glGetUniformLocation(quadProgram, "uExposure")
            uAlphaMul = GLES30.glGetUniformLocation(quadProgram, "uAlphaMul")

            quadBuffer = floatArrayOf(
                -1f, -1f, 1f, -1f, -1f, 1f,
                -1f, 1f, 1f, -1f, 1f, 1f,
            ).toBuffer()
            uploadPoints()
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            viewW = width.coerceAtLeast(1)
            viewH = height.coerceAtLeast(1)
            releaseTargets()
            buildTargets()
        }

        private fun buildTargets() {
            // The scene, at the surface size, with four samples so a thread has a clean edge.
            val samples = intArrayOf(0)
            GLES30.glGetIntegerv(GLES30.GL_MAX_SAMPLES, samples, 0)
            val msaa = if (samples[0] >= 4) 4 else 1

            val fb = IntArray(1)
            val rb = IntArray(1)
            GLES30.glGenFramebuffers(1, fb, 0)
            msFbo = fb[0]
            GLES30.glGenRenderbuffers(1, rb, 0)
            msColor = rb[0]
            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, msColor)
            if (msaa > 1) {
                GLES30.glRenderbufferStorageMultisample(
                    GLES30.GL_RENDERBUFFER, msaa, GLES30.GL_RGBA8, viewW, viewH,
                )
            } else {
                GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_RGBA8, viewW, viewH)
            }
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, msFbo)
            GLES30.glFramebufferRenderbuffer(
                GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, msColor,
            )

            // Where the multisampled buffer is resolved to.
            sceneTex = texture(viewW, viewH)
            sceneFbo = framebuffer(sceneTex)

            bloomW = (viewW / 4).coerceAtLeast(1)
            bloomH = (viewH / 4).coerceAtLeast(1)
            bloomTexA = texture(bloomW, bloomH)
            bloomFboA = framebuffer(bloomTexA)
            bloomTexB = texture(bloomW, bloomH)
            bloomFboB = framebuffer(bloomTexB)

            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        }

        private fun texture(w: Int, h: Int): Int {
            val t = IntArray(1)
            GLES30.glGenTextures(1, t, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t[0])
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null,
            )
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            return t[0]
        }

        private fun framebuffer(tex: Int): Int {
            val f = IntArray(1)
            GLES30.glGenFramebuffers(1, f, 0)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, f[0])
            GLES30.glFramebufferTexture2D(
                GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, tex, 0,
            )
            return f[0]
        }

        private fun releaseTargets() {
            if (msFbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(msFbo), 0)
            if (msColor != 0) GLES30.glDeleteRenderbuffers(1, intArrayOf(msColor), 0)
            if (sceneFbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(sceneFbo), 0)
            if (bloomFboA != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(bloomFboA), 0)
            if (bloomFboB != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(bloomFboB), 0)
            if (sceneTex != 0) GLES30.glDeleteTextures(1, intArrayOf(sceneTex), 0)
            if (bloomTexA != 0) GLES30.glDeleteTextures(1, intArrayOf(bloomTexA), 0)
            if (bloomTexB != 0) GLES30.glDeleteTextures(1, intArrayOf(bloomTexB), 0)
            msFbo = 0; msColor = 0; sceneFbo = 0; bloomFboA = 0; bloomFboB = 0
            sceneTex = 0; bloomTexA = 0; bloomTexB = 0
        }

        override fun onDrawFrame(gl: GL10?) {
            val now = SystemClock.elapsedRealtime()
            val dt = if (lastFrame == 0L) 16f else (now - lastFrame).toFloat().coerceAtMost(64f)
            lastFrame = now
            val tau = if (target > level) 80f else 400f
            level += (target - level) * (dt / tau).coerceIn(0f, 1f)
            if (!live) target = 0f
            val t = (now - born) / 1000f
            val flare = if (flareAt >= 0) (1f - ((now - flareAt) / 520f)).coerceIn(0f, 1f) else 0f
            if (flare <= 0f && flareAt >= 0) flareAt = -1

            if (msFbo == 0 || sceneFbo == 0) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                GLES30.glClearColor(0f, 0f, 0f, 0f)
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
                return
            }

            // ---- the shell, into the multisampled buffer ----
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, msFbo)
            GLES30.glViewport(0, 0, viewW, viewH)
            GLES30.glClearColor(0f, 0f, 0f, 0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            GLES30.glEnable(GLES30.GL_BLEND)
            // On a dark page a thread adds light and crossings burn. On a light page there is no light
            // to add: the ink is dark and it has to sit on the page, not glow into it.
            val darkPage = DalilPalette.isDarkNight(appContext.resources.configuration.uiMode)
            if (darkPage) GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
            else GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)

            val radius = minOf(viewW, viewH) * 0.30f
            val spin = if (thinking) 2.4f else if (acting) 1.7f else 1f
            val pointPx = (radius * 0.014f).coerceIn(2.2f, 4.5f)

            GLES30.glUseProgram(shellProgram)
            GLES30.glUniform1f(uTime, t)
            GLES30.glUniform1f(uLevel, level)
            GLES30.glUniform1f(uFlare, flare)
            GLES30.glUniform1f(uSize, pointPx)
            GLES30.glUniform1f(uRadius, radius)
            GLES30.glUniform2f(uResolution, viewW.toFloat(), viewH.toFloat())
            GLES30.glUniform1f(uSpin, spin)
            val ink = inkColor()
            GLES30.glUniform4f(uInk, ink[0], ink[1], ink[2], 1f)
            GLES30.glEnableVertexAttribArray(aPos)
            shellBuffer?.let {
                GLES30.glVertexAttribPointer(aPos, 2, GLES30.GL_FLOAT, false, 0, it)
                indexBuffer?.let { idx ->
                    GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, idx)
                }
            }
            GLES30.glDisableVertexAttribArray(aPos)
            GLES30.glDisable(GLES30.GL_BLEND)

            // ---- resolve, bright pass, blur, composite ----
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, msFbo)
            GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, sceneFbo)
            GLES30.glBlitFramebuffer(
                0, 0, viewW, viewH, 0, 0, viewW, viewH,
                GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST,
            )

            GLES30.glUseProgram(quadProgram)
            GLES30.glEnableVertexAttribArray(quadPos)
            GLES30.glVertexAttribPointer(quadPos, 2, GLES30.GL_FLOAT, false, 0, quadBuffer)
            GLES30.glUniform1f(uBloom, 0.9f)
            GLES30.glUniform1f(uExposure, 1.8f)

            // bright pass: what glows is what is already bright
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboA)
            GLES30.glViewport(0, 0, bloomW, bloomH)
            GLES30.glClearColor(0f, 0f, 0f, 0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            GLES30.glUniform1i(uMode, 0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneTex)
            GLES30.glUniform1i(uTex, 0)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)

            // two separable blurs, twice, so the halo is wide and smooth
            for (i in 0 until 2) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboB)
                GLES30.glViewport(0, 0, bloomW, bloomH)
                GLES30.glUniform1i(uMode, 1)
                GLES30.glUniform2f(uDir, 1f / bloomW, 0f)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexA)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)

                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboA)
                GLES30.glViewport(0, 0, bloomW, bloomH)
                GLES30.glUniform2f(uDir, 0f, 1f / bloomH)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexB)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
            }

            // composite straight into the window, on top of the page
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, viewW, viewH)
            GLES30.glClearColor(0f, 0f, 0f, 0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glUniform1i(uMode, 2)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneTex)
            GLES30.glUniform1i(uTex, 0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexA)
            GLES30.glUniform1i(uBloom, 1)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glDisableVertexAttribArray(quadPos)
        }

        /** The thread colour: white on the page, warm white when the page is dark. */
        private fun inkColor(): FloatArray {
            val dark = DalilPalette.isDarkNight(appContext.resources.configuration.uiMode)
            return if (dark) floatArrayOf(0.96f, 0.98f, 1f) else floatArrayOf(0.06f, 0.09f, 0.10f)
        }

        /**
         * A real mesh, not a cloud of points: a sphere of NLON by NLAT quads, each vertex carrying the
         * theta and phi it came from. The threads are drawn in the fragment shader from those two
         * numbers, so a line lies on the surface and takes the surface's light.
         */
        private fun uploadPoints() {
            val verts = FloatArray((NLON + 1) * (NLAT + 1) * 2)
            var k = 0
            for (j in 0..NLAT) {
                val phi = j.toDouble() / NLAT * Math.PI
                for (i in 0..NLON) {
                    verts[k++] = (i.toDouble() / NLON * 2.0 * Math.PI).toFloat()
                    verts[k++] = phi.toFloat()
                }
            }
            shellBuffer = verts.toBuffer()

            // Two triangles per quad. 512 by 256 is 131k vertices, past a 16 bit index, so the indices
            // are 32 bit: ES3 takes them and the buffer is built once.
            val indices = IntArray(NLON * NLAT * 6)
            var t = 0
            for (j in 0 until NLAT) {
                for (i in 0 until NLON) {
                    val a = j * (NLON + 1) + i
                    val b = a + 1
                    val c = (j + 1) * (NLON + 1) + i
                    val d = c + 1
                    indices[t++] = a; indices[t++] = c; indices[t++] = b
                    indices[t++] = b; indices[t++] = c; indices[t++] = d
                }
            }
            indexCount = indices.size
            indexBuffer = ByteBuffer.allocateDirect(indices.size * 4)
                .order(ByteOrder.nativeOrder()).asIntBuffer().apply { put(indices); position(0) }
        }

        private fun FloatArray.toBuffer(): FloatBuffer =
            ByteBuffer.allocateDirect(size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(this@toBuffer)
                position(0)
            }

        private fun build(vertex: String, fragment: String): Int {
            val v = compile(GLES30.GL_VERTEX_SHADER, vertex)
            val f = compile(GLES30.GL_FRAGMENT_SHADER, fragment)
            val p = GLES30.glCreateProgram()
            GLES30.glAttachShader(p, v)
            GLES30.glAttachShader(p, f)
            GLES30.glLinkProgram(p)
            return p
        }

        private fun compile(type: Int, source: String): Int {
            val shader = GLES30.glCreateShader(type)
            GLES30.glShaderSource(shader, source)
            GLES30.glCompileShader(shader)
            return shader
        }
    }

    companion object {
        private const val NLON = 512
        private const val NLAT = 256

        /**
         * A GL orb on a phone, the Canvas orb everywhere else.
         *
         * The screenshot harness has no GL context, so it keeps the Canvas orb — which draws the same
         * sphere from the same maths — and a device gets the shader.
         */
        fun maybe(context: Context): OrbGLView? {
            val harness = Build.FINGERPRINT.contains("robolectric", ignoreCase = true) ||
                Build.PRODUCT.contains("robolectric", ignoreCase = true)
            if (harness) return null
            return runCatching { OrbGLView(context) }.getOrNull()
        }

        private const val SHELL_VERTEX = """#version 300 es
            uniform float uTime;
            uniform float uLevel;
            uniform float uFlare;
            uniform float uRadius;
            uniform float uSpin;
            uniform vec2  uResolution;
            in vec2 aPos;                 // theta, phi
            out vec2  vUv;
            out vec3  vNormal;
            out vec3  vView;
            out float vFold;
            out float vWave;

            float waveAt(float theta, float phi) {
                return 0.65 * sin(3.0 * theta + 1.7 * sin(2.0 * phi))
                     + 0.45 * sin(2.3 * phi + 0.8);
            }

            // The crease is a plane fixed in view space, pulled back into body space each frame, so the
            // fold reads the same on screen however the body turns.
            vec3 foldNormal(float turn) {
                vec3 nv = normalize(vec3(0.58, -0.78, 0.24));
                float ca = cos(-0.349), sa = sin(-0.349);
                float b0y = nv.y * ca + nv.z * sa;
                float b0z = -nv.y * sa + nv.z * ca;
                float ct = cos(turn), st = sin(turn);
                return vec3(nv.x * ct - b0z * st, b0y, nv.x * st + b0z * ct);
            }

            vec3 surfaceAt(float theta, float phi, float depth, float amp, vec3 fn) {
                vec3 b = vec3(sin(phi) * cos(theta), cos(phi), sin(phi) * sin(theta));
                float s = dot(b, fn) + 0.22 * sin(2.0 * theta + 0.6) * sin(phi) - 0.12;
                float fold = depth * exp(-abs(s) / 0.22);
                return b * (1.0 + fold + amp * waveAt(theta, phi));
            }

            void main() {
                float theta = aPos.x;
                float phi   = aPos.y;
                float turn = uTime * 0.1570796 * uSpin;

                // The voice: a loud word deepens the fold and sends a wave out from the middle of the
                // body to its limb, and silence falls back to a slow breath rather than a still frame.
                float breath = 0.006 * sin(uTime * 1.4);
                float depth = 0.140 + 0.260 * uLevel + 0.02 * uFlare;
                float amp = 0.018 + 0.030 * uLevel + breath;
                float rowPhase = floor(phi * 88.0) * 0.35;
                float travel = 0.045 * uLevel
                             * sin(10.0 * (phi - uTime * 1.6) + rowPhase);
                amp += travel;

                vec3 fn = foldNormal(turn);
                vec3 p = surfaceAt(theta, phi, depth, amp, fn);
                vec3 pt = surfaceAt(theta + 0.02, phi, depth, amp, fn) - p;
                vec3 pp = surfaceAt(theta, phi + 0.02, depth, amp, fn) - p;
                vec3 n = normalize(cross(pt, pp));

                float ca = cos(-0.349), sa = sin(-0.349);
                float ct = cos(turn), st = sin(turn);
                p = vec3(p.x * ct + p.z * st, p.y, -p.x * st + p.z * ct);
                p = vec3(p.x, p.y * ca - p.z * sa, p.y * sa + p.z * ca);
                n = vec3(n.x * ct + n.z * st, n.y, -n.x * st + n.z * ct);
                n = vec3(n.x, n.y * ca - n.z * sa, n.y * sa + n.z * ca);

                vUv = vec2(theta / 6.2831853, phi / 3.1415926);
                vNormal = n;
                vView = normalize(-p);
                float s = dot(vec3(sin(phi) * cos(theta), cos(phi), sin(phi) * sin(theta)), fn)
                        + 0.22 * sin(2.0 * theta + 0.6) * sin(phi) - 0.12;
                vFold = s;
                vWave = amp;

                gl_Position = vec4(p.xy * uRadius / (uResolution * 0.5), 0.0, 1.0);
            }
        """.trimIndent()

        private const val SHELL_FRAGMENT = """#version 300 es
            precision highp float;
            uniform vec4  uInk;
            uniform float uTime;
            uniform float uLevel;
            in vec2  vUv;
            in vec3  vNormal;
            in vec3  vView;
            in float vFold;
            in float vWave;
            out vec4 fragColor;

            // The threads: a grid in uv, one pixel wide, antialiased by how fast the coordinate changes.
            float grid(vec2 uv, vec2 count, float width) {
                vec2 g = fract(uv * count);
                vec2 d = min(g, 1.0 - g);
                vec2 w = fwidth(uv * count) * width;
                vec2 l = 1.0 - smoothstep(vec2(0.0), w, d);
                return max(l.x, l.y);
            }

            void main() {
                vec3 n = normalize(vNormal);
                vec3 v = normalize(vView);
                vec3 l = normalize(vec3(-0.45, -0.55, 0.70));

                float lam = max(dot(n, l), 0.0);
                float fres = pow(1.0 - abs(dot(n, v)), 2.2);
                float rim = pow(1.0 - abs(dot(n, v)), 3.2);
                // Blinn-Phong highlight on the threads that face the light: the gloss of the cloth.
                float spec = pow(max(dot(n, normalize(l + v)), 0.0), 42.0);

                // The two sheets: one turned away from the light goes black, and the crease is the edge
                // between them. Same shape as the reference, now on a real surface.
                float darkSheet = smoothstep(0.0, 0.30, vFold);
                float lit = (0.03 + 0.30 * lam + 1.15 * fres + 0.85 * rim + 0.95 * spec) * (1.0 - 0.97 * darkSheet);

                // A thread carries light because it is a thread, not because it is a point: the line is
                // the emissive, and the surface underneath stays nearly black.
                float threads = grid(vUv, vec2(640.0, 320.0), 1.6);
                float band = exp(-abs(vFold) / 0.42);
                // The voice ripples the threads themselves, not only the surface.
                float ripple = 1.0 + 0.45 * uLevel * sin(vUv.y * 28.0 + uTime * 3.2);

                vec3 base = vec3(0.02);
                vec3 colour = base * lit + uInk.rgb * (threads * lit * ripple * (0.45 + 0.75 * band) + 0.03 * threads);
                float alpha = clamp(threads * (0.30 + 0.70 * lit) + lit * 0.10, 0.0, 1.0);
                fragColor = vec4(colour * alpha, alpha);
            }
        """.trimIndent()

        private const val QUAD_VERTEX = """#version 300 es
            in vec2 aPos;
            out vec2 vUv;
            void main() {
                vUv = aPos * 0.5 + 0.5;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """.trimIndent()

        private const val QUAD_FRAGMENT = """#version 300 es
            precision highp float;
            uniform sampler2D uTex;
            uniform sampler2D uBloom;
            uniform int   uMode;     // 0 bright, 1 blur, 2 composite
            uniform vec2  uDir;
            uniform float uExposure;
            in vec2 vUv;
            out vec4 fragColor;

            vec3 aces(vec3 x) {
                const float a = 2.51, b = 0.03, c = 2.43, d = 0.59, e = 0.14;
                return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
            }

            void main() {
                if (uMode == 0) {
                    vec4 c = texture(uTex, vUv);
                    float l = dot(c.rgb, vec3(0.2126, 0.7152, 0.0722));
                    float k = smoothstep(0.25, 0.85, l);
                    fragColor = vec4(c.rgb * k, c.a * k);
                } else if (uMode == 1) {
                    vec4 sum = vec4(0.0);
                    float w[5] = float[](0.227, 0.194, 0.121, 0.054, 0.016);
                    for (int i = 0; i < 5; i++) {
                        vec2 o = uDir * float(i);
                        sum += texture(uTex, vUv + o) * w[i];
                        if (i > 0) sum += texture(uTex, vUv - o) * w[i];
                    }
                    fragColor = sum;
                } else {
                    vec4 scene = texture(uTex, vUv);
                    vec4 glow = texture(uBloom, vUv);
                    vec3 c = scene.rgb + glow.rgb * 0.9;
                    // No filmic curve: it crushed the highlights on the phone and left a grey ball.
                    // Straight exposure, then gamma.
                    c = pow(max(c, 0.0) * uExposure, vec3(1.0 / 2.2)) * 2.5;
                    // Premultiplied: alpha is how much light landed, so the page shows through.
                    float a = clamp(max(max(c.r, c.g), c.b) * 1.15, 0.0, 1.0);
                    fragColor = vec4(c * a, a);
                }
            }
        """.trimIndent()
    }
}
