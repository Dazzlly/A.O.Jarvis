package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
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
 * Immutable pre-computed Fibonacci sphere point cloud + 3 tilted 3D orbital gyroscopic rings.
 */
class CachedParticleGlobe(
    val points: FloatArray,        // [x, y, z, ...] unit vectors
    val rings: List<FloatArray>    // 3 rings, each [x, y, z, ...]
) {
    val pointCount: Int get() = points.size / 3
}

/**
 * Extracted acoustic feature vector driving both GPU GLSL shaders and the Cached 3D Mesh renderer.
 */
data class GlobalformAudioBands(
    val energy: Float,
    val lowBand: Float,
    val midBand: Float,
    val highBand: Float,
    val cadence: Float
)

/**
 * Singleton pre-computed 3D geometry cache & spherical-harmonic audio displacement engine.
 * Computed once lazily and reused across Console, Gemini Live, HUD, and Settings Test Lab.
 */
object Globalform3DMeshCache {

    val crystalMesh: CachedIcosphereMesh by lazy { buildIcosphere(subdivisions = 1) }
    val geodesicMesh: CachedIcosphereMesh by lazy { buildIcosphere(subdivisions = 2) }
    val particleGlobe: CachedParticleGlobe by lazy { buildParticleGlobe(pointCount = 240, ringSegments = 64) }

    fun extractAudioBands(telemetry: SpeechVisualizerTelemetry): GlobalformAudioBands {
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
        val energy = telemetry.energy.coerceIn(0.05f, 1f)
        val low = if (lowCnt > 0) (lowSum / lowCnt) else energy
        val mid = if (midCnt > 0) (midSum / midCnt) else energy
        val high = if (highCnt > 0) (highSum / highCnt) else energy
        val cadence = (pose.jawOpen * 0.55f + pose.energyWeight * 0.45f).coerceIn(0.08f, 1f)
        return GlobalformAudioBands(
            energy = energy,
            lowBand = low.coerceIn(0.05f, 1f),
            midBand = mid.coerceIn(0.05f, 1f),
            highBand = high.coerceIn(0.05f, 1f),
            cadence = cadence
        )
    }

