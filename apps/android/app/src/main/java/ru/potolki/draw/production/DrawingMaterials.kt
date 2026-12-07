package ru.potolki.draw.production

import ru.potolki.draw.document.*
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.objectWalls
import ru.potolki.draw.geometry.resolveObjectWall
import ru.potolki.draw.geometry.widthCm

/** Snapshot kept with the drawing. The warehouse record can subsequently change or disappear. */
data class MaterialProduct(val id: String, val category: String, val name: String, val unit: String, val article: String = "")
data class MaterialAssignment(val target: String, val product: MaterialProduct, val quantity: Double? = null)

private fun Fabric.product() = MaterialProduct(id, "fabrics", "$finish · ${rollWidthCm.toString().removeSuffix(".0")} см", "пог. м", article)
private fun CeilingProfile.product() = MaterialProduct(id, "profiles", name, "м")
internal fun MaterialCatalog.materialProducts() = (fabrics.map { it.product() } + profiles.map { it.product() } +
    items.map { MaterialProduct(it.id, it.category, it.name, it.unit, it.article) }).distinctBy { it.id }

internal fun searchMaterialProducts(products: List<MaterialProduct>, category: String, query: String, assigned: List<MaterialAssignment>): List<MaterialProduct> {
    val used = assigned.filter { it.product.category == category }.map { it.product.id }.toSet()
    val usedOnSides = assigned.filter { it.product.category == category && it.target.startsWith("wall:") }.map { it.product.id }.toSet()
    return products.filter {
        it.category == category && listOf(it.article, it.name).joinToString(" ").contains(query.trim(), ignoreCase = true)
    }.sortedWith(compareBy<MaterialProduct> {
        when {
            category in setOf("profiles", "harpoons") && it.id in usedOnSides -> 0
            category in setOf("profiles", "harpoons") && it.id in used -> 1
            else -> 2
        }
    }
        .thenBy { it.article.lowercase() }.thenBy { it.name.lowercase() })
}

internal data class MaterialTarget(
    val key: String, val title: String, val categories: List<String>,
    val lengthCm: Double? = null, val sideStart: Int? = null, val vertexIndex: Int? = null,
    val kind: DrawingObjectKind? = null, val rollAreaCm2: Double? = null,
)

private val supplies = listOf("consumables", "other")
private val edging = listOf("profiles", "harpoons", "inserts")
private val wallKit = edging + "fasteners" + supplies

private fun DrawingObjectKind.categories(): List<String> = when (this) {
    DrawingObjectKind.SPOTLIGHT, DrawingObjectKind.CHANDELIER -> listOf("lighting", "platforms", "rings")
    DrawingObjectKind.VENT -> listOf("ventilation", "platforms", "rings")
    DrawingObjectKind.PIPE -> listOf("pipes", "rings", "platforms")
    DrawingObjectKind.DOOR, DrawingObjectKind.WINDOW -> listOf("profiles", "inserts", "platforms")
    DrawingObjectKind.CORNICE -> listOf("curtains", "profiles", "platforms", "light_systems", "inserts")
    DrawingObjectKind.LIGHT_LINE, DrawingObjectKind.TRACK, DrawingObjectKind.CONTOUR_LIGHT ->
        listOf("light_systems", "profiles", "lighting", "inserts", "platforms")
    DrawingObjectKind.PROFILE -> edging
} + "fasteners" + supplies

