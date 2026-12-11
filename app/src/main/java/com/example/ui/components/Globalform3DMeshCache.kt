package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.example.voice.GlobalformConfig
import com.example.voice.GlobalformReactivity
import com.example.voice.GlobalformStyle
import com.example.voice.PhonemeVisemeEngine
import com.example.voice.SpeechViseme
import com.example.voice.SpeechVisualizerTelemetry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Immutable pre-computed 3D triangle/edge icosphere mesh stored in flat primitive arrays
 * so per-frame 3D projection runs with minimal GC pressure.
 */
class CachedIcosphereMesh(
    val vertices: FloatArray,      // [x0, y0, z0, x1, y1, z1, ...] unit vectors
    val edges: IntArray,           // [a0, b0, a1, b1, ...] vertex index pairs
    val triangles: IntArray        // [a0, b0, c0, ...] vertex index triples
) {
    val vertexCount: Int get() = vertices.size / 3
    val edgeCount: Int get() = edges.size / 2
    val triangleCount: Int get() = triangles.size / 3
}

/**
 * Immutable pre-computed Fibonacci sphere point cloud + 3 tilted 3D orbital gyroscopic/atomic rings.
 */
class CachedParticleGlobe(
    val points: FloatArray,        // [x, y, z, ...] unit vectors
    val rings: List<FloatArray>    // 3 rings, each [x, y, z, ...]
) {
    val pointCount: Int get() = points.size / 3
}

/**
 * Immutable pre-computed 3D brain-like Neural Network graph distributed over a unit sphere.
 * Connects nearby neurons with synaptic filaments and marks evenly distributed impulse pathways.
 */
class CachedNeuralGraph(
    val nodes: FloatArray,            // [x0, y0, z0, ...] unit sphere neuron coordinates
    val synapses: IntArray,           // [a0, b0, a1, b1, ...] undirected synaptic edge pairs
    val impulseEdgeIndices: IntArray  // Indices into synapses where electric impulses race
) {
    val nodeCount: Int get() = nodes.size / 3
    val synapseCount: Int get() = synapses.size / 2
    val impulseCount: Int get() = impulseEdgeIndices.size
}

/**
 * Pre-recorded 180-keyframe cyclic 3D motion cache (Engine 5: PRE_BAKED_MOTION_CACHE).
 * Stores pre-baked 3×3 rotation matrices, ring spin cosines/sines, 6 atomic electron 3D positions
 * (2 counter-phased electrons per orbital ring), and synaptic impulse phases so per-frame
 * rendering skips orbital trigonometry entirely.
 */
class GlobalformMotionKeyframeCache(
    val keyframeCount: Int,
    val rotMatrices: FloatArray,        // keyframeCount * 9 (row-major 3x3)
    val ringSpinCosSin: FloatArray,     // keyframeCount * 3 * 2 ([cos, sin] per ring)
    val electronPositions: FloatArray,  // keyframeCount * 6 * 3 (6 electrons xyz in ring-tilted space)
    val impulsePhases: FloatArray       // keyframeCount * impulseCount (0..1 travel progress)
)

/**
 * Extracted acoustic feature vector driving GPU GLSL, GPU Vector GL, Cache 3D, and Pre-Baked Cache.
 */
data class GlobalformAudioBands(
    val energy: Float,
    val lowBand: Float,
    val midBand: Float,
    val highBand: Float,
    val cadence: Float,
    val audioGain: Float = 1f
)

/**
 * Singleton pre-computed 3D geometry cache, Neural Network graph, 180-keyframe motion cache,
 * Silence Gate, and spherical-harmonic / spike-ray audio displacement engine.
 */
object Globalform3DMeshCache {

    const val MOTION_KEYFRAME_COUNT = 180
    const val ATOMIC_ELECTRON_COUNT = 6

    val crystalMesh: CachedIcosphereMesh by lazy { buildIcosphere(subdivisions = 1) }
    val geodesicMesh: CachedIcosphereMesh by lazy { buildIcosphere(subdivisions = 2) }
    val particleGlobe: CachedParticleGlobe by lazy { buildParticleGlobe(pointCount = 240, ringSegments = 64) }
    val neuralGraph: CachedNeuralGraph by lazy { buildNeuralGraph(nodeCount = 168) }
    val motionKeyframeCache: GlobalformMotionKeyframeCache by lazy {
        buildMotionKeyframeCache(
            keyframeCount = MOTION_KEYFRAME_COUNT,
            rings = particleGlobe.rings,
            impulseCount = neuralGraph.impulseCount
        )
    }

    /**
     * Strict Silence Gate:
     * - Returns 0f when silent or inactive -> zero audio spikes / deformations (only smooth 3D orbital rotation).
     * - Smoothly ramps 0..1 when mic, TTS, or Gemini Live carries real vocal energy.
     */
    fun computeAudioReactivityGain(telemetry: SpeechVisualizerTelemetry): Float {
        if (!telemetry.isActive) return 0f
        if (telemetry.currentViseme == SpeechViseme.SILENCE && telemetry.energy <= 0.18f) return 0f
        if (telemetry.energy <= 0.14f) return 0f
        return ((telemetry.energy - 0.14f) / 0.86f).coerceIn(0f, 1f)
    }

    fun extractAudioBands(telemetry: SpeechVisualizerTelemetry): GlobalformAudioBands {
        val gain = computeAudioReactivityGain(telemetry)
        val samples = telemetry.waveformSamples
        val n = samples.size.coerceAtLeast(1)
        val third = (n / 3).coerceAtLeast(1)
        var lowSum = 0f
        var midSum = 0f
        var highSum = 0f
        var lowCnt = 0
        var midCnt = 0
        var highCnt = 0

        for (i in 0 until n) {
            val v = samples.getOrElse(i) { telemetry.energy }.coerceIn(0f, 1f)
            when {
                i < third -> {
                    lowSum += v; lowCnt++
                }
                i < third * 2 -> {
                    midSum += v; midCnt++
                }
                else -> {
                    highSum += v; highCnt++
                }
            }
        }
        val pose = PhonemeVisemeEngine.visemePose(telemetry.currentViseme)
        val energy = telemetry.energy.coerceIn(0f, 1f)
        val low = if (lowCnt > 0) (lowSum / lowCnt) else energy
        val mid = if (midCnt > 0) (midSum / midCnt) else energy
        val high = if (highCnt > 0) (highSum / highCnt) else energy
        val cadence = (pose.jawOpen * 0.55f + pose.energyWeight * 0.45f).coerceIn(0.05f, 1f)
        return GlobalformAudioBands(
            energy = energy * gain,
            lowBand = (low.coerceIn(0f, 1f)) * gain,
            midBand = (mid.coerceIn(0f, 1f)) * gain,
            highBand = (high.coerceIn(0f, 1f)) * gain,
            cadence = cadence * gain,
            audioGain = gain
        )
    }

