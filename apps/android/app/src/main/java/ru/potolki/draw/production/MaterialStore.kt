package ru.potolki.draw.production

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import ru.potolki.draw.document.db.AppDatabase
import ru.potolki.draw.document.db.MetaEntity

internal data class CatalogItem(val id: String, val category: String, val name: String, val article: String = "", val unit: String = "шт.", val description: String = "")

internal data class MaterialCatalog(val fabrics: List<Fabric> = emptyList(), val profiles: List<CeilingProfile> = emptyList(), val items: List<CatalogItem> = emptyList(), val details: Map<String, Map<String, String>> = emptyMap())

internal class MaterialStore(context: Context) {
    private val database = AppDatabase.get(context)
    private val dao = database.metaDao()

    fun load(): MaterialCatalog = runBlocking(Dispatchers.IO) {
        database.runInTransaction<MaterialCatalog> {
            val json = dao.get(KEY)?.let(::JSONObject) ?: JSONObject()
            val catalog = catalogFromJson(json)
            val seeded = if (json.optBoolean(STARTER_PRODUCTS_ADDED)) catalog else catalog.withStarterProducts()
            if (json.optBoolean(DEMO_EXCHANGE_MARKED)) seeded
            else seeded.withDemoExchangeMarks().also(::writeCatalog)
        }
    }

    fun save(catalog: MaterialCatalog): MaterialCatalog = runBlocking(Dispatchers.IO) {
        database.runInTransaction<MaterialCatalog> {
            val previous = dao.get(KEY)?.let { catalogFromJson(JSONObject(it)) } ?: MaterialCatalog()
            catalog.preservingExchangeValuesFrom(previous).also(::writeCatalog)
        }
    }

    private fun writeCatalog(catalog: MaterialCatalog) {
        val payload = catalogToJson(catalog).put(STARTER_PRODUCTS_ADDED, true).put(DEMO_EXCHANGE_MARKED, true)
        dao.put(MetaEntity(KEY, payload.toString()))
    }

    companion object {
        internal const val KEY = "materials_catalog_v1"
        private const val STARTER_PRODUCTS_ADDED = "starter_products_v1_added"
        private const val DEMO_EXCHANGE_MARKED = "demo_exchange_v1_marked"
    }
}

internal fun catalogFromJson(json: JSONObject): MaterialCatalog = MaterialCatalog(
    json.optJSONArray("fabrics").readObjects { it.toFabric() },
    json.optJSONArray("profiles").readObjects { it.toProfile() },
    json.optJSONArray("items").readObjects { CatalogItem(it.getString("id"), it.getString("category"), it.getString("name"), it.optString("article", ""), it.optString("unit", "шт."), it.optString("description", "")) },
    json.optJSONObject("details")?.let { all -> all.keys().asSequence().associateWith { id ->
        val fields = all.getJSONObject(id)
        fields.keys().asSequence().associateWith { key -> fields.optString(key, "") }
    } } ?: emptyMap(),
)

internal fun catalogToJson(catalog: MaterialCatalog): JSONObject = JSONObject()
    .put("fabrics", JSONArray(catalog.fabrics.map { it.toJson() }))
    .put("profiles", JSONArray(catalog.profiles.map { it.toJson() }))
    .put("items", JSONArray(catalog.items.map { JSONObject().put("id", it.id).put("category", it.category).put("name", it.name).put("article", it.article).put("unit", it.unit).put("description", it.description) }))
    .put("details", JSONObject().apply { catalog.details.forEach { (id, fields) -> put(id, JSONObject(fields)) } })

internal fun CutSpec.toJson(): JSONObject = JSONObject()
    .put("clearedMaterials", JSONArray(clearedMaterials.toList()))
    .put("materials", JSONArray(materials.map { row ->
        JSONObject().put("target", row.target).put("id", row.product.id)
            .put("category", row.product.category).put("name", row.product.name)
            .put("unit", row.product.unit).put("article", row.product.article).put("quantity", row.quantity)
    }))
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
    clearedMaterials = optJSONArray("clearedMaterials")?.let { array -> (0 until array.length()).map { array.getString(it) }.toSet() } ?: emptySet(),
    materials = optJSONArray("materials").readObjects { row ->
        MaterialAssignment(row.getString("target"), MaterialProduct(row.getString("id"), row.getString("category"),
            row.getString("name"), row.getString("unit"), row.optString("article")),
            row.optDouble("quantity").takeIf { it.isFinite() && it > 0 })
    },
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
