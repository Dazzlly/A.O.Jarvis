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
import com.example.voice.GlobalformMixLayers
import com.example.voice.GlobalformReactivity
import com.example.voice.SpeechVisualizerTelemetry
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private data class VectorGlSnapshot(
    val reactivity: GlobalformReactivity,
    val layers: GlobalformMixLayers,
    val bands: GlobalformAudioBands,
    val r1: Float, val g1: Float, val b1: Float,
    val r2: Float, val g2: Float, val b2: Float,
    val r3: Float, val g3: Float, val b3: Float
)

/**
 * Engine 4 (GPU_OPENGL_VECTOR): Real OpenGL ES 2.0 Vector 3D Renderer mounted in a transparent
 * TextureView.
 *
 * Instead of soft raymarched SDF blobs, renders explicit razor-sharp 3D vector geometry directly
 * on the GPU using GL_LINES (synapses, electric impulse bolts, jumping radial spike-lines,
 * geodesic wireframe, 3D atomic orbital rings) and circular radial-glow GL_POINTS (neuron nodes,
 * ray tip sparks, Fibonacci particles, 6 orbiting atomic electrons, luminous nucleus).
 *
 * Obeys the strict Silence Gate (calm 3D atomic/neural circulation with zero spikes in silence)
 * and falls back cleanly to Cache 3D if EGL/GLES fails.
 */
