package com.lexiviewer

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.SectionIndexer
import android.widget.TextView

sealed class Row {
    class Header(val title: String) : Row()
    class Entry(
        val title: String,
        val sub: String?,
        val payload: Any?,
        val dimmed: Boolean = false,
        val badge: String? = null,
        val badgeColor: Int = 0,
    ) : Row()
}

/** A list with letter/book headers. Implements SectionIndexer for the A–Z fast-scroll thumb. */
class RowAdapter(context: Context) : BaseAdapter(), SectionIndexer {
    private val inflater = LayoutInflater.from(context)
    var rows: List<Row> = emptyList()
        private set
    private var sections: Array<String> = emptyArray()
    private var sectionStart = IntArray(0)
    private var rowSection = IntArray(0)

    fun setRows(newRows: List<Row>) {
        rows = newRows
        val names = ArrayList<String>()
        val starts = ArrayList<Int>()
        rowSection = IntArray(newRows.size)
        newRows.forEachIndexed { i, r ->
            if (r is Row.Header) {
                names.add(r.title.take(2))
                starts.add(i)
            }
            rowSection[i] = (names.size - 1).coerceAtLeast(0)
        }
        sections = names.toTypedArray()
        sectionStart = starts.toIntArray()
        notifyDataSetChanged()
    }

    override fun getCount() = rows.size
    override fun getItem(position: Int): Row = rows[position]
    override fun getItemId(position: Int) = position.toLong()
    override fun getViewTypeCount() = 2
    override fun getItemViewType(position: Int) = if (rows[position] is Row.Header) 0 else 1
    override fun areAllItemsEnabled() = false
    override fun isEnabled(position: Int) = rows[position] is Row.Entry

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        return when (val r = rows[position]) {
            is Row.Header -> {
                val v = convertView ?: inflater.inflate(R.layout.row_header, parent, false)
                (v as TextView).text = r.title
                v
            }
            is Row.Entry -> {
                val v = convertView ?: inflater.inflate(R.layout.row_entry, parent, false)
                val title = v.findViewById<TextView>(R.id.title)
                val sub = v.findViewById<TextView>(R.id.sub)
                val badge = v.findViewById<TextView>(R.id.badge)
                if (r.badge == null) {
                    badge.visibility = View.GONE
                } else {
                    badge.visibility = View.VISIBLE
                    badge.text = r.badge
                    badge.background.mutate().setTint(r.badgeColor)
                }
                title.text = r.title
                title.alpha = if (r.dimmed) 0.5f else 1f
                if (r.sub.isNullOrEmpty()) {
                    sub.visibility = View.GONE
                } else {
                    sub.visibility = View.VISIBLE
                    sub.text = r.sub
                }
                v
            }
        }
    }

    override fun getSections(): Array<Any> = arrayOf(*sections)
    override fun getPositionForSection(sectionIndex: Int): Int =
        if (sectionStart.isEmpty()) 0 else sectionStart[sectionIndex.coerceIn(0, sectionStart.size - 1)]

    override fun getSectionForPosition(position: Int): Int =
        if (rowSection.isEmpty()) 0 else rowSection[position.coerceIn(0, rowSection.size - 1)]
}
