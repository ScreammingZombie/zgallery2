package com.pvm.zombiegallery

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

class MainActivity : BaseActivity() {

    private lateinit var recycler: RecyclerView
    private lateinit var grid: GridLayoutManager
    private lateinit var adapter: GridAdapter
    private lateinit var tabButtons: List<Button>
    private lateinit var btnOrder: Button
    private lateinit var barTools: View
    private lateinit var barSel: View
    private lateinit var txtSel: TextView
    private lateinit var txtEmpty: TextView
    private lateinit var panelPerm: View
    private lateinit var btnShare: Button
    private lateinit var btnRename: Button
    private lateinit var btnInfo: Button
    private lateinit var btnProtect: Button
    private lateinit var btnPathInfo: Button

    private var all: List<MediaItem> = emptyList()
    private var tab = 0 // 0 carpetas, 1 fecha, 2 nombre, 3 todo
    private var currentFolder: String? = null
    private var shown: List<MediaItem> = emptyList()
    private var shownFolders: List<FolderItem> = emptyList()

    // Fotos/videos elegidos (rutas de archivo) o carpetas elegidas (rutas de carpeta).
    private val selected = LinkedHashSet<String>()
    private val selFolders = LinkedHashSet<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Z.applyFont(findViewById(android.R.id.content))

        recycler = findViewById(R.id.recycler)
        btnOrder = findViewById(R.id.btnOrder)
        barTools = findViewById(R.id.barTools)
        barSel = findViewById(R.id.barSel)
        txtSel = findViewById(R.id.txtSel)
        txtEmpty = findViewById(R.id.txtEmpty)
        panelPerm = findViewById(R.id.panelPerm)
        btnShare = findViewById(R.id.btnShare)
        btnRename = findViewById(R.id.btnRename)
        btnInfo = findViewById(R.id.btnInfo)
        btnProtect = findViewById(R.id.btnProtect)
        btnPathInfo = findViewById(R.id.btnPathInfo)
        tabButtons = listOf(
            findViewById(R.id.tab0), findViewById(R.id.tab1),
            findViewById(R.id.tab2), findViewById(R.id.tab3)
        )

        tab = App.inst.prefs.getInt("tab", 0).coerceIn(0, 3)