    /**
     * Deterministic 3D radial displacement factor for any unit sphere direction (nx, ny, nz).
     * Strictly obeys the Silence Gate: when audioGain <= 0.001f, returns 1.0f (clean calm sphere).
     */
    fun computeRadialScale(
        nx: Float,
        ny: Float,
        nz: Float,
        timeSec: Float,
        bands: GlobalformAudioBands,
        reactivity: GlobalformReactivity,
        audioGain: Float = bands.audioGain
    ): Float {
        if (audioGain <= 0.001f) return 1.0f
        val e = bands.energy.coerceIn(0f, 1f)
        val delta = when (reactivity) {
            GlobalformReactivity.HARMONIC_CADENCE -> {
                val h1 = sin(nx * 3.4f + timeSec * 2.6f) * cos(ny * 3.1f - timeSec * 1.9f) * bands.lowBand
                val h2 = sin((ny * 4.6f + nz * 4.2f) + timeSec * 3.8f) * bands.midBand
                val h3 = cos((nx * 5.8f - nz * 5.4f) - timeSec * 4.9f) * bands.highBand * (0.4f + bands.cadence)
                (h1 * 0.18f + h2 * 0.14f + h3 * 0.10f) * (0.35f + e * 0.85f)
            }

            GlobalformReactivity.RADIAL_SPIKES -> {
                val lobeA = abs(sin(nx * 5.5f + ny * 4.8f + timeSec * 4.2f))
                val lobeB = abs(cos(nz * 6.0f - ny * 4.4f - timeSec * 3.6f))
                val spike = lobeA * lobeB
                val boosted = spike * spike * (0.24f + e * 0.56f + bands.highBand * 0.20f)
                boosted - 0.05f * e
            }

            GlobalformReactivity.DYNAMIC_WAVES -> {
                val polar = acos(ny.coerceIn(-1f, 1f))
                val waveMeridian = sin(polar * 5.0f - timeSec * 4.4f) * (0.07f + bands.midBand * 0.13f)
                val waveEquator = cos((nx * 3.2f + nz * 3.2f) + timeSec * 2.5f) * (0.05f + bands.lowBand * 0.10f)
                (waveMeridian + waveEquator) * (0.45f + e * 0.70f)
            }

            GlobalformReactivity.NEURAL_SPIKE_RAYS -> {
                // Tight neural breathing shell so jumping rays stand out crisply from the core web
                val pulse = sin(nx * 4.2f + ny * 3.8f - timeSec * 3.6f) * cos(nz * 4.4f + timeSec * 2.8f)
                (0.04f + e * 0.10f) + pulse * (0.05f + bands.midBand * 0.09f)
            }
        }
        return (1.0f + delta * audioGain).coerceIn(0.74f, 1.54f)
    }

    /**
     * Computes radial jump length for "pontos que saltam como linhas" (points jumping out as glowing lines).
     * Strictly returns 0f during silence (audioGain <= 0.01f).
     */
    fun computeSpikeRayLength(
        nodeIndex: Int,
        nx: Float,
        ny: Float,
        nz: Float,
        timeSec: Float,
        bands: GlobalformAudioBands,
        audioGain: Float,
        reactivity: GlobalformReactivity,
        rayIntensity: Float
    ): Float {
        if (audioGain <= 0.01f) return 0f
        val bandEnergy = when (nodeIndex % 3) {
            0 -> bands.lowBand
            1 -> bands.midBand
            else -> bands.highBand
        }
        val harmonicA = abs(sin(nx * 6.4f + ny * 5.2f + timeSec * 4.6f + nodeIndex * 0.37f))
        val harmonicB = abs(cos(nz * 6.8f - nx * 4.9f - timeSec * 3.9f + nodeIndex * 0.21f))
        val peak = harmonicA * harmonicB
        val threshold = when (reactivity) {
            GlobalformReactivity.NEURAL_SPIKE_RAYS -> 0.26f
            GlobalformReactivity.RADIAL_SPIKES -> 0.22f
            else -> 0.34f
        }
        val excess = ((peak - threshold) / (1f - threshold)).coerceIn(0f, 1f)
        if (excess <= 0.01f) return 0f
        val shaped = excess * excess
        val amplitude = (0.18f + bands.energy * 0.50f + bandEnergy * 0.32f)
        return (shaped * amplitude * audioGain * rayIntensity * 0.72f).coerceIn(0f, 0.92f)
    }

    private fun buildIcosphere(subdivisions: Int): CachedIcosphereMesh {
        val phi = ((1.0 + sqrt(5.0)) / 2.0).toFloat()
        val verts = mutableListOf<FloatArray>()
        fun addNormalized(x: Float, y: Float, z: Float): Int {
            val len = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-6f)
            verts.add(floatArrayOf(x / len, y / len, z / len))
            return verts.lastIndex
        }

        addNormalized(-1f, phi, 0f); addNormalized(1f, phi, 0f)
        addNormalized(-1f, -phi, 0f); addNormalized(1f, -phi, 0f)
        addNormalized(0f, -1f, phi); addNormalized(0f, 1f, phi)
        addNormalized(0f, -1f, -phi); addNormalized(0f, 1f, -phi)
        addNormalized(phi, 0f, -1f); addNormalized(phi, 0f, 1f)
        addNormalized(-phi, 0f, -1f); addNormalized(-phi, 0f, 1f)

        var faces = mutableListOf(
            intArrayOf(0, 11, 5), intArrayOf(0, 5, 1), intArrayOf(0, 1, 7), intArrayOf(0, 7, 10), intArrayOf(0, 10, 11),
            intArrayOf(1, 5, 9), intArrayOf(5, 11, 4), intArrayOf(11, 10, 2), intArrayOf(10, 7, 6), intArrayOf(7, 1, 8),
            intArrayOf(3, 9, 4), intArrayOf(3, 4, 2), intArrayOf(3, 2, 6), intArrayOf(3, 6, 8), intArrayOf(3, 8, 9),
            intArrayOf(4, 9, 5), intArrayOf(2, 4, 11), intArrayOf(6, 2, 10), intArrayOf(8, 6, 7), intArrayOf(9, 8, 1)
        )

