package ar.pariz.guarani

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Actualizaciones de la app desde el repositorio público de GitHub.
 *
 * Cada versión publicada deja en el repositorio `publicado/version.json` con su número, la dirección del APK, su
 * suma SHA-256 y las novedades. La app lo consulta (como mucho dos veces por día), avisa si hay una versión nueva y,
 * si el usuario quiere, la baja, comprueba que la suma coincida y abre el instalador de Android. Android además solo
 * instala la actualización si está firmada con la misma clave que la versión instalada.
 *
 * Desde la 2.1 la actualización es automática: la revisión en segundo plano baja la versión nueva y la instala con
 * el instalador de paquetes de Android. En Android 12 o más nuevo no hace falta tocar nada (la app se actualiza a sí
 * misma); en Android 8 a 11, Android pide confirmar con un toque y la app lo avisa con una notificación.
 */
object Actualizador {
    const val REPO = "parizeliseo/SIU-GUARANI-PUBLICO"
    const val URL_VERSION = "https://raw.githubusercontent.com/$REPO/main/publicado/version.json"
    const val URL_PAGINA = "https://github.com/$REPO"
    /** Cada cuánto se consulta GitHub (como mucho). */
    const val CADA_MS = 6 * 60 * 60_000L
    /** Un intento automático por versión cada este tiempo (si falló, se reintenta después). */
    private const val REINTENTO_MS = 6 * 60 * 60_000L
    const val ACCION_ESTADO = "ar.pariz.guarani.ESTADO_INSTALACION"
    /** Número fijo del aviso de versión nueva: el recordatorio de cada día reemplaza al anterior, no se amontonan. */
    const val NOTIF_ID = 77
    /** Si la versión nueva sigue sin instalarse, se vuelve a avisar una vez por día. */
    private const val RECORDAR_MS = 22 * 60 * 60_000L

    /** La pantalla de la app está a la vista: no se instala solo (se cerraría en la cara del usuario). */
    @Volatile var appVisible = false
    private const val MAX_BYTES = 60L * 1024 * 1024
    private const val PREFS = "actualizacion"

    data class Version(
        val code: Long, val nombre: String, val apk: String, val sha256: String,
        val tamano: Long, val fecha: String, val novedades: List<String>
    ) {
        fun json(): JSONObject = JSONObject().put("versionCode", code).put("versionName", nombre).put("apk", apk)
            .put("sha256", sha256).put("tamano", tamano).put("fecha", fecha).put("novedades", org.json.JSONArray(novedades))
    }

    /** Solo se bajan APK del propio repositorio, por https. */
    fun apkPermitida(url: String): Boolean {
        val u = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        if (!u.scheme.equals("https", true)) return false
        val path = u.path ?: return false
        if (!path.endsWith(".apk")) return false
        return when (u.host?.lowercase()) {
            "raw.githubusercontent.com" -> path.startsWith("/$REPO/")
            "github.com" -> path.startsWith("/$REPO/")
            else -> false
        }
    }

    /** Lee version.json. Devuelve null si falta algo o la dirección del APK no es del repositorio. */
    fun parse(txt: String): Version? = runCatching {
        val o = JSONObject(txt)
        val v = Version(o.getLong("versionCode"), o.getString("versionName"), o.getString("apk"),
            o.getString("sha256").lowercase(), o.optLong("tamano"), o.optString("fecha"),
            o.optJSONArray("novedades")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList())
        if (v.code <= 0 || v.nombre.isBlank() || !apkPermitida(v.apk) || !Regex("^[0-9a-f]{64}$").matches(v.sha256)) null else v
    }.getOrNull()

    fun codigoInstalado(c: Context): Long =
        runCatching { PackageInfoCompat.getLongVersionCode(c.packageManager.getPackageInfo(c.packageName, 0)) }.getOrDefault(0L)
    fun nombreInstalado(c: Context): String =
        runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull() ?: "?"

