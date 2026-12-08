package ru.potolki.draw.document

import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.SketchGeometry
import ru.potolki.draw.geometry.SeamSettings
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.vertexName
import ru.potolki.draw.geometry.measureCurve
import ru.potolki.draw.geometry.fitSampledCircle
import ru.potolki.draw.geometry.tangentJointAngleDeg
import ru.potolki.draw.production.CutSpec
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2

private fun newId(): String = UUID.randomUUID().toString()

data class DrawingDocument(
    val id: String = newId(),
    val title: String = "Новый чертёж",
    val base: DrawingContour? = null,
    val contours: List<DrawingContour> = emptyList(),
    val objects: List<DrawingObject> = emptyList(),
    val notes: List<DrawingNote> = emptyList(),
    val seams: List<DrawingSeam> = emptyList(),
    val seamSettings: SeamSettings = SeamSettings(),
    val formHistory: List<ContourChange> = emptyList(),
    val levels: List<DrawingLevel> = emptyList(),
    val euroKraabMarks: List<EuroKraabMark> = emptyList(),
    val cutSpec: CutSpec? = null,
) {
    /**
     * Area a shop actually covers: the contour minus its openings. The editor and the PDF use the
     * same rule, so the order list must not report a different number.
     */
    val netAreaCm2: Double
        get() = ((base?.areaCm2 ?: 0.0) - contours.filter { it.isCutout }.sumOf { it.areaCm2 }).coerceAtLeast(0.0)

    /** Outline length including the outline of every opening. */
    val netPerimeterCm: Double
        get() = (base?.perimeterCm ?: 0.0) + contours.filter { it.isCutout }.sumOf { it.perimeterCm }

    internal val hasDrawingContent: Boolean get() = this != replaceDrawingContent()

    internal fun replaceDrawingContent(contour: DrawingContour? = null): DrawingDocument =
        DrawingDocument(id = id, title = title, base = contour, cutSpec = cutSpec?.copy(manual = null))
}

/**
 * Documented behaviour of a EUROKRAAB mark: it changes the indicated side only when that side is
 * at most this long. The exact delta is not documented anywhere, so the shop enters
 * [compensationCm] and nothing here guesses it.
 */
const val EURO_KRAAB_MAX_SIDE_CM = 25.0

data class EuroKraabMark(
    val contourId: String,
    val from: Int,
    val to: Int,
    val id: String = newId(),
    /** Added to the production length of the indicated side; the room contour is unchanged. */
    val compensationCm: Double = 0.0,
)

/** One side corrected for production by a EUROKRAAB mark. */
data class EuroKraabApplication(
    val sideIndex: Int,
    val from: Int,
    val to: Int,
    val nominalCm: Double,
    val compensationCm: Double,
) {
    val productionCm: Double get() = nominalCm + compensationCm
    /** The documented auto-application limit; beyond it the correction needs a shop decision. */
    val withinDocumentedLimit: Boolean get() = nominalCm <= EURO_KRAAB_MAX_SIDE_CM
}

data class ContourChange(
    val name: String,
    val before: DrawingContour,
    val after: DrawingContour,
    val wallChanges: List<WallAttachmentChange> = emptyList(),
    val seamBefore: SeamSettings? = null,
    val seamAfter: SeamSettings? = null,
)

data class WallAttachmentChange(val before: DrawingObject, val after: DrawingObject)

data class DrawingLevel(val start: Vec2, val end: Vec2, val heightCm: Double, val id: String = newId())