        repeat(subdivisions.coerceIn(0, 2)) {
            val midpointCache = HashMap<Long, Int>()
            fun midpoint(a: Int, b: Int): Int {
                val lo = minOf(a, b).toLong()
                val hi = maxOf(a, b).toLong()
                val key = (lo shl 32) or hi
                midpointCache[key]?.let { return it }
                val va = verts[a]
                val vb = verts[b]
                val idx = addNormalized(
                    (va[0] + vb[0]) * 0.5f,
                    (va[1] + vb[1]) * 0.5f,
                    (va[2] + vb[2]) * 0.5f
                )
                midpointCache[key] = idx
                return idx
            }

            val nextFaces = ArrayList<IntArray>(faces.size * 4)
            for (f in faces) {
                val a = midpoint(f[0], f[1])
                val b = midpoint(f[1], f[2])
                val c = midpoint(f[2], f[0])
                nextFaces.add(intArrayOf(f[0], a, c))
                nextFaces.add(intArrayOf(f[1], b, a))
                nextFaces.add(intArrayOf(f[2], c, b))
                nextFaces.add(intArrayOf(a, b, c))
            }
            faces = nextFaces
        }

        val edgeSet = LinkedHashSet<Long>()
        val edgeList = ArrayList<Int>()
        val triArray = IntArray(faces.size * 3)
        var tCursor = 0
        for (f in faces) {
            triArray[tCursor++] = f[0]
            triArray[tCursor++] = f[1]
            triArray[tCursor++] = f[2]
            val pairs = arrayOf(f[0] to f[1], f[1] to f[2], f[2] to f[0])
            for ((u, v) in pairs) {
                val lo = minOf(u, v).toLong()
                val hi = maxOf(u, v).toLong()
                val key = (lo shl 32) or hi
                if (edgeSet.add(key)) {
                    edgeList.add(u)
                    edgeList.add(v)
                }
            }
        }

        val vertArray = FloatArray(verts.size * 3)
        for (i in verts.indices) {
            vertArray[i * 3] = verts[i][0]
            vertArray[i * 3 + 1] = verts[i][1]
            vertArray[i * 3 + 2] = verts[i][2]
        }

        return CachedIcosphereMesh(
            vertices = vertArray,
            edges = edgeList.toIntArray(),
            triangles = triArray
        )
    }

    private fun buildParticleGlobe(pointCount: Int, ringSegments: Int): CachedParticleGlobe {
        val points = FloatArray(pointCount * 3)
        val goldenAngle = (PI * (3.0 - sqrt(5.0))).toFloat()
        for (i in 0 until pointCount) {
            val y = 1f - (i.toFloat() / (pointCount - 1).coerceAtLeast(1)) * 2f
            val r = sqrt((1f - y * y).coerceAtLeast(0f))
            val theta = goldenAngle * i
            points[i * 3] = cos(theta) * r
            points[i * 3 + 1] = y
            points[i * 3 + 2] = sin(theta) * r
        }

        // 3 tilted atomic/gyroscopic rings in classic ⚛ 3D orbital planes
        val tilts = listOf(
            Pair(0.46f, 0.18f),
            Pair(-0.56f, 1.06f),
            Pair(1.16f, -0.48f)
        )
        val rings = tilts.map { (tiltX, tiltZ) ->
            val arr = FloatArray(ringSegments * 3)
            val cx = cos(tiltX); val sx = sin(tiltX)
            val cz = cos(tiltZ); val sz = sin(tiltZ)
            for (s in 0 until ringSegments) {
                val a = (s.toFloat() / ringSegments) * (2.0 * PI).toFloat()
                val x0 = cos(a)
                val y0 = 0f
                val z0 = sin(a)
                val y1 = y0 * cx - z0 * sx
                val z1 = y0 * sx + z0 * cx
                val x2 = x0 * cz - y1 * sz
                val y2 = x0 * sz + y1 * cz
                arr[s * 3] = x2
                arr[s * 3 + 1] = y2
                arr[s * 3 + 2] = z1
            }
            arr
        }

        return CachedParticleGlobe(points = points, rings = rings)
    }

    private fun buildNeuralGraph(nodeCount: Int): CachedNeuralGraph {
        val nodes = FloatArray(nodeCount * 3)
        val goldenAngle = (PI * (3.0 - sqrt(5.0))).toFloat()
        for (i in 0 until nodeCount) {
            val y = 1f - (i.toFloat() / (nodeCount - 1).coerceAtLeast(1)) * 2f
            val r = sqrt((1f - y * y).coerceAtLeast(0f))
            val theta = goldenAngle * i
            // Subtle organic cortical shell depth variation (0.94..1.03)
            val organicShell = 0.96f + 0.06f * sin(i * 1.7f)
            nodes[i * 3] = cos(theta) * r * organicShell
            nodes[i * 3 + 1] = y * organicShell
            nodes[i * 3 + 2] = sin(theta) * r * organicShell
        }

        val maxDistSq = 0.43f * 0.43f
        val edgeSet = LinkedHashSet<Long>()
        val edgeList = ArrayList<Int>(nodeCount * 8)
        val neighborCounts = IntArray(nodeCount)

        for (i in 0 until nodeCount) {
            val xi = nodes[i * 3]
            val yi = nodes[i * 3 + 1]
            val zi = nodes[i * 3 + 2]
            for (j in (i + 1) until nodeCount) {
                if (neighborCounts[i] >= 5 && neighborCounts[j] >= 5) continue
                val dx = xi - nodes[j * 3]
                val dy = yi - nodes[j * 3 + 1]
                val dz = zi - nodes[j * 3 + 2]
                val dSq = dx * dx + dy * dy + dz * dz
                if (dSq <= maxDistSq) {
                    val key = (i.toLong() shl 32) or j.toLong()
                    if (edgeSet.add(key)) {
                        edgeList.add(i)
                        edgeList.add(j)
                        neighborCounts[i]++
                        neighborCounts[j]++
                    }
                }
            }
        }

        val synapses = edgeList.toIntArray()
        val synapseCount = synapses.size / 2
        val impulseTarget = minOf(36, synapseCount)
        val impulseEdgeIndices = IntArray(impulseTarget) { k ->
            if (synapseCount == 0) 0 else ((k * synapseCount) / impulseTarget.coerceAtLeast(1))
        }

        return CachedNeuralGraph(
            nodes = nodes,
            synapses = synapses,
            impulseEdgeIndices = impulseEdgeIndices
        )
    }

    private fun buildMotionKeyframeCache(
        keyframeCount: Int,
        rings: List<FloatArray>,
        impulseCount: Int
    ): GlobalformMotionKeyframeCache {
        val rotMatrices = FloatArray(keyframeCount * 9)
        val ringSpinCosSin = FloatArray(keyframeCount * 3 * 2)
        val electronPositions = FloatArray(keyframeCount * ATOMIC_ELECTRON_COUNT * 3)
        val impulsePhases = FloatArray(keyframeCount * impulseCount.coerceAtLeast(1))
        val twoPi = (2.0 * PI).toFloat()

        for (k in 0 until keyframeCount) {
            val t = k.toFloat() / keyframeCount.toFloat() // 0..1 exact periodic cycle
            val yaw = t * twoPi
            val pitch = sin(t * twoPi) * 0.38f + 0.22f
            val roll = cos(t * twoPi) * 0.16f

            val cy = cos(yaw); val sy = sin(yaw)
            val cp = cos(pitch); val sp = sin(pitch)
            val cr = cos(roll); val sr = sin(roll)

            // Combined Rz(roll) * Rx(pitch) * Ry(yaw)
            val mBase = k * 9
            rotMatrices[mBase + 0] = cr * cy + sr * sp * sy
            rotMatrices[mBase + 1] = -sr * cp
            rotMatrices[mBase + 2] = cr * sy - sr * sp * cy

            rotMatrices[mBase + 3] = sr * cy - cr * sp * sy
            rotMatrices[mBase + 4] = cr * cp
            rotMatrices[mBase + 5] = sr * sy + cr * sp * cy

            rotMatrices[mBase + 6] = -cp * sy
            rotMatrices[mBase + 7] = sp
            rotMatrices[mBase + 8] = cp * cy

            // Pre-bake 3 atomic ring spins and 6 orbiting electrons (2 per ring)
            for (rIdx in 0 until 3) {
                val spinTurns = when (rIdx) {
                    0 -> 1f
                    1 -> -2f
                    else -> 1f
                }
                val spin = t * twoPi * spinTurns
                val cs = cos(spin)
                val ss = sin(spin)
                val sBase = (k * 3 + rIdx) * 2
                ringSpinCosSin[sBase] = cs
                ringSpinCosSin[sBase + 1] = ss

                val ringArr = rings[rIdx % rings.size]
                val segs = (ringArr.size / 3).coerceAtLeast(1)
                for (eSlot in 0 until 2) {
                    val electronIdx = rIdx * 2 + eSlot
                    val phaseFrac = (t * (if (rIdx % 2 == 0) 2f else -2f) + eSlot * 0.5f + rIdx * 0.17f)
                    val wrapped = ((phaseFrac % 1f) + 1f) % 1f
                    val segIdx = (wrapped * segs).toInt().coerceIn(0, segs - 1) * 3
                    val rx0 = ringArr[segIdx]
                    val ry0 = ringArr[segIdx + 1]
                    val rz0 = ringArr[segIdx + 2]
                    val rx1 = rx0 * cs + rz0 * ss
                    val rz1 = -rx0 * ss + rz0 * cs
                    val eBase = (k * ATOMIC_ELECTRON_COUNT + electronIdx) * 3
                    electronPositions[eBase] = rx1
                    electronPositions[eBase + 1] = ry0
                    electronPositions[eBase + 2] = rz1
                }
            }

            // Pre-bake synaptic electric impulse phases
            for (imp in 0 until impulseCount) {
                val p = (t * 3f + (imp.toFloat() / impulseCount.coerceAtLeast(1))) % 1f
                impulsePhases[k * impulseCount + imp] = p
            }
        }

        return GlobalformMotionKeyframeCache(
            keyframeCount = keyframeCount,
            rotMatrices = rotMatrices,
            ringSpinCosSin = ringSpinCosSin,
            electronPositions = electronPositions,
            impulsePhases = impulsePhases
        )
    }
}

