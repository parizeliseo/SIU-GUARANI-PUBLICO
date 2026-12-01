package ar.pariz.guarani

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config as RConfig
import java.security.MessageDigest

/** La app busca versiones nuevas en su repositorio, avisa una vez y solo instala el APK original. */
@RunWith(RobolectricTestRunner::class)
@RConfig(sdk = [34])
class ActualizadorTest {
    private lateinit var c: Context
    private val APK = "https://raw.githubusercontent.com/${Actualizador.REPO}/main/publicado/Guarani-al-dia-9.9.apk"
    private val contenido = "APK de prueba".toByteArray()
    private val sha = MessageDigest.getInstance("SHA-256").digest(contenido).joinToString("") { "%02x".format(it) }
    private fun json(code: Long, apk: String = APK, suma: String = sha) =
        """{"versionCode":$code,"versionName":"9.9","apk":"$apk","sha256":"$suma","tamano":${contenido.size},"fecha":"2026-12-01","novedades":["Avisos más claros","Más rápida"]}"""
    private val nm get() = c.getSystemService(NotificationManager::class.java)
    private val original = Actualizador.bajarTexto
    private val originalArchivo = Actualizador.bajarArchivo

    @Before fun prep() {
        c = ApplicationProvider.getApplicationContext()
        shadowOf(c as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Notifier.createChannels(c)
    }
    @After fun fin() { Actualizador.bajarTexto = original; Actualizador.bajarArchivo = originalArchivo }

    @Test fun soloDelRepositorioYPorHttps() {
        assertTrue(Actualizador.apkPermitida(APK))
        assertTrue(Actualizador.apkPermitida("https://github.com/${Actualizador.REPO}/raw/main/publicado/x.apk"))
        assertFalse(Actualizador.apkPermitida(APK.replace("https:", "http:")))
        assertFalse(Actualizador.apkPermitida("https://raw.githubusercontent.com/otro/repo/main/x.apk"))
        assertFalse(Actualizador.apkPermitida("https://ejemplo.com/${Actualizador.REPO}/x.apk"))
        assertFalse(Actualizador.apkPermitida("https://raw.githubusercontent.com/${Actualizador.REPO}/main/publicado/version.json"))
        assertNotNull(Actualizador.parse(json(99)))
        assertNull(Actualizador.parse(json(99, apk = "https://ejemplo.com/a.apk")))
        assertNull(Actualizador.parse(json(99, suma = "abc")))
        assertNull(Actualizador.parse("{}"))
    }

    @Test fun avisaUnaVezCuandoHayVersionNueva() {
        Actualizador.bajarTexto = { json(9999) }
        val v = Actualizador.buscar(c, ahora = true)!!
        assertEquals("9.9", v.nombre)
        assertEquals("9.9", Actualizador.disponible(c)?.nombre)
        val n = shadowOf(nm).allNotifications.single()
        assertEquals(Notifier.CH_APP, n.channelId)
        assertEquals("Nueva versión de Guaraní al día: 9.9", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("actualizacion", shadowOf(n.contentIntent).savedIntent.getStringExtra("ir"))
        Actualizador.buscar(c, ahora = true)
        assertEquals("no repite el aviso", 1, shadowOf(nm).allNotifications.size)
        // Sin pedirlo, no vuelve a consultar antes de 12 horas.
        Actualizador.bajarTexto = { throw AssertionError("no debía consultar") }
        assertEquals("9.9", Actualizador.buscar(c)?.nombre)
    }

    @Test fun sinNovedadSiYaEstaInstalada() {
        Actualizador.bajarTexto = { json(1) }
        assertNull(Actualizador.buscar(c, ahora = true))
        assertNull(Actualizador.disponible(c))
        assertTrue(shadowOf(nm).allNotifications.isEmpty())
    }

    @Test fun descargaSoloSiLaSumaCoincide() {
        val v = Actualizador.parse(json(9999))!!
        Actualizador.bajarArchivo = { contenido.inputStream() to contenido.size.toLong() }
        val avance = mutableListOf<Int>()
        val f = Actualizador.descargar(c, v) { avance += it }
        assertArrayEquals(contenido, f.readBytes()); assertEquals(100, avance.last())
        // Un archivo cambiado en el camino se descarta.
        Actualizador.bajarArchivo = { "APK alterado!".toByteArray().inputStream() to 13L }
        assertThrows(SecurityException::class.java) { Actualizador.descargar(c, v) }
        assertTrue(java.io.File(c.cacheDir, "actualizacion").listFiles()!!.isEmpty())
    }
}
