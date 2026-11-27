package com.lexiviewer

import android.content.res.ColorStateList
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.MenuItem
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import java.util.Locale

/** One book: its A–Z index (with tabs when the book has several indexes, e.g. Lexi-Calc "All" and "Category"). */
class BookActivity : BaseActivity() {
    companion object {
        const val EXTRA_BOOK = "book"
    }

    private lateinit var book: Book
    private lateinit var list: ListView
    private lateinit var filter: EditText
    private lateinit var tabs: LinearLayout
    private lateinit var progress: ProgressBar
    private lateinit var empty: TextView
    private lateinit var adapter: RowAdapter
    private var types: List<IndexType> = emptyList()
    private var current = 0
    private var items: List<IndexItem> = emptyList()
    private var lowerNames: List<String> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_book)
        actionBar?.setDisplayHomeAsUpEnabled(true)
        Library.ensureLoaded(this)
        book = Library.bookForPath(intent.getStringExtra(EXTRA_BOOK) ?: "")
        title = Library.displayName(this, book)
        current = savedInstanceState?.getInt("tab") ?: 0

        list = findViewById(R.id.list)
        filter = findViewById(R.id.filter)
        tabs = findViewById(R.id.tabs)
        progress = findViewById(R.id.progress)
        empty = findViewById(R.id.empty)
        adapter = RowAdapter(this)
        list.adapter = adapter
        list.isFastScrollEnabled = true

        list.setOnItemClickListener { _, _, pos, _ ->
            val item = (adapter.getItem(pos) as? Row.Entry)?.payload as? IndexItem ?: return@setOnItemClickListener
            Nav.openIndexItem(this, book, item)
        }
        filter.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = showItems()
        })

        progress.visibility = View.VISIBLE
        Bg.exec.execute {
            val t = try {
                Library.db(book).indexTypes()
            } catch (e: Exception) {
                emptyList()
            }
            runOnUiThread {
                types = t
                buildTabs()
                loadType(current.coerceIn(0, (t.size - 1).coerceAtLeast(0)))
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", current)
    }

    private fun buildTabs() {
        tabs.removeAllViews()
        findViewById<View>(R.id.tabs_scroll).visibility = if (types.size > 1) View.VISIBLE else View.GONE
        types.forEachIndexed { i, t ->
            val tv = layoutInflater.inflate(R.layout.tab, tabs, false) as TextView
            tv.text = t.name
            tv.setTextColor(
                ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_selected), intArrayOf()),
                    intArrayOf(themeColor(R.attr.appOnSecondaryContainer), themeColor(R.attr.appOnSurfaceVariant))
                )
            )
            tv.setOnClickListener { loadType(i) }
            tabs.addView(tv)
        }
    }

    private fun loadType(index: Int) {
        if (types.isEmpty()) {
            progress.visibility = View.GONE
            empty.visibility = View.VISIBLE
            empty.text = "This book has no entries."
            return
        }
        current = index
        for (i in 0 until tabs.childCount) tabs.getChildAt(i).isSelected = i == index
        progress.visibility = View.VISIBLE
        val type = types[index]
        Bg.exec.execute {
            val loaded = try {
                Library.db(book).indexItems(type)
            } catch (e: Exception) {
                emptyList()
            }
            val lower = loaded.map { it.name.lowercase(Locale.getDefault()) }
            runOnUiThread {
                if (current != index) return@runOnUiThread
                items = loaded
                lowerNames = lower
                progress.visibility = View.GONE
                showItems()
                list.setSelection(0)
            }
        }
    }

    private fun showItems() {
        val q = filter.text.toString().trim().lowercase(Locale.getDefault())
        val rows = ArrayList<Row>(items.size + 30)
        var section: String? = null
        items.forEachIndexed { i, item ->
            if (q.isNotEmpty() && !lowerNames[i].contains(q)) return@forEachIndexed
            if (item.section != section) {
                section = item.section
                rows.add(Row.Header(item.section))
            }
            rows.add(Row.Entry(item.name, null, item))
        }
        adapter.setRows(rows)
        empty.visibility = if (rows.isEmpty() && progress.visibility != View.VISIBLE) View.VISIBLE else View.GONE
        empty.text = if (q.isEmpty()) "This index is empty." else "No matches."
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish(); return true
        }
        return super.onOptionsItemSelected(item)
    }
}
