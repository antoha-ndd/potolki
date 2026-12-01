package ru.potolki.draw.production

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import ru.potolki.draw.document.db.AppDatabase
import ru.potolki.draw.document.db.MetaEntity

internal data class MaterialCatalog(val fabrics: List<Fabric> = emptyList(), val profiles: List<CeilingProfile> = emptyList())

internal class MaterialStore(context: Context) {
    private val dao = AppDatabase.get(context).metaDao()

    fun load(): MaterialCatalog = runBlocking(Dispatchers.IO) {
        val json = dao.get(KEY)?.let(::JSONObject) ?: return@runBlocking MaterialCatalog()
        MaterialCatalog(
            json.optJSONArray("fabrics").readObjects { it.toFabric() },
            json.optJSONArray("profiles").readObjects { it.toProfile() },
        )
    }

    fun save(catalog: MaterialCatalog) = runBlocking(Dispatchers.IO) {
        val payload = JSONObject()
            .put("fabrics", JSONArray(catalog.fabrics.map { it.toJson() }))
            .put("profiles", JSONArray(catalog.profiles.map { it.toJson() }))
        dao.put(MetaEntity(KEY, payload.toString()))
    }

    private companion object {
        const val KEY = "materials_catalog_v1"
    }
}

internal fun CutSpec.toJson(): JSONObject = JSONObject()
    .put("fabric", fabric?.toJson())
    .put("profile", profile?.toJson())
    .put("alongAllowance", alongAllowanceCm)
    .put("acrossAllowance", acrossAllowanceCm)
    .put("drop", dropCm)
    .put("gap", gapCm)
    .put("manual", manual?.let {
        JSONObject().put("direction", it.directionDeg).put("offsets", JSONArray(it.offsetsCm))
    })

internal fun JSONObject.toCutSpec(): CutSpec = CutSpec(
    fabric = optJSONObject("fabric")?.toFabric(),
    profile = optJSONObject("profile")?.toProfile(),
    alongAllowanceCm = optDouble("alongAllowance", 0.0),
    acrossAllowanceCm = optDouble("acrossAllowance", 0.0),
    dropCm = optDouble("drop").takeIf { it.isFinite() },
    gapCm = optDouble("gap").takeIf { it.isFinite() },
    manual = optJSONObject("manual")?.let { manual ->
        val offsets = manual.getJSONArray("offsets")
        ManualSeams(manual.getDouble("direction"), List(offsets.length()) { offsets.getDouble(it) })
    },
)

private fun Fabric.toJson(): JSONObject = JSONObject()
    .put("id", id).put("article", article).put("finish", finish)
    .put("roll", rollWidthCm).put("stretched", stretchedWidthCm)
    .put("shrinkAlong", shrinkAlongPercent).put("shrinkAcross", shrinkAcrossPercent)

private fun JSONObject.toFabric(): Fabric = Fabric(
    getString("id"), getString("article"), getString("finish"), getDouble("roll"), getDouble("stretched"),
    getDouble("shrinkAlong"), getDouble("shrinkAcross"),
)

internal fun CeilingProfile.toJson(): JSONObject = JSONObject().put("id", id).put("name", name)
    .put("drop", minimumDropCm).put("minGap", minimumGapCm).put("maxGap", maximumGapCm)

internal fun JSONObject.toProfile(): CeilingProfile = CeilingProfile(
    getString("id"), getString("name"), getDouble("drop"),
    optDouble("minGap").takeIf { it.isFinite() }, optDouble("maxGap").takeIf { it.isFinite() },
)

private fun <T> JSONArray?.readObjects(read: (JSONObject) -> T): List<T> =
    if (this == null) emptyList() else List(length()) { read(getJSONObject(it)) }