/**
 * High-definition 3D Perspective Canvas Renderer supporting:
 * - Engine 2: Cache 3D Vetorial (live smooth trig + full Layer Mixer)
 * - Engine 5: Cache de Movimento Pré-Gravado (180 pre-baked keyframes, zero orbital trig)
 * - All 5 base styles, all 4 reactivity modes, composable Layer Mixer (Neural Synapses,
 *   Points Jumping as Lines, Atomic Orbits + Electrons, Geodesic Wireframe, Particles, Core),
 *   and strict Silence Gate (calm 3D rotation with zero spikes in silence).
 */
@Composable
fun GlobalformCached3DCanvas(
    config: GlobalformConfig,
    telemetry: SpeechVisualizerTelemetry,
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    compact: Boolean = false,
    usePreBakedMotionCache: Boolean = false,
    onFpsUpdated: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val latestTelemetry by rememberUpdatedState(telemetry)
    val latestConfig by rememberUpdatedState(config)

    var timeSec by remember { mutableFloatStateOf(0f) }
    var keyframeCursor by remember { mutableFloatStateOf(0f) }
    var smoothAudioGain by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        var accumFrames = 0
        var fpsWindowStart = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    val speed = latestConfig.layers.orbitSpeed.coerceIn(0.3f, 2.0f)
                    timeSec += dt * speed
                    // Complete 180-keyframe orbital cycle in ~9.5s at speed 1.0x
                    keyframeCursor = (keyframeCursor + dt * 19f * speed) % Globalform3DMeshCache.MOTION_KEYFRAME_COUNT

                    val targetGain = Globalform3DMeshCache.computeAudioReactivityGain(latestTelemetry)
                    val blendRate = if (targetGain > smoothAudioGain) 0.34f else 0.13f
                    val nextGain = smoothAudioGain + (targetGain - smoothAudioGain) * blendRate
                    smoothAudioGain = if (nextGain < 0.004f && targetGain <= 0.001f) 0f else nextGain
                }
                lastNanos = frameNanos
                if (fpsWindowStart == 0L) fpsWindowStart = frameNanos
                accumFrames++
                val elapsed = frameNanos - fpsWindowStart
                if (elapsed >= 500_000_000L) {
                    val fps = ((accumFrames * 1_000_000_000L) / elapsed).toInt().coerceIn(1, 120)
                    onFpsUpdated?.invoke(fps)
                    accumFrames = 0
                    fpsWindowStart = frameNanos
                }
            }
        }
    }

    val bands = remember(telemetry) { Globalform3DMeshCache.extractAudioBands(telemetry) }
    val geodesic = remember { Globalform3DMeshCache.geodesicMesh }
    val crystal = remember { Globalform3DMeshCache.crystalMesh }
    val particleGlobe = remember { Globalform3DMeshCache.particleGlobe }
    val neuralGraph = remember { Globalform3DMeshCache.neuralGraph }
    val motionCache = remember { Globalform3DMeshCache.motionKeyframeCache }

    val maxVerts = max(max(geodesic.vertexCount, particleGlobe.pointCount), neuralGraph.nodeCount)
    val projX = remember(maxVerts) { FloatArray(maxVerts) }
    val projY = remember(maxVerts) { FloatArray(maxVerts) }
    val projZ = remember(maxVerts) { FloatArray(maxVerts) }
    val dispScale = remember(maxVerts) { FloatArray(maxVerts) }
    val triDepthOrder = remember(geodesic.triangleCount) { IntArray(geodesic.triangleCount) { it } }
    val triDepthVals = remember(geodesic.triangleCount) { FloatArray(geodesic.triangleCount) }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val minDim = minOf(w, h)
        if (minDim <= 8f) return@Canvas
        val cx = w * 0.5f
        val cy = h * 0.5f
        val baseRadius = minDim * 0.31f
        val cameraDist = 3.2f
        val layers = config.layers.clamped()
        val audioGain = smoothAudioGain
        val liveEnergy = bands.energy * audioGain

        // Compute 3x3 rotation matrix either from Pre-Baked Motion Keyframe Cache or real-time trig
        val kfIdx = keyframeCursor.toInt().coerceIn(0, motionCache.keyframeCount - 1)
        val m00: Float; val m01: Float; val m02: Float
        val m10: Float; val m11: Float; val m12: Float
        val m20: Float; val m21: Float; val m22: Float
        val cpitchForRings: Float
        val spitchForRings: Float

        if (usePreBakedMotionCache) {
            val b = kfIdx * 9
            m00 = motionCache.rotMatrices[b + 0]; m01 = motionCache.rotMatrices[b + 1]; m02 = motionCache.rotMatrices[b + 2]
            m10 = motionCache.rotMatrices[b + 3]; m11 = motionCache.rotMatrices[b + 4]; m12 = motionCache.rotMatrices[b + 5]
            m20 = motionCache.rotMatrices[b + 6]; m21 = motionCache.rotMatrices[b + 7]; m22 = motionCache.rotMatrices[b + 8]
            cpitchForRings = m11.coerceIn(-1f, 1f)
            spitchForRings = m21.coerceIn(-1f, 1f)
        } else {
            val yaw = timeSec * 0.62f
            val pitch = sin(timeSec * 0.42f) * 0.38f + 0.22f
            val roll = cos(timeSec * 0.31f) * 0.16f
            val cyaw = cos(yaw); val syaw = sin(yaw)
            val cpitch = cos(pitch); val spitch = sin(pitch)
            val croll = cos(roll); val sroll = sin(roll)
            m00 = croll * cyaw + sroll * spitch * syaw
            m01 = -sroll * cpitch
            m02 = croll * syaw - sroll * spitch * cyaw
            m10 = sroll * cyaw - croll * spitch * syaw
            m11 = croll * cpitch
            m12 = sroll * syaw + croll * spitch * cyaw
            m20 = -cpitch * syaw
            m21 = spitch
            m22 = cpitch * cyaw
            cpitchForRings = cpitch
            spitchForRings = spitch
        }

        fun projectIntoBuffer(x0: Float, y0: Float, z0: Float, radiusPx: Float, outIdx: Int) {
            val rx = m00 * x0 + m01 * y0 + m02 * z0
            val ry = m10 * x0 + m11 * y0 + m12 * z0
            val rz = m20 * x0 + m21 * y0 + m22 * z0
            val persp = cameraDist / (cameraDist - rz).coerceAtLeast(0.8f)
            projX[outIdx] = cx + rx * radiusPx * persp
            projY[outIdx] = cy + ry * radiusPx * persp
            projZ[outIdx] = rz
        }

        fun projectSingleX(x0: Float, y0: Float, z0: Float, radiusPx: Float): Float {
            val rx = m00 * x0 + m01 * y0 + m02 * z0
            val rz = m20 * x0 + m21 * y0 + m22 * z0
            val persp = cameraDist / (cameraDist - rz).coerceAtLeast(0.8f)
            return cx + rx * radiusPx * persp
        }

        fun projectSingleY(x0: Float, y0: Float, z0: Float, radiusPx: Float): Float {
            val ry = m10 * x0 + m11 * y0 + m12 * z0
            val rz = m20 * x0 + m21 * y0 + m22 * z0
            val persp = cameraDist / (cameraDist - rz).coerceAtLeast(0.8f)
            return cy + ry * radiusPx * persp
        }

        // 1. Ambient holographic aura (calm in silence, expands gently with voice)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryColor.copy(alpha = 0.24f + liveEnergy * 0.24f),
                    secondaryColor.copy(alpha = 0.09f + bands.midBand * audioGain * 0.10f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = minDim * 0.49f
            ),
            radius = minDim * 0.49f,
            center = Offset(cx, cy)
        )

        // 2. Base translucent surface for Liquid Plasma or Crystal Polyhedron styles
        if (config.style == GlobalformStyle.LIQUID_PLASMA || config.style == GlobalformStyle.CRYSTAL_POLYHEDRON) {
            val isCrystal = config.style == GlobalformStyle.CRYSTAL_POLYHEDRON
            val mesh = if (isCrystal || compact) crystal else geodesic
            val vCount = mesh.vertexCount
            val verts = mesh.vertices
            for (i in 0 until vCount) {
                val nx = verts[i * 3]
                val ny = verts[i * 3 + 1]
                val nz = verts[i * 3 + 2]
                val s = Globalform3DMeshCache.computeRadialScale(nx, ny, nz, timeSec, bands, config.reactivity, audioGain)
                dispScale[i] = s
                projectIntoBuffer(nx * s, ny * s, nz * s, baseRadius * 1.03f, i)
            }
            val tris = mesh.triangles
            val triCount = mesh.triangleCount
            for (t in 0 until triCount) {
                val i0 = tris[t * 3]; val i1 = tris[t * 3 + 1]; val i2 = tris[t * 3 + 2]
                triDepthVals[t] = (projZ[i0] + projZ[i1] + projZ[i2]) / 3f
                triDepthOrder[t] = t
            }
            for (i in 1 until triCount) {
                val key = triDepthOrder[i]
                val keyVal = triDepthVals[key]
                var j = i - 1
                while (j >= 0 && triDepthVals[triDepthOrder[j]] > keyVal) {
                    triDepthOrder[j + 1] = triDepthOrder[j]
                    j--
                }
                triDepthOrder[j + 1] = key
            }

            val path = Path()
            val edgeW = if (compact) 0.9.dp.toPx() else 1.4.dp.toPx()
            for (idx in 0 until triCount) {
                val t = triDepthOrder[idx]
                val i0 = tris[t * 3]; val i1 = tris[t * 3 + 1]; val i2 = tris[t * 3 + 2]
                val avgZ = triDepthVals[t]
                if (!isCrystal && avgZ < -0.55f) continue
                val x0 = projX[i0]; val y0 = projY[i0]
                val x1 = projX[i1]; val y1 = projY[i1]
                val x2 = projX[i2]; val y2 = projY[i2]
                val cross = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0)
                if (cross <= 0f) continue

                path.reset()
                path.moveTo(x0, y0)
                path.lineTo(x1, y1)
                path.lineTo(x2, y2)
                path.close()

                if (isCrystal) {
                    val ux = x1 - x0; val uy = y1 - y0; val uz = (projZ[i1] - projZ[i0]) * baseRadius
                    val vx = x2 - x0; val vy = y2 - y0; val vz = (projZ[i2] - projZ[i0]) * baseRadius
                    val fnx = uy * vz - uz * vy
                    val fny = uz * vx - ux * vz
                    val fnz = ux * vy - uy * vx
                    val fLen = sqrt(fnx * fnx + fny * fny + fnz * fnz).coerceAtLeast(1e-5f)
                    val ndotl = ((-0.45f * fnx - 0.55f * fny + 0.70f * fnz) / fLen).coerceIn(0f, 1f)
                    val spec = ndotl * ndotl * ndotl
                    val facetFill = lerp(
                        secondaryColor.copy(alpha = 0.45f),
                        lerp(primaryColor, Color.White, spec * 0.65f).copy(alpha = 0.78f),
                        (0.25f + ndotl * 0.75f).coerceIn(0f, 1f)
                    )
                    drawPath(path = path, color = facetFill)
                    drawPath(
                        path = path,
                        color = lerp(primaryColor, Color.White, 0.35f).copy(alpha = 0.72f),
                        style = Stroke(width = edgeW)
                    )
                } else {
                    val fresnel = (1f - ((avgZ + 0.1f) / 1.35f).coerceIn(0f, 1f))
                    val avgScale = (dispScale[i0] + dispScale[i1] + dispScale[i2]) / 3f
                    val heat = ((avgScale - 0.90f) * 1.6f).coerceIn(0f, 1f)
                    val fill = lerp(
                        lerp(secondaryColor.copy(alpha = 0.68f), primaryColor.copy(alpha = 0.84f), heat),
                        lerp(tertiaryColor, Color.White, 0.32f),
                        (fresnel * fresnel).coerceIn(0f, 0.82f)
                    )
                    drawPath(path = path, color = fill)
                }
            }
        }

        // 3. Layer: Luminous Central Nucleus (showCoreGlow)
        if (layers.showCoreGlow) {
            val coreR = baseRadius * (0.36f + liveEnergy * 0.20f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.65f + liveEnergy * 0.25f),
                        primaryColor.copy(alpha = 0.54f + liveEnergy * 0.18f),
                        tertiaryColor.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = coreR
                ),
                radius = coreR,
                center = Offset(cx, cy)
            )
        }

        // 4. Layer: Geodesic Wireframe Mesh (showGeodesicMesh)
        if (layers.showGeodesicMesh) {
            val mesh = if (compact) crystal else geodesic
            val vCount = mesh.vertexCount
            val verts = mesh.vertices
            for (i in 0 until vCount) {
                val nx = verts[i * 3]
                val ny = verts[i * 3 + 1]
                val nz = verts[i * 3 + 2]
                val s = Globalform3DMeshCache.computeRadialScale(nx, ny, nz, timeSec, bands, config.reactivity, audioGain)
                dispScale[i] = s
                projectIntoBuffer(nx * s, ny * s, nz * s, baseRadius, i)
            }
            val edges = mesh.edges
            val baseStroke = if (compact) 0.9.dp.toPx() else 1.25.dp.toPx()
            val meshAlphaBoost = if (layers.showNeuralSynapses) 0.55f else 0.88f
            for (eIdx in 0 until mesh.edgeCount) {
                val a = edges[eIdx * 2]
                val b = edges[eIdx * 2 + 1]
                val avgZ = (projZ[a] + projZ[b]) * 0.5f
                val depthAlpha = ((avgZ + 1.25f) / 2.5f).coerceIn(0.10f, 0.96f)
                val energyTint = ((dispScale[a] + dispScale[b]) * 0.5f - 0.96f).coerceIn(0f, 0.55f)
                val edgeColor = lerp(secondaryColor, primaryColor, depthAlpha)
                    .let { lerp(it, tertiaryColor, energyTint) }
                drawLine(
                    color = edgeColor.copy(alpha = depthAlpha * meshAlphaBoost),
                    start = Offset(projX[a], projY[a]),
                    end = Offset(projX[b], projY[b]),
                    strokeWidth = baseStroke * (0.55f + depthAlpha * 0.60f),
                    cap = StrokeCap.Round
                )
            }
            val dotBase = if (compact) 1.2.dp.toPx() else 1.9.dp.toPx()
            for (i in 0 until vCount) {
                if (projZ[i] > -0.15f) {
                    val depth = ((projZ[i] + 0.15f) / 1.4f).coerceIn(0.2f, 1f)
                    val peakBoost = (dispScale[i] - 0.98f).coerceIn(0f, 0.5f)
                    drawCircle(
                        color = lerp(primaryColor, Color.White, peakBoost * 0.9f).copy(alpha = depth * 0.88f),
                        radius = dotBase * (0.6f + depth * 0.5f + peakBoost * 0.5f),
                        center = Offset(projX[i], projY[i])
                    )
                }
            }
        }

        // 5. Layer: Brain-like 3D Neural Network Synapses + Traveling Electric Impulses
        if (layers.showNeuralSynapses) {
            val nCount = neuralGraph.nodeCount
            val nodes = neuralGraph.nodes
            for (i in 0 until nCount) {
                val nx = nodes[i * 3]
                val ny = nodes[i * 3 + 1]
                val nz = nodes[i * 3 + 2]
                val s = Globalform3DMeshCache.computeRadialScale(nx, ny, nz, timeSec, bands, config.reactivity, audioGain)
                dispScale[i] = s
                projectIntoBuffer(nx * s, ny * s, nz * s, baseRadius * 0.96f, i)
            }

            val maxSynapses = (neuralGraph.synapseCount * layers.synapseDensity)
                .toInt()
                .coerceIn(24, neuralGraph.synapseCount)
            val synStroke = if (compact) 0.8.dp.toPx() else 1.1.dp.toPx()
            val synapses = neuralGraph.synapses

            for (sIdx in 0 until maxSynapses) {
                val a = synapses[sIdx * 2]
                val b = synapses[sIdx * 2 + 1]
                val avgZ = (projZ[a] + projZ[b]) * 0.5f
                val depth = ((avgZ + 1.25f) / 2.5f).coerceIn(0.08f, 1f)
                val synCol = lerp(secondaryColor, primaryColor, depth)
                drawLine(
                    color = synCol.copy(alpha = depth * (0.34f + liveEnergy * 0.42f)),
                    start = Offset(projX[a], projY[a]),
                    end = Offset(projX[b], projY[b]),
                    strokeWidth = synStroke * (0.55f + depth * 0.65f),
                    cap = StrokeCap.Round
                )
            }

            // Traveling luminous electric synaptic impulses (gentle drift in silence, blazing fast during voice)
            val impCount = neuralGraph.impulseCount
            val impEdges = neuralGraph.impulseEdgeIndices
            val sparkStroke = if (compact) 1.5.dp.toPx() else 2.3.dp.toPx()
            val sparkRadius = if (compact) 1.8.dp.toPx() else 2.8.dp.toPx()

            for (imp in 0 until impCount) {
                val edgeIdx = impEdges[imp]
                if (edgeIdx >= maxSynapses) continue
                val a = synapses[edgeIdx * 2]
                val b = synapses[edgeIdx * 2 + 1]
                val avgZ = (projZ[a] + projZ[b]) * 0.5f
                if (avgZ < -0.35f) continue

                val phase = if (usePreBakedMotionCache) {
                    motionCache.impulsePhases[kfIdx * impCount + imp]
                } else {
                    val speedBoost = 0.42f + liveEnergy * 1.45f
                    ((timeSec * speedBoost + imp * 0.137f) % 1f)
                }
                val tail = (phase - 0.28f).coerceAtLeast(0f)
                val sx0 = projX[a] + (projX[b] - projX[a]) * tail
                val sy0 = projY[a] + (projY[b] - projY[a]) * tail
                val sx1 = projX[a] + (projX[b] - projX[a]) * phase
                val sy1 = projY[a] + (projY[b] - projY[a]) * phase

                val depth = ((avgZ + 0.35f) / 1.6f).coerceIn(0.25f, 1f)
                val sparkCol = lerp(tertiaryColor, Color.White, 0.45f + liveEnergy * 0.45f)
                drawLine(
                    color = sparkCol.copy(alpha = depth * (0.42f + liveEnergy * 0.56f)),
                    start = Offset(sx0, sy0),
                    end = Offset(sx1, sy1),
                    strokeWidth = sparkStroke,
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = Color.White.copy(alpha = depth * (0.50f + liveEnergy * 0.48f)),
                    radius = sparkRadius * (0.65f + liveEnergy * 0.45f),
                    center = Offset(sx1, sy1)
                )
            }

            // Glowing neuron soma dots
            val neuronBase = if (compact) 1.3.dp.toPx() else 2.1.dp.toPx()
            for (i in 0 until nCount) {
                val depth = ((projZ[i] + 1.25f) / 2.5f).coerceIn(0.10f, 1f)
                val activeBoost = (dispScale[i] - 1.0f).coerceIn(0f, 0.5f)
                val col = lerp(primaryColor, Color.White, activeBoost * 1.2f)
                drawCircle(
                    color = col.copy(alpha = depth * (0.48f + liveEnergy * 0.45f)),
                    radius = neuronBase * (0.45f + depth * 0.72f + activeBoost * 0.65f),
                    center = Offset(projX[i], projY[i])
                )
            }
        }

        // 6. Layer: Fibonacci 3D Particle Cloud + 7. Layer: Points Jumping Outward as Glowing Lines ("pontos que saltam como linhas")
        if (layers.showFibonacciParticles || layers.showSpikeLines) {
            val pts = particleGlobe.points
            val pCount = if (compact) (particleGlobe.pointCount / 2) else particleGlobe.pointCount
            val ptSizeBase = if (compact) 1.4.dp.toPx() else 2.2.dp.toPx()
            val rayStroke = if (compact) 1.3.dp.toPx() else 2.0.dp.toPx()

            for (i in 0 until pCount) {
                val nx = pts[i * 3]
                val ny = pts[i * 3 + 1]
                val nz = pts[i * 3 + 2]
                val s = Globalform3DMeshCache.computeRadialScale(nx, ny, nz, timeSec, bands, config.reactivity, audioGain)
                dispScale[i] = s
                projectIntoBuffer(nx * s, ny * s, nz * s, baseRadius * 0.96f, i)
            }

            for (i in 0 until pCount) {
                val depth = ((projZ[i] + 1.25f) / 2.5f).coerceIn(0.12f, 1f)
                val bx = projX[i]
                val by = projY[i]

                if (layers.showFibonacciParticles) {
                    val boost = (dispScale[i] - 0.98f).coerceIn(0f, 0.55f)
                    val col = when (i % 3) {
                        0 -> lerp(primaryColor, Color.White, boost * 0.85f)
                        1 -> lerp(secondaryColor, primaryColor, depth)
                        else -> lerp(tertiaryColor, Color.White, boost * 0.65f)
                    }
                    drawCircle(
                        color = col.copy(alpha = (0.22f + depth * 0.76f).coerceIn(0.2f, 1f)),
                        radius = ptSizeBase * (0.42f + depth * 0.78f + boost * 0.5f),
                        center = Offset(bx, by)
                    )
                }

                // Points jumping outward as luminous radial lines on voice peaks (strictly 0 in silence!)
                if (layers.showSpikeLines && audioGain > 0.01f) {
                    val nx = pts[i * 3]
                    val ny = pts[i * 3 + 1]
                    val nz = pts[i * 3 + 2]
                    val rayLen = Globalform3DMeshCache.computeSpikeRayLength(
                        nodeIndex = i,
                        nx = nx,
                        ny = ny,
                        nz = nz,
                        timeSec = timeSec,
                        bands = bands,
                        audioGain = audioGain,
                        reactivity = config.reactivity,
                        rayIntensity = layers.rayIntensity
                    )
                    if (rayLen > 0.025f) {
                        val sOut = dispScale[i] + rayLen
                        val tipX = projectSingleX(nx * sOut, ny * sOut, nz * sOut, baseRadius * 0.96f)
                        val tipY = projectSingleY(nx * sOut, ny * sOut, nz * sOut, baseRadius * 0.96f)
                        val rayAlpha = (depth * (0.45f + rayLen * 1.15f)).coerceIn(0.18f, 0.98f)
                        val rayCol = when (i % 3) {
                            0 -> lerp(primaryColor, Color.White, 0.35f)
                            1 -> lerp(tertiaryColor, Color.White, 0.45f)
                            else -> lerp(secondaryColor, primaryColor, 0.65f)
                        }
                        drawLine(
                            color = rayCol.copy(alpha = rayAlpha),
                            start = Offset(bx, by),
                            end = Offset(tipX, tipY),
                            strokeWidth = rayStroke * (0.55f + depth * 0.65f),
                            cap = StrokeCap.Round
                        )
                        // Bright glowing point at the tip of the jumping line
                        drawCircle(
                            color = Color.White.copy(alpha = (rayAlpha * 0.95f).coerceIn(0.25f, 1f)),
                            radius = ptSizeBase * (0.55f + depth * 0.55f),
                            center = Offset(tipX, tipY)
                        )
                    }
                }
            }
        }

        // 8. Layer: 3 Tilted 3D Atomic Orbital Rings + 6 Glowing Orbiting Electrons ⚛
        // Always smoothly rotating in 3D even during silence!
        if (layers.showAtomicOrbits) {
            val ringColors = listOf(primaryColor, secondaryColor, tertiaryColor)
            val ringStroke = if (compact) 1.1.dp.toPx() else 1.7.dp.toPx()
            val electronRadius = if (compact) 2.5.dp.toPx() else 4.0.dp.toPx()
            val ringPath = Path()

            particleGlobe.rings.forEachIndexed { rIdx, ringPts ->
                val segs = ringPts.size / 3
                val ringRadius = baseRadius * (1.16f + rIdx * 0.09f + liveEnergy * 0.09f)
                val cs: Float
                val ss: Float
                if (usePreBakedMotionCache) {
                    val sBase = (kfIdx * 3 + rIdx) * 2
                    cs = motionCache.ringSpinCosSin[sBase]
                    ss = motionCache.ringSpinCosSin[sBase + 1]
                } else {
                    val spin = timeSec * (0.82f + rIdx * 0.28f) * (if (rIdx % 2 == 0) 1f else -1f)
                    cs = cos(spin)
                    ss = sin(spin)
                }

                ringPath.reset()
                for (s in 0..segs) {
                    val idx = (s % segs) * 3
                    val rx0 = ringPts[idx]
                    val ry0 = ringPts[idx + 1]
                    val rz0 = ringPts[idx + 2]
                    val rx1 = rx0 * cs + rz0 * ss
                    val rz1 = -rx0 * ss + rz0 * cs
                    val ry2 = ry0 * cpitchForRings - rz1 * spitchForRings
                    val rz2 = ry0 * spitchForRings + rz1 * cpitchForRings
                    val persp = cameraDist / (cameraDist - rz2).coerceAtLeast(0.8f)
                    val sx = cx + rx1 * ringRadius * persp
                    val sy = cy + ry2 * ringRadius * persp
                    if (s == 0) ringPath.moveTo(sx, sy) else ringPath.lineTo(sx, sy)
                }
                val rColor = ringColors[rIdx % ringColors.size]
                drawPath(
                    path = ringPath,
                    color = rColor.copy(alpha = 0.42f + liveEnergy * 0.34f),
                    style = Stroke(width = ringStroke, cap = StrokeCap.Round)
                )

                // Draw 2 glowing orbiting electrons per atomic ring
                for (eSlot in 0 until 2) {
                    val ex1: Float
                    val ey0: Float
                    val ez1: Float
                    if (usePreBakedMotionCache) {
                        val eBase = (kfIdx * Globalform3DMeshCache.ATOMIC_ELECTRON_COUNT + rIdx * 2 + eSlot) * 3
                        ex1 = motionCache.electronPositions[eBase]
                        ey0 = motionCache.electronPositions[eBase + 1]
                        ez1 = motionCache.electronPositions[eBase + 2]
                    } else {
                        val orbitPhase = (timeSec * (1.25f + rIdx * 0.32f) * (if (rIdx % 2 == 0) 1f else -1f) + eSlot * PI.toFloat())
                        val wrapped = (((orbitPhase / (2f * PI.toFloat())) % 1f) + 1f) % 1f
                        val segIdx = (wrapped * segs).toInt().coerceIn(0, segs - 1) * 3
                        val rx0 = ringPts[segIdx]
                        ey0 = ringPts[segIdx + 1]
                        val rz0 = ringPts[segIdx + 2]
                        ex1 = rx0 * cs + rz0 * ss
                        ez1 = -rx0 * ss + rz0 * cs
                    }
                    val ey2 = ey0 * cpitchForRings - ez1 * spitchForRings
                    val ez2 = ey0 * spitchForRings + ez1 * cpitchForRings
                    val persp = cameraDist / (cameraDist - ez2).coerceAtLeast(0.8f)
                    val ex = cx + ex1 * ringRadius * persp
                    val ey = cy + ey2 * ringRadius * persp
                    val eDepth = ((ez2 + 1.25f) / 2.5f).coerceIn(0.28f, 1f)

                    // Outer soft atomic electron glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.92f * eDepth),
                                rColor.copy(alpha = 0.65f * eDepth),
                                Color.Transparent
                            ),
                            center = Offset(ex, ey),
                            radius = electronRadius * (1.9f + liveEnergy * 0.55f)
                        ),
                        radius = electronRadius * (1.9f + liveEnergy * 0.55f),
                        center = Offset(ex, ey)
                    )
                    // Crisp white-hot electron core
                    drawCircle(
                        color = Color.White.copy(alpha = (0.78f + eDepth * 0.22f).coerceIn(0.5f, 1f)),
                        radius = electronRadius * (0.48f + eDepth * 0.35f),
                        center = Offset(ex, ey)
                    )
                }
            }
        }
    }
}
