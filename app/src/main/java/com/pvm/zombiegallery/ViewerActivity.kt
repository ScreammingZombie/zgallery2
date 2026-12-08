package com.pvm.zombiegallery

import android.content.Intent
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import android.widget.VideoView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import java.io.File

class ViewerActivity : BaseActivity() {

    private lateinit var pager: ViewPager2
    private lateinit var txtName: TextView
    private lateinit var txtCount: TextView
    private lateinit var btnEdit: Button
    private lateinit var adapter: PageAdapter
    private val paths = ArrayList<String>()
    private val animated = HashSet<String>()
    private var lastPage = 0

    private val editLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) {
            val np = r.data?.getStringExtra("path")
            val copy = r.data?.getBooleanExtra("copy", false) ?: false
            val pos = pager.currentItem
            if (!copy && np != null && pos in paths.indices) paths[pos] = np
            App.viewerList = paths.toList()
            adapter.notifyItemChanged(pos)
            refreshBar()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        paths.addAll(App.viewerList)
        if (paths.isEmpty()) {
            finish()
            return
        }
        setContentView(R.layout.activity_viewer)
        Z.applyFont(findViewById(android.R.id.content))

        pager = findViewById(R.id.pager)
        txtName = findViewById(R.id.txtName)
        txtCount = findViewById(R.id.txtCount)
        btnEdit = findViewById(R.id.vEdit)

        adapter = PageAdapter()
        pager.adapter = adapter
        val start = intent.getIntExtra("index", 0).coerceIn(0, paths.size - 1)
        pager.setCurrentItem(start, false)
        lastPage = start
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                pauseVideoAt(lastPage)
                lastPage = position
                refreshBar()
            }
        })

        findViewById<Button>(R.id.vShare).setOnClickListener {
            currentPath()?.let { FileOps.share(this, listOf(it)) }
        }
        btnEdit.setOnClickListener {
            currentPath()?.let {
                editLauncher.launch(Intent(this, EditActivity::class.java).putExtra("path", it))
            }
        }
        findViewById<Button>(R.id.vInfo).setOnClickListener {
            val p = currentPath() ?: return@setOnClickListener
            val f = File(p)
            Z.showInfo(this, MediaItem(p, f.name, f.lastModified(), f.length(), FileOps.isVideo(p)))
        }
        findViewById<Button>(R.id.vRename).setOnClickListener { rename() }
        findViewById<Button>(R.id.vMove).setOnClickListener { transfer(true) }
        findViewById<Button>(R.id.vCopy).setOnClickListener { transfer(false) }
        findViewById<Button>(R.id.vDelete).setOnClickListener { confirmDelete() }

        refreshBar()
    }

    override fun onPause() {
        super.onPause()
        if (::pager.isInitialized) pauseVideoAt(pager.currentItem)
    }

    private fun currentPath(): String? = paths.getOrNull(pager.currentItem)

    private fun refreshBar() {
        val p = currentPath() ?: return
        txtName.text = File(p).name
        txtCount.text = "${pager.currentItem + 1} / ${paths.size}"
        val canEdit = !FileOps.isVideo(p) && !animated.contains(p) && !p.endsWith(".gif", ignoreCase = true)
        btnEdit.isEnabled = canEdit
    }

    private fun pauseVideoAt(pos: Int) {
        val rv = pager.getChildAt(0) as? RecyclerView ?: return
        (rv.findViewHolderForAdapterPosition(pos) as? VideoPage)?.pause()
    }

    // ---- Acciones ----
    private fun rename() {
        val p = currentPath() ?: return
        val pos = pager.currentItem
        Z.askText(this, "Renombrar", File(p).nameWithoutExtension, "Nombre", "Renombrar") { n ->
            if (n.isBlank() || n.contains('/')) {
                Z.toast(this, "Nombre inválido")
                return@askText
            }
            App.io.execute {
                val r = FileOps.rename(this, p, n)
                App.main.post {
                    if (r == null) {
                        Z.toast(this, "No se pudo renombrar (¿ya existe ese nombre?)")
                    } else if (pos in paths.indices) {
                        paths[pos] = r
                        App.viewerList = paths.toList()
                        adapter.notifyItemChanged(pos)
                        refreshBar()
                    }
                }
            }
        }
    }

    private fun confirmDelete() {
        val p = currentPath() ?: return
        AlertDialog.Builder(this)
            .setTitle("Borrar")
            .setMessage("¿Borrar este archivo? No se puede deshacer.")
            .setPositiveButton("Borrar") { _, _ ->
                Z.busy(this, "Borrando…", { FileOps.delete(this, listOf(p)) }) { n ->
                    if ((n ?: 0) > 0) removeCurrent() else Z.toast(this, "No se pudo borrar")
                }
            }
            .setNegativeButton("Cancelar", null)
            .create().showZ()
    }

    private fun removeCurrent() {
        val pos = pager.currentItem
        if (pos !in paths.indices) return
        paths.removeAt(pos)
        App.viewerList = paths.toList()
        if (paths.isEmpty()) {
            finish()
            return
        }
        adapter.notifyItemRemoved(pos)
        pager.post {
            lastPage = pager.currentItem
            refreshBar()
        }
    }

    private fun transfer(move: Boolean) {
        val p = currentPath() ?: return
        Z.busy(this, "Un momento…", {
            Repo.folders(Repo.visible(Repo.loadAll(this)), App.inst.hiddenFolders())
        }) { folders ->
            Z.pickFolder(this, if (move) "Mover a…" else "Copiar a…", folders ?: emptyList()) { dir ->
                Z.busy(this, if (move) "Moviendo…" else "Copiando…", {
                    FileOps.transfer(this, listOf(p), dir, move)
                }) { n ->
                    if ((n ?: 0) > 0) {
                        Z.toast(this, if (move) "Movido" else "Copiado")
                        if (move) removeCurrent()
                    } else {
                        Z.toast(this, "No se pudo")
                    }
                }
            }
        }
    }

    // ---- Paginas ----
    abstract class PageVH(v: View) : RecyclerView.ViewHolder(v) {
        abstract fun bind(path: String)
        open fun release() {}
    }

    inner class ImagePage(v: View) : PageVH(v) {
        private val zoom: ZoomImageView = v.findViewById(R.id.zoom)
        private val err: TextView = v.findViewById(R.id.txtErr)
        private var current: String? = null

        override fun bind(path: String) {
            current = path
            err.visibility = View.GONE
            zoom.setImageDrawable(null)
            App.io.execute {
                val d = Img.decodeDrawable(path, 4096)
                App.main.post {
                    if (current != path) return@post
                    if (d == null) {
                        err.visibility = View.VISIBLE
                    } else {
                        zoom.setImageDrawable(d)
                        if (d is AnimatedImageDrawable) {
                            animated.add(path)
                            d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                            d.start()
                            if (paths.getOrNull(pager.currentItem) == path) refreshBar()
                        }
                    }
                }
            }
        }

        override fun release() {
            current = null
            (zoom.drawable as? AnimatedImageDrawable)?.stop()
            zoom.setImageDrawable(null)
        }
    }

    inner class VideoPage(v: View) : PageVH(v) {
        private val video: VideoView = v.findViewById(R.id.video)
        private val btnPlay: Button = v.findViewById(R.id.btnPlay)
        private val seek: SeekBar = v.findViewById(R.id.seek)
        private val time: TextView = v.findViewById(R.id.txtTime)
        private val handler = Handler(Looper.getMainLooper())
        private var userSeeking = false
        private var prepared = false

        private val ticker = object : Runnable {
            override fun run() {
                if (prepared && !userSeeking) {
                    seek.progress = video.currentPosition
                    time.text = fmt(video.currentPosition) + " / " + fmt(video.duration)
                }
                handler.postDelayed(this, 300)
            }
        }

        init {
            Z.applyFont(v)
            btnPlay.setOnClickListener {
                if (!prepared) return@setOnClickListener
                if (video.isPlaying) {
                    video.pause()
                    btnPlay.text = "Play"
                } else {
                    video.start()
                    btnPlay.text = "Pausa"
                }
            }
            seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser && prepared) {
                        video.seekTo(progress)
                        time.text = fmt(progress) + " / " + fmt(video.duration)
                    }
                }

                override fun onStartTrackingTouch(sb: SeekBar) {
                    userSeeking = true
                }

                override fun onStopTrackingTouch(sb: SeekBar) {
                    userSeeking = false
                }
            })
            video.setOnCompletionListener {
                btnPlay.text = "Play"
                seek.progress = 0
                video.seekTo(1)
            }
        }

        private fun fmt(ms: Int): String {
            val s = ms.coerceAtLeast(0) / 1000
            return "%d:%02d".format(s / 60, s % 60)
        }

        override fun bind(path: String) {
            prepared = false
            btnPlay.text = "Play"
            seek.progress = 0
            time.text = "0:00"
            video.setOnPreparedListener { mp ->
                prepared = true
                seek.max = mp.duration
                time.text = "0:00 / " + fmt(mp.duration)
                video.seekTo(1) // muestra el primer cuadro
            }
            video.setVideoPath(path)
            handler.removeCallbacks(ticker)
            handler.post(ticker)
        }

        fun pause() {
            if (prepared && video.isPlaying) video.pause()
            btnPlay.text = "Play"
        }

        override fun release() {
            handler.removeCallbacks(ticker)
            prepared = false
            try {
                video.stopPlayback()
            } catch (e: Exception) {
            }
        }
    }

    inner class PageAdapter : RecyclerView.Adapter<PageVH>() {
        override fun getItemCount(): Int = paths.size

        override fun getItemViewType(position: Int): Int =
            if (FileOps.isVideo(paths[position])) 1 else 0

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageVH {
            val inf = LayoutInflater.from(parent.context)
            return if (viewType == 1) {
                VideoPage(inf.inflate(R.layout.page_video, parent, false))
            } else {
                ImagePage(inf.inflate(R.layout.page_image, parent, false))
            }
        }

        override fun onBindViewHolder(holder: PageVH, position: Int) {
            holder.bind(paths[position])
        }

        override fun onViewRecycled(holder: PageVH) {
            holder.release()
        }
    }
}
