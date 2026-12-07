package ar.pariz.guarani

import org.junit.Assert.*
import org.junit.Test

/** Año, período y ciclo de cada materia, escritos como los escriba cada institución. */
class AnioTest {
    @Test fun anio() {
        for ((t, e) in listOf("1" to "1", "2°" to "2", "3er año" to "3", "1er. Año" to "1", "Primer año" to "1", "SEGUNDO AÑO" to "2",
                "Año 4" to "4", "2.º año" to "2", "1.er año" to "1", "Año: 5" to "5", "Tercer año - Ciclo superior" to "3", "Plan 2019" to "", "Materia" to "", "" to ""))
            assertEquals(t, e, Lector.anioDe(t))
    }

    @Test fun periodo() {
        for ((t, e) in listOf("1er Cuatrimestre" to "1.er cuatrimestre", "2do. cuatrimestre" to "2.º cuatrimestre", "1° Cuat." to "1.er cuatrimestre",
                "1C" to "1.er cuatrimestre", "2C" to "2.º cuatrimestre", "Segundo Cuatrimestre" to "2.º cuatrimestre", "Cuatrimestre 2" to "2.º cuatrimestre",
                "Primer semestre" to "1.er semestre", "3er Trimestre" to "3.er trimestre", "1er Bimestre" to "1.er bimestre", "Anual" to "Anual", "1.er cuatrimestre" to "1.er cuatrimestre", "2.º semestre" to "2.º semestre",
                "ANUAL" to "Anual", "Curso de Verano" to "Curso de verano", "Cuatrimestral" to "Cuatrimestral", "Módulo II" to "Módulo 2", "MODULO 3: Gestión" to "Módulo 3", "Primer módulo" to "Módulo 1", "1 sede" to "1 sede"))
            assertEquals(t, e, Lector.periodoDe(t))
        assertEquals("", Lector.periodoDe("Primer año", estricto = true))
        assertEquals("", Lector.periodoDe("Seguridad Informática", estricto = true))
    }

    @Test fun ciclo() {
        assertEquals("Ciclo de Complementación Curricular", Lector.cicloDe("Ciclo de Complementación Curricular"))
        assertEquals("Ciclo Básico", Lector.cicloDe("Ciclo Básico · Primer año"))
        assertEquals("", Lector.cicloDe("Licenciatura - Ciclo de Complementación"))
    }

    @Test fun planAgrupadoPorTitulos() {
        // Sin columnas Año / Período: los toma de los títulos y de los renglones separadores.
        val regs = Lector.dePlan(LectorTest.pagina("plan_agrupado"))
        val u = regs.associate { it.nombre to (it.anio to it.periodo) }
        assertEquals(6, regs.size)
        assertEquals("1" to "1.er cuatrimestre", u["Estadística y Probabilidad"])
        assertEquals("1" to "1.er cuatrimestre", u["Electromagnetismo"])
        assertEquals("1" to "2.º cuatrimestre", u["Base de Datos"])
        assertEquals("2" to "1.er semestre", u["Seguridad Informática"])
        assertEquals("2" to "Anual", u["Trabajo Integrador Final"])
        // Los renglones separadores no son materias.
        assertTrue(regs.none { it.nombre.contains("semestre", true) || it.nombre == "Anual" })
    }

    @Test fun planConColumnasSigueIgual() {
        val u = Lector.dePlan(LectorTest.pagina("plan_estudio")).associate { it.nombre to (it.anio to it.periodo) }
        assertEquals("1" to "Anual", u["Análisis Matemático I"])
        assertEquals("1" to "1.er cuatrimestre", u["Álgebra y Geometría"])
        assertEquals("2" to "2.º cuatrimestre", u["Ética Profesional"])
        assertEquals("5" to "Anual", u["Trabajo Final"])
    }

    @Test fun lasMateriasGuardanAnioYPeriodo() {
        val m = Lector.consolidar(Lector.dePlan(LectorTest.pagina("plan_agrupado"))).associateBy { it.nombre }
        assertEquals("2", m["Seguridad Informática"]!!.anio)
        assertEquals("1.er semestre", m["Seguridad Informática"]!!.periodo)
    }
}
