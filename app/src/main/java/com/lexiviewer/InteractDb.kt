package com.lexiviewer

import android.database.sqlite.SQLiteDatabase

/**
 * Reads interact.db (Lexi-Interact). Interactions ("monographs") are stored between two categories
 * (a single drug or a class such as Beta-Blockers); category_generic_xref maps drugs to categories,
 * and the exception tables list drugs or brands an interaction does not apply to.
 */
class InteractDb(val book: Book, private val db: SQLiteDatabase) {

    /** A drug in the picker: a generic (brandId null) or a brand of that generic. */
    data class Drug(val genericId: Long, val brandId: Long?, val name: String, val generic: String)

    data class Hit(val monographId: Long, val risk: Int, val title: String, val summary: String)

    companion object {
        private val RISK_LETTER = mapOf(1 to "A", 2 to "B", 3 to "C", 4 to "D", 5 to "X")
        private val RISK_TEXT = mapOf(
            1 to "No known interaction",
            2 to "No action needed",
            3 to "Monitor therapy",
            4 to "Consider therapy modification",
            5 to "Avoid combination",
        )
        private val RISK_COLOR = mapOf(
            1 to 0xFF2E7D32.toInt(), 2 to 0xFF689F38.toInt(), 3 to 0xFFF9A825.toInt(),
            4 to 0xFFEF6C00.toInt(), 5 to 0xFFC62828.toInt(),
        )

        fun riskLetter(risk: Int) = RISK_LETTER[risk] ?: "?"
        fun riskText(risk: Int) = RISK_TEXT[risk] ?: ""
        fun riskColor(risk: Int) = RISK_COLOR[risk] ?: 0xFF6B7280.toInt()
        private fun cssColor(risk: Int) = String.format("#%06X", riskColor(risk) and 0xFFFFFF)
    }

    private fun args(vararg a: Any): Array<String> = a.map { it.toString() }.toTypedArray()

    // ------------------------------------------------------------------ drug picker

