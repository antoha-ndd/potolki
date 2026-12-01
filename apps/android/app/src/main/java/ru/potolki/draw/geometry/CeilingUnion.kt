package ru.potolki.draw.geometry

import kotlin.math.abs
import kotlin.math.ulp

object CeilingUnion {
    /**
     * Unites two simple polygon outlines, in either winding. Returns the positively wound outer
     * contour without a closing duplicate or redundant collinear vertices.
     *
     * @throws IllegalArgumentException if either polygon is invalid, or if their union cannot
     * be represented by one simple contour (disjoint parts, point contact, or holes).
     */
    fun combine(first: List<Vec2>, second: List<Vec2>): List<Vec2> {
        val all = first + second
        require(all.all { it.x.isFinite() && it.y.isFinite() }) {
            "Координаты вершин должны быть конечными числами"
        }
        val eps = maxOf(Vec2.EPS, all.maxOfOrNull { maxOf(it.x.ulp, it.y.ulp) * 4 } ?: 0.0)
        val a = normalize(first, eps)
        val b = normalize(second, eps)

        // Weld coincident input vertices. A proper crossing is computed once and assigned to
        // both edges; endpoint and collinear intersections reuse the input vertex IDs instead.
        val points = a.toMutableList()
        val aIds = a.indices.toList()
        val bIds = b.map { p ->
            a.indexOfFirst { it.dist(p) <= eps }.takeIf { it >= 0 }
                ?: points.size.also { points += p }
        }
        fun edges(ids: List<Int>) = ids.indices.map { i ->
            val start = ids[i]
            val end = ids[(i + 1) % ids.size]
            require(start != end) { "Слишком близкие вершины контуров" }
            Edge(start, end, Segment(points[start], points[end]))
        }
        val aEdges = edges(aIds)
        val bEdges = edges(bIds)
        for (edgeA in aEdges) for (edgeB in bEdges) {
            for (id in listOf(edgeA.from, edgeA.to)) {
                if (edgeB.segment.contains(points[id], eps)) edgeB.cuts += id
            }
            for (id in listOf(edgeB.from, edgeB.to)) {
                if (edgeA.segment.contains(points[id], eps)) edgeA.cuts += id
            }
            edgeA.segment.crossing(edgeB.segment, eps)?.let { point ->
                val id = points.size
                points += point
                edgeA.cuts += id
                edgeB.cuts += id
            }
        }

        fun fragments(edges: List<Edge>) = buildSet {
            for (edge in edges) {
                val cuts = edge.cuts.sortedBy { edge.segment.along(points[it]) }
                for (i in 0 until cuts.lastIndex) {
                    val from = cuts[i]
                    val to = cuts[i + 1]
                    require(points[from].dist(points[to]) > eps) { "Слишком близкие пересечения контуров" }
                    add(Fragment(from, to))
                }
            }
        }

        // The interiors lie to the left of both sets of directed fragments. Coincident
        // fragments in opposite directions are seams, while same-direction ones appear once.
        // Each remaining fragment's midpoint is sufficient to classify the whole fragment.
        val aFragments = fragments(aEdges)
        val bFragments = fragments(bEdges)
        val boundary = linkedSetOf<Fragment>()
        fun collect(own: Set<Fragment>, other: Set<Fragment>, polygon: List<Vec2>) {
            for (edge in own) {
                if (Fragment(edge.to, edge.from) in other) continue
                val start = points[edge.from]
                val midpoint = start + (points[edge.to] - start) * 0.5
                if (edge in other || !inside(midpoint, polygon)) boundary += edge
            }
        }
        collect(aFragments, bFragments, bIds.map { points[it] })
        collect(bFragments, aFragments, a)

        val next = mutableMapOf<Int, Int>()
        val incoming = mutableSetOf<Int>()
        for ((from, to) in boundary) {
            require(next.put(from, to) == null && incoming.add(to)) {
                "Контуры соприкасаются только в точке или образуют самокасание"
            }
        }
        require(next.isNotEmpty() && next.keys == incoming) { "Не удалось собрать общий контур" }

        val rings = mutableListOf<List<Vec2>>()
        while (next.isNotEmpty()) {
            val start = next.keys.first()
            val ring = mutableListOf<Vec2>()
            var current = start
            do {
                ring += points[current]
                current = next.remove(current) ?: throw IllegalArgumentException("Не удалось собрать общий контур")
            } while (current != start)
            rings += ring
        }
        require(rings.none { signedArea2(it) < 0.0 }) { "Объединение образует внутреннее отверстие" }
        require(rings.size == 1) { "Контуры не пересекаются и не имеют общей стороны" }

        val outline = rings.single().toMutableList()
        var i = 0
        while (i < outline.size && outline.size > 3) {
            val prev = outline[(i + outline.lastIndex) % outline.size]
            val nextPoint = outline[(i + 1) % outline.size]
            if (Segment(prev, nextPoint).contains(outline[i], eps)) {
                outline.removeAt(i)
                i = maxOf(0, i - 1)
            } else i++
        }
        val result = normalize(outline, eps)
        val start = result.indices.minWithOrNull(compareBy({ result[it].x }, { result[it].y }))!!
        return result.drop(start) + result.take(start)
    }

