package ru.potolki.draw.document

import org.json.JSONObject

/** The envelope distinguishes a portable archive from legacy preferences and recovery data. */
internal object ProjectArchive {
    fun encode(project: Project): String = JSONObject()
        .put("format", "apriori-orders")
        .put("version", 1)
        .put("project", JSONObject(ProjectJson.encode(project)))
        .toString()

    fun decode(raw: String): Project {
        val root = JSONObject(raw)
        require(root.getString("format") == "apriori-orders" && root.getInt("version") == 1) {
            "Неизвестный формат или версия архива"
        }
        return decodeCompleteProject(root.getJSONObject("project").toString(), assignMissingNumbers = false)
    }

    fun merge(local: Project, incoming: Project, replaceMatches: Boolean): Project {
        val orders = local.orders.associateByTo(linkedMapOf()) { it.id }
        incoming.orders.forEach { if (replaceMatches || it.id !in orders) orders[it.id] = it }
        val clients = local.clients.clients.associateByTo(linkedMapOf()) { it.id }
        incoming.clients.clients.forEach { if (replaceMatches || it.id !in clients) clients[it.id] = it }
        val merged = local.copy(orders = orders.values.toList(), clients = ClientDirectory(clients.values.toList()))
        val ceilings = merged.orders.flatMap { it.ceilings }.map { it.id }
        require(ceilings.distinct().size == ceilings.size) { "Один потолок указан в разных заказах" }
        return merged
    }
}

internal fun decodeCompleteProject(raw: String, assignMissingNumbers: Boolean = true): Project {
    val root = JSONObject(raw)
    val project = ProjectJson.decode(raw, assignMissingNumbers)
    val orders = root.getJSONArray("orders")
    require(project.orders.size == orders.length())
    project.orders.forEachIndexed { index, order ->
        require(order.ceilings.size == orders.getJSONObject(index).getJSONArray("ceilings").length())
    }
    require(project.clients.clients.size == (root.optJSONArray("clients")?.length() ?: 0))
    val identifiers = listOf(project.orders.map { it.id }, project.clients.clients.map { it.id },
        project.orders.flatMap { it.ceilings }.map { it.id })
    require(identifiers.all { ids -> ids.all { it.isNotBlank() } && ids.distinct().size == ids.size })
    return project
}

internal fun readLegacyProject(primary: String?, backup: String?): Pair<Project, Boolean>? {
    for ((raw, fromBackup) in listOf(primary to false, backup to true)) {
        if (raw != null) runCatching { decodeCompleteProject(raw) }.getOrNull()?.let { return it to fromBackup }
    }
    return null
}