    private fun p(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Cómo se baja un texto (en las pruebas se reemplaza). */
    @Volatile internal var bajarTexto: (String) -> String = { url -> conexion(url).inputStream.bufferedReader().use { it.readText() } }
    /** Cómo se baja un archivo: el contenido y su tamaño (-1 si no se sabe). En las pruebas se reemplaza. */
    @Volatile internal var bajarArchivo: (String) -> Pair<java.io.InputStream, Long> = { url -> conexion(url).let { it.inputStream to it.contentLengthLong } }

    private fun conexion(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "GuaraniAlDia")
        c.setRequestProperty("Cache-Control", "no-cache")
        if (c.responseCode !in 200..299) throw IllegalStateException("HTTP ${c.responseCode}")
        // Si hubo redirección, tiene que seguir siendo GitHub.
        val h = c.url.host.lowercase()
        if (h != "raw.githubusercontent.com" && h != "github.com" && !h.endsWith(".githubusercontent.com")) throw SecurityException("Destino inesperado: $h")
        return c
    }

    /** La versión nueva ya conocida (si es más nueva que la instalada). */
    fun disponible(c: Context): Version? =
        p(c).getString("ultima", null)?.let { parse(it) }?.takeIf { it.code > codigoInstalado(c) }

    fun ultimaConsulta(c: Context): Long = p(c).getLong("consulta", 0L)

    /**
     * Consulta si hay una versión nueva (como mucho cada 12 horas, salvo [ahora]). Avisa una sola vez por versión.
     * Corre fuera del hilo de la pantalla.
     */
    fun buscar(c: Context, ahora: Boolean = false): Version? {
        if (!ahora && (!Config.buscarActualizaciones(c) || System.currentTimeMillis() - ultimaConsulta(c) < CADA_MS)) return disponible(c)
        val v = parse(bajarTexto(URL_VERSION)) ?: throw IllegalStateException("version.json no válido")
        p(c).edit().putString("ultima", v.json().toString()).putLong("consulta", System.currentTimeMillis()).apply()
        if (v.code <= codigoInstalado(c)) return null
        avisar(c, v)
        return v
    }

    /**
     * Notificación de versión nueva: la primera vez que aparece y, mientras no se instale, otra vez por día
     * (reemplazando a la anterior). Con el botón «Actualizar ahora».
     */
    fun avisar(c: Context, v: Version, ahora: Long = System.currentTimeMillis()) {
        val pr = p(c)
        val nueva = pr.getLong("avisada", 0L) != v.code
        if (!nueva && ahora - pr.getLong("avisada_ms", 0L) < RECORDAR_MS) return
        pr.edit().putLong("avisada", v.code).putLong("avisada_ms", ahora).apply()
        val titulo = if (nueva) "Nueva versión de Guaraní al día: ${v.nombre}" else "Guaraní al día ${v.nombre} está disponible"
        val texto = if (nueva) v.novedades.firstOrNull() ?: "Tocá para actualizar." else "Todavía tenés la ${nombreInstalado(c)}. Tocá para actualizar."
        Notifier.notify(c, Notifier.CH_APP, titulo, texto,
            listOf("Versión ${v.nombre} (tenés la ${nombreInstalado(c)})") + v.novedades.take(5), tab = "dash", ir = "actualizacion",
            acciones = listOf(Notifier.Accion("Actualizar ahora", "actualizar", v.nombre)), idFijo = NOTIF_ID)
    }