    private fun normalize(input: List<Vec2>, eps: Double): List<Vec2> {
        val vertices = if (input.size > 1 && input.first().dist(input.last()) <= eps) input.dropLast(1) else input
        require(vertices.size >= 3) { "Контур должен иметь не менее трёх вершин" }
        val edges = vertices.indices.map { i -> Segment(vertices[i], vertices[(i + 1) % vertices.size]) }
        require(edges.all { it.length.isFinite() && it.length > eps }) { "Проверьте длины сторон контура" }
        for (i in edges.indices) {
            val s = edges[i]
            val following = edges[(i + 1) % edges.size]
            require(!s.contains(following.end, eps) && !following.contains(s.start, eps)) {
                "Соседние стороны контура накладываются"
            }
            for (j in i + 2 until edges.size) {
                if (i == 0 && j == edges.lastIndex) continue
                val t = edges[j]
                require(!s.contains(t.start, eps) && !s.contains(t.end, eps) &&
                    !t.contains(s.start, eps) && !t.contains(s.end, eps) && s.crossing(t, eps) == null) {
                    "Контур пересекает или касается сам себя"
                }
            }
        }
        val area = signedArea2(vertices)
        require(area.isFinite() && abs(area) > eps * edges.sumOf { it.length }) {
            "Контур должен иметь ненулевую площадь"
        }
        return if (area > 0.0) vertices else vertices.asReversed()
    }

    private fun signedArea2(polygon: List<Vec2>): Double {
        val origin = polygon.first()
        return (1 until polygon.lastIndex).sumOf { i ->
            (polygon[i] - origin).cross(polygon[i + 1] - origin)
        }
    }

    private fun inside(p: Vec2, polygon: List<Vec2>): Boolean {
        var inside = false
        for (i in polygon.indices) {
            val a = polygon[i] - p
            val b = polygon[(i + 1) % polygon.size] - p
            if ((a.y > 0.0) != (b.y > 0.0) && a.x + (b.x - a.x) * (-a.y / (b.y - a.y)) > 0.0) {
                inside = !inside
            }
        }
        return inside
    }

    private data class Fragment(val from: Int, val to: Int)

    private class Edge(val from: Int, val to: Int, val segment: Segment) {
        val cuts = linkedSetOf(from, to)
    }

    private class Segment(val start: Vec2, val end: Vec2) {
        private val vector = end - start
        val length = vector.length()
        private val direction = vector * (1.0 / length)

        fun along(p: Vec2): Double = direction.dot(p - start)
        private fun side(p: Vec2): Double = direction.cross(p - start)

        fun contains(p: Vec2, eps: Double): Boolean =
            abs(side(p)) <= eps && along(p) in -eps..length + eps

        private fun opposite(a: Double, b: Double, eps: Double): Boolean =
            (a < -eps && b > eps) || (b < -eps && a > eps)

        fun crossing(other: Segment, eps: Double): Vec2? {
            val s0 = other.side(start)
            val s1 = other.side(end)
            if (!opposite(s0, s1, eps) || !opposite(side(other.start), side(other.end), eps)) return null
            return if (abs(s0) <= abs(s1)) start + vector * (s0 / (s0 - s1))
            else end - vector * (s1 / (s1 - s0))
        }
    }
}
