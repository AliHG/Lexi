package com.lexiviewer

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.ListView
import android.widget.TextView

/** Favorites or history list. Long-press an entry to remove it. */
class SavedActivity : Activity() {
    companion object {
        const val EXTRA_MODE = "mode"
    }

    private lateinit var prefs: Prefs
    private lateinit var adapter: RowAdapter
    private lateinit var empty: TextView
    private var favorites = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_saved)
        actionBar?.setDisplayHomeAsUpEnabled(true)
        prefs = Prefs(this)
        favorites = intent.getStringExtra(EXTRA_MODE) != "history"
        title = if (favorites) "Favorites" else "History"
        empty = findViewById(R.id.empty)
        val list = findViewById<ListView>(R.id.list)
        adapter = RowAdapter(this)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, pos, _ ->
            val doc = (adapter.getItem(pos) as? Row.Entry)?.payload as? SavedDoc ?: return@setOnItemClickListener
            Nav.openSaved(this, doc)
        }
        list.setOnItemLongClickListener { _, _, pos, _ ->
            val doc = (adapter.getItem(pos) as? Row.Entry)?.payload as? SavedDoc ?: return@setOnItemLongClickListener false
            AlertDialog.Builder(this)
                .setTitle(doc.title)
                .setItems(arrayOf("Remove")) { _, _ ->
                    if (favorites) prefs.removeFavorite(doc) else prefs.removeHistory(doc)
                    show()
                }
                .show()
            true
        }
    }

    override fun onResume() {
        super.onResume()
        Library.ensureLoaded(this)
        show()
    }

    private fun show() {
        val docs = if (favorites) prefs.favorites() else prefs.history()
        adapter.setRows(docs.map { d ->
            val book = Library.bookByName(d.bookFile)
            Row.Entry(d.title, book?.let { Library.displayName(this, it) } ?: d.bookFile, d)
        })
        empty.visibility = if (docs.isEmpty()) View.VISIBLE else View.GONE
        empty.text = if (favorites) "No favorites yet. Tap the star on any page to add it." else "Nothing viewed yet."
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (!favorites) menu.add(0, 1, 0, "Clear history")
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
            1 -> {
                prefs.clearHistory(); show()
            }
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }
}
