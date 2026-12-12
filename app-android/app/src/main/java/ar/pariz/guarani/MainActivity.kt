package ar.pariz.guarani

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.Settings
import android.view.View
import android.webkit.*
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var dashWeb: WebView
    private lateinit var dashSwipe: SwipeRefreshLayout
    private lateinit var gWeb: WebView
    private lateinit var menuWeb: WebView
    private lateinit var webPane: View
    private lateinit var setPane: View
    private lateinit var nav: BottomNavigationView
    private var gLoadedFor: String? = null        // cuenta cargada en la pestaña Guaraní
    private var lastAutoLogin = 0L
    private var askingSave = false
    private var ssoUntil = 0L                    // venimos del botón de ingreso único de la cuenta
    private var editingId: String? = null         // cuenta que se edita en Ajustes (null = nueva)
    private var fileCb: ValueCallback<Array<Uri>>? = null

    private val pickFile = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        fileCb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data))
        fileCb = null
    }
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    /** Descargas pedidas desde la pestaña Guaraní: id → nombre de archivo. */
    private val descargas = HashMap<Long, String>()
    private val alTerminarDescarga = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val id = i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
            val nombre = descargas.remove(id) ?: return
            descargaLista(id, nombre)
        }
    }

    private fun cur(): Profile? = Profiles.active(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val root = findViewById<View>(R.id.root)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.ime())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            androidx.core.view.WindowInsetsCompat.CONSUMED
        }
        dashWeb = findViewById(R.id.dashWeb)
        dashSwipe = findViewById(R.id.dashSwipe)
        gWeb = findViewById(R.id.guaraniWeb)
        menuWeb = findViewById(R.id.menuWeb)
        webPane = findViewById(R.id.webPane)
        setPane = findViewById(R.id.setPane)
        nav = findViewById(R.id.nav)

        editingId = cur()?.id
        setupDashboard()
        setupGuarani()
        setupMenu()
        setupSettings()

        nav.setOnItemSelectedListener { show(it.itemId); true }
        findViewById<View>(R.id.carreraBar).setOnClickListener { elegirCarrera() }
        findViewById<View>(R.id.btnCarrera).setOnClickListener { elegirCarrera() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    nav.selectedItemId == R.id.nav_web && gWeb.canGoBack() -> gWeb.goBack()
                    nav.selectedItemId != R.id.nav_dash -> nav.selectedItemId = R.id.nav_dash
                    else -> finish()
                }
            }
        })

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        WorkManager.getInstance(this).getWorkInfosByTagLiveData(CheckWorker.TAG).observe(this) { list ->
            val corriendo = list.firstOrNull { it.state == WorkInfo.State.RUNNING }
            dashSwipe.isRefreshing = corriendo != null
            // Progreso en vivo arriba del tablero; se redibuja todo solo cuando cambia el estado (no en cada página).
            val txt = corriendo?.progress?.getString(CheckWorker.PROGRESO).orEmpty()
            if (::dashWeb.isInitialized) dashWeb.evaluateJavascript("window.dash && dash.progreso && dash.progreso(${JSONObject.quote(if (corriendo != null) txt.ifBlank { "Revisando Guaraní" } else "")})", null)
            val estados = list.joinToString { it.id.toString() + it.state }
            if (estados != ultimosEstados) { ultimosEstados = estados; refreshPages(); updateStatus() }
        }

        ContextCompat.registerReceiver(this, alTerminarDescarga, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED)

        if (!Config.configured(this)) { editingId = null; nav.selectedItemId = R.id.nav_set }
        handleIntent(intent)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(alTerminarDescarga) }
        super.onDestroy()
    }

    override fun onPause() {
        Actualizador.appVisible = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        Actualizador.appVisible = true
        refreshPages()
        updateStatus()
        actualizarSiHaceFalta()
        buscarVersionNueva(ahora = false)
    }

    // ---------------- Versión nueva de la app ----------------

    /** Consulta GitHub (fuera de la pantalla); con [ahora] avisa el resultado aunque no haya novedad. */
    private fun buscarVersionNueva(ahora: Boolean) {
        if (!ahora && (!Config.buscarActualizaciones(this) || System.currentTimeMillis() - Actualizador.ultimaConsulta(this) < Actualizador.CADA_MS)) return
        Thread {
            val r = runCatching { Actualizador.buscar(this, ahora) }
            runOnUiThread {
                refreshPages(); mostrarVersion()
                if (ahora) toast(r.fold({ v -> if (v != null) "Hay una versión nueva: ${v.nombre}" else "Tenés la última versión (${Actualizador.nombreInstalado(this)})" },
                    { "No se pudo consultar GitHub. Probá más tarde." }))
            }
        }.start()
    }

    private var descargando = false

    /** Baja la versión nueva, comprueba su suma SHA-256 y abre el instalador de Android. */
    private fun actualizarApp() {
        val v = Actualizador.disponible(this) ?: run { toast("Tenés la última versión"); return }
        if (descargando) return
        if (!Actualizador.puedeInstalar(this)) {
            toast("Activá «Permitir de esta fuente» para Guaraní al día y volvé a tocar Actualizar")
            runCatching { Actualizador.pedirPermisoInstalar(this) }
            return
        }
        descargando = true
        fun progreso(t: String) = dashWeb.evaluateJavascript("window.dash && dash.progreso && dash.progreso(${JSONObject.quote(t)})", null)
        progreso("Descargando la versión ${v.nombre}…")
        Thread {
            val r = runCatching { Actualizador.descargar(this, v) { pc -> runOnUiThread { progreso("Descargando la versión ${v.nombre}: $pc %") } } }
            runOnUiThread {
                descargando = false; progreso("")
                // Instalador de paquetes de Android (en Android 12+ sin pasos extra); si no se puede, el instalador clásico.
                r.onSuccess { f -> runCatching { Actualizador.instalarSesion(this, f, v, false); toast("Instalando la ${v.nombre}…") }
                    .recoverCatching { Actualizador.instalar(this, f) }.onFailure { toast("No se pudo abrir el instalador") } }
                    .onFailure { e -> toast(if (e is SecurityException) "La descarga no es el archivo original: se descartó" else "No se pudo descargar. Probá más tarde.") }
            }
        }.start()
    }

    private fun mostrarVersion() {
        val v = Actualizador.disponible(this)
        findViewById<TextView>(R.id.setVersion)?.text = "Versión instalada: ${Actualizador.nombreInstalado(this)}" +
            (v?.let { " · disponible: ${it.nombre}" } ?: "")
        findViewById<Button>(R.id.btnUpdNow)?.visibility = if (v != null) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.btnUpdNow)?.text = v?.let { "Actualizar a la ${it.nombre}" } ?: ""
        val est = Actualizador.estado(this)
        findViewById<TextView>(R.id.setUpdEstado)?.apply { text = est; visibility = if (est.isBlank()) View.GONE else View.VISIBLE }
    }

    /** Al abrir la app, si la última lectura de Guaraní tiene más de 10 minutos, se actualiza sola. */
    private fun actualizarSiHaceFalta() {
        val p = cur() ?: return
        val ultima = Store.resumen(this, p.id).optLong("ultima_ok_ms", 0L)
        val intento = Store.resumen(this, p.id).optString("ultima_revision")
        if (System.currentTimeMillis() - ultima < 10 * 60_000L) return
        // Si la sesión está vencida y no hay contraseña guardada, insistir no sirve: no se reintenta solo.
        if (intento.isNotBlank() && Store.resumen(this, p.id).optString("sesion") == "vencida" && !Profiles.tienePass(this, p.id)) return
        if (System.currentTimeMillis() - ultimoAuto < 5 * 60_000L) return
        ultimoAuto = System.currentTimeMillis()
        Scheduler.checkNow(this, p.id)
    }
    private var ultimoAuto = 0L
    private var ultimosEstados = ""

    private fun handleIntent(i: Intent?) {
        // Las órdenes con datos (cambiar de cuenta, compartir, agendar, ir a una pestaña) solo valen si las
        // armó esta app: otra app del teléfono no puede abrirla con textos o acciones propias.
        // Sin datos de por medio: ir a una pestaña o pedir una revisión (atajos del ícono y del widget).
        if (i?.getStringExtra("accion") == "revisar") {
            i.removeExtra("accion"); Scheduler.checkNow(this); toast("Revisando Guaraní…"); nav.selectedItemId = R.id.nav_dash
        }
        if (i?.getStringExtra("accion") == "carrera") { i.removeExtra("accion"); elegirCarrera() }
        if (!Seguridad.esPropio(this, i)) { irAPestaña(i?.getStringExtra("tab")); return }
        i?.getStringExtra("pid")?.let { if (Profiles.get(this, it) != null) switchTo(it) }
        // Botones de las notificaciones: «Compartir» y «Agendar».
        val hacer = i?.getStringExtra("hacer")
        if (hacer != null) {
            val datos = i.getStringExtra("datos").orEmpty()
            i.removeExtra("hacer")
            i.getIntExtra("nid", 0).takeIf { it != 0 }?.let { getSystemService(NotificationManager::class.java).cancel(it) }
            when (hacer) {
                "compartir" -> Compartir.enviarTexto(this, encabezadoCompartir() + datos, "Compartir calificación")
                "agendar" -> agendar(datos)
                "actualizar" -> { nav.selectedItemId = R.id.nav_dash; actualizarApp() }
            }
        }
        // Aviso de inscripción abierta: abre esa página de Guaraní (solo si es de la cuenta y usa https).
        i?.getStringExtra("url")?.let { u ->
            i.removeExtra("url")
            val p = cur()
            if (p != null && Seguridad.esHttps(u) && sameSite(u, p)) { openInGuarani(u); return }
        }
        irAPestaña(i?.getStringExtra("tab"))
        // Aviso de nota o examen: el tablero, en esa sección y esa materia.
        i?.getStringExtra("ir")?.let { sec ->
            irEnTablero(sec, i.getStringExtra("buscar").orEmpty())
            i.removeExtra("ir"); i.removeExtra("buscar")
        }
    }

    /** Destino del tablero pendiente hasta que termine de cargar (si la app se abrió desde un aviso). */
    private var irPendiente: Pair<String, String>? = null
    private var tableroListo = false

    private fun irEnTablero(sec: String, buscar: String) {
        nav.selectedItemId = R.id.nav_dash
        if (!tableroListo) { irPendiente = sec to buscar; return }
        // Después de un cambio de cuenta el tablero se vuelve a dibujar: se espera un instante para no perder el salto.
        dashWeb.postDelayed({
            dashWeb.evaluateJavascript("window.dash && dash.refresh(); window.dash && dash.ir && dash.ir(${JSONObject.quote(sec)}, ${JSONObject.quote(buscar)})", null)
        }, 350)
    }

    private fun irAPestaña(tab: String?) {
        when (tab) {
            "web" -> nav.selectedItemId = R.id.nav_web
            "dash" -> nav.selectedItemId = R.id.nav_dash
            "menu" -> nav.selectedItemId = R.id.nav_menu
            "set" -> nav.selectedItemId = R.id.nav_set
        }
    }

    private fun show(id: Int) {
        dashSwipe.visibility = if (id == R.id.nav_dash) View.VISIBLE else View.GONE
        menuWeb.visibility = if (id == R.id.nav_menu) View.VISIBLE else View.GONE
        webPane.visibility = if (id == R.id.nav_web) View.VISIBLE else View.GONE
        setPane.visibility = if (id == R.id.nav_set) View.VISIBLE else View.GONE
        if (id == R.id.nav_web) ensureGuaraniLoaded()
        if (id == R.id.nav_set) loadSettingsFields()
        pestaña = id
        refreshPages()
    }

    /** Cambia la cuenta activa (tablero, menú y pestaña Guaraní). */
    private fun switchTo(pid: String) {
        if (cur()?.id == pid) return
        Profiles.setActive(this, pid)
        Widget.actualizar(this)
        editingId = pid
        gLoadedFor = null
        ultimaAlineacion = 0L
        Profiles.get(this, pid)?.let { toast("Carrera: " + Profiles.carreraDe(this, it).ifBlank { it.nombre }) }
        if (webPane.visibility == View.VISIBLE) ensureGuaraniLoaded()
        refreshPages()
        updateStatus()
    }

    private fun refreshPages() {
        barraCarrera()
        if (::dashWeb.isInitialized) dashWeb.evaluateJavascript("window.dash && dash.refresh()", null)
        if (::menuWeb.isInitialized) menuWeb.evaluateJavascript("window.dash && dash.refresh()", null)
    }

    // ---------------- Tablero y Menú ----------------
    @SuppressLint("SetJavaScriptEnabled")
    private fun setupDashboard() {
        Seguridad.endurecer(dashWeb.settings)
        dashWeb.settings.javaScriptEnabled = true
        dashWeb.settings.domStorageEnabled = true
        dashWeb.addJavascriptInterface(Bridge(), "Android")
        dashWeb.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, req: WebResourceRequest?): Boolean = true
            override fun onPageFinished(view: WebView?, url: String?) {
                tableroListo = true
                irPendiente?.let { (sec, q) -> irPendiente = null; irEnTablero(sec, q) }
            }
        }
        dashWeb.loadUrl("file:///android_asset/dashboard.html")
        dashSwipe.setColorSchemeColors(0xFF1F5C4A.toInt())
        dashSwipe.setOnRefreshListener { cur()?.let { Scheduler.checkNow(this, it.id) } ?: run { dashSwipe.isRefreshing = false } }
        dashSwipe.setOnChildScrollUpCallback { _, _ -> dashWeb.scrollY > 0 }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupMenu() {
        Seguridad.endurecer(menuWeb.settings)
        menuWeb.settings.javaScriptEnabled = true
        menuWeb.addJavascriptInterface(Bridge(), "Android")
        menuWeb.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, req: WebResourceRequest?): Boolean = true
        }
        menuWeb.loadUrl("file:///android_asset/menu.html")
    }

    /** Puente con las páginas locales (tablero y menú). Solo se carga en visores de archivos propios. */
    inner class Bridge {
        @JavascriptInterface fun get(name: String): String {
            val p = cur() ?: return "[]"
            return if (name in Store.DATASETS) Store.get(this@MainActivity, p.id, name) else "[]"
        }
        @JavascriptInterface fun status(): String = cur()?.let { Store.status(this@MainActivity, it.id) } ?: ""
        @JavascriptInterface fun base(): String = cur()?.url ?: ""
        @JavascriptInterface fun account(): String {
            val p = cur() ?: return "{}"
            val r = Store.resumen(this@MainActivity, p.id)
            val props = Profiles.propuestasDelUsuario(this@MainActivity, p)
            // Propuestas del usuario que no sigue ninguna cuenta (ni esta ni sus hermanas): se ofrecen con un botón.
            val seguidas = (listOf(p) + Profiles.hermanas(this@MainActivity, p)).map { Profiles.propuestaDe(this@MainActivity, it) }.filter { it.isNotBlank() }
            val sinCuenta = if (seguidas.isEmpty()) emptyList() else props.filter { pr -> seguidas.none { Lector.norm(it) == Lector.norm(pr) || Lector.mismaPropuesta(it, pr) } }
            // Todas las propuestas del usuario, cada una con su cuenta si ya tiene (para pasar de una a otra con un toque).
            val lista = JSONArray()
            propuestasConCuenta(p).forEach { (pr, cuenta) ->
                lista.put(JSONObject().put("nombre", pr).put("id", cuenta?.id ?: "").put("actual", cuenta?.id == p.id))
            }
            return p.json().put("carrera", Profiles.carreraDe(this@MainActivity, p)).put("carrera_manual", p.carrera.isNotBlank())
                .put("plan", r.optString("plan")).put("propuestas", JSONArray(props)).put("sin_cuenta", JSONArray(sinCuenta))
                .put("propuestas_cuentas", lista)
                .put("usuario", Profiles.user(this@MainActivity, p.id)).toString()
        }
        /** Compartir calificaciones como texto. cat: "" (todas) o una categoría. */
        @JavascriptInterface fun share(cat: String) { runOnUiThread { compartirCalificaciones(cat) } }
        /** Pasar un examen al calendario del teléfono. Recibe el evento como JSON. */
        @JavascriptInterface fun calendar(json: String) { runOnUiThread { agendar(json) } }
        @JavascriptInterface fun exportar() { runOnUiThread { exportarPlanilla() } }
        @JavascriptInterface fun cuentaPara(propuesta: String) { runOnUiThread { crearCuentaPara(propuesta) } }
        @JavascriptInterface fun actualizacion(): String = Actualizador.disponible(this@MainActivity)?.json()
            ?.put("instalada", Actualizador.nombreInstalado(this@MainActivity))?.toString() ?: "{}"
        @JavascriptInterface fun actualizar() { runOnUiThread { actualizarApp() } }
        @JavascriptInterface fun elegirCarrera() { runOnUiThread { this@MainActivity.elegirCarrera() } }
        @JavascriptInterface fun openSection(url: String, seccion: String) { runOnUiThread { abrirSeccion(url, seccion) } }
        /** Recordatorio propio: abre el calendario con el título listo para elegir fecha. */
        @JavascriptInterface fun reminder(materia: String) {
            runOnUiThread {
                val t = if (materia.isBlank()) "Examen" else "Examen: $materia"
                if (!Compartir.agendar(this@MainActivity, t, Store.today(), null, cuentaComoTexto())) toast("No encontré una app de calendario")
            }
        }
        /** Documento oficial de Guaraní: se descarga del sitio con tu sesión. */
        @JavascriptInterface fun doc(json: String) { runOnUiThread { abrirDocumento(json) } }
        @JavascriptInterface fun soundSettings() { runOnUiThread { abrirAjustesDeSonido() } }
        @JavascriptInterface fun accounts(): String =
            JSONArray(Profiles.all(this@MainActivity).map { JSONObject().put("id", it.id).put("nombre", it.nombre) }).toString()
        @JavascriptInterface fun setActive(id: String) { runOnUiThread { switchTo(id) } }
        @JavascriptInterface fun checkNow() {
            runOnUiThread { cur()?.let { Scheduler.checkNow(this@MainActivity, it.id); toast("Revisando ${it.nombre}…") } }
        }
        @JavascriptInterface fun openGuarani() { runOnUiThread { nav.selectedItemId = R.id.nav_web } }
        @JavascriptInterface fun openSettings() { runOnUiThread { nav.selectedItemId = R.id.nav_set } }
        @JavascriptInterface fun newAccount() { runOnUiThread { editingId = null; nav.selectedItemId = R.id.nav_set; loadSettingsFields() } }
        @JavascriptInterface fun open(url: String) {
            runOnUiThread { val p = cur(); if (p != null && sameSite(url, p)) openInGuarani(url) }
        }
    }

    // ---------------- Compartir, calendario y documentos ----------------
    private fun cuentaComoTexto(): String {
        val p = cur() ?: return ""
        return listOf(p.institucion, Profiles.carreraDe(this, p)).filter { it.isNotBlank() }.joinToString(" · ")
    }
    private fun encabezadoCompartir(): String = cuentaComoTexto().let { if (it.isBlank()) "" else "$it\n" }

    private fun compartirCalificaciones(cat: String) {
        val p = cur() ?: return
        val materias = Store.arr(this, p.id, "materias")
        if (materias.length() == 0) { toast("Todavía no hay calificaciones para compartir"); return }
        Compartir.enviarTexto(this, Compartir.texto(p.institucion, Profiles.carreraDe(this, p), Store.resumen(this, p.id), materias, cat))
    }

    private var ultimaAlineacion = 0L

    /**
     * En la pestaña Guaraní, deja elegida la propuesta de la cuenta (si el usuario tiene varias). Así una cuenta de
     * la Diplomatura no muestra páginas de la Licenciatura, y un aviso abre la página de la carrera correcta.
     */
    private fun alinearPropuesta(view: WebView, p: Profile) {
        if (cur()?.id != p.id || System.currentTimeMillis() - ultimaAlineacion < 8_000) return
        val lista = Profiles.propuestasDelUsuario(this, p); if (lista.size < 2) return
        val objetivo = Lector.elegirPropuesta(Profiles.propuestaDe(this, p), lista) ?: return
        view.evaluateJavascript(Scraper.ALINEAR_PROPUESTA.replace("OBJETIVO", JSONObject.quote(objetivo))) { r ->
            if (r?.contains("ok") == true) { ultimaAlineacion = System.currentTimeMillis(); toast("Propuesta: $objetivo") }
        }
    }

    // ---------------- Cambiar de carrera ----------------

    /** Las propuestas del usuario, cada una con su cuenta (o null si todavía no tiene). */
    private fun propuestasConCuenta(p: Profile): List<Pair<String, Profile?>> {
        val hermanas = listOf(p) + Profiles.hermanas(this, p)
        return Profiles.propuestasDelUsuario(this, p).map { pr ->
            pr to hermanas.firstOrNull { h -> Profiles.propuestaDe(this, h).let { it.isNotBlank() && (Lector.norm(it) == Lector.norm(pr) || Lector.mismaPropuesta(it, pr) || Lector.esLaElegida(it, pr)) } }
        }
    }

    private data class OpcionCarrera(val texto: String, val cuenta: Profile?, val propuesta: String?, val actual: Boolean)

    /** Todo lo que se puede elegir: las propuestas de esta cuenta (con o sin cuenta) y las otras cuentas. */
    private fun opcionesCarrera(): List<OpcionCarrera> {
        val p = cur() ?: return emptyList()
        val ops = mutableListOf<OpcionCarrera>()
        propuestasConCuenta(p).forEach { (pr, c) ->
            ops += OpcionCarrera(if (c == null) "$pr  (+ crear cuenta)" else pr, c, if (c == null) pr else null, c?.id == p.id)
        }
        if (ops.none { it.actual }) ops.add(0, OpcionCarrera(Profiles.carreraDe(this, p).ifBlank { p.nombre }, p, null, true))
        val vistas = ops.mapNotNull { it.cuenta?.id }.toSet()
        Profiles.all(this).filter { it.id !in vistas }.forEach { o ->
            val nombre = Profiles.carreraDe(this, o).ifBlank { o.nombre }
            ops += OpcionCarrera(if (o.institucion.isNotBlank() && o.institucion != p.institucion) "$nombre · ${o.institucion}" else nombre, o, null, false)
        }
        return ops
    }

    /** Barra de arriba: la carrera que se ve y el botón «Cambiar» (si hay más de una para elegir). */
    private var pestaña = R.id.nav_dash

    private fun barraCarrera(tab: Int = pestaña) {
        val bar = findViewById<View>(R.id.carreraBar) ?: return
        val p = cur()
        val ops = if (p == null) emptyList() else opcionesCarrera()
        // En el Tablero el botón está en el encabezado; acá, arriba del Menú y de la pestaña Guaraní. Siempre que haya cuenta.
        bar.visibility = if (p != null && (tab == R.id.nav_menu || tab == R.id.nav_web)) View.VISIBLE else View.GONE
        if (p != null) findViewById<TextView>(R.id.carreraNombre).text = ops.firstOrNull { it.actual }?.texto ?: p.nombre
    }

    /** Se tocó «Buscar mis carreras»: al cargar Guaraní, se lee el selector y se vuelve a mostrar la lista. */
    private var buscandoCarreras = 0L

    private fun buscarCarreras() {
        buscandoCarreras = System.currentTimeMillis()
        toast("Buscando tus carreras en Guaraní…")
        nav.selectedItemId = R.id.nav_web
        if (gLoadedFor != null) gWeb.postDelayed({ leerPropuestasDe(gWeb) }, 600)
        cur()?.let { Scheduler.checkNow(this, it.id) }
    }

    /**
     * Lee el selector de propuestas de la página abierta en la pestaña Guaraní y lo guarda en la cuenta (así el botón
     * «Cambiar carrera» tiene la lista aunque la revisión todavía no haya terminado).
     */
    private fun leerPropuestasDe(view: WebView) {
        val p = cur() ?: return
        view.evaluateJavascript(Scraper.LEER_PROPUESTAS) { r ->
            val o = runCatching { JSONObject(JSONArray("[$r]").optString(0)) }.getOrNull()
            val props = o?.optJSONArray("props")?.let { a -> (0 until a.length()).map { Lector.limpio(a.optString(it)) } }
                ?.filter { it.length > 2 }?.distinct().orEmpty()
            if (props.size >= 2) {
                val res = Store.resumen(this, p.id)
                val antes = res.optJSONArray("propuestas")?.toString()
                res.put("propuestas", JSONArray(props))
                if (res.optString("propuesta").isBlank()) Lector.limpio(o?.optString("sel").orEmpty()).takeIf { it.length > 2 }?.let { res.put("propuesta", it) }
                if (antes != res.optJSONArray("propuestas")?.toString()) { Store.putResumen(this, p.id, res); refreshPages() }
            }
            if (buscandoCarreras > 0 && System.currentTimeMillis() - buscandoCarreras < 60_000) {
                buscandoCarreras = 0
                if (props.size >= 2) elegirCarrera()
                else toast("No encontré el selector de propuestas en esta página. Si tenés una sola carrera en esta institución, no hay otra para elegir.")
            }
        }
    }

    /** Lista para pasar de una carrera a otra con un toque (o crear la cuenta de una que todavía no tiene). */
    private fun elegirCarrera() {
        val ops = opcionesCarrera()
        if (ops.isEmpty()) { toast("Primero agregá tu cuenta de Guaraní"); nav.selectedItemId = R.id.nav_set; return }
        if (ops.size < 2) {
            // Todavía no se leyó la lista de carreras: se busca en Guaraní (el selector de propuestas de arriba).
            MaterialAlertDialogBuilder(this)
                .setTitle("Cambiar de carrera")
                .setMessage("Por ahora la app conoce una sola carrera: «${ops[0].texto}».\n\nTocá «Buscar mis carreras»: la app abre Guaraní, lee el selector de propuestas y te muestra todas para elegir.")
                .setPositiveButton("Buscar mis carreras") { _, _ -> buscarCarreras() }
                .setNeutralButton("Agregar otra cuenta") { _, _ -> editingId = null; nav.selectedItemId = R.id.nav_set; loadSettingsFields() }
                .setNegativeButton("Cancelar", null)
                .show()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Cambiar de carrera")
            .setSingleChoiceItems(ops.map { it.texto }.toTypedArray(), ops.indexOfFirst { it.actual }) { d, n ->
                d.dismiss()
                val o = ops[n]
                when {
                    o.actual -> {}
                    o.cuenta != null -> switchTo(o.cuenta.id)
                    o.propuesta != null -> crearCuentaPara(o.propuesta)
                }
            }
            .setNeutralButton("Agregar otra cuenta") { _, _ -> editingId = null; nav.selectedItemId = R.id.nav_set; loadSettingsFields() }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    /** Nueva cuenta con el mismo usuario y Guaraní, fija en otra propuesta (así cada carrera tiene sus notas). */
    private fun crearCuentaPara(propuesta: String) {
        val p = cur() ?: return
        if (propuesta.isBlank() || propuesta !in Profiles.propuestasDelUsuario(this, p)) return
        val nombre = propuesta.replace(Regex("\\s+"), " ").let { if (it.length > 42) it.take(40).trimEnd() + "…" else it }
        val nueva = Profile(Profiles.newId(), nombre, p.institucion, p.url, p.savePass, propuesta)
        Profiles.save(this, nueva, Profiles.user(this, p.id), if (p.savePass) Profiles.pass(this, p.id).ifEmpty { null } else null)
        Store.setTexto(this, nueva.id, "propuesta_fija", propuesta)
        Profiles.setActive(this, nueva.id)
        Widget.actualizar(this)
        Scheduler.checkNow(this, nueva.id)
        toast("Cuenta creada para $nombre. Revisando…")
        gLoadedFor = null
        refreshPages()
    }

    private fun exportarPlanilla() {
        val p = cur() ?: return
        val materias = Store.arr(this, p.id, "materias")
        if (materias.length() == 0) { toast("Todavía no hay materias para exportar"); return }
        runCatching { Compartir.enviarPlanilla(this, "Notas " + p.nombre + " " + Store.today(), Compartir.csv(p.institucion, Profiles.carreraDe(this, p), materias)) }
            .onFailure { toast("No se pudo exportar la planilla") }
    }

    private fun agendar(json: String) {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return
        val detalle = listOf(o.optString("detalle"), cuentaComoTexto()).filter { it.isNotBlank() }.joinToString("\n")
        if (!Compartir.agendar(this, o.optString("evento", "Examen"), o.optString("fecha"), o.optString("hora").ifBlank { null }, detalle))
            toast("No encontré una app de calendario en el teléfono")
    }

    /** Abre un documento de Guaraní. Si tiene enlace propio se descarga; si no, se abre la página que lo ofrece. */
    private fun abrirDocumento(json: String) {
        val p = cur() ?: return
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return
        val url = o.optString("url"); val pagina = o.optString("pagina")
        when {
            url.isNotBlank() && sameSite(url, p) -> { openInGuarani(url); toast("Pidiendo el documento a Guaraní…") }
            pagina.isNotBlank() && sameSite(pagina, p) -> {
                openInGuarani(pagina)
                Toast.makeText(this, "Tocá el botón de PDF o «Generar» en esta página de Guaraní", Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Terminó una descarga: ofrece abrirla o compartirla. El archivo es el que entregó Guaraní, sin tocar. */
    private fun descargaLista(id: Long, nombre: String) {
        val dm = getSystemService(DownloadManager::class.java)
        val uri = runCatching { dm.getUriForDownloadedFile(id) }.getOrNull()
        val mime = runCatching { dm.getMimeTypeForDownloadedFile(id) }.getOrNull() ?: "application/pdf"
        if (uri == null) { toast("No se pudo descargar $nombre"); return }
        if (mime.startsWith("text/html")) {
            AlertDialog.Builder(this).setTitle("Guaraní no entregó un archivo")
                .setMessage("En lugar del documento devolvió una página. Abrí la sección en la pestaña Guaraní y usá el botón de PDF de esa pantalla.")
                .setPositiveButton("Entendido", null).show()
            return
        }
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this).setTitle("Descarga lista")
            .setMessage("$nombre\nQuedó guardado en la carpeta Descargas, tal como lo emitió Guaraní.")
            .setPositiveButton("Abrir") { _, _ ->
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }.onFailure { toast("No hay una app para abrir este archivo") }
            }
            .setNeutralButton("Compartir") { _, _ ->
                val i = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                runCatching { startActivity(Intent.createChooser(i, "Compartir $nombre")) }
            }
            .setNegativeButton("Cerrar", null).show()
    }

    /** Guarda en PDF la página de Guaraní que se está viendo, tal como la muestra el sitio. */
    private fun guardarPaginaComoPdf() {
        val titulo = (gWeb.title?.ifBlank { null } ?: "Guaraní").replace(Regex("[\\\\/:*?\"<>|]"), " ").take(60)
        runCatching {
            (getSystemService(Context.PRINT_SERVICE) as PrintManager)
                .print(titulo, gWeb.createPrintDocumentAdapter(titulo), PrintAttributes.Builder().build())
        }.onFailure { toast("Este teléfono no permite guardar la página como PDF") }
    }

    private fun abrirAjustesDeSonido() {
        runCatching {
            startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName).putExtra(Settings.EXTRA_CHANNEL_ID, Notifier.CH_NOTAS))
        }.onFailure { toast("Abrí Configuración → Apps → Guaraní al día → Notificaciones") }
    }

    // ---------------- Guaraní completo ----------------
    private fun ensureGuaraniLoaded() {
        val p = cur() ?: return
        if (gLoadedFor == p.id) return
        if (Profiles.useSessionOf(this, p)) gWeb.clearHistory()
        gLoadedFor = p.id
        findViewById<TextView>(R.id.webTitle).text = p.nombre
        findViewById<TextView>(R.id.webSub).text = cuentaComoTexto()
        gWeb.loadUrl(p.url)
    }

    fun openInGuarani(url: String) {
        nav.selectedItemId = R.id.nav_web
        ensureGuaraniLoaded()
        gWeb.loadUrl(url)
    }

    /** Sección a tocar cuando termine de cargar la página (sub-secciones del Menú). */
    private var seccionPendiente: String? = null

    /** Abre una página de Guaraní y entra en una de sus secciones («Domicilio», «Historia completa»…). */
    private fun abrirSeccion(url: String, seccion: String) {
        val p = cur() ?: return
        if (!Seguridad.esHttps(url) || !sameSite(url, p)) return
        seccionPendiente = seccion.take(80)
        openInGuarani(url)
    }

    private fun tocarSeccionPendiente(view: WebView, intento: Int = 0) {
        val s = seccionPendiente ?: return
        view.evaluateJavascript(Scraper.TOCAR_SECCION.replace("OBJETIVO", JSONObject.quote(s))) { r ->
            // Guaraní dibuja la página en etapas: se reintenta un par de veces si todavía no está.
            if (r?.contains("ok") == true || intento >= 4) seccionPendiente = null
            else view.postDelayed({ tocarSeccionPendiente(view, intento + 1) }, 700)
        }
    }

    /** Mismo sitio que la cuenta: mismo dominio (incluye el ingreso único de la institución). */
    private fun sameSite(url: String, p: Profile): Boolean {
        val h = Uri.parse(url).host ?: return false
        return h.equals(p.host, true) || siteOf(h) == siteOf(p.host)
    }
    private fun siteOf(host: String): String {
        val parts = host.lowercase().split('.')
        val n = if (parts.size >= 3 && parts[parts.size - 2] in setOf("edu", "gob", "gov", "com", "org", "net")) 3 else 2
        return parts.takeLast(n).joinToString(".")
    }

    private val SSO = Regex("auth=(saml|cas|oidc|arai)", RegexOption.IGNORE_CASE)

    /** Servidores de ingreso único a los que Guaraní nos redirigió (no cualquier página que se abra después). */
    private val ssoHosts = mutableSetOf<String>()

    /**
     * Al tocar «ingresar con el usuario de la institución», Guaraní lleva a otro servidor (SAML/CAS).
     * Se confía en ESE servidor —el primero fuera del sitio, o al que se llegue por redirección— y solo
     * durante 2 minutos; un enlace cualquiera abierto después no recibe la contraseña.
     */
    private fun notarIngresoUnico(u: Uri, p: Profile, redireccion: Boolean) {
        val url = u.toString()
        if (sameSite(url, p)) {
            if (SSO.containsMatchIn(url)) { ssoUntil = System.currentTimeMillis() + 120_000; ssoHosts.clear() }
            return
        }
        if (System.currentTimeMillis() >= ssoUntil) return
        val h = u.host?.lowercase() ?: return
        if (ssoHosts.isEmpty() || redireccion) ssoHosts += h
    }

    /**
     * Página donde se puede escribir la contraseña: tiene que ser https y ser de la institución, o el ingreso
     * único al que Guaraní redirigió hace instantes.
     */
    private fun trusted(url: String, p: Profile): Boolean {
        if (!Seguridad.esHttps(url)) return false
        if (sameSite(url, p)) return true
        val h = Uri.parse(url).host?.lowercase() ?: return false
        return System.currentTimeMillis() < ssoUntil && h in ssoHosts
    }

    /** Si Guaraní muestra el formulario de ingreso y la contraseña está guardada, entra solo. */
    private fun autoLogin(view: WebView?) {
        val p = cur() ?: return
        val url = view?.url ?: return
        if (!trusted(url, p)) return
        val u = Profiles.user(this, p.id); val pw = Profiles.pass(this, p.id)
        if (u.isEmpty() || pw.isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - lastAutoLogin < 60_000) return
        val js = """
(function(u,p){
  var pw=document.querySelector('input[type=password]');
  if(!pw||pw.offsetParent===null){
    var s=document.querySelector('a[href*="auth=saml"],a[href*="auth=cas"],a[href*="auth=oidc"],a[href*="auth=arai"]');
    if(s){ location.href=s.href; return 'ok'; } return 'no'; }
  var f=pw.form; if(!f) return 'no';
  if(document.querySelector('.alert-error,.alert-danger')) return 'error';
  var us=f.querySelector('input[name=usuario],input[name=username],input[name=user],input[type=email],input[type=text]'); if(us) us.value=u; pw.value=p;
  var b=f.querySelector('#login,input[type=submit],button[type=submit]'); if(b) b.click(); else f.submit();
  return 'ok';
})(${JSONObject.quote(u)},${JSONObject.quote(pw)})"""
        view.evaluateJavascript(js) { r -> if (r?.contains("ok") == true && !SSO.containsMatchIn(url)) lastAutoLogin = now }
    }

    /** Engancha el formulario de ingreso para ofrecer guardar la contraseña cuando la escribís a mano. */
    private val HOOK = """
(function(){ if(window.__gadHook) return; window.__gadHook=1;
  function cap(f){ f=f||document; var pw=f.querySelector('input[type=password]'); if(!pw||!pw.value) return;
    var us=f.querySelector('input[name=usuario],input[name=username],input[name=user],input[type=email],input[type=text]');
    try{ GuaraniLogin.captured(us?us.value:'', pw.value); }catch(x){} }
  document.addEventListener('submit', function(e){ cap(e.target); }, true);
  document.addEventListener('click', function(e){ var t=e.target; if(t && (t.id==='login' || t.type==='submit')) cap(t.form); }, true);
})()"""

    inner class LoginBridge {
        @JavascriptInterface fun captured(user: String, pass: String) {
            runOnUiThread { offerSave(user, pass) }
        }
    }

    private fun offerSave(user: String, pass: String) {
        val p = cur() ?: return
        val url = gWeb.url ?: return
        if (!trusted(url, p) || pass.isEmpty() || askingSave) return
        if (Profiles.user(this, p.id) == user && Profiles.pass(this, p.id) == pass) return
        if (Store.flag(this, p.id, "never_save")) return
        askingSave = true
        AlertDialog.Builder(this)
            .setTitle("¿Guardar la contraseña?")
            .setMessage("Para «${p.nombre}». Queda cifrada en este teléfono y la app entra sola a Guaraní cuando la sesión vence, así no te perdés ningún aviso.")
            .setPositiveButton("Guardar") { _, _ ->
                Profiles.savePassword(this, p.id, user, pass); toast("Contraseña guardada"); loadSettingsFields()
            }
            .setNegativeButton("Ahora no", null)
            .setNeutralButton("Nunca para esta cuenta") { _, _ -> Store.setFlag(this, p.id, "never_save", true) }
            .setOnDismissListener { askingSave = false }
            .show()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupGuarani() {
        val progress = findViewById<ProgressBar>(R.id.webProgress)
        val title = findViewById<TextView>(R.id.webTitle)
        Seguridad.endurecer(gWeb.settings)
        with(gWeb.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = true
            userAgentString = userAgentString.replace("; wv", "")
        }
        gWeb.addJavascriptInterface(LoginBridge(), "GuaraniLogin")
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(gWeb, true)
        gWeb.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                progress.visibility = View.VISIBLE
                val p = cur()
                if (url != null && p != null) notarIngresoUnico(Uri.parse(url), p, redireccion = false)
            }
            override fun onPageFinished(view: WebView?, url: String?) {
                progress.visibility = View.GONE
                title.text = view?.title?.ifBlank { null } ?: cur()?.nombre ?: "SIU Guaraní"
                findViewById<TextView>(R.id.webSub).text = cuentaComoTexto()
                CookieManager.getInstance().flush()
                val p = cur()
                if (p != null && url != null && trusted(url, p)) view?.evaluateJavascript(HOOK, null)
                view?.postDelayed({ autoLogin(view) }, 900)
                if (p != null && url != null && sameSite(url, p)) view?.postDelayed({ alinearPropuesta(view, p) }, 1200)
                if (p != null && url != null && sameSite(url, p)) view?.postDelayed({ leerPropuestasDe(view) }, 2200)
                if (seccionPendiente != null) view?.postDelayed({ tocarSeccionPendiente(view) }, 900)
            }
            override fun shouldOverrideUrlLoading(view: WebView?, req: WebResourceRequest?): Boolean {
                val u = req?.url ?: return false
                if (u.scheme == "http" || u.scheme == "https") {
                    val p = cur()
                    if (req.isForMainFrame && p != null) notarIngresoUnico(u, p, req.isRedirect)
                    return false
                }
                if (Seguridad.externoPermitido(u)) runCatching { startActivity(Intent(Intent.ACTION_VIEW, u)) }
                return true
            }
        }
        gWeb.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, p: Int) { progress.progress = p }
            override fun onShowFileChooser(w: WebView?, cb: ValueCallback<Array<Uri>>?, params: FileChooserParams?): Boolean {
                fileCb?.onReceiveValue(null)
                fileCb = cb
                return try { pickFile.launch(params!!.createIntent()); true } catch (e: Exception) { fileCb = null; false }
            }
        }
        gWeb.setDownloadListener { url, ua, cd, mime, _ ->
            if (!url.startsWith("http")) {
                toast("Guaraní arma este archivo en la página: usá «Guardar esta página como PDF»")
                return@setDownloadListener
            }
            runCatching {
                val name = URLUtil.guessFileName(url, cd, mime)
                val req = DownloadManager.Request(Uri.parse(url))
                    .addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url) ?: "")
                    .addRequestHeader("User-Agent", ua)
                    .setMimeType(mime)
                    .setTitle(name)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                descargas[getSystemService(DownloadManager::class.java).enqueue(req)] = name
                toast("Descargando $name")
            }.onFailure { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        }
        findViewById<ImageButton>(R.id.webBack).setOnClickListener { if (gWeb.canGoBack()) gWeb.goBack() }
        findViewById<ImageButton>(R.id.webHome).setOnClickListener { cur()?.let { gWeb.loadUrl(it.url) } }
        findViewById<ImageButton>(R.id.webReload).setOnClickListener { gWeb.reload() }
        findViewById<ImageButton>(R.id.webPdf).setOnClickListener { guardarPaginaComoPdf() }
    }

    // ---------------- Ajustes ----------------
    private val accSpinner by lazy { findViewById<Spinner>(R.id.accSpinner) }
    private val fInst by lazy { findViewById<AutoCompleteTextView>(R.id.setInst) }
    private val fUrl by lazy { findViewById<EditText>(R.id.setUrl) }
    private val fName by lazy { findViewById<EditText>(R.id.setName) }
    private val fCarrera by lazy { findViewById<EditText>(R.id.setCarrera) }
    private val fUser by lazy { findViewById<EditText>(R.id.setUser) }
    private val fPass by lazy { findViewById<EditText>(R.id.setPass) }
    private val fSave by lazy { findViewById<CheckBox>(R.id.setSavePass) }
    private var spinnerIds: List<String?> = emptyList()
    private var spinnerLabels: List<String> = emptyList()

    private fun setupSettings() {
        findViewById<Spinner>(R.id.setInterval).adapter = listaSimple(Config.INTERVAL_LABELS)

        val insts = Instituciones.all(this)
        fInst.setAdapter(ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, insts))
        fInst.setOnItemClickListener { parent, _, pos, _ ->
            val inst = parent.getItemAtPosition(pos) as Instituciones.Inst
            fUrl.setText(inst.url)
            if (fName.text.isBlank()) fName.setText(inst.nombre)
        }

        accSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                // Solo actuar si la persona eligió OTRA cuenta. Sin esta comprobación, volver a cargar los
                // campos disparaba de nuevo este aviso y la pantalla se recargaba sin parar, borrando lo escrito.
                val pid = spinnerIds.getOrNull(pos)
                if (pid == editingId) return
                editingId = pid
                if (pid != null) switchTo(pid)
                loadSettingsFields()
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        findViewById<Button>(R.id.accNew).setOnClickListener { editingId = null; loadSettingsFields(); fInst.requestFocus() }

        findViewById<Button>(R.id.btnSave).setOnClickListener { saveAccount() }
        findViewById<Button>(R.id.btnDelete).setOnClickListener {
            val p = Profiles.get(this, editingId) ?: return@setOnClickListener
            AlertDialog.Builder(this)
                .setTitle("¿Borrar «${p.nombre}»?")
                .setMessage("Se borran del teléfono la contraseña, las notas guardadas y las novedades de esta cuenta. En Guaraní no cambia nada.")
                .setPositiveButton("Borrar") { _, _ ->
                    Profiles.delete(this, p.id)
                    editingId = cur()?.id; gLoadedFor = null
                    loadSettingsFields(); refreshPages(); toast("Cuenta borrada")
                }
                .setNegativeButton("Cancelar", null).show()
        }

        findViewById<Button>(R.id.btnGeneral).setOnClickListener { guardarGenerales(true) }
        // Revisiones y avisos se guardan solos al tocar cada opción.
        listOf(R.id.setAll, R.id.setWifi, R.id.setKeep, R.id.setFixed).forEach { id ->
            findViewById<MaterialSwitch>(id).setOnCheckedChangeListener { _, _ -> if (!llenandoAjustes) guardarGenerales(false) }
        }
        findViewById<Spinner>(R.id.setInterval).onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { if (!llenandoAjustes) guardarGenerales(false) }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        findViewById<MaterialSwitch>(R.id.setAutoUpd).setOnCheckedChangeListener { _, v ->
            if (!llenandoAjustes) Config.setBuscarActualizaciones(this, v)
            findViewById<MaterialSwitch>(R.id.setAutoInstall).isEnabled = v
        }
        findViewById<MaterialSwitch>(R.id.setAutoInstall).setOnCheckedChangeListener { _, v -> if (!llenandoAjustes) Config.setActualizarSolo(this, v) }
        findViewById<Button>(R.id.btnUpdCheck).setOnClickListener { toast("Buscando…"); buscarVersionNueva(ahora = true) }
        findViewById<Button>(R.id.btnUpdNow).setOnClickListener { nav.selectedItemId = R.id.nav_dash; actualizarApp() }
        findViewById<MaterialSwitch>(R.id.setNoche).setOnCheckedChangeListener { _, v -> if (!llenandoAjustes) Config.setSilencioNoche(this, v) }
        findViewById<Spinner>(R.id.setTema).apply {
            adapter = listaSimple(Config.TEMAS)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    if (!llenandoAjustes && pos != Config.tema(this@MainActivity)) {
                        Config.setTema(this@MainActivity, pos)
                        // La app maneja sola los cambios de modo: se vuelve a dibujar y queda en Ajustes.
                        intent = Seguridad.firmar(this@MainActivity, Intent(intent).putExtra("tab", "set"))
                        recreate()
                    }
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        findViewById<Button>(R.id.btnCheck).setOnClickListener { Scheduler.checkNow(this); toast("Revisando todas las cuentas…") }
        findViewById<Button>(R.id.btnTest).setOnClickListener {
            Notifier.notify(this, Notifier.CH_NOTAS, "Prueba: nueva calificación en Guaraní",
                "Así suena y se ve el aviso cuando cargan una nota.", subtexto = cuentaComoTexto())
        }
        findViewById<Button>(R.id.btnSound).setOnClickListener { abrirAjustesDeSonido() }
        findViewById<Button>(R.id.btnBattery).setOnClickListener {
            val pm = getSystemService(PowerManager::class.java)
            if (pm.isIgnoringBatteryOptimizations(packageName)) toast("Ya está permitido.")
            else runCatching {
                @SuppressLint("BatteryLife")
                val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                startActivity(i)
            }
        }
        findViewById<Button>(R.id.btnPages).setOnClickListener {
            val pid = editingId ?: return@setOnClickListener
            Store.setWatched(this, pid, findViewById<EditText>(R.id.setPages).text.toString().lines())
            toast("Páginas guardadas")
        }
        findViewById<Button>(R.id.btnReset).setOnClickListener {
            val pid = editingId ?: return@setOnClickListener
            Store.clearSnapshots(this, pid)
            Store.setFlag(this, pid, "baseline_done", false)
            Scheduler.checkNow(this, pid)
            toast("Tomando una foto nueva de Guaraní")
        }
        loadSettingsFields()
    }

    private var llenandoAjustes = false
    private var ultimoGeneral = ""

    /** Lista desplegable con el texto del mismo tamaño que el resto de la pantalla. */
    private fun listaSimple(items: List<String>): ArrayAdapter<String> =
        ArrayAdapter(this, R.layout.lista_item, items).apply { setDropDownViewResource(R.layout.lista_desplegada) }

    private fun guardarGenerales(avisar: Boolean) {
        val intervalo = Config.INTERVALS[findViewById<Spinner>(R.id.setInterval).selectedItemPosition.coerceAtLeast(0)]
        val todo = findViewById<MaterialSwitch>(R.id.setAll).isChecked; val wifi = findViewById<MaterialSwitch>(R.id.setWifi).isChecked
        val keep = findViewById<MaterialSwitch>(R.id.setKeep).isChecked; val fijo = findViewById<MaterialSwitch>(R.id.setFixed).isChecked
        val firma = "$intervalo|$todo|$wifi|$keep|$fijo"
        if (firma == ultimoGeneral && !avisar) return
        val cambioRevision = ultimoGeneral.substringBefore('|') != intervalo.toString() || ultimoGeneral.split('|').getOrNull(2) != wifi.toString()
        ultimoGeneral = firma
        Config.saveGeneral(this, intervalo, todo, wifi, keep, fijo)
        if (cambioRevision || avisar) Scheduler.schedule(this, replace = true)
        Scheduler.keepAlive(this)
        WatchService.sync(this)
        if (avisar) toast("Guardado")
    }

    private fun saveAccount() {
        val url = Profiles.normalizeUrl(fUrl.text.toString().ifBlank {
            Instituciones.all(this).firstOrNull { it.nombre.equals(fInst.text.toString().trim(), true) }?.url ?: ""
        })
        if (url.isBlank() || Uri.parse(url).host.isNullOrBlank()) {
            fUrl.error = "Elegí tu institución o escribí la dirección de tu Guaraní"; return
        }
        if (!Seguridad.esHttps(url)) {
            fUrl.error = "La dirección tiene que empezar con https://. Sin cifrado la app no envía tu contraseña."; return
        }
        val inst = Instituciones.nameFor(this, url) ?: fInst.text.toString().trim().ifBlank { Uri.parse(url).host!! }
        val nombre = fName.text.toString().trim().ifBlank { inst }
        val old = Profiles.get(this, editingId)
        val prof = Profile(old?.id ?: Profiles.newId(), nombre, inst, url, fSave.isChecked, fCarrera.text.toString().trim())
        val pass = fPass.text.toString().takeIf { it.isNotEmpty() }
        Profiles.save(this, prof, fUser.text.toString(), if (fSave.isChecked) pass else null)
        if (old != null && old.url != url) { Store.setWatched(this, prof.id, emptyList()); Store.clearSnapshots(this, prof.id) }
        // Otra carrera para esta cuenta: se vuelve a leer todo desde cero, sin avisos, para no mezclar.
        if (old != null && Lector.norm(old.carrera) != Lector.norm(prof.carrera)) {
            Store.setTexto(this, prof.id, "propuesta_fija", ""); Store.setFlag(this, prof.id, "lectura_v3", false)
        }
        editingId = prof.id
        Profiles.setActive(this, prof.id)
        gLoadedFor = null
        Scheduler.schedule(this, replace = false)
        Scheduler.checkNow(this, prof.id)
        Scheduler.keepAlive(this)
        WatchService.sync(this)
        toast(if (old == null) "Cuenta creada. Primera revisión en marcha." else "Cuenta guardada")
        loadSettingsFields(); refreshPages()
    }

    private fun loadSettingsFields() {
        val all = Profiles.all(this)
        if (editingId != null && all.none { it.id == editingId }) editingId = cur()?.id
        // Lista de cuentas
        val labels = all.map { it.nombre } + listOf("(cuenta nueva)")
        spinnerIds = all.map { it.id } + listOf(null)
        if (labels != spinnerLabels) {      // la lista solo se rearma si cambió
            spinnerLabels = labels
            accSpinner.adapter = listaSimple(labels)
        }
        val sel = spinnerIds.indexOf(editingId).coerceAtLeast(0)
        if (accSpinner.selectedItemPosition != sel) accSpinner.setSelection(sel, false)

        val p = Profiles.get(this, editingId)
        fInst.setText(p?.institucion ?: "", false)
        fUrl.setText(p?.url ?: ""); fUrl.error = null
        fName.setText(p?.nombre ?: "")
        (fCarrera as? android.widget.AutoCompleteTextView)?.setText(p?.carrera ?: "", false) ?: fCarrera.setText(p?.carrera ?: "")
        // Propuestas del usuario para elegir (si tiene varias, cada cuenta sigue una sola y no se mezclan).
        val props = p?.let { Profiles.propuestasDelUsuario(this, it) } ?: emptyList()
        (fCarrera as? com.google.android.material.textfield.MaterialAutoCompleteTextView)?.setSimpleItems(props.toTypedArray())
        val sigue = p?.let { Profiles.propuestaDe(this, it) }.orEmpty()
        findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.tilCarrera).helperText = when {
            props.size > 1 -> "Tu usuario tiene ${props.size} propuestas. Esta cuenta sigue: ${sigue.ifBlank { "la que esté elegida en Guaraní" }}. " +
                "Para ver otra, agregá otra cuenta con el mismo usuario y elegila acá."
            sigue.isNotBlank() -> "Leída de Guaraní: $sigue."
            else -> "Se completa sola al leer Guaraní."
        }
        fUser.setText(p?.let { Profiles.user(this, it.id) } ?: "")
        fPass.setText(p?.let { Profiles.pass(this, it.id) } ?: "")
        fSave.isChecked = p?.savePass ?: true
        findViewById<Button>(R.id.btnDelete).visibility = if (p != null) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.btnSave).text = if (p == null) "Agregar cuenta y revisar" else "Guardar cambios y revisar"
        findViewById<EditText>(R.id.setPages).setText(p?.let { Store.watched(this, it.id).joinToString("\n") } ?: "")

        llenandoAjustes = true
        findViewById<Spinner>(R.id.setInterval).setSelection(Config.INTERVALS.indexOf(Config.interval(this)).coerceAtLeast(0), false)
        findViewById<MaterialSwitch>(R.id.setAll).isChecked = Config.notifyAll(this)
        findViewById<MaterialSwitch>(R.id.setWifi).isChecked = Config.wifiOnly(this)
        findViewById<MaterialSwitch>(R.id.setKeep).isChecked = Config.keepAlive(this)
        findViewById<MaterialSwitch>(R.id.setFixed).isChecked = Config.fixed(this)
        findViewById<MaterialSwitch>(R.id.setNoche).isChecked = Config.silencioNoche(this)
        findViewById<MaterialSwitch>(R.id.setAutoUpd).isChecked = Config.buscarActualizaciones(this)
        findViewById<MaterialSwitch>(R.id.setAutoInstall).isChecked = Config.actualizarSoloGuardado(this)
        findViewById<MaterialSwitch>(R.id.setAutoInstall).isEnabled = Config.buscarActualizaciones(this)
        mostrarVersion()
        findViewById<Spinner>(R.id.setTema).setSelection(Config.tema(this), false)
        ultimoGeneral = "${Config.interval(this)}|${Config.notifyAll(this)}|${Config.wifiOnly(this)}|${Config.keepAlive(this)}|${Config.fixed(this)}"
        accSpinner.post { llenandoAjustes = false }
        updateStatus()
    }

    private fun updateStatus() {
        val p = Profiles.get(this, editingId)
        findViewById<TextView>(R.id.setStatus)?.text =
            if (p == null) "Elegí tu institución, poné tu usuario y tocá «Agregar cuenta»."
            else "Última revisión: " + Store.status(this, p.id)
        if (::dashWeb.isInitialized) dashWeb.evaluateJavascript("window.setAppStatus && setAppStatus()", null)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
