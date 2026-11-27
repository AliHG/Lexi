package com.lexiviewer

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.widget.Toast

/** Opening books and documents from any screen. */
object Nav {
    fun openBook(activity: Activity, book: Book) {
        activity.startActivity(Intent(activity, BookActivity::class.java).putExtra(BookActivity.EXTRA_BOOK, book.file.path))
    }

    fun openInteract(activity: Activity, book: Book) {
        activity.startActivity(Intent(activity, InteractActivity::class.java).putExtra(InteractActivity.EXTRA_BOOK, book.file.path))
    }

    fun openDoc(activity: Activity, book: Book, docId: Long) {
        activity.startActivity(
            Intent(activity, DocActivity::class.java)
                .putExtra(DocActivity.EXTRA_BOOK, book.file.path)
                .putExtra(DocActivity.EXTRA_DOC, docId)
        )
    }

    fun openSaved(activity: Activity, doc: SavedDoc) {
        Library.ensureLoaded(activity)
        val book = Library.bookByName(doc.bookFile)
        if (book == null) {
            Toast.makeText(activity, "${doc.bookFile} is not in the current Lexi folder", Toast.LENGTH_LONG).show()
            return
        }
        openDoc(activity, book, doc.docId)
    }

    /** An index entry can point to one document or several; ask which one when there are several. */
    fun openIndexItem(activity: Activity, book: Book, item: IndexItem) {
        Bg.exec.execute {
            val docs = try {
                Library.db(book).documentsFor(item)
            } catch (e: Exception) {
                emptyList()
            }
            activity.runOnUiThread {
                if (activity.isFinishing) return@runOnUiThread
                when (docs.size) {
                    0 -> Toast.makeText(activity, "No document for \"${item.name}\"", Toast.LENGTH_SHORT).show()
                    1 -> openDoc(activity, book, docs[0].id)
                    else -> AlertDialog.Builder(activity)
                        .setTitle(item.name)
                        .setItems(docs.map { it.title }.toTypedArray()) { _, which -> openDoc(activity, book, docs[which].id) }
                        .show()
                }
            }
        }
    }
}
