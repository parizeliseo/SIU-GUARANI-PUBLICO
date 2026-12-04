package ar.pariz.guarani

import android.content.Context

/** Ajustes generales (valen para todas las cuentas). */
object Config {
    val INTERVALS = listOf(15, 30, 60, 120, 360)
    val INTERVAL_LABELS = listOf("15 minutos", "30 minutos", "1 hora", "2 horas", "6 horas")

    private fun p(c: Context) = c.getSharedPreferences("config", Context.MODE_PRIVATE)

    fun interval(c: Context): Int = p(c).getInt("interval", 30)
    fun notifyAll(c: Context): Boolean = p(c).getBoolean("all", true)
    fun wifiOnly(c: Context): Boolean = p(c).getBoolean("wifi", false)
    /** Tocar Guaraní cada pocos minutos para que la sesión no venza. */
    fun keepAlive(c: Context): Boolean = p(c).getBoolean("keepalive", true)
    /** Vigilancia permanente con notificación fija (para teléfonos que cierran las apps). */
    fun fixed(c: Context): Boolean = p(c).getBoolean("fixed", false)
    const val KEEPALIVE_MIN = 8L

    /** Buscar solo si hay una versión nueva de la app (en el repositorio de GitHub). */
    fun buscarActualizaciones(c: Context): Boolean = p(c).getBoolean("upd", true)
    fun setBuscarActualizaciones(c: Context, v: Boolean) { p(c).edit().putBoolean("upd", v).apply() }
    /** Bajar e instalar sola la versión nueva (si además se buscan versiones nuevas). */
    fun actualizarSolo(c: Context): Boolean = buscarActualizaciones(c) && p(c).getBoolean("upd_auto", true)
    fun actualizarSoloGuardado(c: Context): Boolean = p(c).getBoolean("upd_auto", true)
    fun setActualizarSolo(c: Context, v: Boolean) { p(c).edit().putBoolean("upd_auto", v).apply() }

    /** Silencio de noche: los avisos llegan igual, pero sin sonido ni vibración entre las 23 y las 7. */
    fun silencioNoche(c: Context): Boolean = p(c).getBoolean("noche", false)
    fun setSilencioNoche(c: Context, v: Boolean) { p(c).edit().putBoolean("noche", v).apply() }
    const val NOCHE_DESDE = 23
    const val NOCHE_HASTA = 7
    fun esDeNoche(hora: Int) = hora >= NOCHE_DESDE || hora < NOCHE_HASTA
    fun enSilencio(c: Context, hora: Int = java.time.LocalTime.now(Store.TZ).hour) = silencioNoche(c) && esDeNoche(hora)

    /** Tema: 0 = el del teléfono, 1 = claro, 2 = oscuro. */
    val TEMAS = listOf("Igual que el teléfono", "Claro", "Oscuro")
    fun tema(c: Context): Int = p(c).getInt("tema", 0)
    fun setTema(c: Context, t: Int) { p(c).edit().putInt("tema", t).apply(); aplicarTema(c) }
    fun aplicarTema(c: Context) {
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(when (tema(c)) {
            1 -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
            2 -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            else -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        })
    }

    fun configured(c: Context): Boolean = Profiles.all(c).isNotEmpty()

    fun saveGeneral(c: Context, interval: Int, all: Boolean, wifi: Boolean, keepAlive: Boolean, fixed: Boolean) {
        p(c).edit().putInt("interval", interval).putBoolean("all", all).putBoolean("wifi", wifi)
            .putBoolean("keepalive", keepAlive).putBoolean("fixed", fixed).apply()
    }

    // ----- Lo que guardaba la versión de una sola cuenta (para migrar) -----
    fun legacyUrl(c: Context): String? = if (p(c).getBoolean("configured", false)) p(c).getString("url", null) else null
    fun clearLegacy(c: Context) { p(c).edit().remove("url").remove("configured").apply() }
}