data class DrawingContour(
    val id: String = newId(),
    val name: String = "Контур",
    val vertices: List<Vec2> = emptyList(),
    val closed: Boolean = false,
    /** Side indices refer to the starting vertex, including the last vertex for a closing side. */
    val measuredSides: Map<Int, Double> = emptyMap(),
    val diagonals: List<Diagonal> = emptyList(),
    val measuredAngles: Map<Int, Double> = emptyMap(),
    /** Generated geometry has known coordinates even when no field measurements constrain it. */
    val fixedGeometry: Boolean = false,
    val isCutout: Boolean = false,
    val hasPreliminaryCompensation: Boolean = false,
    val curvedEdges: Set<Int> = emptySet(),
    val positioningWalls: List<Int> = emptyList(),
    val unconfirmedSides: Set<Int> = emptySet(),
    val unconfirmedAngles: Set<Int> = emptySet(),
) {
    val constructionVertexNames: Map<Int, String> get() = vertices.indices
        .filter(::isConstructionVertex)
        .mapIndexed { number, index -> index to vertexName(number) }
        .toMap()

    fun isConstructionVertex(index: Int): Boolean {
        if (index !in vertices.indices) return false
        val previous = (index + vertices.size - 1) % vertices.size
        return index !in curvedEdges || previous !in curvedEdges
    }

    fun isCorner(index: Int): Boolean {
        if (!isConstructionVertex(index)) return false
        val previous = (index + vertices.size - 1) % vertices.size
        return index !in curvedEdges && previous !in curvedEdges
    }

    /** True where an angle is reported: a straight corner or a measured straight-to-arc joint. */
    fun showsAngle(index: Int): Boolean = isCorner(index) || tangentJoints.containsKey(index)

    /** Signed area before the absolute value, needed for the winding of curved contours. */
    val signedAreaCm2: Double
        get() {
            if (!isPolygon) return 0.0
            val origin = vertices.first()
            val sampled = vertices.indices.sumOf { (vertices[it] - origin).cross(vertices[(it + 1) % vertices.size] - origin) } / 2
            if (vertices.indices.all { it in curvedEdges }) return sampled + measureCurve(vertices, closed = true).signedAreaCorrection
            val correction = curves.sumOf { curve ->
                val samples = mutableListOf(vertices[curve.from])
                var index = curve.from
                while (index != curve.to) {
                    index = (index + 1) % vertices.size
                    samples += vertices[index]
                }
                measureCurve(samples, closed = false).signedAreaCorrection
            }
            return sampled + correction
        }

    /**
     * Interior angles where a straight wall meets one sampled arc, measured against the arc
     * tangent rather than the neighbouring chord. Joints between two different arcs stay
     * unknown: the curve labels do not distinguish their centres.
     */
    /** One measured straight-to-arc joint: the reported angle and both travel directions. */
    data class JointMeasure(val angleDeg: Double, val tangentIn: Vec2, val tangentOut: Vec2)

    val jointMeasures: Map<Int, JointMeasure> get() {
        if (!isPolygon || curvedEdges.isEmpty()) return emptyMap()
        val n = vertices.size
        val winding = if (signedAreaCm2 > 0) 1.0 else -1.0
        val result = mutableMapOf<Int, JointMeasure>()
        for (index in 0 until n) {
            val incomingCurved = (index + n - 1) % n in curvedEdges
            val outgoingCurved = index in curvedEdges
            if (incomingCurved == outgoingCurved) continue

            val tangentIn: Vec2
            val tangentOut: Vec2
            if (outgoingCurved) {
                val run = curveRunFrom(index)
                val circle = fitSampledCircle(run) ?: continue
                tangentOut = circle.tangentAt(vertices[index]) ?: continue
                tangentIn = (vertices[index] - vertices[(index + n - 1) % n]).normalized()
            } else {
                val run = curveRunInto(index)
                val circle = fitSampledCircle(run) ?: continue
                tangentIn = circle.tangentAt(vertices[index]) ?: continue
                tangentOut = (vertices[(index + 1) % n] - vertices[index]).normalized()
            }
            tangentJointAngleDeg(tangentIn, tangentOut, winding)?.let {
                result[index] = JointMeasure(it, tangentIn, tangentOut)
            }
        }
        return result
    }

    val tangentJoints: Map<Int, Double> get() = jointMeasures.mapValues { it.value.angleDeg }

    /**
     * Production corrections for EUROKRAAB marks that name an actual side of this contour.
     * A mark between non-adjacent vertices is not a side and corrects nothing.
     */
    fun euroKraabApplications(marks: List<EuroKraabMark>): List<EuroKraabApplication> {
        if (!isPolygon) return emptyList()
        val n = vertices.size
        return marks.mapNotNull { mark ->
            if (mark.contourId != id || mark.from !in vertices.indices || mark.to !in vertices.indices) return@mapNotNull null
            if (mark.to != (mark.from + 1) % n) return@mapNotNull null
            EuroKraabApplication(
                sideIndex = mark.from,
                from = mark.from,
                to = mark.to,
                nominalCm = vertices[mark.from].dist(vertices[mark.to]),
                compensationCm = mark.compensationCm,
            )
        }
    }

    /** Travel directions in drawing coordinates, for drawing the same sector the number reports. */
    val jointTangents: Map<Int, Pair<Vec2, Vec2>> get() = jointMeasures.mapValues { it.value.tangentIn to it.value.tangentOut }

    /** Vertices of the contiguous arc starting at [start], both ends included. */
    private fun curveRunFrom(start: Int): List<Vec2> {
        val n = vertices.size
        val run = mutableListOf(vertices[start])
        var index = start
        while (index in curvedEdges && run.size <= n) {
            index = (index + 1) % n
            run += vertices[index]
        }
        return run
    }

    /** Vertices of the contiguous arc ending at [end], both ends included. */
    private fun curveRunInto(end: Int): List<Vec2> {
        val n = vertices.size
        val run = mutableListOf(vertices[end])
        var index = (end + n - 1) % n
        while (index in curvedEdges && run.size <= n) {
            run.add(0, vertices[index])
            index = (index + n - 1) % n
        }
        return run
    }
    private val isPolygon: Boolean get() = closed && vertices.size >= 3

    val sides: List<DrawingLength> get() {
        val count = if (isPolygon) vertices.size else (vertices.size - 1).coerceAtLeast(0)
        return (0 until count).map { from ->
            val to = (from + 1) % vertices.size
            DrawingLength(from, to, vertices[from].dist(vertices[to]), measuredSides[from])
        }
    }

    /** Consecutive sampled edges form one measured path, including across the closing edge. */
    val curves: List<DrawingLength> get() {
        if (!isPolygon || curvedEdges.isEmpty()) return emptyList()
        val edges = sides
        if (vertices.indices.all { it in curvedEdges }) {
            return listOf(DrawingLength(0, 0, measureCurve(vertices, closed = true).length, null))
        }
        return vertices.indices.filter { index ->
            index in curvedEdges && (index + vertices.size - 1) % vertices.size !in curvedEdges
        }.map { start ->
            var end = start
            val samples = mutableListOf(vertices[start])
            while (end in curvedEdges) {
                end = edges[end].to
                samples += vertices[end]
            }
            DrawingLength(start, end, measureCurve(samples, closed = false).length, null)
        }
    }

    val perimeterCm: Double get() = sides.filterNot { it.from in curvedEdges }.sumOf { it.computedCm } + curves.sumOf { it.computedCm }

    val areaCm2: Double get() {
        if (!isPolygon) return 0.0
        val origin = vertices.first()
        val sampled = vertices.indices.sumOf { (vertices[it] - origin).cross(vertices[(it + 1) % vertices.size] - origin) } / 2
        if (vertices.indices.all { it in curvedEdges }) return abs(sampled + measureCurve(vertices, closed = true).signedAreaCorrection)
        val correction = curves.sumOf { curve ->
            val samples = mutableListOf(vertices[curve.from])
            var index = curve.from
            while (index != curve.to) {
                index = (index + 1) % vertices.size
                samples += vertices[index]
            }
            measureCurve(samples, closed = false).signedAreaCorrection
        }
        return abs(sampled + correction)
    }

    val diagonalLengths: List<DrawingLength> get() = diagonals.mapNotNull { diagonal ->
        diagonalLength(diagonal.from, diagonal.to, diagonal.lengthCm)
    }

    /** Returns dimensions for a potential or measured diagonal between non-adjacent vertices. */
    fun diagonalLength(from: Int, to: Int): DrawingLength? {
        val measurement = diagonals.firstOrNull {
            it.from == from && it.to == to || it.from == to && it.to == from
        }
        return diagonalLength(from, to, measurement?.lengthCm)
    }

    private fun diagonalLength(from: Int, to: Int, measuredCm: Double?): DrawingLength? {
        if (from !in vertices.indices || to !in vertices.indices || abs(from - to) < 2) return null
        if (isPolygon && abs(from - to) == vertices.lastIndex) return null
        return DrawingLength(from, to, vertices[from].dist(vertices[to]), measuredCm)
    }

    val angles: List<DrawingAngle> get() {
        if (vertices.size < 3) return emptyList()
        val indices = if (isPolygon) vertices.indices else 1 until vertices.lastIndex
        val interior = if (isPolygon) SketchGeometry.interiorAnglesDeg(vertices) else emptyList()
        val joints = tangentJoints
        return indices.map { i ->
            val previous = vertices[(i - 1 + vertices.size) % vertices.size] - vertices[i]
            val next = vertices[(i + 1) % vertices.size] - vertices[i]
            val angle = if (joints.containsKey(i)) {
                joints[i]
            } else if (previous.length() < Vec2.EPS || next.length() < Vec2.EPS) {
                null
            } else {
                interior.getOrNull(i) ?: Math.toDegrees(abs(atan2(previous.cross(next), previous.dot(next))))
            }
            DrawingAngle(i, angle?.takeIf { it.isFinite() }, measuredAngles[i])
        }
    }
}

