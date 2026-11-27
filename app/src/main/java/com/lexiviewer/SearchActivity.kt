package com.lexiviewer

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.MenuItem
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView

/** Searches the index of every book at once, results grouped by book. */
class SearchActivity : Activity() {
    private class Hit(val book: Book, val item: IndexItem)

    private lateinit var input: EditText
    private lateinit var list: ListView
    private lateinit var empty: TextView
    private lateinit var progress: ProgressBar
    private lateinit var adapter: RowAdapter
    private val handler = Handler(Looper.getMainLooper())
    @Volatile
    private var generation = 0
    private val runSearch = Runnable { search() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)
        actionBar?.setDisplayHomeAsUpEnabled(true)
        title = "Search all books"
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        input = findViewById(R.id.filter)
        list = findViewById(R.id.list)
        empty = findViewById(R.id.empty)
        progress = findViewById(R.id.progress)
        adapter = RowAdapter(this)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, pos, _ ->
            val hit = (adapter.getItem(pos) as? Row.Entry)?.payload as? Hit ?: return@setOnItemClickListener
            Nav.openIndexItem(this, hit.book, hit.item)
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                handler.removeCallbacks(runSearch)
                handler.postDelayed(runSearch, 250)
            }
        })
        input.requestFocus()
    }

    private fun search() {
        val q = input.text.toString().trim()
        val gen = ++generation
        if (q.length < 2) {
            adapter.setRows(emptyList())
            progress.visibility = View.GONE
            empty.visibility = View.VISIBLE
            empty.text = "Type at least 2 letters to search every book."
            return
        }
        progress.visibility = View.VISIBLE
        Bg.exec.execute {
            Library.ensureLoaded(this)
            val rows = ArrayList<Row>()
            for (book in Library.books) {
                if (gen != generation) return@execute
                if (!book.supported) continue
                val found = try {
                    Library.db(book).search(q, 40)
                } catch (e: Exception) {
                    emptyList()
                }
                if (found.isEmpty()) continue
                rows.add(Row.Header(Library.displayName(this, book)))
                found.forEach { rows.add(Row.Entry(it.name, null, Hit(book, it))) }
            }
            runOnUiThread {
                if (gen != generation) return@runOnUiThread
                progress.visibility = View.GONE
                adapter.setRows(rows)
                list.setSelection(0)
                empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
                empty.text = "No results for \"$q\"."
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish(); return true
        }
        return super.onOptionsItemSelected(item)
    }
}