internal fun materialTargets(
    doc: DrawingDocument, contour: DrawingContour?, ready: Boolean,
    plan: CutPlan? = null, generatedSeams: List<DrawingSeam> = emptyList(),
): List<MaterialTarget> = buildList {
    add(MaterialTarget("canvas", "Полотно потолка", listOf("fabrics") + supplies, plan?.rollLengthCm, rollAreaCm2 = plan?.rollAreaCm2))
    add(MaterialTarget("perimeter", "Весь периметр", wallKit, contour?.perimeterCm?.takeIf { ready }))
    if (contour != null && contour.closed) {
        val names = contour.constructionVertexNames
        val sides = (contour.sides.filterNot { it.from in contour.curvedEdges } + contour.curves).sortedBy { it.from }
        sides.forEach { side ->
            val label = when {
                side.from == side.to -> "Круговая кромка"
                side.from in contour.curvedEdges -> "Дуга ${names[side.from]}–${names[side.to]}"
                else -> "Сторона ${names[side.from]}–${names[side.to]}"
            }
            add(MaterialTarget("wall:${contour.id}:${side.from}", label, wallKit, side.computedCm.takeIf { ready }, sideStart = side.from))
        }
        names.forEach { (i, name) ->
            add(MaterialTarget("corner:${contour.id}:$i", "Узел $name", listOf("fasteners", "inserts", "profiles") + supplies, vertexIndex = i))
        }
    }
    val walls = contour?.objectWalls().orEmpty()
    doc.objects.forEachIndexed { index, obj ->
        val length = when (obj.kind) {
            DrawingObjectKind.SPOTLIGHT, DrawingObjectKind.CHANDELIER, DrawingObjectKind.PIPE, DrawingObjectKind.VENT -> null
            else -> obj.resolveObjectWall(walls).widthCm.takeIf { ready }
        }
        add(MaterialTarget("object:${obj.id}", "№${index + 1}", obj.kind.categories(), length, kind = obj.kind))
    }
    doc.contours.forEachIndexed { i, c ->
        val categories = if (c.isCutout) listOf("rings", "pipes", "ventilation") + wallKit else listOf("fabrics") + wallKit
        add(MaterialTarget("contour:${c.id}", "${c.name} №${i + 1}", categories, c.perimeterCm.takeIf { ready && c.closed }))
    }
    doc.levels.forEachIndexed { i, level ->
        add(MaterialTarget("level:${level.id}", "Переход уровня №${i + 1}", wallKit + "light_systems",
            level.start.dist(level.end).takeIf { ready }))
    }
    doc.euroKraabMarks.forEachIndexed { i, mark ->
        add(MaterialTarget("mark:${mark.id}", "Узел EuroKraab №${i + 1}", wallKit))
    }
    if (doc.cutSpec?.fabric == null) doc.seams.forEachIndexed { i, seam ->
        add(MaterialTarget("seam:${seam.id}", "Шов №${i + 1}", supplies, seam.start.dist(seam.end).takeIf { ready }))
    }
    if (generatedSeams.isNotEmpty()) add(MaterialTarget("welds", "Расчётные швы", supplies,
        generatedSeams.sumOf { it.start.dist(it.end) }.takeIf { ready }))
}

internal fun DrawingDocument.materialRows(): List<MaterialAssignment> {
    val spec = cutSpec ?: CutSpec()
    val technical = buildList {
        spec.fabric?.let { add(MaterialAssignment("canvas", it.product())) }
        spec.profile?.let { add(MaterialAssignment("perimeter", it.product())) }
        objects.forEach { obj ->
            if (obj.kind.acceptsProfile) obj.installationProfile()?.let { add(MaterialAssignment("object:${obj.id}", it.product())) }
        }
    }
    return spec.materials + technical.filter { entry -> spec.materials.none { it.target == entry.target && it.product.category == entry.product.category } }
}

internal fun DrawingDocument.sideProfile(index: Int): MaterialProduct? {
    return sideMaterial(index, "profiles")
}

internal fun DrawingDocument.sideMaterial(index: Int, category: String): MaterialProduct? {
    val contour = base ?: return null
    if (!contour.closed || index !in contour.vertices.indices) return null
    val key = "wall:${contour.id}:$index"
    if ("$key|$category" in cutSpec?.clearedMaterials.orEmpty()) return null
    val rows = materialRows().filter { it.product.category == category }
    return rows.firstOrNull { it.target == key }?.product ?: rows.firstOrNull { it.target == "perimeter" }?.product
}

internal fun DrawingDocument.shouldOfferPerimeterProfile(side: Int): Boolean {
    return shouldOfferPerimeterMaterial(side, "profiles")
}

internal fun DrawingDocument.shouldOfferPerimeterMaterial(side: Int, category: String): Boolean {
    val contour = base ?: return false
    val sides = materialTargets(this, contour, false).mapNotNull { it.sideStart }
    return side in sides && sides.any { it != side } && sides.filter { it != side }.all { sideMaterial(it, category) == null }
}

