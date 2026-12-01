package ar.pariz.guarani

import android.content.Context
import android.content.Intent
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
 */
object Actualizador {
    const val REPO = "parizeliseo/SIU-GUARANI-PUBLICO"
    const val URL_VERSION = "https://raw.githubusercontent.com/$REPO/main/publicado/version.json"
    const val URL_PAGINA = "https://github.com/$REPO"
    private const val CADA_MS = 12 * 60 * 60_000L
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
        if (p(c).getLong("avisada", 0L) != v.code) {
            p(c).edit().putLong("avisada", v.code).apply()
            Notifier.notify(c, Notifier.CH_APP, "Nueva versión de Guaraní al día: ${v.nombre}",
                v.novedades.firstOrNull() ?: "Tocá para actualizar.",
                listOf("Versión ${v.nombre} (tenés la ${nombreInstalado(c)})") + v.novedades.take(5), tab = "dash", ir = "actualizacion")
        }
        return v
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