data class DrawingLength(
    val from: Int,
    val to: Int,
    val computedCm: Double,
    val measuredCm: Double?
)

data class DrawingAngle(val vertex: Int, val computedDeg: Double?, val measuredDeg: Double?)

enum class DrawingObjectKind {
    SPOTLIGHT, CHANDELIER, VENT, PIPE,
    DOOR, WINDOW, CORNICE, LIGHT_LINE, TRACK, PROFILE, CONTOUR_LIGHT
}

data class DrawingObject(
    val id: String = newId(),
    val kind: DrawingObjectKind,
    val position: Vec2,
    val diameterCm: Double = 8.0,
    val rotationDeg: Double = 0.0,
    val attributes: Map<String, String> = emptyMap()
)

data class DrawingNote(val id: String = newId(), val position: Vec2, val text: String)

data class DrawingSeam(val id: String = newId(), val start: Vec2, val end: Vec2)

/** History is local to an open drawing. Each edit creates one undo step. */
class DrawingHistory private constructor(
    val document: DrawingDocument,
    private val past: List<DrawingDocument>,
    private val future: List<DrawingDocument>
) {
    constructor(document: DrawingDocument) : this(document, emptyList(), emptyList())

    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    fun edit(next: DrawingDocument): DrawingHistory {
        require(next.id == document.id) { "Start a new history when switching drawings" }
        return if (next == document) this else {
            DrawingHistory(next, (past + document).takeLast(MAX_UNDO_STEPS), emptyList())
        }
    }

    fun edit(transform: (DrawingDocument) -> DrawingDocument): DrawingHistory = edit(transform(document))

    fun undo(): DrawingHistory = if (canUndo) {
        DrawingHistory(past.last(), past.dropLast(1), future + document)
    } else this

    fun redo(): DrawingHistory = if (canRedo) {
        DrawingHistory(future.last(), past + document, future.dropLast(1))
    } else this

    private companion object {
        const val MAX_UNDO_STEPS = 100
    }
}