internal fun DrawingDocument.assignProfileToPerimeter(side: Int, product: MaterialProduct, catalog: MaterialCatalog): DrawingDocument {
    return assignMaterialToPerimeter(side, product, catalog)
}

internal fun DrawingDocument.assignMaterialToPerimeter(side: Int, product: MaterialProduct, catalog: MaterialCatalog): DrawingDocument {
    val contour = base ?: return this
    if (product.category !in setOf("profiles", "harpoons") || !shouldOfferPerimeterMaterial(side, product.category)) return this
    val target = materialTargets(this, contour, false).first { it.key == "perimeter" }
    val withoutSide = materialRows().firstOrNull { it.target == "wall:${contour.id}:$side" && it.product.category == product.category }
        ?.let { removeMaterial(it) } ?: this
    val spec = withoutSide.cutSpec ?: CutSpec()
    return withoutSide.copy(cutSpec = spec.copy(clearedMaterials = spec.clearedMaterials.filterNot { it.endsWith("|${product.category}") }.toSet()))
        .assignMaterial(target, product, catalog)
}

internal fun DrawingDocument.clearSideMaterial(side: Int, category: String): DrawingDocument {
    val contour = base ?: return this
    if (category !in setOf("profiles", "harpoons") || sideMaterial(side, category) == null) return this
    val key = "wall:${contour.id}:$side"
    val local = materialRows().firstOrNull { it.target == key && it.product.category == category }
    val removed = local?.let { removeMaterial(it) } ?: this
    val spec = removed.cutSpec ?: CutSpec()
    val inherited = removed.materialRows().any { it.target == "perimeter" && it.product.category == category }
    return if (inherited) removed.copy(cutSpec = spec.copy(clearedMaterials = spec.clearedMaterials + "$key|$category")) else removed
}

private fun MaterialTarget.exclusive(category: String) = category == "fabrics" ||
    (category in edging && (key == "perimeter" || sideStart != null)) ||
    (category == "profiles" && kind?.acceptsProfile == true)

internal fun DrawingDocument.assignMaterial(target: MaterialTarget, product: MaterialProduct, catalog: MaterialCatalog): DrawingDocument {
    if (product.category !in target.categories) return this
    val spec = cutSpec ?: CutSpec()
    val rows = spec.materials.filterNot { it.target == target.key && target.exclusive(product.category) && it.product.category == product.category && it.product.id != product.id }
    val selected = rows.find { it.target == target.key && it.product.id == product.id }
    val next = if (selected == null) rows + MaterialAssignment(target.key, product) else rows.map {
        if (it != selected) it else selected.copy(product = product, quantity = selected.quantity.takeIf { selected.product.unit == product.unit })
    }
    var changed = spec.copy(materials = next, clearedMaterials = spec.clearedMaterials - "${target.key}|${product.category}")
    if (target.key == "canvas" && product.category == "fabrics") {
        val fabric = catalog.fabrics.find { it.id == product.id && it.valid }
        changed = changed.copy(fabric = fabric, manual = spec.manual.takeIf { fabric == spec.fabric })
    }
    val profile = catalog.profiles.find { it.id == product.id && it.valid }
    if (target.key == "perimeter" && product.category == "profiles") changed = changed.copy(profile = profile)
    val result = copy(cutSpec = changed)
    return if (target.kind?.acceptsProfile == true && product.category == "profiles") result.withNodeProfile(target.key, profile) else result
}

private fun DrawingDocument.withNodeProfile(key: String, profile: CeilingProfile?) = copy(objects = objects.map { obj ->
    if (key != "object:${obj.id}") obj else {
        val attributes = obj.attributes - ProfileAtNode
        obj.copy(attributes = if (profile == null) attributes else attributes + (ProfileAtNode to profile.toJson().toString()))
    }
})

