package com.lexiviewer

import android.database.sqlite.SQLiteDatabase
import java.util.Locale

data class IndexType(val id: Long, val name: String)

/** An index entry. A negative id means "this is a document id" (books without an index). */
data class IndexItem(val id: Long, val name: String, val section: String)

data class DocRef(val id: Long, val title: String)

data class Page(val title: String, val html: String, val sections: List<String>)

/** Reads one Lexicomp book database (tables: chapter, document, field, viewfield, indexitem ...). */
class BookDb(val book: Book, private val db: SQLiteDatabase) {

    companion object {
        const val FT_NAME = 14L
        const val FT_SCRIPTS = 1433L
        const val FT_CALCULATOR = 1434L
        const val FT_INCLUDES = 1452L
        const val FT_CSS = 1453L
        const val FT_TEST_SCRIPTS = 1455L
        private val HIDDEN = setOf(FT_NAME, FT_SCRIPTS, FT_INCLUDES, FT_CSS, FT_TEST_SCRIPTS)
    }

    private fun args(vararg a: Any): Array<String> = a.map { it.toString() }.toTypedArray()

    fun indexTypes(): List<IndexType> {
        val out = ArrayList<IndexType>()
        db.rawQuery(
            "SELECT t.id, t.name FROM indextype t WHERE EXISTS " +
                "(SELECT 1 FROM indexitem i WHERE i.indextype_id = t.id) ORDER BY t.id", null
        ).use { c -> while (c.moveToNext()) out.add(IndexType(c.getLong(0), c.getString(1))) }
        if (out.isEmpty()) {
            // No index: list documents chapter by chapter instead.
            db.rawQuery(
                "SELECT c.id, c.title FROM chapter c WHERE EXISTS " +
                    "(SELECT 1 FROM document d WHERE d.chapter_id = c.id) ORDER BY c.id", null
            ).use { c -> while (c.moveToNext()) out.add(IndexType(-c.getLong(0), c.getString(1))) }
        }
        return out
    }

