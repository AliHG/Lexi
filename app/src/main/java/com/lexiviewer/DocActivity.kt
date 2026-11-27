package com.lexiviewer

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast

/** Shows one document (monograph, calculator ...) as a web page built from its HTML fields. */
class DocActivity : BaseActivity() {
    companion object {
        const val EXTRA_BOOK = "book"
        const val EXTRA_DOC = "doc"
        private const val BASE_URL = "file:///android_asset/"
        private val ZOOMS = intArrayOf(80, 90, 100, 115, 130, 150, 175, 200)

        private const val M_FAV = 1
        private const val M_SECTIONS = 2
        private const val M_FIND = 3
        private const val M_EXPAND = 4
        private const val M_COLLAPSE = 5
        private const val M_TEXT = 6
    }

    private lateinit var prefs: Prefs
    private lateinit var web: WebView
    private lateinit var findBar: View
    private lateinit var findInput: EditText
    private lateinit var findCount: TextView
    private lateinit var progress: ProgressBar
    private lateinit var book: Book
    private var docId = 0L
    private var page: Page? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_doc)
        actionBar?.setDisplayHomeAsUpEnabled(true)
        prefs = Prefs(this)
        Library.ensureLoaded(this)
        book = Library.bookForPath(intent.getStringExtra(EXTRA_BOOK) ?: "")
        docId = intent.getLongExtra(EXTRA_DOC, -1)
        title = Library.displayName(this, book)

        web = findViewById(R.id.web)
        progress = findViewById(R.id.progress)
        findBar = findViewById(R.id.find_bar)
        findInput = findViewById(R.id.find_input)
        findCount = findViewById(R.id.find_count)

        web.setBackgroundColor(themeColor(R.attr.appSurface)) // no white flash in dark mode
        web.settings.javaScriptEnabled = true
        web.settings.textZoom = prefs.textZoom
        web.settings.builtInZoomControls = true
        web.settings.displayZoomControls = false
        web.settings.useWideViewPort = false
        web.webChromeClient = WebChromeClient() // enables alert() used by the calculators
        web.webViewClient = object : WebViewClient() {
            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = handleLink(url)
        }
        web.setFindListener { active, total, done ->
            if (done) findCount.text = if (total == 0) "0/0" else "${active + 1}/$total"
        }

        findInput.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || event?.keyCode == KeyEvent.KEYCODE_ENTER) {
                web.findAllAsync(findInput.text.toString()); true
            } else false
        }
        findViewById<View>(R.id.find_next).setOnClickListener { web.findNext(true) }
        findViewById<View>(R.id.find_prev).setOnClickListener { web.findNext(false) }
        findViewById<View>(R.id.find_close).setOnClickListener { closeFind() }

        load()
    }

    private fun load() {
        progress.visibility = View.VISIBLE
        Bg.exec.execute {
            val p = try {
                if (book.kind == BookKind.INTERACT) Library.interact(book).buildPage(docId)
                else Library.db(book).buildPage(docId)
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                progress.visibility = View.GONE
                page = p
                if (p == null) {
                    Toast.makeText(this, "This page could not be found", Toast.LENGTH_LONG).show()
                    finish()
                    return@runOnUiThread
                }
                title = p.title
                actionBar?.subtitle = Library.displayName(this, book)
                val html = when {
                    isBlack -> p.html.replaceFirst("<html>", "<html class=\"dark black\">")
                    isDark -> p.html.replaceFirst("<html>", "<html class=\"dark\">")
                    else -> p.html
                }
                val themed = html.replaceFirst("</head>", "<style>" + pageColorsCss() + "</style></head>")
                web.loadDataWithBaseURL(BASE_URL, themed, "text/html", "utf-8", null)
                prefs.addHistory(saved())
                invalidateOptionsMenu()
            }
        }
    }

    private fun saved() = SavedDoc(book.fileName, docId, page?.title ?: "")

    private fun handleLink(url: String): Boolean {
        val uri = Uri.parse(url)
        when (uri.scheme?.lowercase()) {
            "http", "https", "mailto", "tel" -> {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                } catch (e: Exception) {
                    Toast.makeText(this, "No app can open this link", Toast.LENGTH_SHORT).show()
                }
                return true
            }
            "about", "javascript" -> return false
        }
        if (url.startsWith(BASE_URL) && uri.fragment != null) return false
        if (url.startsWith("lexi-global:")) {
            val gid = url.removePrefix("lexi-global:").toLongOrNull() ?: return true
            Bg.exec.execute {
                val target = Library.findByGlobalId(gid, book)
                runOnUiThread {
                    if (target != null) Nav.openDoc(this, target.first, target.second)
                    else Toast.makeText(this, "No monograph for this drug in your books", Toast.LENGTH_SHORT).show()
                }
            }
            return true
        }
        // Links to other documents: look the number up as a document id or global id.
        val numbers = Regex("\\d{3,}").findAll(url).map { it.value.toLongOrNull() }.filterNotNull().toList()
        Bg.exec.execute {
            var target: Pair<Book, Long>? = null
            for (n in numbers.asReversed()) {
                target = Library.findDocument(n, book)
                if (target != null) break
            }
            runOnUiThread {
                val t = target
                if (t != null) Nav.openDoc(this, t.first, t.second)
                else Toast.makeText(this, "Link target not found in your books", Toast.LENGTH_SHORT).show()
            }
        }
        return true
    }

    private fun js(code: String) = web.evaluateJavascript(code, null)

    private fun showFind() {
        findBar.visibility = View.VISIBLE
        findInput.requestFocus()
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(findInput, 0)
    }

    private fun closeFind() {
        findBar.visibility = View.GONE
        web.clearMatches()
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(findInput.windowToken, 0)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        val fav = page != null && prefs.isFavorite(saved())
        menu.add(0, M_FAV, 0, if (fav) "Remove favorite" else "Add to favorites")
            .setIcon(if (fav) R.drawable.ic_star else R.drawable.ic_star_border)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        menu.add(0, M_SECTIONS, 1, "Sections").setIcon(R.drawable.ic_toc)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        menu.add(0, M_FIND, 2, "Find in page")
        menu.add(0, M_EXPAND, 3, "Expand all")
        menu.add(0, M_COLLAPSE, 4, "Collapse all")
        menu.add(0, M_TEXT, 5, "Text size")
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
            M_FAV -> if (page != null) {
                val now = prefs.toggleFavorite(saved())
                Toast.makeText(this, if (now) "Added to favorites" else "Removed from favorites", Toast.LENGTH_SHORT).show()
                invalidateOptionsMenu()
            }
            M_SECTIONS -> {
                val labels = page?.sections ?: emptyList()
                if (labels.isEmpty()) Toast.makeText(this, "No sections", Toast.LENGTH_SHORT).show()
                else AlertDialog.Builder(this).setTitle("Jump to section")
                    .setItems(labels.toTypedArray()) { _, which -> js("lexiJump($which)") }.show()
            }
            M_FIND -> showFind()
            M_EXPAND -> js("lexiAll(true)")
            M_COLLAPSE -> js("lexiAll(false)")
            M_TEXT -> {
                val names = ZOOMS.map { "$it%" }.toTypedArray()
                val checked = ZOOMS.indexOfFirst { it == prefs.textZoom }
                AlertDialog.Builder(this).setTitle("Text size")
                    .setSingleChoiceItems(names, checked) { d, which ->
                        prefs.textZoom = ZOOMS[which]
                        web.settings.textZoom = ZOOMS[which]
                        d.dismiss()
                    }.show()
            }
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (findBar.visibility == View.VISIBLE) closeFind()
        else @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
