package com.lexiviewer

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView

/**
 * Lexi-Interact: build a list of drugs and see every interaction between them, highest risk first.
 * With one drug in the list, shows all interactions listed for that drug.
 */
class InteractActivity : Activity() {
    companion object {
        const val EXTRA_BOOK = "book"
    }

    private class Selected(val drug: InteractDb.Drug)
    private class Suggestion(val drug: InteractDb.Drug)

    private lateinit var book: Book
    private lateinit var prefs: Prefs
    private lateinit var input: EditText
    private lateinit var list: ListView
    private lateinit var empty: TextView
    private lateinit var progress: ProgressBar
    private lateinit var adapter: RowAdapter
    private val handler = Handler(Looper.getMainLooper())
    private val runSearch = Runnable { suggest() }
    @Volatile
    private var generation = 0
    private var drugs: MutableList<InteractDb.Drug> = ArrayList()
    private var hits: List<InteractDb.Hit> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)
        actionBar?.setDisplayHomeAsUpEnabled(true)
        prefs = Prefs(this)
        Library.ensureLoaded(this)
        book = Library.bookForPath(intent.getStringExtra(EXTRA_BOOK) ?: "")
        title = Library.displayName(this, book)

        input = findViewById(R.id.filter)
        input.hint = "Add a drug (generic or brand)"
        list = findViewById(R.id.list)
        empty = findViewById(R.id.empty)
        progress = findViewById(R.id.progress)
        adapter = RowAdapter(this)
        list.adapter = adapter
        drugs = prefs.interactDrugs.toMutableList()

        list.setOnItemClickListener { _, _, pos, _ ->
            when (val p = (adapter.getItem(pos) as? Row.Entry)?.payload) {
                is Suggestion -> add(p.drug)
                is Selected -> confirmRemove(p.drug)
                is InteractDb.Hit -> Nav.openDoc(this, book, p.monographId)
                "clear" -> confirmClear()
            }
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                handler.removeCallbacks(runSearch)
                handler.postDelayed(runSearch, 200)
            }
        })
        analyze()
    }

    private fun drugLabel(d: InteractDb.Drug) =
        if (d.brandId != null && d.generic.isNotBlank() && !d.generic.equals(d.name, true)) "${d.name} (${d.generic})" else d.name

    // ------------------------------------------------------------------ adding drugs

    private fun suggest() {
        val q = input.text.toString().trim()
        val gen = ++generation
        if (q.isEmpty()) {
            showList()
            return
        }
        progress.visibility = View.VISIBLE
        Bg.exec.execute {
            val found = try {
                Library.interact(book).searchDrugs(q, 60)
            } catch (e: Exception) {
                emptyList()
            }
            runOnUiThread {
                if (gen != generation) return@runOnUiThread
                progress.visibility = View.GONE
                val rows = found.map { d ->
                    Row.Entry(d.name, if (d.brandId != null) "Brand of ${d.generic}" else null, Suggestion(d))
                }
                adapter.setRows(rows)
                list.setSelection(0)
                empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
                empty.text = "No drug matches \"$q\"."
            }
        }
    }

    private fun add(drug: InteractDb.Drug) {
        if (drugs.none { it.genericId == drug.genericId && it.brandId == drug.brandId }) drugs.add(drug)
        prefs.interactDrugs = drugs
        input.setText("")
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(input.windowToken, 0)
        analyze()
    }

    private fun confirmRemove(drug: InteractDb.Drug) {
        AlertDialog.Builder(this)
            .setTitle(drugLabel(drug))
            .setItems(arrayOf("Remove from list")) { _, _ ->
                drugs.remove(drug)
                prefs.interactDrugs = drugs
                analyze()
            }
            .show()
    }

    private fun confirmClear() {
        AlertDialog.Builder(this)
            .setMessage("Remove all drugs from the list?")
            .setPositiveButton("Clear") { _, _ ->
                drugs.clear()
                prefs.interactDrugs = drugs
                analyze()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ------------------------------------------------------------------ results

    private fun analyze() {
        val gen = ++generation
        val snapshot = drugs.toList()
        hits = emptyList()
        showList()
        if (snapshot.isEmpty()) return
        progress.visibility = View.VISIBLE
        Bg.exec.execute {
            val result = try {
                val db = Library.interact(book)
                if (snapshot.size == 1) db.interactionsFor(snapshot[0]) else db.interactions(snapshot)
            } catch (e: Exception) {
                emptyList()
            }
            runOnUiThread {
                if (gen != generation) return@runOnUiThread
                progress.visibility = View.GONE
                hits = result
                showList()
            }
        }
    }

    private fun showList() {
        if (input.text.isNotEmpty()) return
        val rows = ArrayList<Row>()
        if (drugs.isNotEmpty()) rows.add(Row.Header("Drug list (${drugs.size})"))
        drugs.forEach { rows.add(Row.Entry(drugLabel(it), "Tap to remove", Selected(it))) }
        if (drugs.size > 1) rows.add(Row.Entry("Clear list", null, "clear", dimmed = true))
        if (drugs.isNotEmpty() && progress.visibility != View.VISIBLE) {
            rows.add(
                Row.Header(
                    if (drugs.size == 1) "All interactions for ${drugs[0].name} (${hits.size})"
                    else "Interactions found (${hits.size})"
                )
            )
            if (hits.isEmpty()) {
                rows.add(
                    Row.Entry(
                        if (drugs.size == 1) "No interactions listed" else "No interactions found",
                        if (drugs.size == 1) null else "Add more drugs or check the spelling of brand names.",
                        null, dimmed = true
                    )
                )
            }
            hits.forEach { h ->
                rows.add(
                    Row.Entry(
                        h.title, h.summary, h, badge = InteractDb.riskLetter(h.risk),
                        badgeColor = InteractDb.riskColor(h.risk)
                    )
                )
            }
        }
        adapter.setRows(rows)
        empty.visibility = if (drugs.isEmpty()) View.VISIBLE else View.GONE
        empty.text = "Type a drug name above to add it.\n\nAdd two or more drugs to check them against each other, " +
            "or one drug to see all of its interactions.\n\nRisk ratings: X avoid combination · D consider therapy " +
            "modification · C monitor therapy · B no action needed · A no known interaction."
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 1, 0, "Clear list")
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
            1 -> confirmClear()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }
}
