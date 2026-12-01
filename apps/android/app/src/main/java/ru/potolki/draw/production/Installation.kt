package ru.potolki.draw.production

import org.json.JSONObject
import ru.potolki.draw.document.DrawingObject
import ru.potolki.draw.document.DrawingObjectKind
import ru.potolki.draw.geometry.depthCm
import ru.potolki.draw.geometry.isWallOpening

internal const val BackingConfirmed = "backingConfirmed"
internal const val OpeningClearance = "openingClearanceCm"
internal const val MountDrop = "mountDropCm"
internal const val NicheRequiredDepth = "nicheRequiredDepthCm"
internal const val ProfileAtNode = "installationProfile"
internal const val GapAtNode = "installationGapCm"

internal val DrawingObjectKind.requiresBacking: Boolean
    get() = this == DrawingObjectKind.SPOTLIGHT || this == DrawingObjectKind.CHANDELIER ||
        this == DrawingObjectKind.TRACK || this == DrawingObjectKind.LIGHT_LINE || this == DrawingObjectKind.CONTOUR_LIGHT

internal val DrawingObjectKind.acceptsProfile: Boolean
    get() = this == DrawingObjectKind.PROFILE || this == DrawingObjectKind.CORNICE ||
        this == DrawingObjectKind.CONTOUR_LIGHT || this == DrawingObjectKind.LIGHT_LINE

internal val installationAttributes = setOf(BackingConfirmed, OpeningClearance, MountDrop, NicheRequiredDepth, ProfileAtNode, GapAtNode)

internal data class InstallationIssue(val message: String, val objectId: String? = null, val contour: Boolean = false)

internal fun DrawingObject.installationNumber(key: String): Double? =
    attributes[key]?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }

internal fun DrawingObject.installationProfile(): CeilingProfile? =
    attributes[ProfileAtNode]?.let { raw -> runCatching { JSONObject(raw).toProfile() }.getOrNull()?.takeIf { it.valid } }

internal fun installationIssues(spec: CutSpec, levelHeights: List<Double>, objects: List<DrawingObject>): List<InstallationIssue> =
    buildList {
        val profile = spec.profile?.takeIf { it.valid }
        val drop = spec.dropCm?.takeIf { it.isFinite() && it >= 0 }
        if (profile == null) add(InstallationIssue("Выберите профиль"))
        if (drop == null) add(InstallationIssue("Укажите общий опуск потолка"))
        if (profile != null) checkProfile(profile, drop, spec.gapCm)
        objects.forEach { item ->
            item.installationProfile()?.let { own ->
                val localDrop = item.installationNumber(MountDrop) ?: drop.takeIf { levelHeights.isEmpty() }
                if (localDrop == null) add(InstallationIssue("Укажите опуск для этого профиля", item.id))
                checkProfile(own, localDrop, item.installationNumber(GapAtNode), item.id)
            }
            if (item.kind.requiresBacking && item.attributes[BackingConfirmed] != "true") {
                add(InstallationIssue("Подтвердите закладную", item.id))
            }
            if (item.kind.isWallOpening) {
                val assignedDrop = item.installationNumber(MountDrop)
                val openingDrop = assignedDrop ?: drop.takeIf { levelHeights.isEmpty() }
                val clearance = item.installationNumber(OpeningClearance)
                when {
                    clearance == null -> add(InstallationIssue("Укажите расстояние от перекрытия до верха проёма", item.id))
                    openingDrop == null && levelHeights.isNotEmpty() -> add(InstallationIssue("Укажите опуск потолка у проёма", item.id))
                    openingDrop != null && openingDrop >= clearance -> add(InstallationIssue("Потолок пересекает верх проёма", item.id))
                }
            }
            if (item.kind == DrawingObjectKind.CORNICE) {
                val minimum = item.installationNumber(NicheRequiredDepth)
                when {
                    minimum == null -> add(InstallationIssue("Укажите требуемую глубину ниши", item.id))
                    item.depthCm < minimum -> add(InstallationIssue("Глубина ниши меньше требуемой", item.id))
                }
            }
        }
    }

private fun MutableList<InstallationIssue>.checkProfile(
    profile: CeilingProfile, drop: Double?, gap: Double?, objectId: String? = null,
) {
    if (drop != null && drop < profile.minimumDropCm) {
        add(InstallationIssue("Увеличьте опуск до минимального для выбранного профиля", objectId))
    }
    val minimum = profile.minimumGapCm
    val maximum = profile.maximumGapCm
    if (minimum != null && maximum != null && (gap == null || gap !in minimum..maximum)) {
        add(InstallationIssue("Укажите зазор в пределах допуска профиля", objectId))
    }
}