    /**
     * Deterministic 3D radial displacement factor for any unit sphere direction (nx, ny, nz).
     * Mirrors the exact math inside our GLSL vertex/fragment shaders so GPU and Cache match visually.
     */
    fun computeRadialScale(
        nx: Float,
        ny: Float,
        nz: Float,
        timeSec: Float,
        bands: GlobalformAudioBands,
        reactivity: GlobalformReactivity
    ): Float {
        val e = bands.energy
        val delta = when (reactivity) {
            GlobalformReactivity.HARMONIC_CADENCE -> {
                val h1 = sin(nx * 3.4f + timeSec * 2.6f) * cos(ny * 3.1f - timeSec * 1.9f) * bands.lowBand
                val h2 = sin((ny * 4.6f + nz * 4.2f) + timeSec * 3.8f) * bands.midBand
                val h3 = cos((nx * 5.8f - nz * 5.4f) - timeSec * 4.9f) * bands.highBand * bands.cadence
                (h1 * 0.16f + h2 * 0.12f + h3 * 0.09f) * (0.45f + e * 0.85f)
            }

            GlobalformReactivity.RADIAL_SPIKES -> {
                val lobeA = abs(sin(nx * 5.5f + ny * 4.8f + timeSec * 4.2f))
                val lobeB = abs(cos(nz * 6.0f - ny * 4.4f - timeSec * 3.6f))
                val spike = (lobeA * lobeB)
                val boosted = spike * spike * (0.20f + e * 0.52f + bands.highBand * 0.18f)
                boosted - 0.06f * e
            }

            GlobalformReactivity.DYNAMIC_WAVES -> {
                val polar = acos(ny.coerceIn(-1f, 1f))
                val waveMeridian = sin(polar * 5.0f - timeSec * 4.4f) * (0.07f + bands.midBand * 0.11f)
                val waveEquator = cos((nx * 3.2f + nz * 3.2f) + timeSec * 2.5f) * (0.05f + bands.lowBand * 0.08f)
                (waveMeridian + waveEquator) * (0.55f + e * 0.65f)
            }
        }
        return (1.0f + delta).coerceIn(0.68f, 1.52f)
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

        // 3 tilted gyroscopic rings in distinct 3D orbital planes
        val tilts = listOf(
            Pair(0.42f, 0.15f),
            Pair(-0.55f, 1.05f),
            Pair(1.18f, -0.45f)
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
                // Rotate around X then Z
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
}

/**
 * Pure pre-cached 3D perspective renderer (used when engine == CACHED_3D_MESH,
 * on compact banners, or as seamless zero-crash fallback if EGL/GLES is unavailable).
 * Renders all 4 geometric styles and all 3 audio reactivity behaviors in true 3D perspective.
 */
@Composable
fun GlobalformCached3DCanvas(
    config: GlobalformConfig,
    telemetry: SpeechVisualizerTelemetry,
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    compact: Boolean = false,
    onFpsUpdated: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var timeSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        var accumFrames = 0
        var fpsWindowStart = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    timeSec += dt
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

    // Reusable scratch buffers to keep GC allocations near zero
    val maxVerts = max(geodesic.vertexCount, particleGlobe.pointCount)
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
        val baseRadius = minDim * 0.34f
        val cameraDist = 3.1f

        val speedMult = when (config.reactivity) {
            GlobalformReactivity.DYNAMIC_WAVES -> 1.15f + bands.energy * 0.75f
            GlobalformReactivity.RADIAL_SPIKES -> 0.75f + bands.energy * 0.45f
            GlobalformReactivity.HARMONIC_CADENCE -> 0.85f + bands.cadence * 0.55f
        }
        val yaw = timeSec * 0.62f * speedMult
        val pitch = sin(timeSec * 0.42f) * 0.42f + 0.22f
        val roll = cos(timeSec * 0.31f) * 0.18f

        val cyaw = cos(yaw); val syaw = sin(yaw)
        val cpitch = cos(pitch); val spitch = sin(pitch)
        val croll = cos(roll); val sroll = sin(roll)

        fun projectPoint(x0: Float, y0: Float, z0: Float, radiusPx: Float, outIdx: Int) {
            // Rotate Y (yaw)
            val x1 = x0 * cyaw + z0 * syaw
            val z1 = -x0 * syaw + z0 * cyaw
            // Rotate X (pitch)
            val y2 = y0 * cpitch - z1 * spitch
            val z2 = y0 * spitch + z1 * cpitch
            // Rotate Z (roll)
            val x3 = x1 * croll - y2 * sroll
            val y3 = x1 * sroll + y2 * croll

            val persp = cameraDist / (cameraDist - z2).coerceAtLeast(0.8f)
            projX[outIdx] = cx + x3 * radiusPx * persp
            projY[outIdx] = cy + y3 * radiusPx * persp
            projZ[outIdx] = z2
        }

        // Background volumetric aura synced to theme & vocal energy
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryColor.copy(alpha = 0.30f + bands.energy * 0.22f),
                    secondaryColor.copy(alpha = 0.12f + bands.midBand * 0.08f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = minDim * 0.50f
            ),
            radius = minDim * 0.50f,
            center = Offset(cx, cy)
        )

        when (config.style) {
            GlobalformStyle.GEODESIC_HOLO -> {
                val mesh = if (compact) crystal else geodesic
                val vCount = mesh.vertexCount
                val verts = mesh.vertices
                for (i in 0 until vCount) {
                    val nx = verts[i * 3]
                    val ny = verts[i * 3 + 1]
                    val nz = verts[i * 3 + 2]
                    val s = Globalform3DMeshCache.computeRadialScale(nx, ny, nz, timeSec, bands, config.reactivity)
                    dispScale[i] = s
                    projectPoint(nx * s, ny * s, nz * s, baseRadius, i)
                }

                // Glowing holographic core inside the geodesic cage
                val coreR = baseRadius * (0.48f + bands.energy * 0.18f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.45f + bands.energy * 0.25f),
                            primaryColor.copy(alpha = 0.55f),
                            tertiaryColor.copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = coreR
                    ),
                    radius = coreR,
                    center = Offset(cx, cy)
                )

                val edges = mesh.edges
                val baseStroke = if (compact) 1.0.dp.toPx() else 1.35.dp.toPx()
                for (eIdx in 0 until mesh.edgeCount) {
                    val a = edges[eIdx * 2]
                    val b = edges[eIdx * 2 + 1]
                    val avgZ = (projZ[a] + projZ[b]) * 0.5f
                    val depthAlpha = ((avgZ + 1.25f) / 2.5f).coerceIn(0.10f, 0.96f)
                    val energyTint = ((dispScale[a] + dispScale[b]) * 0.5f - 0.92f).coerceIn(0f, 0.55f)
                    val edgeColor = lerp(secondaryColor, primaryColor, depthAlpha)
                        .let { lerp(it, tertiaryColor, energyTint) }
                    drawLine(
                        color = edgeColor.copy(alpha = depthAlpha * 0.88f),
                        start = Offset(projX[a], projY[a]),
                        end = Offset(projX[b], projY[b]),
                        strokeWidth = baseStroke * (0.55f + depthAlpha * 0.65f),
                        cap = StrokeCap.Round
                    )
                }

                // Bright luminous geodesic vertices on front hemisphere
                val dotBase = if (compact) 1.4.dp.toPx() else 2.2.dp.toPx()
                for (i in 0 until vCount) {
                    if (projZ[i] > -0.15f) {
                        val depth = ((projZ[i] + 0.15f) / 1.4f).coerceIn(0.2f, 1f)
                        val peakBoost = (dispScale[i] - 0.95f).coerceIn(0f, 0.5f)
                        drawCircle(
                            color = lerp(primaryColor, Color.White, peakBoost * 0.9f).copy(alpha = depth * 0.92f),
                            radius = dotBase * (0.65f + depth * 0.55f + peakBoost * 0.6f),
                            center = Offset(projX[i], projY[i])
                        )
                    }
                }
            }

