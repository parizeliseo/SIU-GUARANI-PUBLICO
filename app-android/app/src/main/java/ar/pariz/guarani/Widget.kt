package ar.pariz.guarani

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Widget de la pantalla de inicio: promedio, avance, aprobadas, próximo examen e inscripciones
 * abiertas de la cuenta activa. Se actualiza solo después de cada revisión; el botón revisa ahora.
 */
class Widget : AppWidgetProvider() {

    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = actualizar(c)

    override fun onReceive(c: Context, i: Intent) {
        super.onReceive(c, i)
        // Solo el botón del propio widget (firmado) pide una revisión.
        if (i.action == REVISAR && Seguridad.esPropio(c, i)) {
            Scheduler.checkNow(c)
            actualizar(c, revisando = true)
        }
    }

    data class Datos(
        val cuenta: String, val carrera: String, val promedio: String, val avance: String, val aprobadas: String,
        val examen: String, val inscripciones: String?, val revision: String
    )

    companion object {
        const val REVISAR = "ar.pariz.guarani.widget.REVISAR"

        private fun num(v: Double, dec: Int) = String.format(java.util.Locale.forLanguageTag("es-AR"), "%.${dec}f", v)

        /** Lo que muestra el widget, armado con los datos guardados de la cuenta activa. */
        fun datos(c: Context, hoy: LocalDate = LocalDate.now(Store.TZ)): Datos? {
            val p = Profiles.active(c) ?: return null
            val r = Store.resumen(c, p.id)
            val mats = Store.arr(c, p.id, "materias")
            val aprob = (0 until mats.length()).count { mats.optJSONObject(it)?.optString("cat") in setOf("aprobada", "promocionada") }
            val prom = r.optDouble("promedio").takeIf { !it.isNaN() }?.let { num(it, 2) } ?: "—"
            val av = r.optDouble("avance_pct").takeIf { !it.isNaN() }?.let { num(it, if (it % 1.0 == 0.0) 0 else 1) + " %" } ?: "—"

            val cal = Store.arr(c, p.id, "calendario")
            val prox = (0 until cal.length()).mapNotNull { cal.optJSONObject(it) }
                .mapNotNull { e -> runCatching { LocalDate.parse(e.optString("fecha").take(10)) }.getOrNull()?.let { it to e } }
                .filter { !it.first.isBefore(hoy) }
                .minWithOrNull(compareBy({ it.first }, { it.second.optString("hora") }))
            val examen = prox?.let { (d, e) ->
                val n = ChronoUnit.DAYS.between(hoy, d)
                val cuando = when (n) { 0L -> "hoy"; 1L -> "mañana"; else -> "en $n días" }
                val que = e.optString("evento").ifBlank { e.optString("materia") }.ifBlank { "Examen" }
                    .replace(Regex("^(Examen|Evaluación|Parcial)\\s*:\\s*", RegexOption.IGNORE_CASE), "")
                "Examen $cuando: $que" + (e.optString("hora").takeIf { it.isNotBlank() }?.let { " · $it h" } ?: "")
            } ?: "Sin exámenes con fecha"

            val hab = Store.arr(c, p.id, "habilitaciones")
            val abiertas = (0 until hab.length()).mapNotNull { hab.optJSONObject(it) }.filter { it.optString("estado") == Habilitaciones.ABIERTA }
            val insc = abiertas.takeIf { it.isNotEmpty() }?.let { a ->
                "Inscripción abierta: " + a.first().optString("materia") + (if (a.size > 1) " (+${a.size - 1})" else "")
            }
            val rev = r.optString("ultima_revision").takeIf { it.length >= 16 }?.let {
                "Revisado " + it.substring(8, 10) + "/" + it.substring(5, 7) + " " + it.substring(11, 16)
            } ?: "Todavía no se revisó"
            return Datos(p.nombre.ifBlank { "Guaraní al día" }, Profiles.carreraDe(c, p).ifBlank { p.institucion }, prom, av, aprob.toString(), examen, insc, rev)
        }

        fun vistas(c: Context, revisando: Boolean = false): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_resumen)
            val d = datos(c)
            if (d == null) {
                v.setTextViewText(R.id.w_cuenta, "Guaraní al día")
                v.setTextViewText(R.id.w_carrera, "Tocá para agregar tu cuenta")
                v.setTextViewText(R.id.w_examen, "")
            } else {
                v.setTextViewText(R.id.w_cuenta, d.cuenta)
                // Una inscripción abierta es lo más urgente: ocupa la segunda línea, en dorado.
                if (d.inscripciones != null && !revisando) {
                    v.setTextViewText(R.id.w_carrera, d.inscripciones); v.setTextColor(R.id.w_carrera, 0xFFF2C14E.toInt())
                } else {
                    v.setTextViewText(R.id.w_carrera, (if (revisando) "Revisando Guaraní…" else d.revision) + " · " + d.carrera)
                    v.setTextColor(R.id.w_carrera, 0xFFD8EAE2.toInt())
                }
                v.setTextViewText(R.id.w_promedio, d.promedio)
                v.setTextViewText(R.id.w_avance, d.avance)
                v.setTextViewText(R.id.w_aprobadas, d.aprobadas)
                v.setTextViewText(R.id.w_examen, d.examen)
            }
            val abrir = Seguridad.firmar(c, Intent(c, MainActivity::class.java).putExtra("tab", "dash")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            v.setOnClickPendingIntent(R.id.w_raiz, PendingIntent.getActivity(c, 7001, abrir, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            val rev = Seguridad.firmar(c, Intent(c, Widget::class.java).setAction(REVISAR))
            v.setOnClickPendingIntent(R.id.w_revisar, PendingIntent.getBroadcast(c, 7002, rev, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            return v
        }

        /** Redibuja todos los widgets puestos (no hace nada si no hay ninguno). */
        fun actualizar(c: Context, revisando: Boolean = false) {
            runCatching {
                val m = AppWidgetManager.getInstance(c) ?: return
                val ids = m.getAppWidgetIds(ComponentName(c, Widget::class.java))
                if (ids.isNotEmpty()) m.updateAppWidget(ids, vistas(c, revisando))
            }
        }
    }
}
