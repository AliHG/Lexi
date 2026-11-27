package com.lexiviewer

import android.database.Cursor
import android.os.Environment
import java.io.File

/**
 * Writes a small text file describing a database the viewer can't read yet (tables, columns,
 * row counts and a few sample rows), so support for it can be added without sending the whole file.
 */
object StructureReport {
    fun write(book: Book): File {
        val sb = StringBuilder()
        sb.append("Lexi Viewer structure report\nFile: ").append(book.fileName)
            .append(" (").append(book.file.length()).append(" bytes)\n\n")
        val db = Library.openDb(book.file)
        try {
            val tables = ArrayList<Pair<String, String>>()
            db.rawQuery("SELECT name, sql FROM sqlite_master WHERE type IN ('table','view','index') ORDER BY type DESC, name", null)
                .use { c -> while (c.moveToNext()) tables.add((c.getString(0) ?: "") to (c.getString(1) ?: "")) }
            for ((name, sql) in tables) {
                sb.append("== ").append(name).append('\n').append(sql).append('\n')
                if (sql.trimStart().startsWith("CREATE INDEX", ignoreCase = true)) {
                    sb.append('\n'); continue
                }
                try {
                    db.rawQuery("SELECT count(*) FROM \"$name\"", null).use { c ->
                        if (c.moveToFirst()) sb.append("rows: ").append(c.getLong(0)).append('\n')
                    }
                    db.rawQuery("SELECT * FROM \"$name\" LIMIT 3", null).use { c -> appendRows(sb, c) }
                } catch (e: Exception) {
                    sb.append("(could not read: ").append(e.message).append(")\n")
                }
                sb.append('\n')
            }
        } finally {
            db.close()
        }
        @Suppress("DEPRECATION")
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        dir.mkdirs()
        val out = File(dir, "LexiViewer-report-" + book.file.nameWithoutExtension + ".txt")
        out.writeText(sb.toString())
        return out
    }

    private fun appendRows(sb: StringBuilder, c: Cursor) {
        while (c.moveToNext()) {
            sb.append("  {")
            for (i in 0 until c.columnCount) {
                if (i > 0) sb.append(", ")
                sb.append(c.getColumnName(i)).append('=')
                when (c.getType(i)) {
                    Cursor.FIELD_TYPE_NULL -> sb.append("null")
                    Cursor.FIELD_TYPE_BLOB -> sb.append("<blob ").append(c.getBlob(i).size).append(" bytes>")
                    else -> {
                        val v = c.getString(i) ?: ""
                        sb.append(if (v.length > 400) v.substring(0, 400) + "…" else v)
                    }
                }
            }
            sb.append("}\n")
        }
    }
}
