package ar.pariz.guarani

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat

/**
 * Resultado de una instalación de [Actualizador.instalarSesion]. Solo lo puede llamar Android (no está exportado).
 * - Falta un toque del usuario: si la app está a la vista, se abre la confirmación; si no, queda una notificación.
 * - Falló: se avisa, y queda el botón «Actualizar» del tablero para hacerlo a mano.
 */
class InstalacionReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Actualizador.ACCION_ESTADO) return
        val version = i.getStringExtra("version").orEmpty()
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmar = IntentCompat.getParcelableExtra(i, Intent.EXTRA_INTENT, Intent::class.java) ?: return
                // Tiene que ser el instalador del sistema, nunca esta misma app.
                if (confirmar.component?.packageName == c.packageName || confirmar.`package` == c.packageName) return
                confirmar.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                Actualizador.setEstado(c, "La $version espera tu confirmación")
                if (Actualizador.appVisible && runCatching { c.startActivity(confirmar) }.isSuccess) return
                Notifier.notificarConfirmacion(c, version, confirmar)
            }
            PackageInstaller.STATUS_SUCCESS -> Actualizador.setEstado(c, "")
            PackageInstaller.STATUS_FAILURE_ABORTED -> Actualizador.setEstado(c, "Actualización a la $version cancelada")
            else -> {
                Actualizador.setEstado(c, "No se pudo instalar la $version sola")
                if (i.getBooleanExtra("auto", false))
                    Notifier.notify(c, Notifier.CH_APP, "Guaraní al día $version está lista",
                        "No se pudo instalar sola. Tocá para actualizar.", tab = "dash", ir = "actualizacion")
            }
        }
    }
}