    /** Baja el APK a la caché, comprueba tamaño y SHA-256. [progreso] recibe 0..100. */
    fun descargar(c: Context, v: Version, progreso: (Int) -> Unit = {}): File {
        val dir = File(c.cacheDir, "actualizacion").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val f = File(dir, "Guarani-al-dia-${v.nombre}.apk")
        val (entrada, largo) = bajarArchivo(v.apk)
        val total = largo.takeIf { it > 0 } ?: v.tamano
        val md = MessageDigest.getInstance("SHA-256")
        var leidos = 0L; var ultimo = -1
        entrada.use { ins -> f.outputStream().use { out ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = ins.read(buf); if (n < 0) break
                leidos += n; if (leidos > MAX_BYTES) throw IllegalStateException("El archivo es demasiado grande")
                md.update(buf, 0, n); out.write(buf, 0, n)
                if (total > 0) { val pc = (leidos * 100 / total).toInt().coerceIn(0, 100); if (pc != ultimo) { ultimo = pc; progreso(pc) } }
            }
        } }
        val suma = md.digest().joinToString("") { "%02x".format(it) }
        if (suma != v.sha256) { f.delete(); throw SecurityException("La suma SHA-256 no coincide: el archivo no es el original") }
        if (leidos == 0L) { f.delete(); throw IllegalStateException("Descarga vacía") }
        return f
    }

    /** Cómo se instala (en las pruebas se reemplaza). */
    @Volatile internal var instalarCon: (Context, File, Version, Boolean) -> Unit = { c, f, v, auto -> instalarSesion(c, f, v, auto) }

    /**
     * Actualización automática (desde la revisión en segundo plano): si hay una versión nueva, la baja, comprueba su
     * SHA-256 y la instala. No lo hace con la app a la vista, ni con datos móviles si el usuario eligió «Solo con
     * Wi-Fi», ni más de una vez cada 6 horas por versión. Devuelve true si empezó una instalación.
     */
    fun autoActualizar(c: Context): Boolean {
        if (!Config.actualizarSolo(c) || appVisible) return false
        val v = disponible(c) ?: return false
        if (Config.wifiOnly(c) && runCatching { c.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered }.getOrDefault(true)) return false
        val pr = p(c)
        if (pr.getLong("auto_code", 0L) == v.code && System.currentTimeMillis() - pr.getLong("auto_ms", 0L) < REINTENTO_MS) return false
        pr.edit().putLong("auto_code", v.code).putLong("auto_ms", System.currentTimeMillis()).apply()
        val f = descargar(c, v)
        instalarCon(c, f, v, true)
        return true
    }

    /**
     * Instala con el instalador de paquetes de Android. En Android 12+ pide no molestar al usuario: como la app se
     * actualiza a sí misma, Android lo permite sin confirmación. Si igual hace falta un toque, el resultado llega a
     * [InstalacionReceiver], que abre la confirmación o deja una notificación.
     */
    fun instalarSesion(c: Context, f: File, v: Version, auto: Boolean) {
        val pi = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(c.packageName)
            setSize(f.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        try {
            pi.openSession(id).use { s ->
                s.openWrite("base.apk", 0, f.length()).use { out -> f.inputStream().use { it.copyTo(out) }; s.fsync(out) }
                val i = Intent(c, InstalacionReceiver::class.java).setAction(ACCION_ESTADO).setPackage(c.packageName)
                    .putExtra("auto", auto).putExtra("version", v.nombre)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                s.commit(PendingIntent.getBroadcast(c, id, i, flags).intentSender)
            }
            p(c).edit().putString("estado", "Instalando la ${v.nombre}…").apply()
        } catch (e: Throwable) {
            runCatching { pi.abandonSession(id) }
            throw e
        }
    }

    fun estado(c: Context): String = p(c).getString("estado", "").orEmpty()
    internal fun setEstado(c: Context, t: String) { p(c).edit().putString("estado", t).apply() }

    /** Después de actualizarse (Android avisa con MY_PACKAGE_REPLACED): una notificación con las novedades. */
    fun alActualizarse(c: Context) {
        val instalada = codigoInstalado(c)
        val pr = p(c)
        if (pr.getLong("festejada", 0L) == instalada) return
        pr.edit().putLong("festejada", instalada).putString("estado", "").apply()
        runCatching { androidx.core.app.NotificationManagerCompat.from(c).cancel(NOTIF_ID) }
        val v = pr.getString("ultima", null)?.let { parse(it) }?.takeIf { it.code == instalada }
        Notifier.notify(c, Notifier.CH_APP, "Guaraní al día se actualizó a la ${nombreInstalado(c)}",
            v?.novedades?.firstOrNull() ?: "Ya tenés la versión nueva.", v?.novedades?.take(5).orEmpty(), tab = "dash")
    }

    /** ¿Android deja que esta app abra el instalador? (Ajuste «Instalar apps desconocidas».) */
    fun puedeInstalar(c: Context): Boolean = Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()

    fun pedirPermisoInstalar(c: Context) {
        c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Abre el instalador de Android con el APK ya verificado. */
    fun instalar(c: Context, f: File) {
        val uri = FileProvider.getUriForFile(c, c.packageName + ".archivos", f)
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
