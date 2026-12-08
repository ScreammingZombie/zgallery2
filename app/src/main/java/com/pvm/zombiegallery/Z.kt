package com.pvm.zombiegallery

import android.app.Activity
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Environment
import android.text.InputType
import android.text.format.Formatter
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun AlertDialog.showZ(): AlertDialog {
    show()
    val tf = App.inst.scary
    for (b in intArrayOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)) {
        getButton(b)?.typeface = tf
    }
    return this
}

object Z {

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    fun toast(ctx: Context, s: String) {
        Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()
    }

    // Pone la fuente zombie en todos los botones de una pantalla.
    fun applyFont(root: View) {
        if (root is Button) {
            root.typeface = App.inst.scary
        } else if (root is ViewGroup) {
            for (i in 0 until root.childCount) applyFont(root.getChildAt(i))
        }
    }

    fun askText(
        act: Activity, title: String, initial: String, hint: String,
        okText: String, onOk: (String) -> Unit
    ) {
        val et = EditText(act)
        et.setText(initial)
        et.setSingleLine()
        et.hint = hint
        et.setSelection(et.text.length)
        val box = FrameLayout(act)
        box.setPadding(dp(act, 20), dp(act, 8), dp(act, 20), 0)
        box.addView(et)
        AlertDialog.Builder(act)
            .setTitle(title)
            .setView(box)
            .setPositiveButton(okText) { _, _ -> onOk(et.text.toString().trim()) }
            .setNegativeButton("Cancelar", null)
            .create().showZ()
    }

    private fun passField(act: Activity, hint: String): EditText {
        val et = EditText(act)
        et.hint = hint
        et.setSingleLine()
        et.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        return et
    }

