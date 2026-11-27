package com.lexiviewer

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import java.io.File
import java.util.ArrayDeque
import java.util.Locale

/** Access to the folder on internal storage that holds the Lexi .db files. */
object Storage {
    const val REQ_PERMISSION = 11
    const val REQ_FOLDER = 12

    val root: File get() = Environment.getExternalStorageDirectory()

    fun hasAccess(context: Context): Boolean = when {
        Build.VERSION.SDK_INT >= 30 -> Environment.isExternalStorageManager()
        Build.VERSION.SDK_INT >= 23 ->
            context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        else -> true
    }

    fun requestAccess(activity: Activity) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                activity.startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + activity.packageName))
                )
            } catch (e: Exception) {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else if (Build.VERSION.SDK_INT >= 23) {
            activity.requestPermissions(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE),
                REQ_PERMISSION
            )
        }
    }

    fun pickFolder(activity: Activity) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        try {
            activity.startActivityForResult(intent, REQ_FOLDER)
        } catch (e: Exception) {
            android.widget.Toast.makeText(activity, "No folder picker on this device", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    /** Turns a folder picked with the system picker into a normal file path. */
    fun treeUriToFile(uri: Uri): File? = try {
        val id = DocumentsContract.getTreeDocumentId(uri)
        val colon = id.indexOf(':')
        val volume = if (colon >= 0) id.substring(0, colon) else id
        val path = if (colon >= 0) id.substring(colon + 1) else ""
        val base = if (volume.equals("primary", ignoreCase = true)) root else File("/storage/$volume")
        if (path.isEmpty()) base else File(base, path)
    } catch (e: Exception) {
        null
    }

    fun hasDbFiles(dir: File): Boolean =
        dir.isDirectory && dir.listFiles()?.any { it.isFile && it.name.endsWith(".db", ignoreCase = true) } == true

    fun savedFolder(context: Context): File? =
        Prefs(context).folder?.let { File(it) }?.takeIf { hasDbFiles(it) }

    /** Saved folder, else /sdcard/lexi (what the old app used). */
    fun knownFolder(context: Context): File? {
        savedFolder(context)?.let { return it }
        for (name in listOf("lexi", "Lexi", "LEXI")) {
            val f = File(root, name)
            if (hasDbFiles(f)) return f
        }
        return null
    }

    private val lexiFile = Regex("^\\d+_[a-z0-9_]+\\.db$")
    private val lexiMarkers = setOf("calc.db", "interact.db", "drugid.db")

    private fun looksLikeLexi(dir: File): Boolean {
        val names = dir.list()?.map { it.lowercase(Locale.US) } ?: return false
        return names.any { it in lexiMarkers } || names.count { lexiFile.matches(it) } >= 2
    }

    /** Searches internal storage (a few levels deep) for a folder of Lexi databases. Background thread only. */
    fun autodetect(): File? {
        val queue = ArrayDeque<Pair<File, Int>>()
        queue.add(root to 0)
        var visited = 0
        while (queue.isNotEmpty() && visited < 5000) {
            val (dir, depth) = queue.removeFirst()
            visited++
            if (looksLikeLexi(dir)) return dir
            if (depth >= 6) continue
            dir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") && !(depth == 0 && it.name == "Android") }
                ?.sortedBy { it.name.lowercase(Locale.US) }
                ?.forEach { queue.add(it to depth + 1) }
        }
        return null
    }
}
