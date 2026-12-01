package ar.pariz.guarani

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as RConfig
import javax.crypto.KeyGenerator

/** «Que esté todo»: historia con los filtros de Guaraní, todas las propuestas y las sub-secciones de cada página. */
@RunWith(RobolectricTestRunner::class)
@RConfig(sdk = [34])
class TodoTest {
    private lateinit var c: Context
    @Before fun prep() {
        c = ApplicationProvider.getApplicationContext()
        Boveda.reiniciar(); Boveda.claveDe = { KeyGenerator.getInstance("AES").apply { init(256) }.generateKey() }
    }

    @Test fun historiaConLosFiltrosDeGuarani() {
        val h = Lector.historia(Lector.deHistoria(LectorTest.pagina("historia_academica")))
        val por = h.groupBy({ it.second }, { it.first.nombre })
        assertEquals(listOf("Análisis Matemático I"), por["exa_apr"]); assertEquals(listOf("Análisis Matemático I"), por["exa_des"])
        assertTrue(por["cur_apr"]!!.contains("Análisis Matemático I"))
        assertEquals(listOf("Programación I"), por["cur_prom"])
        assertEquals(1, por["cur_aus"]!!.size); assertEquals(1, por["rec_eqa"]!!.size); assertEquals(1, por["cur_enc"]!!.size)
        // Del más nuevo al más viejo.
        val fechas = h.mapNotNull { it.first.fecha }
        assertEquals(fechas.sortedDescending(), fechas)
        // Reconocimientos que Guaraní separa: resolución, créditos, equivalencia desaprobada.
        fun reg(tipo: String, res: String) = Lector.Reg("X", "X-1", Lector.tipoDeTexto(tipo), Lector.cat(tipo, res)!!, null, "2026-01-01", "historia")
        assertEquals("rec_res", Lector.filtroHistoria(reg("Aprobación por resolución", "Aprobado")))
        assertEquals("rec_cre", Lector.filtroHistoria(reg("Créditos", "Aprobado")))
        assertEquals("rec_eqd", Lector.filtroHistoria(reg("Equivalencia", "Desaprobado")))
        assertEquals("exa_aus", Lector.filtroHistoria(reg("Examen", "Ausente")))
        assertEquals("Examen · Desaprobado", Lector.etiquetaFiltro("exa_des"))
    }

    @Test fun subseccionesDeCadaPagina() {
        val datos = LectorTest.pagina("datos_censales")
        assertEquals(15, datos.subs.size)
        assertEquals(listOf("Datos personales", "Domicilio", "Datos de contacto"), datos.subs.take(3))
        assertTrue(datos.subs.containsAll(listOf("Datos de salud", "Allegados", "Discapacidad")))
        assertEquals(listOf("Materias en curso", "Materias aprobadas", "Cursadas aprobadas", "Historia completa"), LectorTest.pagina("historia_academica").subs)
        assertTrue(LectorTest.pagina("plan_estudio").subs.isEmpty())
        // Quedan guardadas para el Menú, una entrada por página.
        val p = Profile("t1", "Lic", "Ejemplo", "https://guarani.ejemplo.edu.ar/autogestion/", true)
        Profiles.save(c, p, "u", "x")
        Analyzer(c, p).process(Scraper.Result(Scraper.State.OK, listOf(datos, LectorTest.pagina("historia_academica")), emptyList()))
        val sm = JSONArray(Store.get(c, p.id, "submenu"))
        assertEquals(2, sm.length())
        assertEquals("Domicilio", sm.getJSONObject(0).getJSONArray("items").getString(1))
        // Y la historia, movimiento por movimiento.
        assertTrue(Store.get(c, p.id, "historia").contains("\"f\":\"cur_prom\""))
    }

    /** El menú de propuestas de Guaraní: nombres cortados, el ✔ de la elegida y el nombre completo en «title». */
    @Test fun nombresDePropuestas() {
        assertEquals("Licenciatura en gestión y seguridad de l...", Lector.limpio("✔ Licenciatura en gestión y seguridad de l..."))
        assertTrue(Lector.esLaElegida("✔ Licenciatura en gestión y seguridad de l...", "Licenciatura en Gestión y Seguridad de las Tecnologías de la Información"))
        val cuatro = listOf("Curso de nivelación ingreso ciclo de lic...", "Diplomatura en gestión integral de riesg...",
            "Diplomatura universitaria en seguridad y...", "Licenciatura en gestión y seguridad de l...")
        assertEquals("Diplomatura en gestión integral de riesg...", Lector.elegirPropuesta("Diplomatura en Gestión Integral de Riesgos", cuatro))
        assertEquals("Diplomatura universitaria en seguridad y...", Lector.elegirPropuesta("Dip. Univ. en Seguridad y Desar. De Fronteras", cuatro))
        assertEquals("Curso de nivelación ingreso ciclo de lic...", Lector.elegirPropuesta("Curso de nivelación ingreso ciclo de licenciatura", cuatro))
    }
}
