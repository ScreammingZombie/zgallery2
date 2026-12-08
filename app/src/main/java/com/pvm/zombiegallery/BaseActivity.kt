package com.pvm.zombiegallery

import android.view.MotionEvent
import androidx.appcompat.app.AppCompatActivity

// Todas las pantallas cuentan los toques: 10 seguidos abren el dialogo de carpetas ocultas.
open class BaseActivity : AppCompatActivity() {

    // Se llama cuando se bloquean o desbloquean las carpetas ocultas.
    open fun onLockChanged() {}

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && App.inst.registerTap()) {
            Z.passwordDialog(this)
            return true
        }
        return super.dispatchTouchEvent(ev)
    }
}