data class DrawingLibrary(
    val drawings: List<DrawingDocument> = listOf(DrawingDocument()),
    val activeId: String = drawings.first().id
) {
    init {
        require(drawings.any { it.id == activeId }) { "Active drawing is missing" }
    }

    val current: DrawingDocument get() = drawings.first { it.id == activeId }

    /** Replaces an existing drawing without switching, or appends and activates a new drawing. */
    fun save(document: DrawingDocument): DrawingLibrary = if (drawings.any { it.id == document.id }) {
        copy(drawings = drawings.map { if (it.id == document.id) document else it })
    } else {
        copy(drawings = drawings + document, activeId = document.id)
    }

    fun newDrawing(title: String = "Новый чертёж"): DrawingLibrary = save(DrawingDocument(title = title))

    fun select(id: String): DrawingLibrary = if (drawings.any { it.id == id }) copy(activeId = id) else this

    /** Replaces one drawing without switching to it. Empty titles are ignored. */
    fun rename(id: String, title: String): DrawingLibrary {
        val clean = title.trim().take(80)
        if (clean.isEmpty() || drawings.none { it.id == id }) return this
        return copy(drawings = drawings.map { if (it.id == id) it.copy(title = clean) else it })
    }

    /**
     * Removes a drawing and picks a neighbour. The last remaining drawing is kept: the editor
     * always needs somewhere to put the next stroke, and an empty library has no active id.
     */
    fun remove(id: String): DrawingLibrary {
        val index = drawings.indexOfFirst { it.id == id }
        if (index == -1) return this
        val remaining = drawings.filterNot { it.id == id }
        if (remaining.isEmpty()) return this
        val nextId = if (activeId == id) remaining[index.coerceAtMost(remaining.lastIndex)].id else activeId
        return DrawingLibrary(remaining, nextId)
    }
}