    fun createPassword(act: BaseActivity, onDone: () -> Unit) {
        val app = App.inst
        val a = passField(act, "Contraseña")
        val b = passField(act, "Repetir contraseña")
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(act, 20), dp(act, 8), dp(act, 20), 0)
        box.addView(a)
        box.addView(b)
        AlertDialog.Builder(act)
            .setTitle(if (app.hasPassword()) "Nueva contraseña" else "Creá una contraseña")
            .setView(box)
            .setPositiveButton("Guardar") { _, _ ->
                val p1 = a.text.toString()
                val p2 = b.text.toString()
                if (p1.length < 4) {
                    toast(act, "Poné al menos 4 caracteres")
                } else if (p1 != p2) {
                    toast(act, "Las contraseñas no coinciden")
                } else {
                    app.setPassword(p1)
                    app.unlock()
                    toast(act, "Contraseña guardada")
                    onDone()
                    act.onLockChanged()
                }
            }
            .setNegativeButton("Cancelar", null)
            .create().showZ()
    }

    // Se llama despues de 10 toques seguidos.
    fun passwordDialog(act: BaseActivity) {
        val app = App.inst
        if (!app.hasPassword()) {
            createPassword(act) {}
            return
        }
        if (app.unlocked) {
            AlertDialog.Builder(act)
                .setTitle("Carpetas ocultas")
                .setItems(arrayOf("Volver a ocultarlas", "Cambiar contraseña")) { _, w ->
                    if (w == 0) {
                        app.lock()
                        act.onLockChanged()
                    } else {
                        createPassword(act) {}
                    }
                }
                .setNegativeButton("Cerrar", null)
                .create().showZ()
            return
        }
        val et = passField(act, "Contraseña")
        val box = FrameLayout(act)
        box.setPadding(dp(act, 20), dp(act, 8), dp(act, 20), 0)
        box.addView(et)
        AlertDialog.Builder(act)
            .setTitle("Carpetas ocultas")
            .setView(box)
            .setPositiveButton("Entrar") { _, _ ->
                if (app.checkPassword(et.text.toString())) {
                    app.unlock()
                    toast(act, "Carpetas ocultas visibles")
                    act.onLockChanged()
                } else {
                    toast(act, "Contraseña incorrecta")
                }
            }
            .setNegativeButton("Cancelar", null)
            .create().showZ()
    }

    // Elegir carpeta destino para mover o copiar.
    fun pickFolder(act: Activity, title: String, folders: List<FolderItem>, onPick: (File) -> Unit) {
        val sorted = folders.sortedBy { it.name.lowercase() }
        val labels = ArrayList<String>()
        labels.add("+ Carpeta nueva…")
        for (f in sorted) {
            val parent = File(f.dir).parentFile?.name ?: ""
            labels.add("${f.name}  —  $parent  (${f.count})")
        }
        AlertDialog.Builder(act)
            .setTitle(title)
            .setItems(labels.toTypedArray()) { _, w ->
                if (w == 0) {
                    askText(act, "Carpeta nueva", "", "Nombre", "Crear") { n ->
                        if (n.isBlank() || n.contains('/')) {
                            toast(act, "Nombre inválido")
                        } else {
                            val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                            onPick(File(base, n))
                        }
                    }
                } else {
                    onPick(File(sorted[w - 1].dir))
                }
            }
            .setNegativeButton("Cancelar", null)
            .create().showZ()
    }

    // Muestra "trabajando" mientras corre algo pesado en segundo plano.
    fun <T> busy(act: Activity, msg: String, work: () -> T, done: (T?) -> Unit) {
        val tv = TextView(act)
        tv.text = msg
        tv.textSize = 16f
        tv.setTextColor(act.resources.getColor(R.color.z_text, act.theme))
        tv.setPadding(dp(act, 24), dp(act, 20), dp(act, 24), dp(act, 20))
        val dlg = AlertDialog.Builder(act).setView(tv).setCancelable(false).create()
        dlg.show()
        App.io.execute {
            val r: T? = try {
                work()
            } catch (e: Throwable) {
                null
            }
            App.main.post {
                if (!act.isFinishing && !act.isDestroyed) dlg.dismiss()
                done(r)
            }
        }
    }

    private fun duration(ms: Long): String {
        val s = ms / 1000
        return "%d:%02d".format(s / 60, s % 60)
    }

    fun showInfo(act: Activity, item: MediaItem) {
        App.io.execute {
            val f = File(item.path)
            val sb = StringBuilder()
            sb.append("Nombre: ").append(f.name).append('\n')
            sb.append("Ruta: ").append(f.parent ?: "").append('\n')
            sb.append("Tamaño: ").append(Formatter.formatFileSize(act, f.length())).append('\n')
            val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("es", "AR"))
            sb.append("Fecha del archivo: ").append(fmt.format(Date(f.lastModified()))).append('\n')
            if (item.isVideo) {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(item.path)
                    val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    if (w != null && h != null) sb.append("Resolución: ").append(w).append(" x ").append(h).append('\n')
                    if (d != null) sb.append("Duración: ").append(duration(d)).append('\n')
                } catch (e: Exception) {
                    // sin datos
                } finally {
                    try {
                        r.release()
                    } catch (e: Exception) {
                    }
                }
            } else {
                val o = BitmapFactory.Options()
                o.inJustDecodeBounds = true
                BitmapFactory.decodeFile(item.path, o)
                if (o.outWidth > 0) {
                    sb.append("Resolución: ").append(o.outWidth).append(" x ").append(o.outHeight).append('\n')
                }
                try {
                    val e = ExifInterface(item.path)
                    val make = e.getAttribute(ExifInterface.TAG_MAKE)
                    val model = e.getAttribute(ExifInterface.TAG_MODEL)
                    if (make != null || model != null) {
                        sb.append("Cámara: ").append(listOfNotNull(make, model).joinToString(" ")).append('\n')
                    }
                    e.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let { sb.append("Toma: ").append(it).append('\n') }
                    e.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.let { sb.append("Exposición: ").append(it).append(" s\n") }
                    e.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { sb.append("Apertura: f/").append(it).append('\n') }
                    e.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.let { sb.append("ISO: ").append(it).append('\n') }
                    val ll = e.latLong
                    if (ll != null) {
                        sb.append("Ubicación: ").append("%.5f, %.5f".format(Locale.US, ll[0], ll[1])).append('\n')
                    }
                } catch (e: Exception) {
                    // sin EXIF
                }
            }
            val text = sb.toString().trim()
            App.main.post {
                if (!act.isFinishing && !act.isDestroyed) {
                    AlertDialog.Builder(act)
                        .setTitle("Información")
                        .setMessage(text)
                        .setPositiveButton("Cerrar", null)
                        .create().showZ()
                }
            }
        }
    }
}