            GlobalformStyle.LIQUID_PLASMA -> {
                val mesh = if (compact) crystal else geodesic
                val vCount = mesh.vertexCount
                val verts = mesh.vertices
                for (i in 0 until vCount) {
                    val nx = verts[i * 3]
                    val ny = verts[i * 3 + 1]
                    val nz = verts[i * 3 + 2]
                    val s = Globalform3DMeshCache.computeRadialScale(nx, ny, nz, timeSec, bands, config.reactivity)
                    dispScale[i] = s
                    projectPoint(nx * s, ny * s, nz * s, baseRadius * 1.04f, i)
                }

                // Sort front-facing triangles back-to-front for smooth fluid plasma shading
                val tris = mesh.triangles
                val triCount = mesh.triangleCount
                for (t in 0 until triCount) {
                    val i0 = tris[t * 3]; val i1 = tris[t * 3 + 1]; val i2 = tris[t * 3 + 2]
                    triDepthVals[t] = (projZ[i0] + projZ[i1] + projZ[i2]) / 3f
                    triDepthOrder[t] = t
                }
                // Lightweight insertion sort (fast for ~80..320 triangles with strong frame coherence)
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
                for (idx in 0 until triCount) {
                    val t = triDepthOrder[idx]
                    val i0 = tris[t * 3]; val i1 = tris[t * 3 + 1]; val i2 = tris[t * 3 + 2]
                    val avgZ = triDepthVals[t]
                    if (avgZ < -0.55f) continue
                    val x0 = projX[i0]; val y0 = projY[i0]
                    val x1 = projX[i1]; val y1 = projY[i1]
                    val x2 = projX[i2]; val y2 = projY[i2]
                    // Back-face culling in screen space
                    val cross = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0)
                    if (cross <= 0f) continue

                    // Fresnel rim factor: lower z near silhouette = hotter plasma edge
                    val fresnel = (1f - ((avgZ + 0.1f) / 1.35f).coerceIn(0f, 1f))
                    val avgScale = (dispScale[i0] + dispScale[i1] + dispScale[i2]) / 3f
                    val heat = ((avgScale - 0.85f) * 1.4f).coerceIn(0f, 1f)
                    val fill = lerp(
                        lerp(secondaryColor.copy(alpha = 0.72f), primaryColor.copy(alpha = 0.86f), heat),
                        lerp(tertiaryColor, Color.White, 0.35f),
                        (fresnel * fresnel).coerceIn(0f, 0.85f)
                    )
                    path.reset()
                    path.moveTo(x0, y0)
                    path.lineTo(x1, y1)
                    path.lineTo(x2, y2)
                    path.close()
                    drawPath(path = path, color = fill)
                }