internal fun DrawingDocument.removeMaterial(row: MaterialAssignment): DrawingDocument {
    val spec = cutSpec ?: CutSpec()
    var changed = spec.copy(materials = spec.materials.filterNot { it.target == row.target && it.product.id == row.product.id })
    if (row.target == "canvas" && row.product.category == "fabrics") changed = changed.copy(fabric = null, manual = null)
    if (row.target == "perimeter" && row.product.category == "profiles") changed = changed.copy(profile = null)
    val result = copy(cutSpec = changed)
    return if (row.product.category == "profiles" && objects.any { "object:${it.id}" == row.target && it.kind.acceptsProfile })
        result.withNodeProfile(row.target, null) else result
}

internal fun DrawingDocument.withMaterialQuantity(row: MaterialAssignment, value: Double?): DrawingDocument {
    val spec = cutSpec ?: CutSpec()
    if (value != null && !validMaterialQuantity(row.product.unit, value)) return this
    val rows = spec.materials.filterNot { it.target == row.target && it.product.id == row.product.id }
    return copy(cutSpec = spec.copy(materials = rows + row.copy(quantity = value)))
}

internal fun validMaterialQuantity(unit: String, value: Double): Boolean = value.isFinite() && value > 0 &&
    (unit.trim().trimEnd('.').lowercase() != "шт" || value % 1.0 == 0.0)

internal fun DrawingDocument.addMaterialObjectCopies(sourceId: String?, copies: List<DrawingObject>): DrawingDocument {
    val result = copy(objects = objects + copies)
    val spec = cutSpec ?: return result
    val kit = spec.materials.filter { it.target == "object:$sourceId" }
    if (kit.isEmpty()) return result
    val added = copies.flatMap { obj ->
        kit.filter { it.product.category in obj.kind.categories() }.map { it.copy(target = "object:${obj.id}") }
    }
    return result.copy(cutSpec = spec.copy(materials = spec.materials + added))
}

internal fun DrawingDocument.repeatMaterialKit(source: MaterialTarget, targets: List<MaterialTarget>): DrawingDocument {
    val kind = source.kind ?: return this
    val kit = materialRows().filter { it.target == source.key }
    val sourceProfile = objects.find { "object:${it.id}" == source.key }?.installationProfile()
    // Apply the original snapshot even after a catalog change.
    val snapshot = MaterialCatalog(profiles = listOfNotNull(sourceProfile))
    var changed = this
    for (target in targets.filter { it.kind == kind && it.key != source.key }) {
        val existing = changed.materialRows().filter { it.target == target.key }
        for (row in kit.filter { entry -> existing.none { it.product.id == entry.product.id } }) {
            changed = changed.assignMaterial(target, row.product, snapshot)
            if (row.quantity != null) changed = changed.withMaterialQuantity(row.copy(target = target.key), row.quantity)
        }
    }
    return changed
}

internal fun materialQuantity(row: MaterialAssignment, target: MaterialTarget, targets: List<MaterialTarget>, rows: List<MaterialAssignment>, cleared: Set<String> = emptySet()): Double? {
    row.quantity?.let { return it }
    val category = row.product.category
    val unit = row.product.unit.lowercase().replace(" ", "").trimEnd('.')
    if (category == "fabrics") {
        if (target.key != "canvas") return null
        return when (unit) {
            "м", "пог.м", "п.м" -> target.lengthCm?.div(100)
            "м²", "м2" -> target.rollAreaCm2?.div(10_000)
            else -> null
        }
    }
    if (unit == "шт" && target.kind != null && category in setOf("lighting", "platforms", "rings", "pipes", "ventilation") &&
        target.kind in setOf(DrawingObjectKind.SPOTLIGHT, DrawingObjectKind.CHANDELIER, DrawingObjectKind.VENT, DrawingObjectKind.PIPE)) return 1.0
    if (unit !in setOf("м", "пог.м", "п.м") || category !in edging + listOf("curtains", "light_systems") &&
        !target.key.startsWith("seam:") && target.key != "welds") return null
    val length = target.lengthCm ?: return null
    val overrides = if (target.key == "perimeter" && category in edging) targets.filter { wall ->
        wall.sideStart != null && (rows.any { it.target == wall.key && it.product.category == category } || "${wall.key}|$category" in cleared)
    }.sumOf { it.lengthCm ?: 0.0 } else 0.0
    return (length - overrides).coerceAtLeast(0.0) / 100
}

