package com.example.ui.components

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import com.example.voice.GlobalformConfig
import com.example.voice.GlobalformRenderEngine
import com.example.voice.SpeechVisualizerTelemetry
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

/**
 * Runtime diagnostics reported by the active 3D Globalform renderer (GPU GLSL or Cached 3D Mesh)
 * for display inside the interactive 3D Test Lab.
 */
data class GlobalformRuntimeStats(
    val activeBackendLabel: String = "Cache 3D",
    val isGpuGlslActive: Boolean = false,
    val fps: Int = 60,
    val qualityTier: String = "Alta"
)

private data class GlslRenderSnapshot(
    val styleIndex: Int,
    val reactivityIndex: Int,
    val adaptiveQuality: Boolean,
    val orbitSpeed: Float,
    val audioGain: Float,
    val energy: Float,
    val lowBand: Float,
    val midBand: Float,
    val highBand: Float,
    val cadence: Float,
    val r1: Float, val g1: Float, val b1: Float,
    val r2: Float, val g2: Float, val b2: Float,
    val r3: Float, val g3: Float, val b3: Float
)

/**
 * Real OpenGL ES 2.0 + GLSL 3D Spectral Globe renderer mounted inside a transparent TextureView.
 *
 * Uses a dedicated GLSL raymarching & analytical 3D geometry shader running on the GPU:
 * - Style 1: 3D Geodesic Holographic Wireframe Sphere + Volumetric Luminous Core
 * - Style 2: 3D Liquid Plasma Organic Sphere with Fresnel Rim & Blinn-Phong Specular
 * - Style 3: 3D JARVIS Fibonacci Particle Sphere + 3 Tilted Gyroscopic Orbital Rings
 * - Style 4: 3D Faceted Crystal Polyhedron with Directional Crystal Facet Shading
 *
 * Automatically monitors frame-time for Engine 3 (Adaptive Quality) and cleanly calls
 * [onFallbackToCache] if EGL/GLES initialization or shader compilation fails on any device.
 */
@Composable
fun GlobalformGlslTextureView(
    config: GlobalformConfig,
    telemetry: SpeechVisualizerTelemetry,
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    onStatsUpdated: ((GlobalformRuntimeStats) -> Unit)? = null,
    onFallbackToCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bands = remember(telemetry) { Globalform3DMeshCache.extractAudioBands(telemetry) }
    val snapshotRef = remember {
        AtomicReference(
            GlslRenderSnapshot(
                styleIndex = config.style.index,
                reactivityIndex = config.reactivity.index,
                adaptiveQuality = config.engine == GlobalformRenderEngine.GPU_GLSL_ADAPTIVE,
                orbitSpeed = config.layers.orbitSpeed,
                audioGain = bands.audioGain,
                energy = bands.energy,
                lowBand = bands.lowBand,
                midBand = bands.midBand,
                highBand = bands.highBand,
                cadence = bands.cadence,
                r1 = primaryColor.red, g1 = primaryColor.green, b1 = primaryColor.blue,
                r2 = secondaryColor.red, g2 = secondaryColor.green, b2 = secondaryColor.blue,
                r3 = tertiaryColor.red, g3 = tertiaryColor.green, b3 = tertiaryColor.blue
            )
        )
    }

    snapshotRef.set(
        GlslRenderSnapshot(
            styleIndex = config.style.index,
            reactivityIndex = config.reactivity.index,
            adaptiveQuality = config.engine == GlobalformRenderEngine.GPU_GLSL_ADAPTIVE,
            orbitSpeed = config.layers.orbitSpeed,
            audioGain = bands.audioGain,
            energy = bands.energy,
            lowBand = bands.lowBand,
            midBand = bands.midBand,
            highBand = bands.highBand,
            cadence = bands.cadence,
            r1 = primaryColor.red, g1 = primaryColor.green, b1 = primaryColor.blue,
            r2 = secondaryColor.red, g2 = secondaryColor.green, b2 = secondaryColor.blue,
            r3 = tertiaryColor.red, g3 = tertiaryColor.green, b3 = tertiaryColor.blue
        )
    )

    val controller = remember {
        GlslTextureRenderController(
            snapshotRef = snapshotRef,
            onStats = { stats -> onStatsUpdated?.invoke(stats) },
            onFallback = onFallbackToCache
        )
    }

    DisposableEffect(controller) {
        onDispose { controller.release() }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                surfaceTextureListener = controller
            }
        }
    )
}