        adapter = GridAdapter(
            onClick = { row -> onRowClick(row) },
            onLong = { row -> onRowLong(row) },
            isSelected = { p -> selected.contains(p) || selFolders.contains(p) }
        )
        grid = GridLayoutManager(this, computeSpan())
        grid.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int =
                if (adapter.rows.getOrNull(position) is Row.Header) grid.spanCount else 1
        }
        recycler.layoutManager = grid
        recycler.adapter = adapter
        recycler.setHasFixedSize(false)

        for (i in tabButtons.indices) {
            tabButtons[i].setOnClickListener {
                if (tab != i || currentFolder != null) {
                    tab = i
                    currentFolder = null
                    App.inst.prefs.edit().putInt("tab", i).apply()
                    clearSelection()
                    render()
                    recycler.scrollToPosition(0)
                }
            }
        }

        btnOrder.setOnClickListener {
            val key = orderKey()
            App.inst.setInverted(key, !App.inst.inverted(key))
            render()
        }
        findViewById<Button>(R.id.btnDup).setOnClickListener {
            startActivity(Intent(this, DuplicatesActivity::class.java))
        }
        findViewById<Button>(R.id.btnPerm).setOnClickListener { askAccess() }

        findViewById<Button>(R.id.btnSelCancel).setOnClickListener { clearSelection() }
        findViewById<Button>(R.id.btnSelAll).setOnClickListener {
            if (selFolders.isNotEmpty()) {
                for (f in shownFolders) selFolders.add(f.dir)
            } else {
                for (m in shown) selected.add(m.path)
            }
            adapter.notifyDataSetChanged()
            updateBars()
        }
        btnShare.setOnClickListener { FileOps.share(this, selected.toList()) }
        findViewById<Button>(R.id.btnMove).setOnClickListener {
            if (selFolders.isNotEmpty()) transferFolders(true) else transfer(true)
        }
        findViewById<Button>(R.id.btnCopy).setOnClickListener {
            if (selFolders.isNotEmpty()) transferFolders(false) else transfer(false)
        }
        btnProtect.setOnClickListener { protectSelected() }
        btnRename.setOnClickListener { renameSelected() }
        btnInfo.setOnClickListener {
            val p = selected.firstOrNull()
            all.firstOrNull { it.path == p }?.let { Z.showInfo(this, it) }
        }
        btnPathInfo.setOnClickListener {
            val d = selFolders.firstOrNull() ?: return@setOnClickListener
            AlertDialog.Builder(this)
                .setTitle("Ruta")
                .setMessage(d)
                .setPositiveButton("Cerrar", null)
                .create().showZ()
        }
        findViewById<Button>(R.id.btnDelete).setOnClickListener {
            if (selFolders.isNotEmpty()) confirmDeleteFolders() else confirmDelete()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    selected.isNotEmpty() || selFolders.isNotEmpty() -> clearSelection()
                    currentFolder != null -> {
                        currentFolder = null
                        render()
                        recycler.scrollToPosition(0)
                    }
                    else -> finish()
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        grid.spanCount = computeSpan()
    }

    override fun onLockChanged() {
        clearSelection()
        render()
    }

    private fun computeSpan(): Int =
        (resources.displayMetrics.widthPixels / Z.dp(this, 110)).coerceAtLeast(3)

    // ---- Permiso de acceso a archivos ----
    private fun hasAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= 30) {
            Environment.isExternalStorageManager()
        } else {
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
                checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    private fun askAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            requestPermissions(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ), 1
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        reload()
    }

    // ---- Carga y armado de la lista ----
    private fun reload() {
        if (!hasAccess()) {
            panelPerm.visibility = View.VISIBLE
            recycler.visibility = View.GONE
            txtEmpty.visibility = View.GONE
            return
        }
        panelPerm.visibility = View.GONE
        recycler.visibility = View.VISIBLE
        App.io.execute {
            val list = Repo.loadAll(this)
            App.main.post {
                if (!isFinishing && !isDestroyed) {
                    all = list
                    render()
                }
            }
        }
    }

    private fun orderKey(): String = if (tab == 0 && currentFolder != null) "folder" else tab.toString()

    private fun sortDate(list: List<MediaItem>, inverted: Boolean): List<MediaItem> =
        if (!inverted) list.sortedByDescending { it.dateMs } else list.sortedBy { it.dateMs }

    private fun sortName(list: List<MediaItem>, inverted: Boolean): List<MediaItem> {
        val s = list.sortedWith { a, b -> a.name.compareTo(b.name, ignoreCase = true) }
        return if (inverted) s.reversed() else s
    }

    private fun render() {
        val app = App.inst
        val vis = Repo.visible(all)
        val existing = HashSet<String>()
        val existingDirs = HashSet<String>()
        for (m in vis) {
            existing.add(m.path)
            existingDirs.add(m.dir)
        }
        selected.retainAll(existing)
        selFolders.retainAll(existingDirs)
        val cf = currentFolder
        if (cf != null && vis.none { it.dir == cf }) currentFolder = null

        val rows = ArrayList<Row>()
        val media: List<MediaItem>
        val inv = app.inverted(orderKey())
        shownFolders = emptyList()

        when {
            tab == 0 && currentFolder == null -> {
                var folders = Repo.folders(vis, app.hiddenFolders())
                folders = folders.sortedWith { a, b -> a.name.compareTo(b.name, ignoreCase = true) }
                if (inv) folders = folders.reversed()
                for (f in folders) rows.add(Row.Folder(f))
                shownFolders = folders
                media = emptyList()
            }
            tab == 0 -> {
                media = sortDate(vis.filter { it.dir == currentFolder }, inv)
                for (m in media) rows.add(Row.Media(m))
            }
            tab == 1 -> {
                media = sortDate(vis, inv)
                val fmt = SimpleDateFormat("EEEE d 'de' MMMM 'de' yyyy", Locale("es", "AR"))
                var last = ""
                for (m in media) {
                    val d = fmt.format(java.util.Date(m.dateMs))
                    if (d != last) {
                        last = d
                        rows.add(Row.Header(d.replaceFirstChar { it.uppercaseChar() }))
                    }
                    rows.add(Row.Media(m))
                }
            }
            tab == 2 -> {
                media = sortName(vis, inv)
                var last = ""
                for (m in media) {
                    val c = m.name.firstOrNull()?.uppercaseChar()
                    val key = if (c != null && c.isLetter()) c.toString() else "#"
                    if (key != last) {
                        last = key
                        rows.add(Row.Header(key))
                    }
                    rows.add(Row.Media(m))
                }
            }
            else -> {
                media = sortDate(vis, inv)
                for (m in media) rows.add(Row.Media(m))
            }
        }
        shown = media
        grid.spanCount = computeSpan()
        adapter.submit(rows)

        txtEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        for (i in tabButtons.indices) tabButtons[i].isSelected = (i == tab)
        btnOrder.text = when {
            tab == 1 || tab == 3 || (tab == 0 && currentFolder != null) ->
                if (!inv) "Nuevas primero" else "Viejas primero"
            else -> if (!inv) "A → Z" else "Z → A"
        }
        updateBars()
    }

    private fun updateBars() {
        val folderMode = selFolders.isNotEmpty()
        val sel = folderMode || selected.isNotEmpty()
        val n = if (folderMode) selFolders.size else selected.size
        barSel.visibility = if (sel) View.VISIBLE else View.GONE
        barTools.visibility = if (sel) View.GONE else View.VISIBLE
        txtSel.text = if (folderMode) {
            if (n == 1) "1 carpeta" else "$n carpetas"
        } else {
            if (n == 1) "1 elegido" else "$n elegidos"
        }
        btnShare.visibility = if (folderMode) View.GONE else View.VISIBLE
        btnRename.visibility = if (!folderMode && n == 1) View.VISIBLE else View.GONE
        btnInfo.visibility = if (!folderMode && n == 1) View.VISIBLE else View.GONE
        btnProtect.visibility = if (folderMode) View.VISIBLE else View.GONE
        btnPathInfo.visibility = if (folderMode && n == 1) View.VISIBLE else View.GONE
        if (folderMode) {
            val hidden = App.inst.hiddenFolders()
            btnProtect.text = if (selFolders.all { it in hidden }) "Desproteger" else "Proteger"
        }
    }

    private fun clearSelection() {
        selected.clear()
        selFolders.clear()
        adapter.notifyDataSetChanged()
        updateBars()
    }

    private fun toggle(path: String) {
        if (!selected.remove(path)) selected.add(path)
        adapter.notifyDataSetChanged()
        updateBars()
    }

    private fun toggleFolder(dir: String) {
        if (!selFolders.remove(dir)) selFolders.add(dir)
        adapter.notifyDataSetChanged()
        updateBars()
    }

    // ---- Toques ----
    private fun onRowClick(row: Row) {
        when (row) {
            is Row.Folder -> {
                if (selFolders.isNotEmpty()) {
                    toggleFolder(row.f.dir)
                } else {
                    currentFolder = row.f.dir
                    render()
                    recycler.scrollToPosition(0)
                }
            }
            is Row.Media -> {
                if (selected.isNotEmpty()) toggle(row.m.path) else openViewer(row.m)
            }
            is Row.Header -> {}
        }
    }

    // Dejar apretado: elige la foto o la carpeta.
    private fun onRowLong(row: Row) {
        when (row) {
            is Row.Media -> toggle(row.m.path)
            is Row.Folder -> toggleFolder(row.f.dir)
            is Row.Header -> {}
        }
    }

    private fun openViewer(m: MediaItem) {
        App.viewerList = shown.map { it.path }
        val idx = shown.indexOfFirst { it.path == m.path }.coerceAtLeast(0)
        startActivity(Intent(this, ViewerActivity::class.java).putExtra("index", idx))
    }

    // ---- Acciones sobre fotos y videos elegidos ----
    private fun confirmDelete() {
        val n = selected.size
        AlertDialog.Builder(this)
            .setTitle("Borrar")
            .setMessage("¿Borrar ${if (n == 1) "1 archivo" else "$n archivos"}? No se puede deshacer.")
            .setPositiveButton("Borrar") { _, _ ->
                val list = selected.toList()
                Z.busy(this, "Borrando…", { FileOps.delete(this, list) }) { cant ->
                    Z.toast(this, "Borrados: ${cant ?: 0}")
                    clearSelection()
                    reload()
                }
            }
            .setNegativeButton("Cancelar", null)
            .create().showZ()
    }

    private fun transfer(move: Boolean) {
        val folders = Repo.folders(Repo.visible(all), App.inst.hiddenFolders())
        Z.pickFolder(this, if (move) "Mover a…" else "Copiar a…", folders) { dir ->
            val list = selected.toList()
            Z.busy(this, if (move) "Moviendo…" else "Copiando…", {
                FileOps.transfer(this, list, dir, move)
            }) { cant ->
                Z.toast(this, (if (move) "Movidos: " else "Copiados: ") + (cant ?: 0))
                clearSelection()
                reload()
            }
        }
    }

    private fun renameSelected() {
        val p = selected.firstOrNull() ?: return
        val f = File(p)
        Z.askText(this, "Renombrar", f.nameWithoutExtension, "Nombre", "Renombrar") { n ->
            if (n.isBlank() || n.contains('/')) {
                Z.toast(this, "Nombre inválido")
                return@askText
            }
            App.io.execute {
                val r = FileOps.rename(this, p, n)
                App.main.post {
                    if (r == null) {
                        Z.toast(this, "No se pudo renombrar (¿ya existe ese nombre?)")
                    } else {
                        clearSelection()
                        reload()
                    }
                }
            }
        }
    }

    // ---- Acciones sobre carpetas enteras ----
    private fun confirmDeleteFolders() {
        val dirs = selFolders.toList()
        val set = dirs.toHashSet()
        val files = Repo.visible(all).filter { it.dir in set }.map { it.path }
        AlertDialog.Builder(this)
            .setTitle("Borrar carpetas")
            .setMessage(
                "¿Borrar ${if (dirs.size == 1) "1 carpeta" else "${dirs.size} carpetas"} " +
                    "con ${files.size} archivos adentro? Se borran las fotos y los videos. No se puede deshacer."
            )
            .setPositiveButton("Borrar") { _, _ ->
                Z.busy(this, "Borrando carpetas…", {
                    var n = 0
                    for (d in dirs) {
                        val mine = files.filter { File(it).parent == d }
                        n += FileOps.deleteFolder(this, File(d), mine)
                        if (!File(d).exists()) App.inst.setHidden(d, false)
                    }
                    n
                }) { cant ->
                    Z.toast(this, "Archivos borrados: ${cant ?: 0}")
                    clearSelection()
                    reload()
                }
            }
            .setNegativeButton("Cancelar", null)
            .create().showZ()
    }

    // Mueve o copia las carpetas elegidas (enteras) adentro de otra carpeta.
    private fun transferFolders(move: Boolean) {
        val dirs = selFolders.toList()
        val folders = Repo.folders(Repo.visible(all), App.inst.hiddenFolders())
            .filter { f -> dirs.none { FileOps.isInside(File(f.dir), File(it)) } }
        Z.pickFolder(
            this,
            if (move) "Mover la carpeta adentro de…" else "Copiar la carpeta adentro de…",
            folders
        ) { dest ->
            Z.busy(this, if (move) "Moviendo carpetas…" else "Copiando carpetas…", {
                var n = 0
                val app = App.inst
                for (d in dirs) {
                    val protectedSrc = Repo.isHidden(d, app.hiddenFolders())
                    val r = FileOps.transferFolder(this, File(d), dest, move)
                    if (r != null) {
                        n++
                        if (move) app.renameHidden(d, r) else if (protectedSrc) app.setHidden(r, true)
                    }
                }
                n
            }) { cant ->
                val c = cant ?: 0
                val verbo = if (move) "movidas" else "copiadas"
                Z.toast(this, if (c == 0) "No se pudo (¿ya está ahí?)" else "Carpetas $verbo: $c")
                clearSelection()
                reload()
            }
        }
    }

    private fun protectSelected() {
        val app = App.inst
        val dirs = selFolders.toList()
        val hidden = app.hiddenFolders()
        if (dirs.all { it in hidden }) {
            for (d in dirs) app.setHidden(d, false)
            Z.toast(this, "Carpetas desprotegidas")
            clearSelection()
            render()
            return
        }
        if (!app.hasPassword()) {
            Z.createPassword(this) { doProtect(dirs) }
            return
        }
        doProtect(dirs)
    }

    private fun doProtect(dirs: List<String>) {
        for (d in dirs) App.inst.setHidden(d, true)
        Z.toast(this, "Carpetas protegidas. Para verlas: 10 toques en la pantalla y la contraseña")
        clearSelection()
        render()
    }
}
