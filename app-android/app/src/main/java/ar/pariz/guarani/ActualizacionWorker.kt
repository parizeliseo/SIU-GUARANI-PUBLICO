package ar.pariz.guarani

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Una vez por día, aparte de la revisión de Guaraní (corre aunque no haya cuenta o la revisión esté en pausa):
 * consulta si hay una versión nueva en el repositorio, avisa con una notificación y, si está permitido, la instala.
 * Si no hay internet en ese momento, WorkManager lo reintenta más tarde.
 */
class ActualizacionWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val c = applicationContext
        if (!Config.buscarActualizaciones(c)) return@withContext Result.success()
        val r = runCatching { Actualizador.buscar(c, ahora = true) }
        if (r.isFailure) return@withContext if (runAttemptCount < 4) Result.retry() else Result.success()
        runCatching { Actualizador.autoActualizar(c) }
        Result.success()
    }
}
