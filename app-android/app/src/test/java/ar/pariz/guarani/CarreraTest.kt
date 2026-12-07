package ar.pariz.guarani

import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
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
import org.robolectric.shadows.ShadowDialog
import org.robolectric.annotation.Config as RConfig
import java.util.concurrent.TimeUnit
import javax.crypto.KeyGenerator

/** El botón «Cambiar carrera»: siempre arriba, lista todas las carreras y pasa de una a otra (o crea la cuenta). */
@RunWith(RobolectricTestRunner::class)
@RConfig(sdk = [34])
class CarreraTest {
    private lateinit var c: Context
    private val LIC = "Licenciatura en gestión y seguridad de las tecnologías de la información"
    private val DIP = "Diplomatura en gestión integral de riesgos"
    private val TODAS = listOf("Curso de nivelación ingreso ciclo de licenciatura", DIP,
        "Diplomatura universitaria en seguridad y desarrollo de fronteras", LIC)

    @Before fun prep() {
        c = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(c, Configuration.Builder().build())
        Boveda.reiniciar(); Boveda.claveDe = { KeyGenerator.getInstance("AES").apply { init(256) }.generateKey() }
    }

    private fun idle() { repeat(6) { shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS) } }

    private fun cuenta(conLista: Boolean): Profile {
        val p = Profile("lic1", "Licenciatura", "IUGNA", "https://guarani.ejemplo.edu.ar/autogestion/", false, "")
        Profiles.save(c, p, "00000000", null); Profiles.setActive(c, p.id)
        Store.setTexto(c, p.id, "propuesta_fija", LIC)
        val r = JSONObject().put("propuesta", LIC)
        if (conLista) r.put("propuestas", JSONArray(TODAS))
        Store.putResumen(c, p.id, r)
        return p
    }

    private fun abrir(): MainActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get().also { idle() }

    private fun dialogo(): AlertDialog = ShadowDialog.getLatestDialog() as AlertDialog

    @Test(timeout = 120_000) fun elBotonEstaArribaYCambiaDeCarrera() {
        val lic = cuenta(conLista = true)
        val act = abrir()
        val nav = act.findViewById<BottomNavigationView>(R.id.nav)
        // En el Tablero el botón está en el encabezado (HTML); en Menú y Guaraní, la barra de arriba.
        assertEquals(View.GONE, act.findViewById<View>(R.id.carreraBar).visibility)
        nav.selectedItemId = R.id.nav_menu; idle()
        assertEquals(View.VISIBLE, act.findViewById<View>(R.id.carreraBar).visibility)
        assertEquals(LIC, act.findViewById<TextView>(R.id.carreraNombre).text.toString())

        act.findViewById<View>(R.id.btnCarrera).performClick(); idle()
        var d = dialogo()
        assertEquals(4, d.listView.adapter.count)
        assertEquals(3, d.listView.checkedItemPosition)          // la actual, marcada
        assertTrue(d.listView.adapter.getItem(1).toString().contains("crear cuenta"))

        // Elegir la Diplomatura (todavía sin cuenta): la crea con el mismo usuario y pasa a ella.
        d.listView.performItemClick(null, 1, 1L); idle()
        val activa = Profiles.active(c)!!
        assertNotEquals(lic.id, activa.id)
        assertEquals(DIP, Profiles.propuestaDe(c, activa))
        assertEquals("00000000", Profiles.user(c, activa.id))
        assertEquals(2, Profiles.all(c).size)

        // Volver a la Licenciatura (ya tiene cuenta): cambia sin crear otra.
        act.findViewById<View>(R.id.carreraBar).performClick(); idle()
        d = dialogo()
        val iLic = (0 until d.listView.adapter.count).first { d.listView.adapter.getItem(it).toString() == LIC }
        d.listView.performItemClick(null, iLic, iLic.toLong()); idle()
        assertEquals(lic.id, Profiles.active(c)!!.id)
        assertEquals(2, Profiles.all(c).size)
        assertEquals(LIC, act.findViewById<TextView>(R.id.carreraNombre).text.toString())
    }

    @Test(timeout = 120_000) fun sinListaOfreceBuscarlaEnGuarani() {
        cuenta(conLista = false)
        val act = abrir()
        val nav = act.findViewById<BottomNavigationView>(R.id.nav)
        nav.selectedItemId = R.id.nav_menu; idle()
        // Aunque la app conozca una sola carrera, el botón está.
        assertEquals(View.VISIBLE, act.findViewById<View>(R.id.carreraBar).visibility)
        act.findViewById<View>(R.id.btnCarrera).performClick(); idle()
        val d = dialogo()
        assertEquals("Buscar mis carreras", d.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); idle()
        assertEquals(R.id.nav_web, nav.selectedItemId)          // abre Guaraní para leer el selector
    }

    @Test fun elNombreCortadoDelSelectorEsLaCarreraElegida() {
        assertTrue(Lector.esLaElegida("Licenciatura en gestión y seguridad de l... ▾", LIC))
        assertFalse(Lector.esLaElegida("Diplomatura en gestión integral de riesg... ▾", LIC))
        assertEquals(DIP, Lector.elegirPropuesta("✔ Diplomatura en gestión integral de riesg...", TODAS))
        assertTrue(Scraper.LEER_PROPUESTAS.contains("cajaPropuestas"))
    }
}
