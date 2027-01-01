package com.youssefhossam.dalil

import android.content.Context
import android.opengl.GLES20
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
 * The Canvas orb can hold the shape but not the light: the reference is a membrane of tens of thousands
 * of points, each one lit by its own depth and by how close it sits to a contour of the fold, and a
 * thousand `drawPoints` calls in software cannot carry that at sixty frames a second. This draws the same
 * sphere with one vertex buffer, one shader pair and two draw calls: the shell, and the dust inside it.
 *
 * The maths is the one the Canvas version already uses, so the two backends look like the same object:
 *  · points on a Fibonacci sphere, generated once on the CPU and uploaded as a vertex buffer;
 *  · one slow ridge folded back on itself — a crease, not a ripple — with a finer wave over it;
 *  · brightness from depth plus the rim, so the silhouette carries the light;
 *  · a point lights up when it sits on a contour of the wave, which is what makes the curved rows of
 *    dots that the reference is made of;
 *  · the far side of the shell is nearly gone, and the inside holds a little dust and nothing else.
 *
 * Nothing here allocates per frame, the surface stops drawing when it is not visible, and the microphone
 * level arrives through [level] with the same 80 ms attack and 400 ms release the rest of the app uses.
 */
class OrbGLView(context: Context) : GLSurfaceView(context) {

