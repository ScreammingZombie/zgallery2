package com.pvm.zombiegallery

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class GridAdapter(
    private val onClick: (Row) -> Unit,
    private val onLong: (Row) -> Unit,
    private val isSelected: (String) -> Boolean
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    var rows: List<Row> = emptyList()
        private set

    fun submit(list: List<Row>) {
        rows = list
        notifyDataSetChanged()
    }

    class HeaderVH(v: View) : RecyclerView.ViewHolder(v) {
        val tv: TextView = v.findViewById(R.id.txtHeader)
    }

    class MediaVH(v: View) : RecyclerView.ViewHolder(v) {
        val img: ImageView = v.findViewById(R.id.img)
        val dim: View = v.findViewById(R.id.dim)
        val badge: TextView = v.findViewById(R.id.badge)
        val check: TextView = v.findViewById(R.id.check)
    }

    class FolderVH(v: View) : RecyclerView.ViewHolder(v) {
        val img: ImageView = v.findViewById(R.id.img)
        val dim: View = v.findViewById(R.id.dim)
        val check: TextView = v.findViewById(R.id.check)
        val tag: TextView = v.findViewById(R.id.tagHidden)
        val name: TextView = v.findViewById(R.id.txtName)
        val count: TextView = v.findViewById(R.id.txtCount)
    }

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is Row.Header -> 0
        is Row.Media -> 1
        is Row.Folder -> 2
    }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return when (viewType) {
            0 -> HeaderVH(inf.inflate(R.layout.item_header, parent, false))
            1 -> MediaVH(inf.inflate(R.layout.item_media, parent, false))
            else -> FolderVH(inf.inflate(R.layout.item_folder, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val row = rows[position]
        when (holder) {
            is HeaderVH -> holder.tv.text = (row as Row.Header).title
            is MediaVH -> {
                val m = (row as Row.Media).m
                Img.thumb(holder.img, m.path, 360)
                val sel = isSelected(m.path)
                holder.dim.visibility = if (sel) View.VISIBLE else View.GONE
                holder.check.visibility = if (sel) View.VISIBLE else View.GONE
                when {
                    m.isVideo -> {
                        holder.badge.text = "VIDEO"
                        holder.badge.visibility = View.VISIBLE
                    }
                    m.isGif -> {
                        holder.badge.text = "GIF"
                        holder.badge.visibility = View.VISIBLE
                    }
                    else -> holder.badge.visibility = View.GONE
                }
                holder.itemView.setOnClickListener { onClick(row) }
                holder.itemView.setOnLongClickListener {
                    onLong(row)
                    true
                }
            }
            is FolderVH -> {
                val f = (row as Row.Folder).f
                Img.thumb(holder.img, f.cover.path, 360)
                holder.name.text = f.name
                holder.count.text = if (f.count == 1) "1 archivo" else "${f.count} archivos"
                holder.tag.visibility = if (f.hidden) View.VISIBLE else View.GONE
                val sel = isSelected(f.dir)
                holder.dim.visibility = if (sel) View.VISIBLE else View.GONE
                holder.check.visibility = if (sel) View.VISIBLE else View.GONE
                holder.itemView.setOnClickListener { onClick(row) }
                holder.itemView.setOnLongClickListener {
                    onLong(row)
                    true
                }
            }
        }
    }
}
