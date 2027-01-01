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
            // The grid, not a Fibonacci sphere: NLON threads from pole to pole and NLAT rows across them.
            // Each vertex carries its own theta and phi; the shader does the rest.
            val shell = FloatArray(NLON * NLAT * 2)
            var k = 0
            for (j in 0 until NLAT) {
                val phi = (j + 0.5) / NLAT * Math.PI
                for (i in 0 until NLON) {
                    val theta = (i + 0.5) / NLON * 2.0 * Math.PI
                    shell[k++] = theta.toFloat()
                    shell[k++] = phi.toFloat()
                }
            }
            shellCount = NLON * NLAT
            shellBuffer = shell.toBuffer()

            val dust = FloatArray(OrbGLView.DUST_POINTS * 3)
            for (i in 0 until OrbGLView.DUST_POINTS) {
                val t = (i * 0.618034).toFloat() * 6.2831853f
                val p = (i * 0.7548777).toFloat() * 3.1415926f
                val r = 0.25f + 0.55f * (((i * 37) % 100) / 100f)
                dust[i * 3] = (Math.sin(p.toDouble()) * Math.cos(t.toDouble())).toFloat() * r
                dust[i * 3 + 1] = Math.cos(p.toDouble()).toFloat() * r
                dust[i * 3 + 2] = (Math.sin(p.toDouble()) * Math.sin(t.toDouble())).toFloat() * r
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
        private const val NLON = 420
        private const val NLAT = 150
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
            attribute vec2 aPos;   // theta, phi
            varying float vBright;

            float waveAt(float theta, float phi) {
                return 0.65 * sin(3.0 * theta + 1.7 * sin(2.0 * phi))
                     + 0.45 * sin(2.3 * phi + 0.8)
                     + 0.10 * sin(8.0 * theta + 3.5 * phi);
            }

            float maskAt(float theta, float phi) {
                vec3 u = vec3(sin(phi) * cos(theta), cos(phi), sin(phi) * sin(theta));
                float d2 = dot(normalize(u), normalize(vec3(0.45, 0.25, 0.86)));
                return smoothstep(-0.25, 0.65, d2);
            }

            // The crease is a plane fixed in view space, so it reads the same on screen however the
            // body turns; it is pulled back into body space so the surface really folds there.
            vec3 foldNormal(float turn) {
                vec3 nv = normalize(vec3(0.58, -0.78, 0.24));
                float ca = cos(-0.349), sa = sin(-0.349);
                float b0y = nv.y * ca + nv.z * sa;
                float b0z = -nv.y * sa + nv.z * ca;
                float ct = cos(turn), st = sin(turn);
                return vec3(nv.x * ct - b0z * st, b0y, nv.x * st + b0z * ct);
            }

            float signedFold(float theta, float phi, vec3 fn) {
                vec3 b = vec3(sin(phi) * cos(theta), cos(phi), sin(phi) * sin(theta));
                return dot(b, fn) + 0.22 * sin(2.0 * theta + 0.6) * sin(phi) - 0.12;
            }

            vec3 surfaceAt(float theta, float phi, float amp, vec3 fn) {
                float m = maskAt(theta, phi);
                vec3 b = vec3(sin(phi) * cos(theta), cos(phi), sin(phi) * sin(theta));
                // abs() of the signed distance keeps the cusp, so the edge stays hard, while exp() keeps
                // the ridge local: a cone would tilt the whole surface by one amount and the body would
                // glow evenly with no dark sheet at all.
                float s = signedFold(theta, phi, fn);
                float fold = 0.16 * exp(-abs(s) / 0.11);
                // The fold is not masked; only the fine wave is smoothed away inside the dark sheet.
                float rr = 1.0 + fold + amp * waveAt(theta, phi) * (0.02 + 0.98 * m);
                return b * rr;
            }

            void main() {
                float theta = aPos.x;
                float phi   = aPos.y;
                float amp = 0.13 * (1.0 + 0.35 * uFlare) + 0.020 * uLevel;

                float turn = uTime * 0.1570796 * (1.0 + 0.25 * uLevel);
                vec3 fn = foldNormal(turn);
                vec3 p = surfaceAt(theta, phi, amp, fn);

                // The normal from two steps along the grid on the displaced surface: that is what puts
                // the shine on the fold instead of on a swollen outline.
                vec3 pt = surfaceAt(theta + 0.02, phi, amp, fn) - p;
                vec3 pp = surfaceAt(theta, phi + 0.02, amp, fn) - p;
                vec3 n = normalize(cross(pt, pp));

                float ct = cos(turn), st = sin(turn);
                float ca = cos(-0.349), sa = sin(-0.349);
                p = vec3(p.x * ct + p.z * st, p.y, -p.x * st + p.z * ct);
                p = vec3(p.x, p.y * ca - p.z * sa, p.y * sa + p.z * ca);
                n = vec3(n.x * ct + n.z * st, n.y, -n.x * st + n.z * ct);
                n = vec3(n.x, n.y * ca - n.z * sa, n.y * sa + n.z * ca);

                // The back of the shell draws nothing at all.
                if (p.z < 0.0) {
                    gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
                    gl_PointSize = 0.0;
                    vBright = 0.0;
                    return;
                }

                vec3 L = normalize(vec3(-0.4, 0.55, 0.73));
                float lam = max(0.0, dot(n, L));
                // Mostly fresnel: what faces the camera shows little, the fold's steep sides blaze, and the
                // constant is small enough that the smooth patch goes genuinely black.
                float fres = pow(1.0 - abs(n.z), 2.2);
                float rim = pow(1.0 - abs(n.z), 3.0);
                // The cloth has two sheets: one catches the light in a wide band falling off from the
                // crease, the other is turned away and goes black as a sheet. That is the lobe.
                float sFold = signedFold(theta, phi, fn);
                float band = exp(-abs(sFold) / 0.36);
                float darkSheet = smoothstep(0.0, 0.28, sFold);
                float bright = (0.02 + 1.05 * fres + 0.20 * pow(lam, 2.0) + 0.60 * rim + 1.60 * band)
                             * (1.0 - 0.97 * darkSheet)
                             * (1.0 + 0.35 * uFlare)
                             * (0.30 + 0.70 * sin(phi));
                vBright = clamp(bright, 0.0, 1.0);

                float depth = (p.z + 1.0) * 0.5;
                float scale = 0.80 + 0.20 * depth;
                float side = min(uResolution.x, uResolution.y);
                float radius = side * 0.30;
                vec2 screen = vec2(p.x, p.y * (1.0 - 0.04 * uFlare)) * scale * radius;
                gl_Position = vec4(screen / (uResolution * 0.5), 0.0, 1.0);
                gl_PointSize = uPointSize * (0.7 + 0.6 * depth);
            }
        """.trimIndent()

        private const val FRAGMENT = """
            precision mediump float;
            uniform vec4 uInk;
            varying float vBright;

            void main() {
                // A round dot, not a square.
                vec2 d = gl_PointCoord - vec2(0.5);
                float r = length(d);
                if (r > 0.5) discard;
                float soft = smoothstep(0.5, 0.18, r);

                // The rows: a point carries light when it sits on a contour of the wave, which is what
                // turns an even net into the curved lines of dots the reference is made of.
                float alpha = (0.45 + 0.55 * vBright) * soft;
                gl_FragColor = vec4(uInk.rgb, alpha * uInk.a);
            }
        """.trimIndent()
    }
}
