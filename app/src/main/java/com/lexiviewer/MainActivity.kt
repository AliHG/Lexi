package com.lexiviewer

import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.format.Formatter
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import java.io.File

/** Library screen: all books in the Lexi folder, plus favorites, history and search. */
class MainActivity : BaseActivity() {
    private lateinit var list: ListView
    private lateinit var messageBox: View
    private lateinit var message: TextView
    private lateinit var action: Button
    private lateinit var progress: ProgressBar
    private lateinit var adapter: RowAdapter
    private lateinit var prefs: Prefs
    private var loading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        list = findViewById(R.id.list)
        messageBox = findViewById(R.id.message_box)
        message = findViewById(R.id.message)
        action = findViewById(R.id.action)
        progress = findViewById(R.id.progress)
        adapter = RowAdapter(this)
        list.adapter = adapter
        findViewById<View>(R.id.search_box).setOnClickListener { startActivity(Intent(this, SearchActivity::class.java)) }

        list.setOnItemClickListener { _, _, pos, _ ->
            val r = adapter.getItem(pos) as? Row.Entry ?: return@setOnItemClickListener
            when (val p = r.payload) {
                "folder" -> folderOptions()
                "favorites", "history" -> startActivity(Intent(this, SavedActivity::class.java).putExtra(SavedActivity.EXTRA_MODE, p as String))
                is Book -> when (p.kind) {
                    BookKind.BOOK -> Nav.openBook(this, p)
                    BookKind.INTERACT -> Nav.openInteract(this, p)
                    BookKind.UNSUPPORTED -> unsupportedDialog(p)
                    BookKind.ERROR -> Toast.makeText(this, "${p.fileName} could not be opened", Toast.LENGTH_LONG).show()
                }
            }
        }
        list.setOnItemLongClickListener { _, _, pos, _ ->
            val book = (adapter.getItem(pos) as? Row.Entry)?.payload as? Book ?: return@setOnItemLongClickListener false
            bookOptions(book)
            true
        }
    }

    override fun onResume() {
        super.onResume()
        refresh(false)
    }

    private fun showMessage(text: String, button: String, onClick: () -> Unit) {
        progress.visibility = View.GONE
        list.visibility = View.GONE
        messageBox.visibility = View.VISIBLE
        message.text = text
        action.text = button
        action.setOnClickListener { onClick() }
    }

    private fun refresh(force: Boolean) {
        if (loading) return
        if (!Storage.hasAccess(this)) {
            showMessage(
                "Lexi Viewer needs access to your files to read the Lexi .db files on internal storage.\n\n" +
                    "On the next screen, turn on \"Allow access to manage all files\".",
                "Grant access"
            ) { Storage.requestAccess(this) }
            return
        }
        val current = Library.folder
        if (!force && current != null && Library.books.isNotEmpty() && current.path == prefs.folder) {
            showBooks()
            return
        }
        loading = true
        messageBox.visibility = View.GONE
        progress.visibility = View.VISIBLE
        Bg.exec.execute {
            val dir = Storage.knownFolder(this) ?: Storage.autodetect()
            if (dir != null) {
                prefs.folder = dir.path
                Library.scan(this, dir)
            }
            runOnUiThread {
                loading = false
                if (dir == null) {
                    showMessage(
                        "No Lexi folder found.\n\nChoose the folder that holds your Lexi .db files " +
                            "(for example calc.db, interact.db, 261_pedip_f.db).",
                        "Choose folder"
                    ) { folderOptions() }
                } else {
                    showBooks()
                }
            }
        }
    }

    private fun showBooks() {
        progress.visibility = View.GONE
        messageBox.visibility = View.GONE
        list.visibility = View.VISIBLE
        val rows = ArrayList<Row>()
        rows.add(Row.Header("Saved"))
        rows.add(Row.Entry("Favorites", "${prefs.favorites().size} saved", "favorites"))
        rows.add(Row.Entry("History", "Recently viewed", "history"))
        rows.add(Row.Header("Folder"))
        rows.add(Row.Entry(Library.folder?.name ?: "Not set", (Library.folder?.path ?: "") + "\nTap to change folder", "folder"))
        rows.add(Row.Header("Library"))
        for (b in Library.books) {
            val size = Formatter.formatShortFileSize(this, b.file.length())
            val sub = when (b.kind) {
                BookKind.BOOK -> "${b.fileName} · $size"
                BookKind.INTERACT -> "${b.fileName} · interaction checker"
                BookKind.UNSUPPORTED -> "${b.fileName} · not supported yet"
                BookKind.ERROR -> "${b.fileName} · could not be opened"
            }
            rows.add(Row.Entry(Library.displayName(this, b), sub, b, dimmed = !b.supported))
        }
        if (Library.books.isEmpty()) rows.add(Row.Entry("No .db files in this folder", null, null, dimmed = true))
        adapter.setRows(rows)
    }

    private fun folderOptions() {
        AlertDialog.Builder(this)
            .setTitle("Lexi folder")
            .setItems(arrayOf("Pick folder", "Type folder path")) { _, which ->
                if (which == 0) Storage.pickFolder(this) else typeFolder()
            }
            .show()
    }

    private fun typeFolder() {
        val input = EditText(this)
        input.setSingleLine()
        input.setText(Library.folder?.path ?: (Storage.root.path + "/"))
        input.setSelection(input.text.length)
        AlertDialog.Builder(this)
            .setTitle("Folder path")
            .setMessage("The folder that holds your .db files, for example\n" + Storage.root.path + "/Lexi db")
            .setView(input)
            .setPositiveButton("Use folder") { _, _ -> useFolder(File(input.text.toString().trim())) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun useFolder(dir: File) {
        if (!Storage.hasDbFiles(dir)) {
            AlertDialog.Builder(this)
                .setTitle("No .db files found")
                .setMessage(dir.path + "\n\nThis folder has no .db files, or the app can't read it.")
                .setPositiveButton("Try again") { _, _ -> folderOptions() }
                .setNegativeButton("Cancel", null)
                .show()
            return
        }
        prefs.folder = dir.path
        refresh(true)
    }

    private fun bookOptions(book: Book) {
        AlertDialog.Builder(this)
            .setTitle(Library.displayName(this, book))
            .setItems(arrayOf("Rename", "Reset name", "Create structure report")) { _, which ->
                when (which) {
                    0 -> rename(book)
                    1 -> {
                        prefs.setBookName(book.fileName, null); showBooks()
                    }
                    2 -> report(book)
                }
            }
            .show()
    }

    private fun rename(book: Book) {
        val input = EditText(this)
        input.setText(Library.displayName(this, book))
        input.setSelectAllOnFocus(true)
        AlertDialog.Builder(this)
            .setTitle("Rename ${book.fileName}")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                prefs.setBookName(book.fileName, input.text.toString()); showBooks()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun unsupportedDialog(book: Book) {
        AlertDialog.Builder(this)
            .setTitle(Library.displayName(this, book))
            .setMessage(
                "This database uses a different layout from the drug books, so the viewer can't show it yet.\n\n" +
                    "Create a small structure report (a text file in Downloads) and share it to add support for this book."
            )
            .setPositiveButton("Create report") { _, _ -> report(book) }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun report(book: Book) {
        Toast.makeText(this, "Creating report…", Toast.LENGTH_SHORT).show()
        Bg.exec.execute {
            val result = try {
                "Saved to:\n" + StructureReport.write(book).path
            } catch (e: Exception) {
                "Could not create report: ${e.message}"
            }
            runOnUiThread {
                AlertDialog.Builder(this).setTitle("Structure report").setMessage(result)
                    .setPositiveButton("OK", null).show()
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 1, 0, "Search").setIcon(R.drawable.ic_search)
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        menu.add(0, 2, 1, "Change folder")
        menu.add(0, 3, 2, "Refresh")
        menu.add(0, 5, 3, "Theme")
        if (Build.VERSION.SDK_INT >= 31) {
            menu.add(0, 6, 4, "Wallpaper colors").setCheckable(true).setChecked(prefs.wallpaperColors)
        }
        menu.add(0, 4, 3, "About")
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            1 -> startActivity(Intent(this, SearchActivity::class.java))
            2 -> folderOptions()
            3 -> refresh(true)
            6 -> {
                prefs.wallpaperColors = !prefs.wallpaperColors
                recreate()
            }
            5 -> AlertDialog.Builder(this)
                .setTitle("Theme")
                .setSingleChoiceItems(BaseActivity.THEME_NAMES, prefs.theme) { d, which ->
                    d.dismiss()
                    if (which != prefs.theme) {
                        prefs.theme = which
                        recreate()
                    }
                }
                .show()
            4 -> AlertDialog.Builder(this)
                .setTitle("Lexi Viewer")
                .setMessage(
                    "Offline viewer for your Lexi database files.\n\n" +
                        "Folder: ${Library.folder?.path ?: "not set"}\n\n" +
                        "The content in the .db files belongs to Wolters Kluwer and its licensors. " +
                        "This viewer is for personal use with files you are licensed to use. " +
                        "Always check important clinical information against a current source."
                )
                .setPositiveButton("OK", null).show()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != Storage.REQ_FOLDER || resultCode != RESULT_OK) return
        val dir: File? = data?.data?.let { Storage.treeUriToFile(it) }
        if (dir == null) {
            Toast.makeText(this, "Could not use that folder. Try typing its path.", Toast.LENGTH_LONG).show()
            typeFolder()
            return
        }
        useFolder(dir)
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh(true)
    }
}