private class GlslTextureRenderController(
    private val snapshotRef: AtomicReference<GlslRenderSnapshot>,
    private val onStats: (GlobalformRuntimeStats) -> Unit,
    private val onFallback: () -> Unit
) : TextureView.SurfaceTextureListener {

    private var renderThread: GlslRenderThread? = null
    private val released = AtomicBoolean(false)

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        if (released.get()) return
        stopThread()
        val thread = GlslRenderThread(
            surfaceTexture = surface,
            initialWidth = width,
            initialHeight = height,
            snapshotRef = snapshotRef,
            onStats = onStats,
            onFallback = onFallback
        )
        renderThread = thread
        thread.start()
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        renderThread?.updateViewport(width, height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        stopThread()
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    fun release() {
        released.set(true)
        stopThread()
    }

    private fun stopThread() {
        renderThread?.requestStop()
        renderThread = null
    }
}

private class GlslRenderThread(
    private val surfaceTexture: SurfaceTexture,
    initialWidth: Int,
    initialHeight: Int,
    private val snapshotRef: AtomicReference<GlslRenderSnapshot>,
    private val onStats: (GlobalformRuntimeStats) -> Unit,
    private val onFallback: () -> Unit
) : Thread("GlobalformGlslThread") {

    @Volatile private var running = true
    @Volatile private var viewportWidth = initialWidth.coerceAtLeast(1)
    @Volatile private var viewportHeight = initialHeight.coerceAtLeast(1)

    fun updateViewport(w: Int, h: Int) {
        viewportWidth = w.coerceAtLeast(1)
        viewportHeight = h.coerceAtLeast(1)
    }

    fun requestStop() {
        running = false
        interrupt()
    }

    override fun run() {
        var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        var program = 0

        try {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) error("EGL display unavailable")
            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) error("EGL init failed")

            val attribList = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] <= 0) {
                error("No matching RGBA8888 GLES2 EGLConfig")
            }
            val eglConfig = configs[0] ?: error("Null EGLConfig")

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            if (eglContext == EGL14.EGL_NO_CONTEXT) error("EGLContext creation failed")

            val surfAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surfaceTexture, surfAttribs, 0)
            if (eglSurface == EGL14.EGL_NO_SURFACE) error("EGLSurface creation failed")

            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                error("eglMakeCurrent failed")
            }

            program = buildShaderProgram(VERTEX_SHADER_GLSL, FRAGMENT_SHADER_GLSL)
            if (program == 0) error("GLSL program link failed")

            val quadVertices = floatArrayOf(
                -1f, -1f,
                 1f, -1f,
                -1f,  1f,
                 1f,  1f
            )
            val vertexBuffer: FloatBuffer = ByteBuffer
                .allocateDirect(quadVertices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(quadVertices)
                    position(0)
                }

            val aPosition = GLES20.glGetAttribLocation(program, "aPosition")
            val uResolution = GLES20.glGetUniformLocation(program, "uResolution")
            val uTime = GLES20.glGetUniformLocation(program, "uTime")
            val uStyle = GLES20.glGetUniformLocation(program, "uStyle")
            val uReactivity = GLES20.glGetUniformLocation(program, "uReactivity")
            val uQuality = GLES20.glGetUniformLocation(program, "uQuality")
            val uAudio = GLES20.glGetUniformLocation(program, "uAudio")
            val uCadence = GLES20.glGetUniformLocation(program, "uCadence")
            val uPrimary = GLES20.glGetUniformLocation(program, "uPrimary")
            val uSecondary = GLES20.glGetUniformLocation(program, "uSecondary")
            val uTertiary = GLES20.glGetUniformLocation(program, "uTertiary")

            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)

            val startNs = System.nanoTime()
            var lastFrameNs = startNs
            var orbitTimeSec = 0f
            var smoothAudioGain = 0f
            var smoothedFrameMs = 16.6f
            var qualityFactor = 1.0f // 1.0 = Alta, 0.72 = Média, 0.48 = Eco
            var frameCount = 0
            var fpsWindowStart = startNs

            while (running && !isInterrupted) {
                val frameStartNs = System.nanoTime()
                val dt = ((frameStartNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastFrameNs = frameStartNs
                val snap = snapshotRef.get()
                orbitTimeSec += dt * snap.orbitSpeed.coerceIn(0.3f, 2.0f)

                val blend = if (snap.audioGain > smoothAudioGain) 0.34f else 0.13f
                val nextGain = smoothAudioGain + (snap.audioGain - smoothAudioGain) * blend
                smoothAudioGain = if (nextGain < 0.004f && snap.audioGain <= 0.001f) 0f else nextGain

                // Adaptive quality monitor for Engine 3 (GPU_GLSL_ADAPTIVE)
                if (snap.adaptiveQuality) {
                    qualityFactor = when {
                        smoothedFrameMs > 26f -> (qualityFactor - 0.04f).coerceAtLeast(0.48f)
                        smoothedFrameMs < 17f -> (qualityFactor + 0.02f).coerceAtMost(1.0f)
                        else -> qualityFactor
                    }
                } else {
                    qualityFactor = 1.0f
                }

                val vw = viewportWidth
                val vh = viewportHeight
                GLES20.glViewport(0, 0, vw, vh)
                GLES20.glClearColor(0f, 0f, 0f, 0f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

                GLES20.glUseProgram(program)
                GLES20.glUniform2f(uResolution, vw.toFloat(), vh.toFloat())
                GLES20.glUniform1f(uTime, orbitTimeSec)
                GLES20.glUniform1f(uStyle, snap.styleIndex.toFloat())
                GLES20.glUniform1f(uReactivity, snap.reactivityIndex.toFloat())
                GLES20.glUniform1f(uQuality, qualityFactor)
                GLES20.glUniform4f(
                    uAudio,
                    snap.energy * smoothAudioGain,
                    snap.lowBand * smoothAudioGain,
                    snap.midBand * smoothAudioGain,
                    snap.highBand * smoothAudioGain
                )
                GLES20.glUniform1f(uCadence, snap.cadence * smoothAudioGain)
                GLES20.glUniform3f(uPrimary, snap.r1, snap.g1, snap.b1)
                GLES20.glUniform3f(uSecondary, snap.r2, snap.g2, snap.b2)
                GLES20.glUniform3f(uTertiary, snap.r3, snap.g3, snap.b3)

                GLES20.glEnableVertexAttribArray(aPosition)
                GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GLES20.glDisableVertexAttribArray(aPosition)

                if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
                    break
                }

                val frameEndNs = System.nanoTime()
                val frameMs = (frameEndNs - frameStartNs) / 1_000_000f
                smoothedFrameMs = smoothedFrameMs * 0.85f + frameMs * 0.15f
                frameCount++

                val windowNs = frameEndNs - fpsWindowStart
                if (windowNs >= 500_000_000L) {
                    val fps = ((frameCount * 1_000_000_000.0) / windowNs).roundToInt().coerceIn(1, 120)
                    val tier = when {
                        !snap.adaptiveQuality -> "Alta"
                        qualityFactor >= 0.88f -> "Alta"
                        qualityFactor >= 0.65f -> "Média"
                        else -> "Eco"
                    }
                    onStats(
                        GlobalformRuntimeStats(
                            activeBackendLabel = if (snap.adaptiveQuality) "GPU GLSL Auto" else "GPU GLSL",
                            isGpuGlslActive = true,
                            fps = fps,
                            qualityTier = tier
                        )
                    )
                    frameCount = 0
                    fpsWindowStart = frameEndNs
                }

                // Cap ~60fps cleanly without burning battery
                val sleepMs = (16L - frameMs.toLong()).coerceIn(1L, 16L)
                try {
                    sleep(sleepMs)
                } catch (_: InterruptedException) {
                    break
                }
            }
        } catch (_: Throwable) {
            if (running) {
                onFallback()
            }
        } finally {
            runCatching {
                if (program != 0) GLES20.glDeleteProgram(program)
                if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(
                        eglDisplay,
                        EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_CONTEXT
                    )
                    if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
                    if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
                    EGL14.eglTerminate(eglDisplay)
                }
            }
        }
    }

    private fun buildShaderProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
        if (vs == 0) return 0
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        if (fs == 0) {
            GLES20.glDeleteShader(vs)
            return 0
        }
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (linkStatus[0] == 0) {
            GLES20.glDeleteProgram(prog)
            return 0
        }
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    companion object {
        private const val VERTEX_SHADER_GLSL = """
            attribute vec2 aPosition;
            varying vec2 vUv;
            void main() {
                vUv = aPosition;
                gl_Position = vec4(aPosition, 0.0, 1.0);
            }
        """

        /**
         * Procedural 3D Spectral Globe GLSL Fragment Shader supporting all 4 geometric styles
         * and all 3 audio reactivity modes in real time on the GPU with premultiplied alpha.
         */
        private const val FRAGMENT_SHADER_GLSL = """
            precision mediump float;
            varying vec2 vUv;

            uniform vec2 uResolution;
            uniform float uTime;
            uniform float uStyle;       // 1=Geodesic, 2=Plasma, 3=JARVIS Particles, 4=Crystal
            uniform float uReactivity;  // 1=Harmonic, 2=Radial Spikes, 3=Dynamic Waves
            uniform float uQuality;     // 0.48..1.0 adaptive step quality
            uniform vec4 uAudio;        // x=energy, y=low, z=mid, w=high
            uniform float uCadence;
            uniform vec3 uPrimary;
            uniform vec3 uSecondary;
            uniform vec3 uTertiary;

            mat2 rot2(float a) {
                float c = cos(a);
                float s = sin(a);
                return mat2(c, -s, s, c);
            }

            vec3 rotate3D(vec3 p, float t, float speedMult) {
                p.xz = rot2(t * 0.65 * speedMult) * p.xz;
                p.yz = rot2(sin(t * 0.42) * 0.40 + 0.22) * p.yz;
                return p;
            }

            float audioDisplacement(vec3 n, float t) {
                float energy = uAudio.x;
                if (energy <= 0.005) return 0.0;
                float lowB = uAudio.y;
                float midB = uAudio.z;
                float highB = uAudio.w;

                if (uReactivity < 1.5) {
                    float h1 = sin(n.x * 3.4 + t * 2.6) * cos(n.y * 3.1 - t * 1.9) * lowB;
                    float h2 = sin(n.y * 4.6 + n.z * 4.2 + t * 3.8) * midB;
                    float h3 = cos(n.x * 5.8 - n.z * 5.4 - t * 4.9) * highB * (0.4 + uCadence);
                    return (h1 * 0.16 + h2 * 0.12 + h3 * 0.09) * (0.35 + energy * 0.85);
                } else if (uReactivity < 2.5) {
                    float s1 = abs(sin(n.x * 5.5 + n.y * 4.8 + t * 4.2));
                    float s2 = abs(cos(n.z * 6.0 - n.y * 4.4 - t * 3.6));
                    float spike = s1 * s2;
                    return spike * spike * (0.22 + energy * 0.48 + highB * 0.18) - 0.05 * energy;
                } else if (uReactivity < 3.5) {
                    float polar = acos(clamp(n.y, -1.0, 1.0));
                    float w1 = sin(polar * 5.0 - t * 4.4) * (0.07 + midB * 0.11);
                    float w2 = cos((n.x + n.z) * 3.2 + t * 2.5) * (0.05 + lowB * 0.08);
                    return (w1 + w2) * (0.45 + energy * 0.65);
                } else {
                    // 4: Neural impulses + sharp radial bursts on audio peaks
                    float s1 = abs(sin(n.x * 6.4 + n.y * 5.2 + t * 4.6));
                    float s2 = abs(cos(n.z * 6.8 - n.x * 4.9 - t * 3.9));
                    float burst = pow(s1 * s2, 3.0);
                    return burst * (0.26 + energy * 0.60 + highB * 0.24);
                }
            }

            // Analytical faceted polyhedron SDF helper (icosahedral symmetry planes)
            float crystalFacetDist(vec3 p, float baseR, float t) {
                vec3 n = normalize(p + vec3(1e-5));
                float disp = audioDisplacement(n, t);
                vec3 a = abs(p);
                float dOct = (a.x + a.y + a.z) * 0.57735;
                float dCube = max(a.x, max(a.y, a.z));
                float dIco = max(dOct * 0.96, max(dCube * 0.88, (a.x * 0.85065 + a.y * 0.52573) * 0.94));
                float dIco2 = max(dIco, max((a.y * 0.85065 + a.z * 0.52573) * 0.94, (a.z * 0.85065 + a.x * 0.52573) * 0.94));
                return dIco2 - (baseR + disp * 0.55);
            }

            float mapScene(vec3 p, float t, float speedMult) {
                vec3 q = rotate3D(p, t, speedMult);
                float baseR = 0.78 + uAudio.x * 0.06;
                if (uStyle > 3.5 && uStyle < 4.5) {
                    return crystalFacetDist(q, baseR, t);
                }
                vec3 n = normalize(q + vec3(1e-5));
                float disp = audioDisplacement(n, t);
                return length(q) - (baseR + disp * 0.52);
            }

            vec3 calcNormal(vec3 p, float t, float speedMult) {
                float eps = (uStyle > 3.5 && uStyle < 4.5) ? 0.008 : 0.015;
                vec2 e = vec2(eps, 0.0);
                return normalize(vec3(
                    mapScene(p + e.xyy, t, speedMult) - mapScene(p - e.xyy, t, speedMult),
                    mapScene(p + e.yxy, t, speedMult) - mapScene(p - e.yxy, t, speedMult),
                    mapScene(p + e.yyx, t, speedMult) - mapScene(p - e.yyx, t, speedMult)
                ));
            }

            // Geodesic latitude/longitude + diagonal triangular wireframe pattern on 3D unit sphere
            float geodesicGrid(vec3 n) {
                float lat = acos(clamp(n.y, -1.0, 1.0)) * 5.0 / 3.14159;
                float lon = (atan(n.z, n.x) / 3.14159 + 1.0) * 6.0;
                float g1 = abs(fract(lat) - 0.5);
                float g2 = abs(fract(lon) - 0.5);
                float g3 = abs(fract(lat + lon * 0.5) - 0.5);
                float g4 = abs(fract(lat - lon * 0.5) - 0.5);
                float edge = min(min(g1, g2), min(g3, g4));
                return 1.0 - smoothstep(0.02, 0.085, edge);
            }

            // Analytical 3D orbital ring glow for Style 3 (JARVIS)
            float ringGlow(vec3 ro, vec3 rd, float r, float tiltX, float tiltZ, float spin) {
                // Intersect ray with tilted ring plane (normal initially (0,1,0))
                vec3 n = vec3(0.0, 1.0, 0.0);
                n.yz = rot2(tiltX) * n.yz;
                n.xy = rot2(tiltZ) * n.xy;
                n.xz = rot2(spin) * n.xz;
                float denom = dot(rd, n);
                if (abs(denom) < 0.001) return 0.0;
                float tHit = -dot(ro, n) / denom;
                if (tHit < 0.0 || tHit > 6.0) return 0.0;
                vec3 hit = ro + rd * tHit;
                float radialDist = abs(length(hit) - r);
                float band = exp(-radialDist * 58.0);
                float dash = 0.68 + 0.32 * sin(atan(hit.z, hit.x) * 8.0 + spin * 3.0);
                return band * dash;
            }

            void main() {
                vec2 aspect = vec2(uResolution.x / max(uResolution.y, 1.0), 1.0);
                vec2 uv = vUv * aspect;
                float radialLen = length(uv);
                float energy = uAudio.x;

                float speedMult = (uReactivity > 2.5)
                    ? (1.15 + energy * 0.75)
                    : ((uReactivity > 1.5) ? (0.75 + energy * 0.45) : (0.85 + uCadence * 0.55));

                vec3 ro = vec3(0.0, 0.0, 2.55);
                vec3 rd = normalize(vec3(uv, -1.78));

                // Subtle volumetric background aura
                vec3 col = vec3(0.0);
                float alpha = 0.0;
                float aura = exp(-radialLen * radialLen * 2.8) * (0.28 + energy * 0.24);
                col += mix(uSecondary, uPrimary, 0.65) * aura;
                alpha = max(alpha, aura * 0.72);

                // Raymarch the 3D Spectral Globe
                int maxSteps = (uQuality > 0.85) ? 38 : ((uQuality > 0.65) ? 28 : 20);
                float tRay = 0.0;
                float hitFlag = 0.0;
                float minDist = 10.0;

                for (int i = 0; i < 38; i++) {
                    if (i >= maxSteps) break;
                    vec3 p = ro + rd * tRay;
                    float d = mapScene(p, uTime, speedMult);
                    minDist = min(minDist, d);
                    if (d < 0.008) {
                        hitFlag = 1.0;
                        break;
                    }
                    if (tRay > 4.6) break;
                    tRay += d * 0.78;
                }

                // Soft atmospheric rim halo around the 3D sphere silhouette
                float rimGlow = exp(-max(minDist, 0.0) * 14.0) * (0.35 + energy * 0.38);
                col += mix(uPrimary, uTertiary, 0.45) * rimGlow * 0.65;
                alpha = max(alpha, rimGlow * 0.65);

                if (hitFlag > 0.5) {
                    vec3 p = ro + rd * tRay;
                    vec3 q = rotate3D(p, uTime, speedMult);
                    vec3 nSurf = calcNormal(p, uTime, speedMult);
                    vec3 nSphere = normalize(q + vec3(1e-5));

                    vec3 lightDir = normalize(vec3(-0.55, 0.65, 0.82));
                    vec3 viewDir = normalize(-rd);
                    float diff = max(dot(nSurf, lightDir), 0.0);
                    vec3 halfVec = normalize(lightDir + viewDir);
                    float spec = pow(max(dot(nSurf, halfVec), 0.0), 22.0);
                    float fresnel = pow(1.0 - max(dot(nSurf, viewDir), 0.0), 2.4);
                    float dispVal = clamp(audioDisplacement(nSphere, uTime) * 2.2 + 0.5, 0.0, 1.0);

                    if (uStyle < 1.5) {
                        // STYLE 1: Geodesic 3D Holographic Sphere + Volumetric Core
                        float wire = geodesicGrid(nSphere);
                        float nodes = pow(wire, 3.0);
                        vec3 coreCol = mix(uSecondary * 0.35, uPrimary, 0.55 + diff * 0.45);
                        vec3 wireCol = mix(uPrimary, vec3(1.0), 0.35 + dispVal * 0.45);
                        vec3 surf = coreCol * (0.28 + fresnel * 0.95)
                            + wireCol * wire * (0.82 + energy * 0.45)
                            + vec3(1.0) * nodes * 0.55
                            + uTertiary * spec * 0.55;
                        col = mix(col, surf, 0.92);
                        alpha = max(alpha, clamp(0.45 + wire * 0.55 + fresnel * 0.45, 0.0, 1.0));
                    } else if (uStyle < 2.5) {
                        // STYLE 2: Liquid Plasma 3D Organic Sphere
                        float plasmaFlow = 0.5 + 0.5 * sin(nSphere.x * 5.0 + nSphere.y * 4.0 - uTime * 3.2 + dispVal * 4.0);
                        vec3 basePlasma = mix(uSecondary, uPrimary, plasmaFlow);
                        basePlasma = mix(basePlasma, uTertiary, dispVal * 0.65);
                        vec3 surf = basePlasma * (0.38 + diff * 0.72)
                            + mix(uPrimary, vec3(1.0), 0.45) * fresnel * (1.05 + energy * 0.45)
                            + vec3(1.0) * spec * 0.95;
                        col = surf;
                        alpha = clamp(0.88 + fresnel * 0.12, 0.0, 1.0);
                    } else if (uStyle < 3.5) {
                        // STYLE 3: JARVIS Particle Sphere (dotted 3D shell + glowing nucleus)
                        vec2 sphGrid = vec2(
                            atan(nSphere.z, nSphere.x) * 9.0 / 3.14159,
                            acos(clamp(nSphere.y, -1.0, 1.0)) * 9.0 / 3.14159
                        );
                        float dotDist = length(fract(sphGrid) - 0.5);
                        float particle = 1.0 - smoothstep(0.10, 0.24, dotDist);
                        float core = exp(-radialLen * radialLen * 11.0) * (0.75 + energy * 0.5);
                        vec3 pCol = mix(uPrimary, vec3(1.0), dispVal * 0.65);
                        vec3 surf = uSecondary * fresnel * 0.55
                            + pCol * particle * (0.95 + energy * 0.55)
                            + mix(uPrimary, vec3(1.0), 0.55) * core;
                        col = col * 0.45 + surf;
                        alpha = max(alpha, clamp(0.28 + particle * 0.72 + fresnel * 0.35 + core * 0.5, 0.0, 1.0));
                    } else if (uStyle < 4.5) {
                        // STYLE 4: Faceted Crystal 3D Polyhedron
                        float crystalEdge = pow(1.0 - abs(dot(nSurf, nSphere)), 0.75);
                        vec3 facetCol = mix(uSecondary * 0.55, uPrimary, 0.35 + diff * 0.65);
                        facetCol = mix(facetCol, uTertiary, dispVal * 0.42);
                        vec3 surf = facetCol * (0.42 + diff * 0.78)
                            + mix(uPrimary, vec3(1.0), 0.5) * fresnel * 0.85
                            + vec3(1.0) * spec * 1.15
                            + mix(uPrimary, vec3(1.0), 0.4) * crystalEdge * 0.65;
                        col = surf;
                        alpha = clamp(0.86 + fresnel * 0.14, 0.0, 1.0);
                    } else {
                        // STYLE 5: Neural Network & Atom 3D Sphere (synaptic filaments + electric pulses)
                        float syn = geodesicGrid(nSphere * 1.15);
                        float pulse = pow(0.5 + 0.5 * sin(nSphere.x * 11.0 + nSphere.y * 9.0 - uTime * (2.5 + energy * 4.0)), 6.0);
                        vec3 synCol = mix(uSecondary, uPrimary, 0.55 + fresnel * 0.45);
                        vec3 impulseCol = mix(uTertiary, vec3(1.0), 0.65);
                        float core = exp(-radialLen * radialLen * 10.0) * (0.72 + energy * 0.45);
                        vec3 surf = synCol * syn * (0.78 + energy * 0.55)
                            + impulseCol * syn * pulse * (0.85 + energy * 0.85)
                            + mix(uPrimary, vec3(1.0), 0.50) * core
                            + uPrimary * fresnel * 0.62;
                        col = col * 0.40 + surf;
                        alpha = max(alpha, clamp(0.32 + syn * 0.68 + fresnel * 0.40 + core * 0.55, 0.0, 1.0));
                    }
                }

                // Style 3 (JARVIS) & Style 5 (Neural Atom): Overlay 3 tilted 3D orbital rings
                if ((uStyle > 2.5 && uStyle < 3.5) || uStyle > 4.5) {
                    float r1 = ringGlow(ro, rd, 1.06 + energy * 0.09, 0.46, 0.18, uTime * 1.05);
                    float r2 = ringGlow(ro, rd, 1.15 + energy * 0.11, -0.56, 1.06, -uTime * 0.86);
                    float r3 = ringGlow(ro, rd, 1.24 + energy * 0.12, 1.16, -0.48, uTime * 0.72);
                    vec3 ringsCol = uPrimary * r1 + uSecondary * r2 + uTertiary * r3;
                    float ringsAlpha = clamp((r1 + r2 + r3) * 0.95, 0.0, 1.0);
                    col += ringsCol * (0.72 + energy * 0.55);
                    alpha = max(alpha, ringsAlpha);
                }

                // Soft circular vignette to prevent any edge clipping against the square TextureView
                float edgeMask = 1.0 - smoothstep(0.84, 1.0, radialLen);
                alpha = clamp(alpha * edgeMask, 0.0, 1.0);
                col = clamp(col * edgeMask, 0.0, 1.0);

                // Premultiplied alpha output for crisp compositing over Jetpack Compose
                gl_FragColor = vec4(col * alpha, alpha);
            }
        """
    }
}
