package ru.potolki.draw.document

import android.content.Context
import org.json.JSONObject

/** A recovery draft is kept separately from the explicitly saved drawing. */
internal class DrawingDrafts(context: Context) {
    private val files = context.getSharedPreferences("ceiling_drafts", Context.MODE_PRIVATE)

    fun read(base: DrawingDocument): DrawingDocument? = runCatching {
        val raw = files.getString(base.id, null) ?: return null
        with(DrawingLibraryJson) {
            val entry = JSONObject(raw)
            if (entry.getJSONObject("base").toDrawing() == base)
                entry.getJSONObject("draft").toDrawing().takeIf { it.id == base.id && it != base }
            else null
        }
    }.getOrNull()

    fun write(base: DrawingDocument, draft: DrawingDocument) {
        if (base == draft) { discard(base.id); return }
        put(base.id, encode(base, draft))
    }

    fun encode(base: DrawingDocument, draft: DrawingDocument): String = with(DrawingLibraryJson) {
        JSONObject().put("base", base.toJson()).put("draft", draft.toJson()).toString()
    }

    fun put(id: String, data: String) { files.edit().putString(id, data).apply() }

    fun discard(id: String) { files.edit().remove(id).apply() }
}