    fun searchDrugs(query: String, limit: Int): List<Drug> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val esc = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val out = LinkedHashMap<String, Drug>()
        for (pattern in listOf("$esc%", "%$esc%")) {
            if (out.size >= limit) break
            db.rawQuery(
                "SELECT i.id, i.brand_id, i.name, g.name FROM item i LEFT JOIN generic g ON g.id = i.id " +
                    "WHERE i.name LIKE ? ESCAPE '\\' ORDER BY i.name COLLATE NOCASE LIMIT ?",
                args(pattern, limit)
            ).use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val d = Drug(
                        c.getLong(0), if (c.isNull(1)) null else c.getLong(1),
                        c.getString(2) ?: "", c.getString(3) ?: ""
                    )
                    out.putIfAbsent("${d.genericId}/${d.brandId}", d)
                }
            }
        }
        return out.values.toList()
    }

    // ------------------------------------------------------------------ interactions

    private val catCache = HashMap<Long, List<Long>>()
    private val catNames = HashMap<Long, String>()

    private fun categories(genericId: Long): List<Long> = catCache.getOrPut(genericId) {
        val out = ArrayList<Long>()
        db.rawQuery("SELECT category_id FROM category_generic_xref WHERE generic_id = ?", args(genericId))
            .use { c -> while (c.moveToNext()) out.add(c.getLong(0)) }
        out
    }

    private fun categoryName(id: Long): String = catNames.getOrPut(id) {
        db.rawQuery("SELECT name FROM category WHERE id = ?", args(id)).use { c ->
            if (c.moveToFirst()) c.getString(0) ?: "" else ""
        }
    }

    /** True if the interaction does not apply to [drug] when it matched through category [cat]. */
    private fun excluded(monographId: Long, cat: Long, drug: Drug): Boolean {
        db.rawQuery(
            "SELECT 1 FROM monograph_generic_exception_xref WHERE monograph_id = ? AND generic_id = ? " +
                "AND (category_id = ? OR category_id IS NULL) LIMIT 1",
            args(monographId, drug.genericId, cat)
        ).use { if (it.moveToFirst()) return true }
        if (drug.brandId != null) {
            db.rawQuery(
                "SELECT 1 FROM monograph_brand_exception_xref WHERE monograph_id = ? AND brand_id = ? LIMIT 1",
                args(monographId, drug.brandId)
            ).use { if (it.moveToFirst()) return true }
        }
        return false
    }

    private fun inList(ids: List<Long>) = ids.joinToString(",")

    /** Interactions between every pair of [drugs], highest risk first. */
    fun interactions(drugs: List<Drug>): List<Hit> {
        val hits = LinkedHashMap<Long, Hit>()
        for (i in drugs.indices) for (j in drugs.indices) {
            if (i == j) continue
            val obj = drugs[i]
            val pre = drugs[j]
            if (obj.genericId == pre.genericId) continue
            val oc = categories(obj.genericId)
            val pc = categories(pre.genericId)
            if (oc.isEmpty() || pc.isEmpty()) continue
            db.rawQuery(
                "SELECT id, risk, object_id, precipitant_id, summary FROM monograph " +
                    "WHERE object_id IN (${inList(oc)}) AND precipitant_id IN (${inList(pc)})", null
            ).use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    if (hits.containsKey(id)) continue
                    if (excluded(id, c.getLong(2), obj) || excluded(id, c.getLong(3), pre)) continue
                    hits[id] = Hit(id, c.getInt(1), "${obj.name} / ${pre.name}", c.getString(4) ?: "")
                }
            }
        }
        return hits.values.sortedWith(compareByDescending<Hit> { it.risk }.thenBy { it.title.lowercase() })
    }

    /** Every interaction listed for one drug, highest risk first. */
    fun interactionsFor(drug: Drug): List<Hit> {
        val cats = categories(drug.genericId)
        if (cats.isEmpty()) return emptyList()
        val hits = ArrayList<Hit>()
        val list = inList(cats)
        db.rawQuery(
            "SELECT id, risk, object_id, precipitant_id, summary FROM monograph " +
                "WHERE object_id IN ($list) OR precipitant_id IN ($list)", null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val objId = c.getLong(2)
                val preId = c.getLong(3)
                val drugIsObject = objId in cats
                val mine = if (drugIsObject) objId else preId
                if (excluded(id, mine, drug)) continue
                val other = categoryName(if (drugIsObject) preId else objId)
                hits.add(Hit(id, c.getInt(1), other, c.getString(4) ?: ""))
            }
        }
        return hits.sortedWith(compareByDescending<Hit> { it.risk }.thenBy { it.title.lowercase() })
    }

    // ------------------------------------------------------------------ monograph page

    private fun lookup(table: String, column: String, id: Long?): String {
        if (id == null) return ""
        return db.rawQuery("SELECT $column FROM $table WHERE id = ?", args(id)).use { c ->
            if (c.moveToFirst()) c.getString(0) ?: "" else ""
        }
    }

    private fun members(categoryId: Long): List<Pair<String, Long?>> {
        val out = ArrayList<Pair<String, Long?>>()
        db.rawQuery(
            "SELECT g.name, g.global_id FROM category_generic_xref x JOIN generic g ON g.id = x.generic_id " +
                "WHERE x.category_id = ? ORDER BY g.name COLLATE NOCASE", args(categoryId)
        ).use { c -> while (c.moveToNext()) out.add((c.getString(0) ?: "") to (if (c.isNull(1)) null else c.getLong(1))) }
        return out
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    /** Drug names link to their monographs in the other books (shared global ids). */
    private fun memberList(list: List<Pair<String, Long?>>): String =
        "<ul>" + list.joinToString("") { (name, gid) ->
            if (gid != null) "<li><a href=\"lexi-global:$gid\">${esc(name)}</a></li>" else "<li>${esc(name)}</li>"
        } + "</ul>"

    fun buildPage(monographId: Long): Page? {
        var risk = 0
        var objId = 0L
        var preId = 0L
        var severity: Long? = null
        var onset: Long? = null
        var reliability: Long? = null
        val text = HashMap<String, String>()
        var found = false
        db.rawQuery(
            "SELECT risk, object_id, precipitant_id, summary, severity_id, onset_id, reliability_id, " +
                "management, discussion, footnotes, dependencies FROM monograph WHERE id = ?",
            args(monographId)
        ).use { c ->
            if (c.moveToFirst()) {
                found = true
                risk = c.getInt(0)
                objId = c.getLong(1)
                preId = c.getLong(2)
                text["summary"] = c.getString(3) ?: ""
                severity = if (c.isNull(4)) null else c.getLong(4)
                onset = if (c.isNull(5)) null else c.getLong(5)
                reliability = if (c.isNull(6)) null else c.getLong(6)
                text["management"] = c.getString(7) ?: ""
                text["discussion"] = c.getString(8) ?: ""
                text["footnotes"] = c.getString(9) ?: ""
                text["dependencies"] = c.getString(10) ?: ""
            }
        }
        if (!found) return null

        val objName = categoryName(objId)
        val preName = categoryName(preId)
        val title = "$objName / $preName"

        val exceptions = ArrayList<String>()
        db.rawQuery(
            "SELECT DISTINCT g.name FROM monograph_generic_exception_xref x JOIN generic g ON g.id = x.generic_id " +
                "WHERE x.monograph_id = ? ORDER BY g.name COLLATE NOCASE", args(monographId)
        ).use { c -> while (c.moveToNext()) exceptions.add(c.getString(0) ?: "") }
        db.rawQuery(
            "SELECT DISTINCT b.name FROM monograph_brand_exception_xref x JOIN brand b ON b.id = x.brand_id " +
                "WHERE x.monograph_id = ? ORDER BY b.name COLLATE NOCASE", args(monographId)
        ).use { c -> while (c.moveToNext()) exceptions.add(c.getString(0) ?: "") }

        val sections = ArrayList<PageHtml.Section>()
        sections.add(
            PageHtml.Section(
                null,
                "<div class=\"risk\"><span class=\"riskbadge\" style=\"background:${cssColor(risk)}\">" +
                    "${riskLetter(risk)}</span><b>Risk Rating ${riskLetter(risk)}:</b> ${esc(riskText(risk))}</div>",
                false
            )
        )
        sections.add(PageHtml.Section("Summary", "<p>${text["summary"]}</p>", false))
        val facts = StringBuilder("<table class=\"facts\">")
        fun fact(label: String, value: String) {
            if (value.isNotBlank()) facts.append("<tr><td>$label</td><td>${esc(value)}</td></tr>")
        }
        fact("Severity", lookup("severity", "severity", severity))
        fact("Onset", lookup("onset", "onset", onset))
        fact("Reliability Rating", lookup("reliability", "reliability", reliability))
        facts.append("</table>")
        sections.add(PageHtml.Section("Severity, Onset and Reliability", facts.toString(), false))
        if (text["dependencies"]!!.isNotBlank()) sections.add(PageHtml.Section("Risk Factor Dependencies", text["dependencies"]!!, false))
        if (text["management"]!!.isNotBlank()) sections.add(PageHtml.Section("Patient Management", "<p>${text["management"]}</p>", false))
        if (text["discussion"]!!.isNotBlank()) sections.add(PageHtml.Section("Discussion", "<p>${text["discussion"]}</p>", false))
        val objMembers = members(objId)
        val preMembers = members(preId)
        if (objMembers.isNotEmpty()) sections.add(PageHtml.Section("$objName: interacting members", memberList(objMembers), false))
        if (preMembers.isNotEmpty()) sections.add(PageHtml.Section("$preName: interacting members", memberList(preMembers), false))
        if (exceptions.isNotEmpty()) {
            sections.add(PageHtml.Section("Exceptions", "<ul>" + exceptions.joinToString("") { "<li>${esc(it)}</li>" } + "</ul>", false))
        }
        if (text["footnotes"]!!.isNotBlank()) sections.add(PageHtml.Section("Footnotes", text["footnotes"]!!, false))

        val html = PageHtml.render(title, "", emptyList(), sections)
        return Page(title, html, sections.mapNotNull { it.label })
    }
}