                // Specular highlight & liquid plasma Fresnel halo
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.38f + bands.highBand * 0.22f),
                            primaryColor.copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = Offset(cx - baseRadius * 0.26f, cy - baseRadius * 0.28f),
                        radius = baseRadius * 0.62f
                    ),
                    radius = baseRadius * 0.62f,
                    center = Offset(cx - baseRadius * 0.26f, cy - baseRadius * 0.28f)
                )
            }

            GlobalformStyle.JARVIS_PARTICLES -> {
                val pts = particleGlobe.points
                val pCount = if (compact) (particleGlobe.pointCount / 2) else particleGlobe.pointCount
                for (i in 0 until pCount) {
                    val nx = pts[i * 3]
                    val ny = pts[i * 3 + 1]
                    val nz = pts[i * 3 + 2]
                    val s = Globalform3DMeshCache.computeRadialScale(nx, ny, nz, timeSec, bands, config.reactivity)
                    dispScale[i] = s
                    projectPoint(nx * s, ny * s, nz * s, baseRadius * 0.96f, i)
                }

                // 3 Tilted 3D Gyroscopic Orbital Rings (JARVIS signature)
                val ringColors = listOf(primaryColor, secondaryColor, tertiaryColor)
                val ringStroke = if (compact) 1.2.dp.toPx() else 1.8.dp.toPx()
                val ringPath = Path()
                particleGlobe.rings.forEachIndexed { rIdx, ringPts ->
                    val segs = ringPts.size / 3
                    val ringRadius = baseRadius * (1.16f + rIdx * 0.10f + bands.energy * 0.10f)
                    val spin = timeSec * (0.9f + rIdx * 0.35f) * (if (rIdx % 2 == 0) 1f else -1f)
                    val cs = cos(spin); val ss = sin(spin)
                    ringPath.reset()
                    for (s in 0..segs) {
                        val idx = (s % segs) * 3
                        val rx0 = ringPts[idx]
                        val ry0 = ringPts[idx + 1]
                        val rz0 = ringPts[idx + 2]
                        val rx1 = rx0 * cs + rz0 * ss
                        val rz1 = -rx0 * ss + rz0 * cs
                        // Apply shared camera pitch
                        val ry2 = ry0 * cpitch - rz1 * spitch
                        val rz2 = ry0 * spitch + rz1 * cpitch
                        val persp = cameraDist / (cameraDist - rz2).coerceAtLeast(0.8f)
                        val sx = cx + rx1 * ringRadius * persp
                        val sy = cy + ry2 * ringRadius * persp
                        if (s == 0) ringPath.moveTo(sx, sy) else ringPath.lineTo(sx, sy)
                    }
                    drawPath(
                        path = ringPath,
                        color = ringColors[rIdx % ringColors.size].copy(alpha = 0.48f + bands.energy * 0.32f),
                        style = Stroke(width = ringStroke, cap = StrokeCap.Round)
                    )
                }

                // Central holographic JARVIS energy nucleus
                val coreR = baseRadius * (0.34f + bands.energy * 0.16f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.72f),
                            primaryColor.copy(alpha = 0.58f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = coreR
                    ),
                    radius = coreR,
                    center = Offset(cx, cy)
                )

                // Render Fibonacci 3D particle cloud with depth-attenuated size & glow
                val ptSizeBase = if (compact) 1.5.dp.toPx() else 2.4.dp.toPx()
                for (i in 0 until pCount) {
                    val depth = ((projZ[i] + 1.25f) / 2.5f).coerceIn(0.12f, 1f)
                    val boost = (dispScale[i] - 0.92f).coerceIn(0f, 0.55f)
                    val col = when (i % 3) {
                        0 -> lerp(primaryColor, Color.White, boost * 0.85f)
                        1 -> lerp(secondaryColor, primaryColor, depth)
                        else -> lerp(tertiaryColor, Color.White, boost * 0.65f)
                    }
                    val r = ptSizeBase * (0.45f + depth * 0.85f + boost * 0.55f)
                    drawCircle(
                        color = col.copy(alpha = (0.20f + depth * 0.80f).coerceIn(0.2f, 1f)),
                        radius = r,
                        center = Offset(projX[i], projY[i])
                    )
                }
            }

            GlobalformStyle.CRYSTAL_POLYHEDRON -> {
                val mesh = crystal
                val vCount = mesh.vertexCount
                val verts = mesh.vertices
                for (i in 0 until vCount) {
                    val nx = verts[i * 3]
                    val ny = verts[i * 3 + 1]
                    val nz = verts[i * 3 + 2]
                    val s = Globalform3DMeshCache.computeRadialScale(nx, ny, nz, timeSec, bands, config.reactivity)
                    dispScale[i] = s
                    projectPoint(nx * s, ny * s, nz * s, baseRadius * 1.04f, i)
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

                // Flat-shaded crystal facets with directional light & crisp neon wireframe ridges
                val path = Path()
                val edgeW = if (compact) 1.0.dp.toPx() else 1.5.dp.toPx()
                for (idx in 0 until triCount) {
                    val t = triDepthOrder[idx]
                    val i0 = tris[t * 3]; val i1 = tris[t * 3 + 1]; val i2 = tris[t * 3 + 2]
                    val x0 = projX[i0]; val y0 = projY[i0]
                    val x1 = projX[i1]; val y1 = projY[i1]
                    val x2 = projX[i2]; val y2 = projY[i2]
                    val cross = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0)
                    if (cross <= 0f) continue

                    // Compute faceted screen-space normal for crisp crystalline lighting
                    val ux = x1 - x0; val uy = y1 - y0; val uz = (projZ[i1] - projZ[i0]) * baseRadius
                    val vx = x2 - x0; val vy = y2 - y0; val vz = (projZ[i2] - projZ[i0]) * baseRadius
                    val fnx = uy * vz - uz * vy
                    val fny = uz * vx - ux * vz
                    val fnz = ux * vy - uy * vx
                    val fLen = sqrt(fnx * fnx + fny * fny + fnz * fnz).coerceAtLeast(1e-5f)
                    // Light from top-left-front
                    val ndotl = ((-0.45f * fnx - 0.55f * fny + 0.70f * fnz) / fLen).coerceIn(0f, 1f)
                    val spec = ndotl * ndotl * ndotl

                    val facetFill = lerp(
                        secondaryColor.copy(alpha = 0.52f),
                        lerp(primaryColor, Color.White, spec * 0.65f).copy(alpha = 0.84f),
                        (0.25f + ndotl * 0.75f).coerceIn(0f, 1f)
                    )
                    path.reset()
                    path.moveTo(x0, y0)
                    path.lineTo(x1, y1)
                    path.lineTo(x2, y2)
                    path.close()
                    drawPath(path = path, color = facetFill)
                    drawPath(
                        path = path,
                        color = lerp(primaryColor, Color.White, 0.35f).copy(alpha = 0.78f),
                        style = Stroke(width = edgeW)
                    )
                }
            }
        }
    }
}
