package ar.pariz.guarani

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El menú de Guaraní se lee completo, también lo que está dentro de los desplegables ocultos, y cada
 * opción guarda su sección. La página de prueba copia el menú real del IUGNA (Reportes con 13 opciones).
 */
class MenuTest {
    private val menu by lazy { Scraper.menuOf(JSONObject(javaClass.getResource("/guarani/inicio.json")!!.readText())) }

    @Test fun todosLosReportesComoEnLaPagina() {
        val reportes = menu.filter { it.seccion == "Reportes" }.map { it.titulo }
        assertEquals(listOf("Actuación provisoria", "Agenda", "Historia académica", "Inasistencias", "Mis inscripciones",
            "Cronograma de evaluaciones", "Oferta de comisiones", "Plan de estudios", "Seguimiento de Solicitud de Título",
            "Seguimiento de Solicitud de Título en la Secretaría de Educación", "Seguimiento de Tesis",
            "Reporte de Solicitudes de Readmisión", "Promedio y porcentaje de avance en la carrera"), reportes)
    }

    @Test fun seccionesYOpcionesSueltas() {
        assertEquals(listOf("Encuestas pendientes"), menu.filter { it.seccion == "Encuestas" }.map { it.titulo })
        assertEquals(listOf("Solicitar Constancias y Certificados"), menu.filter { it.seccion == "Trámites" }.map { it.titulo })
        assertEquals(listOf("Inscripción a Materias", "Inscripción a Exámenes", "Mis datos personales", "Cursos"),
            menu.filter { it.seccion.isEmpty() }.map { it.titulo })
        assertTrue(menu.all { it.url.startsWith("https://") })
        assertEquals(menu.size, menu.distinctBy { it.url }.size)
    }
}
