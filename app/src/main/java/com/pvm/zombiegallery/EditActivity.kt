package com.pvm.zombiegallery

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Bundle
import android.widget.Button
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog

class EditActivity : BaseActivity() {

    private lateinit var crop: CropView
    private lateinit var path: String
    private var bmp: Bitmap? = null
    private var modified = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = intent.getStringExtra("path")
        if (p == null) {
            finish()
            return
        }
        path = p
        setContentView(R.layout.activity_edit)
        Z.applyFont(findViewById(android.R.id.content))
        crop = findViewById(R.id.crop)

        findViewById<Button>(R.id.eLeft).setOnClickListener { rotate(-90f) }
        findViewById<Button>(R.id.eRight).setOnClickListener { rotate(90f) }
        findViewById<Button>(R.id.eFlipH).setOnClickListener { flip(true) }
        findViewById<Button>(R.id.eFlipV).setOnClickListener { flip(false) }
        findViewById<Button>(R.id.eCrop).setOnClickListener { applyCrop() }
        findViewById<Button>(R.id.eSave).setOnClickListener { askSave() }
        findViewById<Button>(R.id.eExit).setOnClickListener { exit() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                exit()
            }
        })

        Z.busy(this, "Abriendo imagen…", { Img.decodeBitmap(path, 4096) }) { b ->
            if (b == null) {
                Z.toast(this, "No se pudo abrir la imagen")
                finish()
            } else {
                bmp = b
                crop.setBitmap(b)
            }
        }
    }

    private fun swap(nb: Bitmap) {
        val old = bmp
        bmp = nb
        modified = true
        crop.setBitmap(nb)
        if (old != null && old !== nb) old.recycle()
    }

    private fun rotate(deg: Float) {
        val b = bmp ?: return
        val m = Matrix()
        m.postRotate(deg)
        swap(Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true))
    }

    private fun flip(horizontal: Boolean) {
        val b = bmp ?: return
        val m = Matrix()
        if (horizontal) m.postScale(-1f, 1f) else m.postScale(1f, -1f)
        swap(Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true))
    }

    private fun applyCrop() {
        val b = bmp ?: return
        if (crop.isFullImage()) {
            Z.toast(this, "Primero mové el recuadro verde")
            return
        }
        val r = crop.cropRect() ?: return
        swap(Bitmap.createBitmap(b, r.left, r.top, r.width(), r.height()))
    }

    private fun askSave() {
        if (bmp == null) return
        if (!modified && crop.isFullImage()) {
            Z.toast(this, "No hay cambios para guardar")
            return
        }
        if (!crop.isFullImage()) {
            // Hay un recuadro sin aplicar: avisar para que no se pierda el recorte.
            AlertDialog.Builder(this)
                .setTitle("Recorte sin aplicar")
                .setMessage("Moviste el recuadro pero no tocaste Recortar. ¿Aplicarlo antes de guardar?")
                .setPositiveButton("Aplicar y guardar") { _, _ ->
                    applyCrop()
                    chooseSave()
                }
                .setNegativeButton("Guardar sin recortar") { _, _ ->
                    if (modified) chooseSave() else Z.toast(this, "No hay cambios para guardar")
                }
                .setNeutralButton("Cancelar", null)
                .create().showZ()
            return
        }
        chooseSave()
    }

    private fun chooseSave() {
        AlertDialog.Builder(this)
            .setTitle("Guardar")
            .setItems(arrayOf("Reemplazar el original", "Guardar como copia")) { _, w ->
                save(w == 1)
            }
            .setNegativeButton("Cancelar", null)
            .create().showZ()
    }

    private fun save(asCopy: Boolean) {
        val b = bmp ?: return
        Z.busy(this, "Guardando…", { FileOps.saveBitmap(this, b, path, asCopy) }) { res ->
            if (res == null) {
                Z.toast(this, "No se pudo guardar")
            } else {
                Z.toast(this, "Guardado")
                setResult(RESULT_OK, Intent().putExtra("path", res).putExtra("copy", asCopy))
                finish()
            }
        }
    }

    private fun exit() {
        if (!modified) {
            finish()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Salir")
            .setMessage("Tenés cambios sin guardar. ¿Salir igual?")
            .setPositiveButton("Salir") { _, _ -> finish() }
            .setNegativeButton("Seguir editando", null)
            .create().showZ()
    }
}
