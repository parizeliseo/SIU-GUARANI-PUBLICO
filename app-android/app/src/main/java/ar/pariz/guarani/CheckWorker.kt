package ar.pariz.guarani

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Revisa una cuenta o todas, una detrás de otra (comparten el navegador y las cookies). */
class CheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    companion object {
        const val TAG = "guarani-check"
        private val lock = Mutex()
        /** Lo que está haciendo la revisión, para mostrarlo en el tablero. */
        const val PROGRESO = "progreso"
        private const val PRESUPUESTO_MS = 9 * 60_000L
        private const val MINIMO_MS = 90_000L
    }

    override suspend fun doWork(): Result {
        val c = applicationContext
        val only = inputData.getString("pid")
        // Primero la cuenta que hace más tiempo que no se revisa: si son muchas y no alcanza el tiempo,
        // las que quedan van primero la próxima vez (ninguna queda sin revisar).
        val cuentas = Profiles.all(c).filter { only == null || it.id == only }.sortedBy { Store.ultimaRevision(c, it.id) }
        val inicio = System.currentTimeMillis()
        lock.withLock {
            for (prof in cuentas) {
                // Android corta un trabajo en segundo plano a los 10 minutos: no se empieza una cuenta sin tiempo.
                val queda = PRESUPUESTO_MS - (System.currentTimeMillis() - inicio)
                if (queda < MINIMO_MS) break
                Store.ensureSeed(c, prof.id)
                Store.setUltimaRevision(c, prof.id)
                Profiles.asignarPropuesta(c, prof)
                try {
                    // Datos de la cuenta fuera del hilo de la pantalla (descifrar no traba la app abierta).
                    val user = Profiles.user(c, prof.id); val pass = Profiles.pass(c, prof.id)
                    val watched = Store.watched(c, prof.id); val propuesta = Profiles.propuestaDe(c, prof)
                    val quien = if (cuentas.size > 1) prof.nombre + ": " else ""
                    val r = withTimeout(minOf(6 * 60_000L, queda)) {
                        withContext(Dispatchers.Main) {
                            Profiles.useSessionOf(c, prof)
                            Scraper(c).apply { progreso = { setProgressAsync(workDataOf(PROGRESO to quien + it)) } }
                                .run(prof.url, user, pass, watched, propuesta)
                        }
                    }
                    Analyzer(c, prof).process(r)
                    Analyzer(c, prof).recordatorios()
                } catch (e: Throwable) {
                    Store.setStatus(c, prof.id, "${Store.shortNow()} · Error en la revisión: ${e.javaClass.simpleName} ${e.message ?: ""}".trim())
                }
                Widget.actualizar(c)
            }
        }
        Scheduler.keepAlive(c)   // la revisión ya renovó la sesión: la cadena arranca de nuevo
        // ¿Hay una versión nueva de la app? (como mucho cada 12 horas; si falla, se reintenta otro día)
        runCatching { Actualizador.buscar(c) }
        // …y si la hay, se baja y se instala sola (si el usuario no lo desactivó).
        runCatching { Actualizador.autoActualizar(c) }
        return Result.success()
    }
}
