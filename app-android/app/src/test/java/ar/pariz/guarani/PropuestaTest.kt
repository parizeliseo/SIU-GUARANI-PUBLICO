package ar.pariz.guarani

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config as RConfig
import javax.crypto.KeyGenerator

/**
 * Un usuario con dos propuestas (como en el IUGNA: Licenciatura y Diplomatura). Cada cuenta sigue una sola
 * y nunca se mezclan sus notas ni sus exámenes. Los nombres son los que muestra Guaraní, con sus abreviaturas.
 */
@RunWith(RobolectricTestRunner::class)
@RConfig(sdk = [34])
class PropuestaTest {
    private val LIC = "Licenciatura en Gestión y Seguridad de las Tecnologías de la Información"
    private val DIP = "Diplomatura Universitaria en Seguridad y Desarrollo de Fronteras"
    private val DIP_CORTA = "Dip. Univ. en Seguridad y Desar. De Fronteras"
    private lateinit var c: Context

    @Before fun prep() {
        c = ApplicationProvider.getApplicationContext()
        Boveda.reiniciar(); Boveda.claveDe = { KeyGenerator.getInstance("AES").apply { init(256) }.generateKey() }
        shadowOf(c as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Notifier.createChannels(c)
    }

    @Test fun reconoceAbreviaturasYCortes() {
        assertTrue(Lector.mismaPropuesta(DIP_CORTA, DIP))
        assertFalse(Lector.mismaPropuesta(DIP_CORTA, LIC))
        assertFalse(Lector.mismaPropuesta(LIC, DIP))
        assertTrue(Lector.esLaElegida("Licenciatura en gestión y seguridad de l...", LIC))
        assertTrue(Lector.esLaElegida("Licenciatura en gestión y seguridad de l…", LIC))
        assertFalse(Lector.esLaElegida("Licenciatura en gestión y seguridad de l...", DIP))
        assertTrue(Lector.esLaElegida("(D-SDF) $DIP", DIP))
        val dos = listOf(LIC, DIP)
        assertEquals(LIC, Lector.elegirPropuesta("Licenciatura", dos))      // escrita a mano, corta
        assertEquals(DIP, Lector.elegirPropuesta(DIP_CORTA, dos))
        assertNull(Lector.elegirPropuesta("Diplomatura", listOf(DIP, "Diplomatura en Catástrofe y Riesgos")))   // ambigua
        assertNull(Lector.elegirPropuesta("Ingeniería", dos))
    }

    /** «Mis inscripciones» trae las filas de todas las propuestas: cada cuenta se queda con las suyas. */
    @Test fun filtraLasFilasDeOtraPropuesta() {
        val t = Scraper.Table("Exámenes - Turnos de exámenes vigentes",
            listOf("Fecha inscripción", "Año", "Turno", "Llamado", "Propuesta", "Actividad", "Mesa", "Fecha de examen", "Estado"),
            listOf(listOf("16/11/2026 05:11:35", "2026", "Ciclos Nov Dic", "Llamado 2", "Licenciatura en Gestión y Seguridad de las Tecnologías de la Información - Ciclo de Complementación",
                    "Instrumentos y Mediciones (GSTI-106)", "Instrumentos y Mediciones", "02/12/2026", "Aceptada"),
                listOf("21/09/2026 10:50", "2026", "2do cuatrimestre", "Llamado 1", DIP_CORTA, "El Fenómeno Delictivo en la Frontera (DDF-3)", "", "05/12/2026", "Aceptada")))
        val p = Scraper.Page("https://siu.iugna.edu.ar/autogestion/inscripciones", "Mis inscripciones", "", tables = listOf(t))
        assertEquals(listOf("Instrumentos y Mediciones (GSTI-106)"), Lector.filtrarPropuesta(p, LIC).tables[0].rows.map { it[5] })
        assertEquals(listOf("El Fenómeno Delictivo en la Frontera (DDF-3)"), Lector.filtrarPropuesta(p, DIP).tables[0].rows.map { it[5] })
        // Los exámenes de cada cuenta son solo los suyos.
        assertEquals(listOf("Instrumentos y Mediciones"), Lector.eventos(listOf(Lector.filtrarPropuesta(p, LIC))).map { it.materia })
        assertEquals(listOf("El Fenómeno Delictivo en la Frontera"), Lector.eventos(listOf(Lector.filtrarPropuesta(p, DIP))).map { it.materia })
    }

    /** Dos cuentas con el mismo usuario: la segunda queda fija en la propuesta que no usa la primera. */
    @Test fun cuentasHermanasEnPropuestasDistintas() {
        val a = Profile("pa", "Licenciatura", "IUGNA", "https://siu.iugna.edu.ar/autogestion/", true)
        val b = Profile("pb", "Diplomatura", "IUGNA", "https://siu.iugna.edu.ar/autogestion/", true)
        Profiles.save(c, a, "30123456", "x"); Profiles.save(c, b, "30123456", "x")
        Store.setTexto(c, "pa", "propuesta_fija", LIC)
        Store.putResumen(c, "pa", JSONObject().put("propuestas", JSONArray(listOf(LIC, DIP))))
        Profiles.asignarPropuesta(c, b)
        assertEquals(DIP, Profiles.propuestaDe(c, b))
        // Un apodo escrito a mano que no es una propuesta no rompe nada: se usa la fija.
        assertEquals(LIC, Profiles.propuestaDe(c, a.copy(carrera = "Mi carrera")))
        assertEquals("Licenciatura", Profiles.propuestaDe(c, a.copy(carrera = "Licenciatura")))     // la elige el lector
        assertEquals(LIC, Lector.elegirPropuesta("Licenciatura", Profiles.propuestasDelUsuario(c, a)))
    }

    /** Al actualizar desde la 1.7, lo mezclado se arma de nuevo una vez, sin avisos falsos. */
    @Test fun rehaceSinAvisarYSoloConSuPropuesta() {
        val p = Profile("pr", "Licenciatura", "IUGNA", "https://siu.iugna.edu.ar/autogestion/", true)
        Profiles.save(c, p, "30123456", "x"); Profiles.setActive(c, p.id)
        // Estado de la 1.7: notas mezcladas, ya avisadas.
        Store.put(c, p.id, "materias", JSONArray().put(JSONObject().put("materia", "El Fenómeno Delictivo en la Frontera").put("cat", "aprobada")))
        listOf("notas_init", "fechas_init", "first_ok", "lectura_v2").forEach { Store.setFlag(c, p.id, it, true) }
        val hist = Scraper.Page("https://siu.iugna.edu.ar/autogestion/historia_academica", "Historia académica",
            "Instrumentos y Mediciones (GSTI-106)\nExamen - 9,00 (Nueve) Aprobado 02/12/2026")
        val r = Scraper.Result(Scraper.State.OK, listOf(hist), listOf(hist.url), propuesta = LIC, propuestas = listOf(LIC, DIP))
        Analyzer(c, p).process(r)
        val nm = c.getSystemService(NotificationManager::class.java)
        assertTrue("no tiene que avisar al rehacer", shadowOf(nm).allNotifications.isEmpty())
        val mats = Store.get(c, p.id, "materias")
        assertTrue(mats.contains("Instrumentos y Mediciones")); assertFalse(mats.contains("Fenómeno"))
        assertEquals(LIC, Profiles.propuestaFija(c, p.id))
        assertTrue(Store.flag(c, p.id, "lectura_v3"))
    }

    /** Si Guaraní no deja elegir la propuesta, no se lee nada (y no se marca la sesión como vencida). */
    @Test fun sinPropuestaNoSeLee() {
        val p = Profile("pn", "Diplomatura", "IUGNA", "https://siu.iugna.edu.ar/autogestion/", true, DIP)
        Profiles.save(c, p, "30123456", "x")
        Analyzer(c, p).process(Scraper.Result(Scraper.State.PROPUESTA, emptyList(), emptyList(), "No se pudo elegir la propuesta «$DIP» en Guaraní"))
        assertTrue(Store.status(c, p.id).contains("para no mezclar"))
        assertNotEquals("vencida", Store.resumen(c, p.id).optString("sesion"))
    }

    /** Cada aviso abre su destino: una nota nueva, esa materia; un cambio en una página, esa página. */
    @Test fun avisosConDestino() {
        val p = Profile("pd", "Licenciatura", "IUGNA", "https://siu.iugna.edu.ar/autogestion/", true)
        Profiles.save(c, p, "30123456", "x"); Profiles.setActive(c, p.id)
        val url = "https://siu.iugna.edu.ar/autogestion/inasistencias"
        val ina = { t: String -> Scraper.Page(url, "SIU Guaraní - Inasistencias", t) }
        val hist = { t: String -> Scraper.Page("https://siu.iugna.edu.ar/autogestion/historia_academica", "Historia académica", t) }
        fun ronda(h: String, i: String) = Analyzer(c, p).process(Scraper.Result(Scraper.State.OK, listOf(hist(h), ina(i)), listOf(url), propuesta = LIC))
        ronda("Instrumentos y Mediciones (GSTI-106)\nEn curso", "Instrumentos y Mediciones: 0 faltas")
        ronda("Instrumentos y Mediciones (GSTI-106)\nExamen - 9,00 (Nueve) Aprobado 02/12/2026", "Instrumentos y Mediciones: 1 falta")
        val nm = c.getSystemService(NotificationManager::class.java)
        val avisos = shadowOf(nm).allNotifications
        fun destino(n: Notification) = shadowOf(n.contentIntent as PendingIntent).savedIntent
        val nota = avisos.single { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("notas") }
        assertEquals("materias", destino(nota).getStringExtra("ir"))
        val cambio = avisos.single { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("inasistencias") }
        assertEquals(url, destino(cambio).getStringExtra("url"))
        // Cada aviso con su propio código: Android no mezcla un destino con otro.
        val codigos = avisos.flatMap { n -> listOf(n.contentIntent) + (n.actions ?: emptyArray()).map { it.actionIntent } }.map { shadowOf(it).requestCode }
        assertEquals(codigos.size, codigos.toSet().size)
    }
}
