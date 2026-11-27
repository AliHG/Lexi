package com.lexiviewer

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** A saved document (favorite or history entry). The book is stored by file name, so moving the folder keeps it working. */
data class SavedDoc(val bookFile: String, val docId: Long, val title: String) {
    fun toJson(): JSONObject = JSONObject().put("b", bookFile).put("d", docId).put("t", title)

    fun same(other: SavedDoc) = bookFile == other.bookFile && docId == other.docId

    companion object {
        fun fromJson(o: JSONObject) = SavedDoc(o.getString("b"), o.getLong("d"), o.optString("t"))
    }
}

class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("lexi", Context.MODE_PRIVATE)

    var folder: String?
        get() = sp.getString("folder", null)
        set(v) {
            sp.edit().putString("folder", v).apply()
        }

    /** Theme mode, one of BaseActivity.THEME_*. */
    var theme: Int
        get() = sp.getInt("theme", 0)
        set(v) {
            sp.edit().putInt("theme", v).commit()
        }

    /** Material You: take the app colours from the wallpaper (Android 12+). */
    var wallpaperColors: Boolean
        get() = sp.getBoolean("wallpaperColors", false)
        set(v) {
            sp.edit().putBoolean("wallpaperColors", v).commit()
        }

    var textZoom: Int
        get() = sp.getInt("textZoom", 100)
        set(v) {
            sp.edit().putInt("textZoom", v).apply()
        }

    fun bookName(fileName: String): String? = sp.getString("name:$fileName", null)

    fun setBookName(fileName: String, name: String?) {
        val e = sp.edit()
        if (name.isNullOrBlank()) e.remove("name:$fileName") else e.putString("name:$fileName", name.trim())
        e.apply()
    }

    private fun load(key: String): MutableList<SavedDoc> {
        val arr = try {
            JSONArray(sp.getString(key, "[]"))
        } catch (e: Exception) {
            JSONArray()
        }
        val out = ArrayList<SavedDoc>()
        for (i in 0 until arr.length()) {
            try {
                out.add(SavedDoc.fromJson(arr.getJSONObject(i)))
            } catch (_: Exception) {
            }
        }
        return out
    }

    private fun save(key: String, list: List<SavedDoc>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        sp.edit().putString(key, arr.toString()).apply()
    }

    fun favorites(): List<SavedDoc> = load("favorites")

    fun isFavorite(doc: SavedDoc) = favorites().any { it.same(doc) }

    /** Returns true if the document is now a favorite. */
    fun toggleFavorite(doc: SavedDoc): Boolean {
        val list = load("favorites")
        val had = list.removeAll { it.same(doc) }
        if (!had) list.add(0, doc)
        save("favorites", list)
        return !had
    }

    fun removeFavorite(doc: SavedDoc) = save("favorites", load("favorites").filterNot { it.same(doc) })

    fun history(): List<SavedDoc> = load("history")

    fun addHistory(doc: SavedDoc) {
        val list = load("history")
        list.removeAll { it.same(doc) }
        list.add(0, doc)
        save("history", list.take(100))
    }

    fun removeHistory(doc: SavedDoc) = save("history", load("history").filterNot { it.same(doc) })

    fun clearHistory() = save("history", emptyList())

    /** The interaction checker's drug list, kept between visits like the old app. */
    var interactDrugs: List<InteractDb.Drug>
        get() {
            val arr = try {
                JSONArray(sp.getString("interactDrugs", "[]"))
            } catch (e: Exception) {
                JSONArray()
            }
            val out = ArrayList<InteractDb.Drug>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    InteractDb.Drug(
                        o.optLong("g"), if (o.has("b")) o.optLong("b") else null,
                        o.optString("n"), o.optString("gn")
                    )
                )
            }
            return out
        }
        set(list) {
            val arr = JSONArray()
            list.forEach { d ->
                val o = JSONObject().put("g", d.genericId).put("n", d.name).put("gn", d.generic)
                if (d.brandId != null) o.put("b", d.brandId)
                arr.put(o)
            }
            sp.edit().putString("interactDrugs", arr.toString()).apply()
        }
}
