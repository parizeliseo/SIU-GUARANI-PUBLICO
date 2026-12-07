package ar.pariz.guarani

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config as RConfig
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Lo nuevo de la 1.7: widget, planilla, silencio de noche, tema y atajos del ícono. */
@RunWith(RobolectricTestRunner::class)
@RConfig(sdk = [34])
class NovedadesTest {
    private val c: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var prof: Profile

    @Before fun prep() {
        WorkManagerTestInitHelper.initializeTestWorkManager(c, Configuration.Builder().build())
        prof = Profile("w1", "Licenciatura", "IUGNA", "https://siu.iugna.edu.ar/autogestion/", true)
        Profiles.save(c, prof, null, null); Profiles.setActive(c, prof.id)
    }

    private fun datosDeEjemplo() {
        Store.putResumen(c, prof.id, JSONObject().put("promedio", 8.25).put("avance_pct", 37.5).put("ultima_revision", "2026-11-27T23:10:00-03:00"))
        Store.put(c, prof.id, "materias", JSONArray()
            .put(JSONObject().put("codigo", "GSTI-106").put("materia", "Instrumentos y Mediciones").put("cat", "aprobada").put("estado", "Aprobada").put("nota", 9).put("fecha", "2026-07-10").put("anio", "1").put("periodo", "2.º cuatrimestre"))
            .put(JSONObject().put("codigo", "GSTI-101").put("materia", "Matemática; parte \"A\"").put("cat", "promocionada").put("estado", "Promocionada").put("nota", 7.5).put("fecha", "2026-06-02"))
            .put(JSONObject().put("codigo", "GSTI-110").put("materia", "Base de Datos").put("cat", "en_curso").put("estado", "En curso").put("nota", JSONObject.NULL)))
        Store.put(c, prof.id, "calendario", JSONArray()
            .put(JSONObject().put("fecha", "2026-11-20").put("evento", "Examen viejo"))
            .put(JSONObject().put("fecha", "2026-12-02").put("hora", "09:00").put("evento", "Examen: Instrumentos y Mediciones")))
        Store.put(c, prof.id, "habilitaciones", JSONArray()
            .put(JSONObject().put("tipo", "examen").put("materia", "Geopolítica").put("estado", "abierta"))
            .put(JSONObject().put("tipo", "examen").put("materia", "Inglés I").put("estado", "abierta"))
            .put(JSONObject().put("tipo", "examen").put("materia", "Ética").put("estado", "cerrada")))
    }

    @Test fun widgetMuestraLoImportante() {
        datosDeEjemplo()
        val d = Widget.datos(c, LocalDate.of(2026, 11, 27))!!
        assertEquals("8,25", d.promedio)
        assertEquals("37,5 %", d.avance)
        assertEquals("2", d.aprobadas)
        assertEquals("Examen en 5 días: Instrumentos y Mediciones · 09:00 h", d.examen)
        assertEquals("Inscripción abierta: Geopolítica (+1)", d.inscripciones)
        assertEquals("Revisado 27/11 23:10", d.revision)
        // Las vistas se arman sin errores (las mismas que dibuja el teléfono).
        val v = Widget.vistas(c).apply(c, null)
        assertEquals("8,25", v.findViewById<TextView>(R.id.w_promedio).text.toString())
        assertEquals("Inscripción abierta: Geopolítica (+1)", v.findViewById<TextView>(R.id.w_carrera).text.toString())
    }

    @Test fun widgetSinCuenta() {
        Profiles.delete(c, prof.id)
        assertNull(Widget.datos(c))
        val v = Widget.vistas(c).apply(c, null)
        assertEquals("Tocá para agregar tu cuenta", v.findViewById<TextView>(R.id.w_carrera).text.toString())
    }

    @Test fun planillaParaExcel() {
        datosDeEjemplo()
        val csv = Compartir.csv("IUGNA", "Licenciatura", Store.arr(c, prof.id, "materias"))
        assertTrue(csv.startsWith("﻿"))
        val l = csv.removePrefix("﻿").split("\r\n")
        assertEquals("Código;Materia;Año;Período;Estado;Nota;Fecha;Detalle", l[3])
        assertEquals("GSTI-106;Instrumentos y Mediciones;1.er año;2.º cuatrimestre;Aprobada;9;10/07/2026;", l[4])
        assertEquals("GSTI-101;\"Matemática; parte \"\"A\"\"\";;;Promocionada;7,5;02/06/2026;", l[5])
        assertEquals("GSTI-110;Base de Datos;;;En curso;;;", l[6])
    }

    @Test fun silencioDeNoche() {
        assertFalse(Config.enSilencio(c, 2))               // apagado por defecto
        Config.setSilencioNoche(c, true)
        assertTrue(Config.enSilencio(c, 23)); assertTrue(Config.enSilencio(c, 2)); assertTrue(Config.enSilencio(c, 6))
        assertFalse(Config.enSilencio(c, 7)); assertFalse(Config.enSilencio(c, 15)); assertFalse(Config.enSilencio(c, 22))
    }

    @Test fun tema() {
        assertEquals(0, Config.tema(c))
        Config.setTema(c, 2)
        assertEquals(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES, androidx.appcompat.app.AppCompatDelegate.getDefaultNightMode())
        Config.setTema(c, 0)
        assertEquals(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, androidx.appcompat.app.AppCompatDelegate.getDefaultNightMode())
    }

    /** Atajos del ícono: sin datos de por medio, así que valen aunque no los arme la app. */
    @Test(timeout = 120_000) fun atajos() {
        val web = Intent(c, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("tab", "web")
        val act = Robolectric.buildActivity(MainActivity::class.java, web).setup().get()
        repeat(4) { shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS) }
        assertEquals(R.id.nav_web, act.findViewById<BottomNavigationView>(R.id.nav).selectedItemId)

        val rev = Intent(c, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("accion", "revisar")
        val act2 = Robolectric.buildActivity(MainActivity::class.java, rev).setup().get()
        repeat(4) { shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS) }
        assertEquals(R.id.nav_dash, act2.findViewById<BottomNavigationView>(R.id.nav).selectedItemId)
        val trabajos = WorkManager.getInstance(c).getWorkInfosByTag(CheckWorker.TAG).get()
        assertTrue("no se pidió la revisión", trabajos.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING })
    }

    /** El botón del widget solo funciona si lo armó la app. */
    @Test fun botonDelWidgetFirmado() {
        Widget().onReceive(c, Intent(c, Widget::class.java).setAction(Widget.REVISAR))
        assertTrue(WorkManager.getInstance(c).getWorkInfosByTag(CheckWorker.TAG).get().isEmpty())
        Widget().onReceive(c, Seguridad.firmar(c, Intent(c, Widget::class.java).setAction(Widget.REVISAR)))
        assertFalse(WorkManager.getInstance(c).getWorkInfosByTag(CheckWorker.TAG).get().isEmpty())
    }
}
