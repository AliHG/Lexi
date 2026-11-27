package com.lexiviewer

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors

/** Background thread pool shared by all screens. */
object Bg {
    val exec = Executors.newFixedThreadPool(2)
}

enum class BookKind { BOOK, INTERACT, UNSUPPORTED, ERROR }

class Book(val file: File, val kind: BookKind) {
    val fileName: String get() = file.name
    val supported: Boolean get() = kind == BookKind.BOOK || kind == BookKind.INTERACT
    val isBook: Boolean get() = kind == BookKind.BOOK
}

/** Best-guess titles for the Lexicomp offline databases. Every book can be renamed in the app. */
object BookNames {
    private val known = mapOf(
        "calc" to "Lexi-Calc",
        "interact" to "Lexi-Interact",
        "drugid" to "Lexi-Drug ID",
        "patch" to "Lexi-Drugs",
        "allergy" to "Lexi-Drug Allergy",
        "idh" to "Lexi-Infectious Diseases",
        "genom" to "Lexi-Pharmacogenomics",
        "pdh" to "Lexi-Pediatric Drugs",
        "nurse" to "Lexi-Nursing",
        "lthdph" to "Lexi-Geriatric Drugs",
        "preglac" to "Pregnancy & Lactation",
        "essential_pda" to "Essentials",
        "essential_ashp" to "AHFS Essentials",
        "pated" to "Patient Education",
        "patnp" to "Patient Education: Natural Products",
        "pedip" to "Pediatric Patient Education",
        "clincons" to "Clinical Considerations",
        "pedcons" to "Pediatric Considerations",
        "stedmans" to "Stedman's Medical Dictionary",
        "lexier" to "Lexi-ER",
        "apme" to "APME",
        "lww_abbrev" to "Medical Abbreviations",
        "fc_rnp2" to "FC RNP",
        "trissels" to "Trissel's IV Compatibility",
    )

    fun default(file: File): String {
        val base = file.nameWithoutExtension.lowercase(Locale.US)
        known[base]?.let { return it }
        val code = base.replace(Regex("^\\d+_"), "").replace(Regex("_f$"), "")
        known[code]?.let { return it }
        return code.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

object Library {
    @Volatile
    var folder: File? = null
        private set

    @Volatile
    var books: List<Book> = emptyList()
        private set

    private val open = HashMap<String, BookDb>()
    private val openInteract = HashMap<String, InteractDb>()
    private val interactTables = setOf("monograph", "item", "category", "category_generic_xref", "generic")

    private val requiredTables = setOf(
        "document", "field", "chapter", "viewfield", "indexitem", "indextype", "indexitem_document"
    )

    fun openDb(file: File): SQLiteDatabase = SQLiteDatabase.openDatabase(
        file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
    )

    private fun detect(file: File): BookKind = try {
        val db = openDb(file)
        try {
            val tables = HashSet<String>()
            db.rawQuery("SELECT lower(name) FROM sqlite_master WHERE type IN ('table','view')", null).use { c ->
                while (c.moveToNext()) tables.add(c.getString(0))
            }
            when {
                tables.containsAll(requiredTables) -> BookKind.BOOK
                tables.containsAll(interactTables) -> BookKind.INTERACT
                else -> BookKind.UNSUPPORTED
            }
        } finally {
            db.close()
        }
    } catch (e: Exception) {
        BookKind.ERROR
    }

    fun displayName(context: Context, book: Book): String =
        Prefs(context).bookName(book.fileName) ?: BookNames.default(book.file)

    /** Scans [dir] for .db files. Runs on a background thread. */
    @Synchronized
    fun scan(context: Context, dir: File): List<Book> {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".db", ignoreCase = true) }
            ?.toList() ?: emptyList()
        val previous = if (dir == folder) books.associateBy { it.file.path } else emptyMap()
        val found = files.map { f -> previous[f.path] ?: Book(f, detect(f)) }
        books = found.sortedBy { displayName(context, it).lowercase(Locale.US) }
        folder = dir
        return books
    }

    /** Makes sure [books] is filled, for screens opened after Android restarted the app. */
    fun ensureLoaded(context: Context) {
        if (books.isNotEmpty()) return
        val dir = Storage.savedFolder(context) ?: return
        scan(context, dir)
    }

    fun bookByName(fileName: String): Book? = books.firstOrNull { it.fileName == fileName }

    fun bookForPath(path: String): Book =
        books.firstOrNull { it.file.path == path } ?: File(path).let { Book(it, detect(it)) }

    @Synchronized
    fun db(book: Book): BookDb =
        open.getOrPut(book.file.path) { BookDb(book, openDb(book.file)) }

    @Synchronized
    fun interact(book: Book): InteractDb =
        openInteract.getOrPut(book.file.path) { InteractDb(book, openDb(book.file)) }

    /** The first book that has a document with this global id (shared across Lexi products). */
    fun findByGlobalId(globalId: Long, prefer: Book?): Pair<Book, Long>? {
        val order = listOfNotNull(prefer?.takeIf { it.isBook }) + books.filter { it.isBook && it.file != prefer?.file }
        for (b in order) {
            try {
                db(b).documentIdForGlobal(globalId)?.let { return b to it }
            } catch (_: Exception) {
            }
        }
        return null
    }

    /** Finds a document by id or global id, preferring [prefer]. Used for links between documents. */
    fun findDocument(number: Long, prefer: Book?): Pair<Book, Long>? {
        val order = listOfNotNull(prefer?.takeIf { it.isBook }) + books.filter { it.isBook && it.file != prefer?.file }
        for (b in order) {
            try {
                db(b).documentIdFor(number)?.let { return b to it }
            } catch (_: Exception) {
            }
        }
        return null
    }
}
