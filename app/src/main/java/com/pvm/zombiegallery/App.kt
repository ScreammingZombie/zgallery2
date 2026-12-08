package com.pvm.zombiegallery

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.security.SecureRandom
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class App : Application() {

    lateinit var prefs: SharedPreferences
        private set

    // Fuente de los botones. Si falta el archivo, usa la del sistema en negrita.
    var scary: Typeface = Typeface.DEFAULT_BOLD
        private set

    // Carpetas ocultas visibles mientras la app esta abierta.
    var unlocked: Boolean = false
        private set

    private var startedCount = 0
    private var tapCount = 0
    private var lastTap = 0L

    override fun onCreate() {
        super.onCreate()
        inst = this
        prefs = getSharedPreferences("zombie_gallery", Context.MODE_PRIVATE)
        scary = try {
            Typeface.createFromAsset(assets, "fonts/Scary_Zombie.ttf")
        } catch (e: Exception) {
            Typeface.DEFAULT_BOLD
        }
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedCount++
            }

            override fun onActivityStopped(activity: Activity) {
                startedCount--
                if (startedCount <= 0) {
                    // Si la app queda en segundo plano, se vuelven a ocultar las carpetas.
                    main.postDelayed({ if (startedCount <= 0) unlocked = false }, 2000)
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    // ---- 10 toques seguidos en cualquier parte de la pantalla ----
    fun registerTap(): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - lastTap > 800) tapCount = 0
        lastTap = now
        tapCount++
        if (tapCount >= 10) {
            tapCount = 0
            return true
        }
        return false
    }

    // ---- Contrasena de carpetas ocultas ----
    fun hasPassword(): Boolean = prefs.getString("pw_hash", null) != null

    fun setPassword(pw: String) {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        prefs.edit()
            .putString("pw_salt", hex(salt))
            .putString("pw_hash", hash(pw, salt))
            .apply()
    }

    fun checkPassword(pw: String): Boolean {
        val saltHex = prefs.getString("pw_salt", null) ?: return false
        val saved = prefs.getString("pw_hash", null) ?: return false
        return hash(pw, unhex(saltHex)) == saved
    }

    fun unlock() {
        unlocked = true
    }

    fun lock() {
        unlocked = false
    }

    private fun hash(pw: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pw.toCharArray(), salt, 60000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return hex(bytes)
    }

    private fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }

    private fun unhex(s: String): ByteArray =
        ByteArray(s.length / 2) { i -> s.substring(i * 2, i * 2 + 2).toInt(16).toByte() }

    // ---- Carpetas ocultas ----
    fun hiddenFolders(): Set<String> = prefs.getStringSet("hidden", emptySet()) ?: emptySet()

    fun setHidden(dir: String, hide: Boolean) {
        val s = HashSet(hiddenFolders())
        if (hide) s.add(dir) else s.remove(dir)
        prefs.edit().putStringSet("hidden", s).apply()
    }

    // Cuando se mueve una carpeta, la proteccion la sigue a su nueva ruta.
    fun renameHidden(old: String, new: String) {
        val s = HashSet<String>()
        var changed = false
        for (h in hiddenFolders()) {
            if (h == old || h.startsWith("$old/")) {
                s.add(new + h.removePrefix(old))
                changed = true
            } else {
                s.add(h)
            }
        }
        if (changed) prefs.edit().putStringSet("hidden", s).apply()
    }

    // ---- Orden invertido por pestana ----
    fun inverted(key: String): Boolean = prefs.getBoolean("inv_$key", false)

    fun setInverted(key: String, v: Boolean) {
        prefs.edit().putBoolean("inv_$key", v).apply()
    }

    companion object {
        lateinit var inst: App
        val io: ExecutorService = Executors.newFixedThreadPool(3)
        val main = Handler(Looper.getMainLooper())

        // Lista que se le pasa al visor (en el orden en que se ve en pantalla).
        var viewerList: List<String> = emptyList()
    }
}