    fun indexItems(type: IndexType): List<IndexItem> {
        val out = ArrayList<IndexItem>()
        if (type.id < 0) {
            db.rawQuery(
                "SELECT id, title FROM document WHERE chapter_id = ? ORDER BY title COLLATE NOCASE",
                args(-type.id)
            ).use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: ""
                    out.add(IndexItem(-c.getLong(0), name, sectionOf(name)))
                }
            }
        } else {
            db.rawQuery(
                "SELECT id, name, section FROM indexitem WHERE indextype_id = ? " +
                    "ORDER BY section COLLATE NOCASE, name COLLATE NOCASE",
                args(type.id)
            ).use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: ""
                    val section = c.getString(2)
                    out.add(IndexItem(c.getLong(0), name, if (section.isNullOrBlank()) sectionOf(name) else section))
                }
            }
        }
        return out
    }

    private fun sectionOf(name: String): String {
        val ch = name.trim().firstOrNull() ?: return "#"
        return if (ch.isLetter()) ch.uppercaseChar().toString() else "#"
    }

    fun documentsFor(item: IndexItem): List<DocRef> {
        if (item.id < 0) return listOf(DocRef(-item.id, item.name))
        val out = ArrayList<DocRef>()
        db.rawQuery(
            "SELECT d.id, d.title FROM indexitem_document x JOIN document d ON d.id = x.document_id " +
                "WHERE x.indexitem_id = ? ORDER BY d.title COLLATE NOCASE",
            args(item.id)
        ).use { c -> while (c.moveToNext()) out.add(DocRef(c.getLong(0), c.getString(1) ?: "")) }
        return out
    }

    /** Index search: names starting with [query] first, then names containing it. */
    fun search(query: String, limit: Int): List<IndexItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val esc = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val out = LinkedHashMap<String, IndexItem>()
        val hasIndex = db.rawQuery("SELECT 1 FROM indexitem LIMIT 1", null).use { it.moveToFirst() }
        for (pattern in listOf("$esc%", "%$esc%")) {
            if (out.size >= limit) break
            val sql = if (hasIndex)
                "SELECT id, name, section FROM indexitem WHERE name LIKE ? ESCAPE '\\' " +
                    "ORDER BY name COLLATE NOCASE LIMIT ?"
            else
                "SELECT -id, title, '' FROM document WHERE title LIKE ? ESCAPE '\\' " +
                    "ORDER BY title COLLATE NOCASE LIMIT ?"
            db.rawQuery(sql, args(pattern, limit)).use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val name = c.getString(1) ?: ""
                    val key = name.lowercase(Locale.US)
                    if (!out.containsKey(key)) out[key] = IndexItem(c.getLong(0), name, c.getString(2) ?: "")
                }
            }
        }
        return out.values.toList()
    }

    /** Resolves a number from a link to a document id (by id, then by global id). */
    fun documentIdFor(number: Long): Long? {
        db.rawQuery("SELECT id FROM document WHERE id = ?", args(number)).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        db.rawQuery("SELECT id FROM document WHERE globalid = ? LIMIT 1", args(number)).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        return null
    }

    fun documentIdForGlobal(globalId: Long): Long? =
        db.rawQuery("SELECT id FROM document WHERE globalid = ? LIMIT 1", args(globalId)).use { c ->
            if (c.moveToFirst()) c.getLong(0) else null
        }

    // ---------------------------------------------------------------- page assembly

    private var bookCss: String? = null

    /** The book's shared stylesheets (calc.db ships style.css and android.css in a "CSS" chapter). */
    private fun bookCss(): String {
        bookCss?.let { return it }
        val sb = StringBuilder()
        db.rawQuery(
            "SELECT d.title, f.content FROM field f JOIN document d ON d.id = f.document_id " +
                "JOIN chapter c ON c.id = d.chapter_id WHERE c.title = 'CSS' AND f.fieldtype_id = ? " +
                "ORDER BY d.title DESC",
            args(FT_CSS)
        ).use { c ->
            while (c.moveToNext()) {
                val title = (c.getString(0) ?: "").lowercase(Locale.US)
                if (title == "style.css" || title == "android.css") sb.append(c.getString(1)).append('\n')
            }
        }
        return sb.toString().also { bookCss = it }
    }

    private fun fieldsOf(docId: Long, types: String? = null): List<Pair<Long, String>> {
        val out = ArrayList<Pair<Long, String>>()
        val sql = "SELECT fieldtype_id, content FROM field WHERE document_id = ?" +
            (if (types != null) " AND fieldtype_id IN ($types)" else "") + " ORDER BY id"
        db.rawQuery(sql, args(docId)).use { c ->
            while (c.moveToNext()) out.add(c.getLong(0) to (c.getString(1) ?: ""))
        }
        return out
    }

    fun buildPage(docId: Long): Page? {
        var title: String? = null
        var viewId = -1L
        db.rawQuery(
            "SELECT d.title, c.view_id FROM document d LEFT JOIN chapter c ON c.id = d.chapter_id WHERE d.id = ?",
            args(docId)
        ).use { c ->
            if (c.moveToFirst()) {
                title = c.getString(0) ?: ""
                viewId = if (c.isNull(1)) -1L else c.getLong(1)
            }
        }
        val docTitle = title ?: return null
        val fields = fieldsOf(docId)

        // Section order and labels come from the document's view.
        val order = ArrayList<Pair<Long, String>>()
        db.rawQuery(
            "SELECT fieldtype_id, label FROM viewfield WHERE view_id = ? ORDER BY sequence", args(viewId)
        ).use { c -> while (c.moveToNext()) order.add(c.getLong(0) to (c.getString(1) ?: "")) }
        val present = fields.map { it.first }.toSet()
        if (order.none { it.first in present && it.first !in HIDDEN }) {
            order.clear()
            db.rawQuery(
                "SELECT fieldtype_id, label, MIN(sequence) AS s FROM viewfield GROUP BY fieldtype_id ORDER BY s",
                null
            ).use { c -> while (c.moveToNext()) order.add(c.getLong(0) to (c.getString(1) ?: "")) }
            val known = order.map { it.first }.toSet()
            fields.map { it.first }.distinct().filter { it !in known }.forEach { order.add(it to "") }
        }

        // Styles and scripts: book CSS, included documents, then the document's own.
        val css = StringBuilder(bookCss())
        val scripts = ArrayList<String>()
        fields.filter { it.first == FT_INCLUDES }.forEach { (_, content) ->
            Regex("\\d+").findAll(content).forEach { m ->
                fieldsOf(m.value.toLong(), "$FT_SCRIPTS,$FT_CSS").forEach { (ft, text) ->
                    if (ft == FT_CSS) css.append(text).append('\n') else scripts.add(text)
                }
            }
        }
        fields.forEach { (ft, text) ->
            if (ft == FT_CSS) css.append(text).append('\n')
            if (ft == FT_SCRIPTS) scripts.add(text)
        }

        val nameHtml = fields.firstOrNull { it.first == FT_NAME }?.second
        val heading = nameHtml?.let { PageHtml.stripTags(it) }?.takeIf { it.isNotBlank() } ?: docTitle

        val sections = ArrayList<PageHtml.Section>()
        for ((ft, label) in order) {
            if (ft in HIDDEN) continue
            val content = fields.filter { it.first == ft }.joinToString("\n") { it.second }
            if (content.isBlank()) continue
            val bare = ft == FT_CALCULATOR || label.isBlank()
            sections.add(PageHtml.Section(if (bare) null else label, content, ft == FT_CALCULATOR))
        }

        val html = PageHtml.render(heading, css.toString(), scripts, sections)
        return Page(heading, html, sections.mapNotNull { it.label })
    }
}