    private val renderer = OrbRenderer()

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
        queueEvent { renderer.requestRenderNow() }
    }

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onDetachedFromWindow() {
        // Off screen means no drawing at all: no frames, no battery, no work.
        renderMode = RENDERMODE_WHEN_DIRTY
        super.onDetachedFromWindow()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    private class OrbRenderer : Renderer {

        var live = false
        var thinking = false
        var acting = false
        var speaking = false
        var done = false
        var alert = false

        private var program = 0
        private var dustProgram = 0
        private var aPos = 0
        private var uTime = 0
        private var uLevel = 0
        private var uFlare = 0
        private var uResolution = 0
        private var uInk = 0
        private var uPointSize = 0

        private var shellBuffer: FloatBuffer? = null
        private var dustBuffer: FloatBuffer? = null
        private var shellCount = 0
        private var dustCount = 0

        private var viewW = 1f
        private var viewH = 1f
        private var level = 0f
        private var target = 0f
        private var lastFrame = 0L
        private var flareAt = -1L
        private val born = SystemClock.elapsedRealtime()

        fun pushLevel(rms: Float) {
            target = ((rms + 2f) / 12f).coerceIn(0f, 1f)
        }

        fun pulse() { flareAt = SystemClock.elapsedRealtime() }

        fun requestRenderNow() { /* the surface is continuous; the flare is read from the clock */ }

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            GLES20.glClearColor(0f, 0f, 0f, 0f)
            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
            program = build(VERTEX, FRAGMENT)
            aPos = GLES20.glGetAttribLocation(program, "aPos")
            uTime = GLES20.glGetUniformLocation(program, "uTime")
            uLevel = GLES20.glGetUniformLocation(program, "uLevel")
            uFlare = GLES20.glGetUniformLocation(program, "uFlare")
            uResolution = GLES20.glGetUniformLocation(program, "uResolution")
            uInk = GLES20.glGetUniformLocation(program, "uInk")
            uPointSize = GLES20.glGetUniformLocation(program, "uPointSize")
            uploadPoints()
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            GLES20.glViewport(0, 0, width, height)
            viewW = width.toFloat()
            viewH = height.toFloat()
        }

        override fun onDrawFrame(gl: GL10?) {
            val now = SystemClock.elapsedRealtime()
            val dt = if (lastFrame == 0L) 16f else (now - lastFrame).toFloat().coerceAtMost(64f)
            lastFrame = now
            // The same meter the rest of the app uses: a word lifts it at once, silence lets it down slowly.
            val tau = if (target > level) 80f else 400f
            level += (target - level) * (dt / tau).coerceIn(0f, 1f)
            if (!live) target = 0f
            val t = (now - born) / 1000f
            val flare = if (flareAt >= 0) (1f - ((now - flareAt) / 520f)).coerceIn(0f, 1f) else 0f
            if (flare <= 0f && flareAt >= 0) flareAt = -1

            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(program)
            GLES20.glUniform1f(uTime, t)
            GLES20.glUniform1f(uLevel, level)
            GLES20.glUniform1f(uFlare, flare)
            GLES20.glUniform2f(uResolution, viewW, viewH)
            GLES20.glUniform4f(uInk, 1f, 1f, 1f, 1f)
            GLES20.glEnableVertexAttribArray(aPos)

            // Dust first, then the shell over it: the inside is behind the membrane.
            dustBuffer?.let {
                GLES20.glUniform1f(uPointSize, 1.4f)
                GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 0, it)
                GLES20.glDrawArrays(GLES20.GL_POINTS, 0, dustCount)
            }
            shellBuffer?.let {
                GLES20.glUniform1f(uPointSize, 1.9f)
                GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 0, it)
                GLES20.glDrawArrays(GLES20.GL_POINTS, 0, shellCount)
            }
            GLES20.glDisableVertexAttribArray(aPos)
        }

        /** Fibonacci points, generated once: the same distribution the Canvas orb draws. */
        private fun uploadPoints() {
            val golden = Math.PI * (3.0 - Math.sqrt(5.0))
            val shell = FloatArray(OrbGLView.SHELL_POINTS * 3)
            for (i in 0 until OrbGLView.SHELL_POINTS) {
                val y = 1.0 - 2.0 * i / (OrbGLView.SHELL_POINTS - 1)
                val radius = Math.sqrt((1.0 - y * y).coerceAtLeast(0.0))
                val theta = golden * i
                shell[i * 3] = (Math.cos(theta) * radius).toFloat()
                shell[i * 3 + 1] = y.toFloat()
                shell[i * 3 + 2] = (Math.sin(theta) * radius).toFloat()
            }
            shellCount = OrbGLView.SHELL_POINTS
            shellBuffer = shell.toBuffer()

            val dust = FloatArray(OrbGLView.DUST_POINTS * 3)
            for (i in 0 until OrbGLView.DUST_POINTS) {
                val k = (i * 7919) % OrbGLView.SHELL_POINTS
                val r = 0.25f + 0.55f * (((i * 37) % 100) / 100f)
                dust[i * 3] = shell[k * 3] * r
                dust[i * 3 + 1] = shell[k * 3 + 1] * r
                dust[i * 3 + 2] = shell[k * 3 + 2] * r
            }
            dustCount = OrbGLView.DUST_POINTS
            dustBuffer = dust.toBuffer()
        }

        private fun FloatArray.toBuffer(): FloatBuffer =
            ByteBuffer.allocateDirect(size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(this@toBuffer)
                position(0)
            }

        private fun build(vertex: String, fragment: String): Int {
            val v = compile(GLES20.GL_VERTEX_SHADER, vertex)
            val f = compile(GLES20.GL_FRAGMENT_SHADER, fragment)
            val p = GLES20.glCreateProgram()
            GLES20.glAttachShader(p, v)
            GLES20.glAttachShader(p, f)
            GLES20.glLinkProgram(p)
            return p
        }

        private fun compile(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            return shader
        }
    }

    companion object {
        private const val SHELL_POINTS = 18000
        private const val DUST_POINTS = 420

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

        private const val VERTEX = """
            uniform float uTime;
            uniform float uLevel;
            uniform float uFlare;
            uniform vec2  uResolution;
            uniform float uPointSize;
            attribute vec3 aPos;
            varying float vBright;
            varying float vWave;
            varying float vDepth;

            void main() {
                // One turn every forty seconds, a quarter faster while the voice is up.
                float turn = uTime * 0.1570796 * (1.0 + 0.25 * uLevel);
                float cs = cos(turn);
                float sn = sin(turn);
                vec3 p = vec3(aPos.x * cs + aPos.z * sn, aPos.y, -aPos.x * sn + aPos.z * cs);

                // The fold: a sine folded back on itself and raised to a small power, so the ridge is
                // narrow and its slopes steep — cloth, not ripple — with a finer wave laid over it.
                float phase  = uTime * 1.0471976;
                float phase2 = uTime * 2.0268;
                float a = p.x * 1.55 + p.y * 0.95 + p.z * 0.35 + phase;
                float crease = pow(1.0 - abs(sin(a)), 0.32);
                float fine = sin((p.x * 0.6 + p.y * 0.85 + p.z * 0.5) * 6.4 + phase2) * 0.30
                           + sin((p.x * 0.9 - p.y * 0.4 + p.z * 0.7) * 4.1 - phase2 * 1.3) * 0.22;
                float w = crease * 1.15 + fine;
                vWave = w;

                float amp = 0.22 + 0.14 * uLevel + 0.04 * uFlare;
                float rr = 1.0 + amp * w;
                float depth = (p.z + 1.0) * 0.5;
                float scale = 0.80 + 0.20 * depth;
                vec3 q = vec3(p.x * rr * scale, p.y * rr * scale, p.z);

                float edge = 1.0 - abs(p.z);
                float foldLight = clamp((w + 0.55) / 2.2, 0.0, 1.0);
                float rim = pow(edge, 1.15) * (0.45 + 0.55 * foldLight);
                // The back of the shell is not faint: it is gone, and its absence cuts the silhouette.
                vBright = p.z < -0.10 ? 0.0 : (0.12 * depth + 0.88 * rim) * (0.20 + 0.80 * edge);
                vDepth = depth;

                // The orb takes a third of the shorter side, the same size it has on the page.
                float side = min(uResolution.x, uResolution.y);
                float radius = side * 0.30;
                vec2 screen = vec2(q.x, q.y * (1.0 - 0.04 * uFlare)) * radius;
                gl_Position = vec4(screen / (uResolution * 0.5), 0.0, 1.0);
                gl_PointSize = uPointSize * (0.7 + 0.6 * depth);
            }
        """.trimIndent()

        private const val FRAGMENT = """
            precision mediump float;
            uniform vec4 uInk;
            varying float vBright;
            varying float vWave;
            varying float vDepth;

            void main() {
                // A round dot, not a square.
                vec2 d = gl_PointCoord - vec2(0.5);
                float r = length(d);
                if (r > 0.5) discard;
                float soft = smoothstep(0.5, 0.18, r);

                // The rows: a point carries light when it sits on a contour of the wave, which is what
                // turns an even net into the curved lines of dots the reference is made of.
                // A point on a contour is near white; a point between contours almost vanishes.
                float onRow = 1.0 - smoothstep(0.10, 0.48, abs(fract(vWave * 1.35) - 0.5) * 2.0);
                float row = 0.02 + 0.98 * onRow;
                float alpha = pow(vBright, 0.75) * row * soft;
                gl_FragColor = vec4(uInk.rgb, alpha * uInk.a);
            }
        """.trimIndent()
    }
}
