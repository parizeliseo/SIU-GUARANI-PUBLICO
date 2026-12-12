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
    private val originalInstalar = Actualizador.instalarCon
    @After fun fin() {
        Actualizador.bajarTexto = original; Actualizador.bajarArchivo = originalArchivo; Actualizador.instalarCon = originalInstalar
        Actualizador.appVisible = false
    }

    @Test fun seInstalaSolaEnSegundoPlanoUnaVezPorVersion() {
        Actualizador.bajarTexto = { json(9999) }
        Actualizador.bajarArchivo = { contenido.inputStream() to contenido.size.toLong() }
        val instaladas = mutableListOf<String>()
        Actualizador.instalarCon = { _, f, v, auto -> assertTrue(auto); assertTrue(f.exists()); instaladas += v.nombre }
        Actualizador.buscar(c, ahora = true)
        // Con la app a la vista no se instala (se cerraría mientras la usás).
        Actualizador.appVisible = true
        assertFalse(Actualizador.autoActualizar(c))
        Actualizador.appVisible = false
        assertTrue(Actualizador.autoActualizar(c))
        assertEquals(listOf("9.9"), instaladas)
        // No insiste enseguida con la misma versión.
        assertFalse(Actualizador.autoActualizar(c))
        assertEquals(1, instaladas.size)
    }

    @Test fun noSeInstalaSolaSiElUsuarioLoDesactiva() {
        Actualizador.bajarTexto = { json(9999) }
        var llamadas = 0
        Actualizador.bajarArchivo = { llamadas++; contenido.inputStream() to contenido.size.toLong() }
        Actualizador.instalarCon = { _, _, _, _ -> fail("no debía instalar") }
        Actualizador.buscar(c, ahora = true)
        Config.setActualizarSolo(c, false)
        assertFalse(Actualizador.autoActualizar(c))
        Config.setActualizarSolo(c, true); Config.setBuscarActualizaciones(c, false)
        assertFalse(Actualizador.autoActualizar(c))
        Config.setBuscarActualizaciones(c, true)
        assertEquals(0, llamadas)
    }

    @Test fun noInstalaUnArchivoAdulterado() {
        Actualizador.bajarTexto = { json(9999) }
        Actualizador.bajarArchivo = { "otra cosa".toByteArray().inputStream() to 9L }
        Actualizador.instalarCon = { _, _, _, _ -> fail("no debía instalar") }
        Actualizador.buscar(c, ahora = true)
        assertThrows(SecurityException::class.java) { Actualizador.autoActualizar(c) }
    }

    @Test fun instalaConElInstaladorDePaquetes() {
        val f = java.io.File(c.cacheDir, "prueba.apk").apply { writeBytes(contenido) }
        val v = Actualizador.parse(json(9999))!!
        Actualizador.instalarSesion(c, f, v, auto = true)
        val pi = c.packageManager.packageInstaller
        val ses = pi.allSessions.single()
        assertEquals(c.packageName, ses.appPackageName)
        assertEquals("Instalando la 9.9…", Actualizador.estado(c))
    }

    private fun resultado(estado: Int, extra: android.content.Intent.() -> Unit = {}) =
        android.content.Intent(Actualizador.ACCION_ESTADO).putExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, estado)
            .putExtra("version", "9.9").putExtra("auto", true).apply(extra)

    @Test fun siAndroidPideConfirmarQuedaUnaNotificacion() {
        val confirmar = android.content.Intent("android.content.pm.action.CONFIRM_INSTALL").setPackage("com.android.packageinstaller")
        InstalacionReceiver().onReceive(c, resultado(android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION) {
            putExtra(android.content.Intent.EXTRA_INTENT, confirmar) })
        val n = shadowOf(nm).allNotifications.single()
        assertEquals("Guaraní al día 9.9 ya está descargada", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("La 9.9 espera tu confirmación", Actualizador.estado(c))
    }

    @Test fun noAbreUnaConfirmacionQueApunteALaPropiaApp() {
        val trampa = android.content.Intent().setClassName(c.packageName, "ar.pariz.guarani.MainActivity")
        InstalacionReceiver().onReceive(c, resultado(android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION) {
            putExtra(android.content.Intent.EXTRA_INTENT, trampa) })
        assertTrue(shadowOf(nm).allNotifications.isEmpty())
        assertNull(shadowOf(c as Application).nextStartedActivity)
    }

    @Test fun siFallaAvisaYQuedaElBotonManual() {
        InstalacionReceiver().onReceive(c, resultado(android.content.pm.PackageInstaller.STATUS_FAILURE))
        assertEquals("No se pudo instalar la 9.9 sola", Actualizador.estado(c))
        assertEquals("Guaraní al día 9.9 está lista", shadowOf(nm).allNotifications.single().extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        // Una intención ajena (otra acción) no hace nada.
        InstalacionReceiver().onReceive(c, android.content.Intent("otra.cosa"))
        assertEquals(1, shadowOf(nm).allNotifications.size)
    }

    private fun titulos() = shadowOf(nm).allNotifications.map { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString() }

    @Test fun recuerdaCadaDiaMientrasNoSeActualiza() {
        val v = Actualizador.parse(json(9999))!!
        val t0 = 1_800_000_000_000L
        Actualizador.avisar(c, v, t0)
        assertEquals(listOf("Nueva versión de Guaraní al día: 9.9"), titulos())
        // El mismo día no insiste.
        Actualizador.avisar(c, v, t0 + 3 * 3_600_000L)
        assertEquals(1, titulos().size)
        // Al otro día lo recuerda, reemplazando al aviso anterior (no se amontonan).
        Actualizador.avisar(c, v, t0 + 24 * 3_600_000L)
        assertEquals(listOf("Guaraní al día 9.9 está disponible"), titulos())
        val n = shadowOf(nm).allNotifications.single()
        assertEquals("Actualizar ahora", n.actions.single().title.toString())
        assertEquals(Actualizador.NOTIF_ID, shadowOf(nm).activeNotifications.single().id)
    }

    @Test fun laRevisionDiariaAvisaAunqueNoHayaCuenta() {
        assertTrue(Profiles.all(c).isEmpty())
        Actualizador.bajarTexto = { json(9999) }
        Actualizador.instalarCon = { _, _, _, _ -> }
        Actualizador.bajarArchivo = { contenido.inputStream() to contenido.size.toLong() }
        val w = androidx.work.testing.TestListenableWorkerBuilder<ActualizacionWorker>(c).build()
        val r = kotlinx.coroutines.runBlocking { w.doWork() }
        assertEquals(androidx.work.ListenableWorker.Result.success(), r)
        assertEquals(listOf("Nueva versión de Guaraní al día: 9.9"), titulos())
    }

    @Test fun laRevisionDiariaReintentaSinInternet() {
        Actualizador.bajarTexto = { throw java.io.IOException("sin red") }
        val w = androidx.work.testing.TestListenableWorkerBuilder<ActualizacionWorker>(c).build()
        assertEquals(androidx.work.ListenableWorker.Result.retry(), kotlinx.coroutines.runBlocking { w.doWork() })
        assertTrue(titulos().isEmpty())
    }

    @Test fun conLaVersionAlDiaNoAvisa() {
        Actualizador.bajarTexto = { json(1) }
        assertNull(Actualizador.buscar(c, ahora = true))
        assertTrue(titulos().isEmpty())
    }

    @Test fun laTareaDiariaQuedaProgramadaSinCuenta() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(c, androidx.work.Configuration.Builder().build())
        Scheduler.actualizaciones(c)
        val infos = androidx.work.WorkManager.getInstance(c).getWorkInfosForUniqueWork("guarani-actualizacion").get()
        assertEquals(1, infos.size)
        assertEquals(24 * 3_600_000L, infos[0].periodicityInfo!!.repeatIntervalMillis)
    }

    @Test fun despuesDeActualizarseAvisaUnaSolaVez() {
        Actualizador.alActualizarse(c); Actualizador.alActualizarse(c)
        val n = shadowOf(nm).allNotifications.single()
        assertTrue(n.extras.getCharSequence(Notification.EXTRA_TITLE).toString().startsWith("Guaraní al día se actualizó"))
    }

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