@Composable
fun GlobalformVectorGlTextureView(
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
            VectorGlSnapshot(
                reactivity = config.reactivity,
                layers = config.layers.clamped(),
                bands = bands,
                r1 = primaryColor.red, g1 = primaryColor.green, b1 = primaryColor.blue,
                r2 = secondaryColor.red, g2 = secondaryColor.green, b2 = secondaryColor.blue,
                r3 = tertiaryColor.red, g3 = tertiaryColor.green, b3 = tertiaryColor.blue
            )
        )
    }

    snapshotRef.set(
        VectorGlSnapshot(
            reactivity = config.reactivity,
            layers = config.layers.clamped(),
            bands = bands,
            r1 = primaryColor.red, g1 = primaryColor.green, b1 = primaryColor.blue,
            r2 = secondaryColor.red, g2 = secondaryColor.green, b2 = secondaryColor.blue,
            r3 = tertiaryColor.red, g3 = tertiaryColor.green, b3 = tertiaryColor.blue
        )
    )

    val controller = remember {
        VectorGlTextureController(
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

private class VectorGlTextureController(
    private val snapshotRef: AtomicReference<VectorGlSnapshot>,
    private val onStats: (GlobalformRuntimeStats) -> Unit,
    private val onFallback: () -> Unit
) : TextureView.SurfaceTextureListener {

    private var renderThread: VectorGlRenderThread? = null
    private val released = AtomicBoolean(false)

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        if (released.get()) return
        stopThread()
        val thread = VectorGlRenderThread(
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

private class VectorGlRenderThread(
    private val surfaceTexture: SurfaceTexture,
    initialWidth: Int,
    initialHeight: Int,
    private val snapshotRef: AtomicReference<VectorGlSnapshot>,
    private val onStats: (GlobalformRuntimeStats) -> Unit,
    private val onFallback: () -> Unit
) : Thread("GlobalformVectorGlThread") {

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
                error("No RGBA8888 GLES2 EGLConfig")
            }
            val eglConfig = configs[0] ?: error("Null EGLConfig")

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            if (eglContext == EGL14.EGL_NO_CONTEXT) error("EGLContext failed")

            val surfAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surfaceTexture, surfAttribs, 0)
            if (eglSurface == EGL14.EGL_NO_SURFACE) error("EGLSurface failed")

            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                error("eglMakeCurrent failed")
            }

            program = buildShaderProgram(VECTOR_VERTEX_SHADER, VECTOR_FRAGMENT_SHADER)
            if (program == 0) error("Vector GLSL link failed")

            val aPos = GLES20.glGetAttribLocation(program, "aPos")
            val aColor = GLES20.glGetAttribLocation(program, "aColor")
            val aPointSize = GLES20.glGetAttribLocation(program, "aPointSize")
            val uIsPoint = GLES20.glGetUniformLocation(program, "uIsPoint")

            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)

            // Shared cached geometry
            val geodesic = Globalform3DMeshCache.geodesicMesh
            val neuralGraph = Globalform3DMeshCache.neuralGraph
            val particleGlobe = Globalform3DMeshCache.particleGlobe

            // Pre-allocated zero-GC scratch arrays & direct NIO buffers (7 floats/vertex: x,y,r,g,b,a,size)
            val maxLineVerts = 5000
            val maxPointVerts = 1200
            val lineData = FloatArray(maxLineVerts * FLOATS_PER_VERTEX)
            val pointData = FloatArray(maxPointVerts * FLOATS_PER_VERTEX)
            val lineBuffer: FloatBuffer = ByteBuffer.allocateDirect(lineData.size * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer()
            val pointBuffer: FloatBuffer = ByteBuffer.allocateDirect(pointData.size * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer()

            val scratchMax = maxOf(geodesic.vertexCount, neuralGraph.nodeCount, particleGlobe.pointCount)
            val projX = FloatArray(scratchMax)
            val projY = FloatArray(scratchMax)
            val projZ = FloatArray(scratchMax)
            val dispScale = FloatArray(scratchMax)

            var lastNs = System.nanoTime()
            var fpsWindowStart = lastNs
            var frameCount = 0
            var timeSec = 0f
            var smoothAudioGain = 0f

            while (running && !isInterrupted) {
                val frameStartNs = System.nanoTime()
                val dt = ((frameStartNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNs = frameStartNs

                val snap = snapshotRef.get()
                val layers = snap.layers
                val bands = snap.bands
                timeSec += dt * layers.orbitSpeed

                val targetGain = bands.audioGain
                val blend = if (targetGain > smoothAudioGain) 0.34f else 0.13f
                val nextGain = smoothAudioGain + (targetGain - smoothAudioGain) * blend
                smoothAudioGain = if (nextGain < 0.004f && targetGain <= 0.001f) 0f else nextGain
                val audioGain = smoothAudioGain
                val liveEnergy = bands.energy * audioGain

                val vw = viewportWidth
                val vh = viewportHeight
                val minDim = minOf(vw, vh).toFloat().coerceAtLeast(1f)
                val aspectX = minDim / vw.toFloat()
                val aspectY = minDim / vh.toFloat()
                val ndcScale = 0.62f
                val cameraDist = 3.2f
                val pointScalePx = (minDim / 220f).coerceIn(0.65f, 2.4f)

                val yaw = timeSec * 0.62f
                val pitch = sin(timeSec * 0.42f) * 0.38f + 0.22f
                val roll = cos(timeSec * 0.31f) * 0.16f
                val cy = cos(yaw); val sy = sin(yaw)
                val cp = cos(pitch); val sp = sin(pitch)
                val cr = cos(roll); val sr = sin(roll)

                val m00 = cr * cy + sr * sp * sy
                val m01 = -sr * cp
                val m02 = cr * sy - sr * sp * cy
                val m10 = sr * cy - cr * sp * sy
                val m11 = cr * cp
                val m12 = sr * sy + cr * sp * cy
                val m20 = -cp * sy
                val m21 = sp
                val m22 = cp * cy

                var lineVertCount = 0
                var pointVertCount = 0

                fun pushLine(
                    x0: Float, y0: Float, x1: Float, y1: Float,
                    r: Float, g: Float, b: Float, a: Float
                ) {
                    if (lineVertCount + 2 > maxLineVerts) return
                    var o = lineVertCount * FLOATS_PER_VERTEX
                    lineData[o++] = x0; lineData[o++] = y0
                    lineData[o++] = r; lineData[o++] = g; lineData[o++] = b; lineData[o++] = a
                    lineData[o++] = 1f
                    lineData[o++] = x1; lineData[o++] = y1
                    lineData[o++] = r; lineData[o++] = g; lineData[o++] = b; lineData[o++] = a
                    lineData[o] = 1f
                    lineVertCount += 2
                }

                fun pushPoint(
                    x: Float, y: Float,
                    r: Float, g: Float, b: Float, a: Float,
                    sizePx: Float
                ) {
                    if (pointVertCount + 1 > maxPointVerts) return
                    var o = pointVertCount * FLOATS_PER_VERTEX
                    pointData[o++] = x; pointData[o++] = y
                    pointData[o++] = r; pointData[o++] = g; pointData[o++] = b; pointData[o++] = a
                    pointData[o] = sizePx
                    pointVertCount++
                }

                fun projectBuf(x0: Float, y0: Float, z0: Float, scale: Float, idx: Int) {
                    val rx = m00 * x0 + m01 * y0 + m02 * z0
                    val ry = m10 * x0 + m11 * y0 + m12 * z0
                    val rz = m20 * x0 + m21 * y0 + m22 * z0
                    val persp = cameraDist / (cameraDist - rz).coerceAtLeast(0.8f)
                    projX[idx] = rx * scale * persp * aspectX
                    projY[idx] = -ry * scale * persp * aspectY
                    projZ[idx] = rz
                }

                // 1. Core Glow (layered radial glow points at origin)
                if (layers.showCoreGlow) {
                    pushPoint(
                        0f, 0f,
                        snap.r1, snap.g1, snap.b1, (0.34f + liveEnergy * 0.24f).coerceIn(0.2f, 0.75f),
                        (88f + liveEnergy * 42f) * pointScalePx
                    )
                    pushPoint(
                        0f, 0f,
                        1f, 1f, 1f, (0.58f + liveEnergy * 0.30f).coerceIn(0.4f, 0.95f),
                        (30f + liveEnergy * 18f) * pointScalePx
                    )
                }

                // 2. Geodesic Wireframe Mesh
                if (layers.showGeodesicMesh) {
                    val vCount = geodesic.vertexCount
                    val verts = geodesic.vertices
                    for (i in 0 until vCount) {
                        val nx = verts[i * 3]; val ny = verts[i * 3 + 1]; val nz = verts[i * 3 + 2]
                        val s = Globalform3DMeshCache.computeRadialScale(nx, ny, nz, timeSec, bands, snap.reactivity, audioGain)
                        dispScale[i] = s
                        projectBuf(nx * s, ny * s, nz * s, ndcScale, i)
                    }
                    val edges = geodesic.edges
                    val alphaMult = if (layers.showNeuralSynapses) 0.50f else 0.86f
                    for (e in 0 until geodesic.edgeCount) {
                        val a = edges[e * 2]; val b = edges[e * 2 + 1]
                        val depth = (((projZ[a] + projZ[b]) * 0.5f + 1.25f) / 2.5f).coerceIn(0.10f, 1f)
                        val r = lerpF(snap.r2, snap.r1, depth)
                        val g = lerpF(snap.g2, snap.g1, depth)
                        val bl = lerpF(snap.b2, snap.b1, depth)
                        pushLine(projX[a], projY[a], projX[b], projY[b], r, g, bl, depth * alphaMult)
                    }
                    for (i in 0 until vCount) {
                        if (projZ[i] > -0.15f) {
                            val depth = ((projZ[i] + 0.15f) / 1.4f).coerceIn(0.2f, 1f)
                            pushPoint(
                                projX[i], projY[i],
                                lerpF(snap.r1, 1f, 0.35f),
                                lerpF(snap.g1, 1f, 0.35f),
                                lerpF(snap.b1, 1f, 0.35f),
                                depth * 0.90f,
                                (5.5f + depth * 4.5f) * pointScalePx
                            )
                        }
                    }
                }

                // 3. Neural Network Synapses + Traveling Electric Impulses
                if (layers.showNeuralSynapses) {
                    val nCount = neuralGraph.nodeCount
                    val nodes = neuralGraph.nodes
                    for (i in 0 until nCount) {
                        val nx = nodes[i * 3]; val ny = nodes[i * 3 + 1]; val nz = nodes[i * 3 + 2]
                        val s = Globalform3DMeshCache.computeRadialScale(nx, ny, nz, timeSec, bands, snap.reactivity, audioGain)
                        dispScale[i] = s
                        projectBuf(nx * s, ny * s, nz * s, ndcScale * 0.96f, i)
                    }
                    val maxSyn = (neuralGraph.synapseCount * layers.synapseDensity)
                        .toInt().coerceIn(24, neuralGraph.synapseCount)
                    val synapses = neuralGraph.synapses
                    for (sIdx in 0 until maxSyn) {
                        val a = synapses[sIdx * 2]; val b = synapses[sIdx * 2 + 1]
                        val depth = (((projZ[a] + projZ[b]) * 0.5f + 1.25f) / 2.5f).coerceIn(0.08f, 1f)
                        val r = lerpF(snap.r2, snap.r1, depth)
                        val g = lerpF(snap.g2, snap.g1, depth)
                        val bl = lerpF(snap.b2, snap.b1, depth)
                        pushLine(
                            projX[a], projY[a], projX[b], projY[b],
                            r, g, bl,
                            depth * (0.36f + liveEnergy * 0.44f)
                        )
                    }
                    // Electric impulses racing along synapses
                    val impEdges = neuralGraph.impulseEdgeIndices
                    val speedBoost = 0.42f + liveEnergy * 1.45f
                    for (imp in impEdges.indices) {
                        val eIdx = impEdges[imp]
                        if (eIdx >= maxSyn) continue
                        val a = synapses[eIdx * 2]; val b = synapses[eIdx * 2 + 1]
                        val avgZ = (projZ[a] + projZ[b]) * 0.5f
                        if (avgZ < -0.35f) continue
                        val phase = (timeSec * speedBoost + imp * 0.137f) % 1f
                        val tail = (phase - 0.30f).coerceAtLeast(0f)
                        val sx0 = projX[a] + (projX[b] - projX[a]) * tail
                        val sy0 = projY[a] + (projY[b] - projY[a]) * tail
                        val sx1 = projX[a] + (projX[b] - projX[a]) * phase
                        val sy1 = projY[a] + (projY[b] - projY[a]) * phase
                        val depth = ((avgZ + 0.35f) / 1.6f).coerceIn(0.28f, 1f)
                        val rr = lerpF(snap.r3, 1f, 0.55f)
                        val gg = lerpF(snap.g3, 1f, 0.55f)
                        val bb = lerpF(snap.b3, 1f, 0.55f)
                        pushLine(sx0, sy0, sx1, sy1, rr, gg, bb, depth * (0.48f + liveEnergy * 0.50f))
                        pushPoint(
                            sx1, sy1, 1f, 1f, 1f,
                            depth * (0.55f + liveEnergy * 0.45f),
                            (7.5f + liveEnergy * 5.0f) * pointScalePx
                        )
                    }
                    // Neuron nodes
                    for (i in 0 until nCount) {
                        val depth = ((projZ[i] + 1.25f) / 2.5f).coerceIn(0.10f, 1f)
                        val boost = (dispScale[i] - 1.0f).coerceIn(0f, 0.5f)
                        pushPoint(
                            projX[i], projY[i],
                            lerpF(snap.r1, 1f, boost * 1.1f),
                            lerpF(snap.g1, 1f, boost * 1.1f),
                            lerpF(snap.b1, 1f, boost * 1.1f),
                            depth * (0.52f + liveEnergy * 0.44f),
                            (4.5f + depth * 5.5f + boost * 4f) * pointScalePx
                        )
                    }
                }

                // 4. Fibonacci Particles + 5. Jumping Spike-Lines ("pontos que saltam como linhas")
                if (layers.showFibonacciParticles || layers.showSpikeLines) {
                    val pts = particleGlobe.points
                    val pCount = particleGlobe.pointCount
                    for (i in 0 until pCount) {
                        val nx = pts[i * 3]; val ny = pts[i * 3 + 1]; val nz = pts[i * 3 + 2]
                        val s = Globalform3DMeshCache.computeRadialScale(nx, ny, nz, timeSec, bands, snap.reactivity, audioGain)
                        dispScale[i] = s
                        projectBuf(nx * s, ny * s, nz * s, ndcScale * 0.96f, i)
                    }
                    for (i in 0 until pCount) {
                        val depth = ((projZ[i] + 1.25f) / 2.5f).coerceIn(0.12f, 1f)
                        val bx = projX[i]; val by = projY[i]
                        if (layers.showFibonacciParticles) {
                            val pr: Float; val pg: Float; val pb: Float
                            when (i % 3) {
                                0 -> { pr = snap.r1; pg = snap.g1; pb = snap.b1 }
                                1 -> { pr = snap.r2; pg = snap.g2; pb = snap.b2 }
                                else -> { pr = snap.r3; pg = snap.g3; pb = snap.b3 }
                            }
                            pushPoint(
                                bx, by, pr, pg, pb,
                                (0.24f + depth * 0.74f).coerceIn(0.2f, 1f),
                                (4.0f + depth * 6.0f) * pointScalePx
                            )
                        }
                        if (layers.showSpikeLines && audioGain > 0.01f) {
                            val nx = pts[i * 3]; val ny = pts[i * 3 + 1]; val nz = pts[i * 3 + 2]
                            val rayLen = Globalform3DMeshCache.computeSpikeRayLength(
                                nodeIndex = i,
                                nx = nx, ny = ny, nz = nz,
                                timeSec = timeSec,
                                bands = bands,
                                audioGain = audioGain,
                                reactivity = snap.reactivity,
                                rayIntensity = layers.rayIntensity
                            )
                            if (rayLen > 0.025f) {
                                val sOut = dispScale[i] + rayLen
                                val x0 = nx * sOut; val y0 = ny * sOut; val z0 = nz * sOut
                                val rx = m00 * x0 + m01 * y0 + m02 * z0
                                val ry = m10 * x0 + m11 * y0 + m12 * z0
                                val rz = m20 * x0 + m21 * y0 + m22 * z0
                                val persp = cameraDist / (cameraDist - rz).coerceAtLeast(0.8f)
                                val tipX = rx * ndcScale * 0.96f * persp * aspectX
                                val tipY = -ry * ndcScale * 0.96f * persp * aspectY
                                val rayAlpha = (depth * (0.48f + rayLen * 1.15f)).coerceIn(0.20f, 0.98f)
                                val rr = lerpF(if (i % 2 == 0) snap.r1 else snap.r3, 1f, 0.40f)
                                val gg = lerpF(if (i % 2 == 0) snap.g1 else snap.g3, 1f, 0.40f)
                                val bb = lerpF(if (i % 2 == 0) snap.b1 else snap.b3, 1f, 0.40f)
                                pushLine(bx, by, tipX, tipY, rr, gg, bb, rayAlpha)
                                pushPoint(
                                    tipX, tipY, 1f, 1f, 1f,
                                    (rayAlpha * 0.96f).coerceIn(0.3f, 1f),
                                    (6.5f + depth * 5.0f) * pointScalePx
                                )
                            }
                        }
                    }
                }

                // 6. 3 Tilted Atomic Orbits + 6 Glowing Orbiting Electrons ⚛ (always moving even in silence!)
                if (layers.showAtomicOrbits) {
                    val rColors = arrayOf(
                        floatArrayOf(snap.r1, snap.g1, snap.b1),
                        floatArrayOf(snap.r2, snap.g2, snap.b2),
                        floatArrayOf(snap.r3, snap.g3, snap.b3)
                    )
                    particleGlobe.rings.forEachIndexed { rIdx, ringPts ->
                        val segs = ringPts.size / 3
                        val ringRad = ndcScale * (1.16f + rIdx * 0.09f + liveEnergy * 0.09f)
                        val spin = timeSec * (0.82f + rIdx * 0.28f) * (if (rIdx % 2 == 0) 1f else -1f)
                        val cs = cos(spin); val ss = sin(spin)
                        val rc = rColors[rIdx % 3]
                        val ringAlpha = (0.44f + liveEnergy * 0.34f).coerceIn(0.35f, 0.90f)

                        var prevX = 0f; var prevY = 0f
                        for (s in 0..segs) {
                            val idx = (s % segs) * 3
                            val rx0 = ringPts[idx]; val ry0 = ringPts[idx + 1]; val rz0 = ringPts[idx + 2]
                            val rx1 = rx0 * cs + rz0 * ss
                            val rz1 = -rx0 * ss + rz0 * cs
                            val ry2 = ry0 * cp - rz1 * sp
                            val rz2 = ry0 * sp + rz1 * cp
                            val persp = cameraDist / (cameraDist - rz2).coerceAtLeast(0.8f)
                            val sx = rx1 * ringRad * persp * aspectX
                            val sy = -ry2 * ringRad * persp * aspectY
                            if (s > 0) {
                                pushLine(prevX, prevY, sx, sy, rc[0], rc[1], rc[2], ringAlpha)
                            }
                            prevX = sx; prevY = sy
                        }

                        // 2 glowing electrons orbiting each ring
                        for (eSlot in 0 until 2) {
                            val orbitPhase = timeSec * (1.25f + rIdx * 0.32f) * (if (rIdx % 2 == 0) 1f else -1f) + eSlot * PI.toFloat()
                            val wrapped = (((orbitPhase / (2f * PI.toFloat())) % 1f) + 1f) % 1f
                            val segIdx = (wrapped * segs).toInt().coerceIn(0, segs - 1) * 3
                            val rx0 = ringPts[segIdx]; val ry0 = ringPts[segIdx + 1]; val rz0 = ringPts[segIdx + 2]
                            val ex1 = rx0 * cs + rz0 * ss
                            val ez1 = -rx0 * ss + rz0 * cs
                            val ey2 = ry0 * cp - ez1 * sp
                            val ez2 = ry0 * sp + ez1 * cp
                            val persp = cameraDist / (cameraDist - ez2).coerceAtLeast(0.8f)
                            val ex = ex1 * ringRad * persp * aspectX
                            val ey = -ey2 * ringRad * persp * aspectY
                            val eDepth = ((ez2 + 1.25f) / 2.5f).coerceIn(0.30f, 1f)

                            // Colored outer halo + white-hot core
                            pushPoint(
                                ex, ey, rc[0], rc[1], rc[2], 0.72f * eDepth,
                                (19f + liveEnergy * 7f) * pointScalePx
                            )
                            pushPoint(
                                ex, ey, 1f, 1f, 1f, 0.96f,
                                (8.5f + eDepth * 3.5f) * pointScalePx
                            )
                        }
                    }
                }

                // Draw onto GPU surface
                GLES20.glViewport(0, 0, vw, vh)
                GLES20.glClearColor(0f, 0f, 0f, 0f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                GLES20.glUseProgram(program)

                val strideBytes = FLOATS_PER_VERTEX * 4

                // Pass 1: GL_LINES
                if (lineVertCount > 0) {
                    lineBuffer.clear()
                    lineBuffer.put(lineData, 0, lineVertCount * FLOATS_PER_VERTEX)
                    lineBuffer.position(0)

                    GLES20.glUniform1f(uIsPoint, 0f)
                    GLES20.glLineWidth((2.2f * pointScalePx).coerceIn(1.5f, 4.5f))

                    GLES20.glEnableVertexAttribArray(aPos)
                    GLES20.glEnableVertexAttribArray(aColor)
                    GLES20.glEnableVertexAttribArray(aPointSize)

                    lineBuffer.position(0)
                    GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, strideBytes, lineBuffer)
                    lineBuffer.position(2)
                    GLES20.glVertexAttribPointer(aColor, 4, GLES20.GL_FLOAT, false, strideBytes, lineBuffer)
                    lineBuffer.position(6)
                    GLES20.glVertexAttribPointer(aPointSize, 1, GLES20.GL_FLOAT, false, strideBytes, lineBuffer)

                    GLES20.glDrawArrays(GLES20.GL_LINES, 0, lineVertCount)
                }

                // Pass 2: GL_POINTS (circular radial-glow sprites)
                if (pointVertCount > 0) {
                    pointBuffer.clear()
                    pointBuffer.put(pointData, 0, pointVertCount * FLOATS_PER_VERTEX)
                    pointBuffer.position(0)

                    GLES20.glUniform1f(uIsPoint, 1f)

                    GLES20.glEnableVertexAttribArray(aPos)
                    GLES20.glEnableVertexAttribArray(aColor)
                    GLES20.glEnableVertexAttribArray(aPointSize)

                    pointBuffer.position(0)
                    GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, strideBytes, pointBuffer)
                    pointBuffer.position(2)
                    GLES20.glVertexAttribPointer(aColor, 4, GLES20.GL_FLOAT, false, strideBytes, pointBuffer)
                    pointBuffer.position(6)
                    GLES20.glVertexAttribPointer(aPointSize, 1, GLES20.GL_FLOAT, false, strideBytes, pointBuffer)

                    GLES20.glDrawArrays(GLES20.GL_POINTS, 0, pointVertCount)
                }

                GLES20.glDisableVertexAttribArray(aPos)
                GLES20.glDisableVertexAttribArray(aColor)
                GLES20.glDisableVertexAttribArray(aPointSize)

                if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) break

                val frameEndNs = System.nanoTime()
                val frameMs = (frameEndNs - frameStartNs) / 1_000_000f
                frameCount++

                val windowNs = frameEndNs - fpsWindowStart
                if (windowNs >= 500_000_000L) {
                    val fps = ((frameCount * 1_000_000_000.0) / windowNs).roundToInt().coerceIn(1, 120)
                    onStats(
                        GlobalformRuntimeStats(
                            activeBackendLabel = "GPU Vetorial",
                            isGpuGlslActive = true,
                            fps = fps,
                            qualityTier = "HD Vetor"
                        )
                    )
                    frameCount = 0
                    fpsWindowStart = frameEndNs
                }

                val sleepMs = (16L - frameMs.toLong()).coerceIn(1L, 16L)
                try {
                    sleep(sleepMs)
                } catch (_: InterruptedException) {
                    break
                }
            }
        } catch (_: Throwable) {
            if (running) onFallback()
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

    private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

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
        private const val FLOATS_PER_VERTEX = 7

        private const val VECTOR_VERTEX_SHADER = """
            attribute vec2 aPos;
            attribute vec4 aColor;
            attribute float aPointSize;
            varying vec4 vColor;
            void main() {
                vColor = aColor;
                gl_Position = vec4(aPos, 0.0, 1.0);
                gl_PointSize = aPointSize;
            }
        """

        private const val VECTOR_FRAGMENT_SHADER = """
            precision mediump float;
            uniform float uIsPoint;
            varying vec4 vColor;
            void main() {
                float a = vColor.a;
                if (uIsPoint > 0.5) {
                    vec2 d = gl_PointCoord - vec2(0.5);
                    float dist = length(d);
                    if (dist > 0.5) discard;
                    float glow = exp(-dist * dist * 13.0);
                    float core = 1.0 - smoothstep(0.18, 0.50, dist);
                    a = a * clamp(core * 0.65 + glow * 0.85, 0.0, 1.0);
                }
                gl_FragColor = vec4(vColor.rgb * a, a);
            }
        """
    }
}
