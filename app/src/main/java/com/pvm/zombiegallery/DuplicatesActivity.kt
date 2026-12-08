package com.pvm.zombiegallery

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.FileInputStream
import java.security.MessageDigest
import kotlin.math.min

class DuplicatesActivity : BaseActivity() {

    class Group(val kind: String, val items: List<MediaItem>)

    sealed class DRow {
        class Head(val text: String) : DRow()
        class Cell(val m: MediaItem) : DRow()
    }

    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var btnStop: Button
    private lateinit var recycler: RecyclerView
    private lateinit var bottom: View
    private lateinit var btnDelete: Button
    private lateinit var grid: GridLayoutManager
    private lateinit var adapter: DupAdapter

    @Volatile
    private var cancelled = false
    private var scanning = true
    private val groups = ArrayList<Group>()
    private val selected = HashSet<String>()
    private var rows: List<DRow> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dup)
        Z.applyFont(findViewById(android.R.id.content))

        status = findViewById(R.id.txtStatus)
        progress = findViewById(R.id.progress)
        btnStop = findViewById(R.id.btnStop)
        recycler = findViewById(R.id.recycler)
        bottom = findViewById(R.id.bottom)
        btnDelete = findViewById(R.id.btnDelete)

        adapter = DupAdapter()
        val span = (resources.displayMetrics.widthPixels / Z.dp(this, 110)).coerceAtLeast(3)
        grid = GridLayoutManager(this, span)
        grid.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int =
                if (rows.getOrNull(position) is DRow.Head) grid.spanCount else 1
        }
        recycler.layoutManager = grid
        recycler.adapter = adapter

        btnStop.setOnClickListener {
            if (scanning) {
                cancelled = true
                btnStop.isEnabled = false
                status.text = "Parando…"
            } else {
                finish()
            }
        }
        findViewById<Button>(R.id.btnMark).setOnClickListener {
            selected.clear()
            for (g in groups) for (i in 1 until g.items.size) selected.add(g.items[i].path)
            refreshUi()
        }
        findViewById<Button>(R.id.btnUnmark).setOnClickListener {
            selected.clear()
            refreshUi()
        }
        btnDelete.setOnClickListener { confirmDelete() }

        startScan()
    }

    override fun onDestroy() {
        cancelled = true
        super.onDestroy()
    }

    // ---- Busqueda ----
    private fun setStatus(text: String, done: Int = -1, total: Int = 0) {
        App.main.post {
            if (isDestroyed) return@post
            status.text = text
            if (total > 0 && done >= 0) {
                progress.isIndeterminate = false
                progress.max = total
                progress.progress = done
            } else {
                progress.isIndeterminate = true
            }
        }
    }

    private fun sha1(path: String): String? {
        return try {
            val md = MessageDigest.getInstance("SHA-1")
            FileInputStream(path).use { fis ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    if (cancelled) return null
                    val n = fis.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            null
        }
    }

    private fun lum(c: Int): Double = 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)

    // Huella de 64 bits de como se ve la imagen (dHash).
    private fun dhash(path: String): Long? {
        return try {
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeFile(path, o)
            if (o.outWidth <= 0 || o.outHeight <= 0) return null
            var sample = 1
            while (min(o.outWidth, o.outHeight) / (sample * 2) >= 64) sample *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = sample
            val bm = BitmapFactory.decodeFile(path, o2) ?: return null
            val small = Bitmap.createScaledBitmap(bm, 9, 8, true)
            if (small !== bm) bm.recycle()
            var h = 0L
            var bit = 0
            for (y in 0 until 8) {
                for (x in 0 until 8) {
                    val a = lum(small.getPixel(x, y))
                    val b = lum(small.getPixel(x + 1, y))
                    if (a > b) h = h or (1L shl bit)
                    bit++
                }
            }
            small.recycle()
            h
        } catch (e: Throwable) {
            null
        }
    }

    private val keeperOrder: Comparator<MediaItem> =
        compareByDescending<MediaItem> { it.size }.thenBy { it.dateMs }

    private fun startScan() {
        App.io.execute {
            try {
                val list = Repo.visible(Repo.loadAll(this))
                val found = ArrayList<Group>()
                setStatus("Buscando archivos idénticos…")

                // 1) Idénticos: mismo tamano y mismo contenido.
                val bySize = list.groupBy { it.size }.filter { it.key > 0 && it.value.size > 1 }
                var total = 0
                for (g in bySize.values) total += g.size
                var done = 0
                val exactMembers = HashSet<String>()
                val exactReps = HashSet<String>()
                for (same in bySize.values) {
                    val byHash = HashMap<String, MutableList<MediaItem>>()
                    for (m in same) {
                        if (cancelled) break
                        val h = sha1(m.path)
                        done++
                        if (done % 3 == 0) setStatus("Comparando contenido… $done / $total", done, total)
                        if (h != null) byHash.getOrPut(h) { ArrayList() }.add(m)
                    }
                    if (cancelled) break
                    for (g in byHash.values) {
                        if (g.size > 1) {
                            val sorted = g.sortedWith(keeperOrder)
                            found.add(Group("Idénticos", sorted))
                            for (m in sorted) exactMembers.add(m.path)
                            exactReps.add(sorted[0].path)
                        }
                    }
                }

                // 2) Parecidos: imagenes que se ven casi iguales.
                if (!cancelled) {
                    val reps = list.filter { !it.isVideo && (it.path !in exactMembers || it.path in exactReps) }
                    val hashes = LongArray(reps.size)
                    val ok = BooleanArray(reps.size)
                    for (i in reps.indices) {
                        if (cancelled) break
                        if (i % 5 == 0) setStatus("Mirando imágenes… $i / ${reps.size}", i, reps.size)
                        val h = dhash(reps[i].path)
                        if (h != null && java.lang.Long.bitCount(h) >= 6) {
                            hashes[i] = h
                            ok[i] = true
                        }
                    }
                    if (!cancelled) {
                        setStatus("Agrupando parecidas…")
                        val parent = IntArray(reps.size) { it }
                        fun find(x: Int): Int {
                            var a = x
                            while (parent[a] != a) {
                                parent[a] = parent[parent[a]]
                                a = parent[a]
                            }
                            return a
                        }
                        for (i in reps.indices) {
                            if (!ok[i]) continue
                            for (j in i + 1 until reps.size) {
                                if (!ok[j]) continue
                                if (java.lang.Long.bitCount(hashes[i] xor hashes[j]) <= 5) {
                                    val ra = find(i)
                                    val rb = find(j)
                                    if (ra != rb) parent[rb] = ra
                                }
                            }
                        }
                        val clusters = HashMap<Int, MutableList<MediaItem>>()
                        for (i in reps.indices) {
                            if (!ok[i]) continue
                            clusters.getOrPut(find(i)) { ArrayList() }.add(reps[i])
                        }
                        for (c in clusters.values) {
                            if (c.size > 1) found.add(Group("Parecidos", c.sortedWith(keeperOrder)))
                        }
                    }
                }

                val wasCancelled = cancelled
                App.main.post {
                    if (isDestroyed) return@post
                    groups.clear()
                    groups.addAll(found)
                    scanning = false
                    btnStop.text = "Cerrar"
                    btnStop.isEnabled = true
                    progress.visibility = View.GONE
                    buildRows()
                    val nFiles = groups.sumOf { it.items.size }
                    status.text = when {
                        groups.isEmpty() && wasCancelled -> "Búsqueda detenida. No se encontró nada."
                        groups.isEmpty() -> "No hay duplicados ni parecidas."
                        else -> (if (wasCancelled) "Búsqueda detenida. " else "") +
                            "${groups.size} grupos, $nFiles archivos. Tocá para marcar; mantené apretado para abrir."
                    }
                }
            } catch (e: Throwable) {
                App.main.post {
                    if (!isDestroyed) {
                        scanning = false
                        progress.visibility = View.GONE
                        btnStop.text = "Cerrar"
                        btnStop.isEnabled = true
                        status.text = "Falló la búsqueda."
                    }
                }
            }
        }
    }

    // ---- Lista ----
    private fun buildRows() {
        val r = ArrayList<DRow>()
        for (g in groups) {
            r.add(DRow.Head("${g.kind} · ${g.items.size} archivos (el primero es el más pesado)"))
            for (m in g.items) r.add(DRow.Cell(m))
        }
        rows = r
        adapter.notifyDataSetChanged()
        refreshUi()
    }

    private fun refreshUi() {
        adapter.notifyDataSetChanged()
        bottom.visibility = if (groups.isEmpty()) View.GONE else View.VISIBLE
        btnDelete.text = "Borrar (${selected.size})"
        btnDelete.isEnabled = selected.isNotEmpty()
    }

    private fun confirmDelete() {
        val n = selected.size
        if (n == 0) return
        AlertDialog.Builder(this)
            .setTitle("Borrar")
            .setMessage("¿Borrar ${if (n == 1) "1 archivo marcado" else "$n archivos marcados"}? No se puede deshacer.")
            .setPositiveButton("Borrar") { _, _ ->
                val list = selected.toList()
                Z.busy(this, "Borrando…", { FileOps.delete(this, list) }) { cant ->
                    Z.toast(this, "Borrados: ${cant ?: 0}")
                    val gone = HashSet<String>()
                    for (p in list) if (!java.io.File(p).exists()) gone.add(p)
                    val keep = ArrayList<Group>()
                    for (g in groups) {
                        val left = g.items.filter { it.path !in gone }
                        if (left.size > 1) keep.add(Group(g.kind, left))
                    }
                    groups.clear()
                    groups.addAll(keep)
                    selected.removeAll(gone)
                    buildRows()
                    if (groups.isEmpty()) status.text = "No quedan grupos."
                }
            }
            .setNegativeButton("Cancelar", null)
            .create().showZ()
    }

    private fun open(m: MediaItem) {
        App.viewerList = listOf(m.path)
        startActivity(Intent(this, ViewerActivity::class.java).putExtra("index", 0))
    }

    inner class DupAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        inner class HeadVH(v: View) : RecyclerView.ViewHolder(v) {
            val tv: TextView = v.findViewById(R.id.txtHeader)
        }

        inner class CellVH(v: View) : RecyclerView.ViewHolder(v) {
            val img: ImageView = v.findViewById(R.id.img)
            val dim: View = v.findViewById(R.id.dim)
            val check: TextView = v.findViewById(R.id.check)
            val name: TextView = v.findViewById(R.id.txtName)
            val meta: TextView = v.findViewById(R.id.txtMeta)
        }

        override fun getItemCount(): Int = rows.size

        override fun getItemViewType(position: Int): Int = if (rows[position] is DRow.Head) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inf = LayoutInflater.from(parent.context)
            return if (viewType == 0) HeadVH(inf.inflate(R.layout.item_header, parent, false))
            else CellVH(inf.inflate(R.layout.item_dup, parent, false))
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val row = rows[position]
            if (holder is HeadVH && row is DRow.Head) {
                holder.tv.text = row.text
            } else if (holder is CellVH && row is DRow.Cell) {
                val m = row.m
                Img.thumb(holder.img, m.path, 360)
                val sel = selected.contains(m.path)
                holder.dim.visibility = if (sel) View.VISIBLE else View.GONE
                holder.check.visibility = if (sel) View.VISIBLE else View.GONE
                holder.name.text = m.name
                holder.meta.text = Formatter.formatShortFileSize(this@DuplicatesActivity, m.size)
                holder.itemView.setOnClickListener {
                    if (!selected.remove(m.path)) selected.add(m.path)
                    refreshUi()
                }
                holder.itemView.setOnLongClickListener {
                    open(m)
                    true
                }
            }
        }
    }
}