/** A changed vertex number may refer to a different physical wall after inserting a corner. */
private fun DrawingContour.wallSamples(index: Int): List<Vec2> {
    val samples = mutableListOf(vertices[index])
    var i = index
    do {
        i = (i + 1) % vertices.size
        samples.add(vertices[i])
    } while (index in curvedEdges && i in curvedEdges && i != index)
    return samples
}

/** Keep old drawings and edits made via the cutting/installation panel in sync with catalog snapshots. */
internal fun DrawingDocument.pruneMaterialAssignments(previous: DrawingDocument): DrawingDocument {
    val spec = cutSpec ?: return this
    if (spec.materials.isEmpty() && spec.clearedMaterials.isEmpty()) return this
    val before = previous.cutSpec
    val old = previous.base
    val topologyChanged = old?.id != base?.id || old?.vertices?.size != base?.vertices?.size ||
        old?.curvedEdges != base?.curvedEdges || old?.closed != base?.closed ||
        (old != null && base != null && old.vertices != base.vertices &&
            old.vertices.withIndex().any { (i, p) -> base.vertices.indexOf(p).let { it >= 0 && it != i } })
    val targets = materialTargets(this, base, false).associateBy { it.key }
    val form = if (old?.id != base?.id) (formHistory.lastOrNull()?.takeIf { it.before.id == old?.id && it.after.id == base?.id }
        ?: previous.formHistory.lastOrNull()?.takeIf { it.after.id == old?.id && it.before.id == base?.id }) else null
    fun remapGeometry(key: String): String? {
        if (!topologyChanged) return key
        if (base == null || old == null || old.id != base.id && form == null) return null
        val index = key.substringAfterLast(':').toIntOrNull()?.takeIf { it in old.vertices.indices } ?: return null
        val mapped = if (form?.name == "Сдвиг стены") index else {
            val found = base.vertices.indexOf(old.vertices[index])
            if (found < 0 || key.startsWith("wall:") && old.wallSamples(index) != base.wallSamples(found)) return null
            found
        }
        return key.substringBefore(':') + ":" + base.id + ":" + mapped
    }
    val cleaned = spec.materials.mapNotNull { row ->
        val key = row.target
        val geometryKey = key.startsWith("wall:") || key.startsWith("corner:")
        val remapped = if (geometryKey && topologyChanged) {
            row.copy(target = remapGeometry(key) ?: return@mapNotNull null)
        } else row
        val target = targets[remapped.target]
        val dormantSeam = key == "welds" && base != null || key.startsWith("seam:") && seams.any { "seam:${it.id}" == key }
        if (!dormantSeam && row.product.category !in target?.categories.orEmpty()) return@mapNotNull null
        val oldRow = before?.materials?.contains(row) == true
        val node = objects.find { "object:${it.id}" == key }
        if (oldRow) {
            val technical = when {
                key == "canvas" && row.product.category == "fabrics" && before?.fabric != spec.fabric -> spec.fabric?.product()
                key == "perimeter" && row.product.category == "profiles" && before?.profile != spec.profile -> spec.profile?.product()
                node?.kind?.acceptsProfile == true && row.product.category == "profiles" &&
                    previous.objects.find { it.id == node.id }?.attributes?.get(ProfileAtNode) != node.attributes[ProfileAtNode] ->
                    node.installationProfile()?.product()
                else -> return@mapNotNull remapped
            }
            return@mapNotNull if (technical?.id == row.product.id)
                remapped.copy(product = technical, quantity = row.quantity.takeIf { row.product.unit == technical.unit }) else null
        }
        remapped
    }
    val cleared = spec.clearedMaterials.mapNotNull { entry ->
        val key = entry.substringBefore('|')
        val category = entry.substringAfter('|', "")
        val mapped = remapGeometry(key) ?: return@mapNotNull null
        if (category in targets[mapped]?.categories.orEmpty()) "$mapped|$category" else null
    }.toSet()
    return if (cleaned == spec.materials && cleared == spec.clearedMaterials) this
        else copy(cutSpec = spec.copy(materials = cleaned, clearedMaterials = cleared))
}
