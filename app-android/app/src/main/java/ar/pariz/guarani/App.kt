package ar.pariz.guarani

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Config.aplicarTema(this)
        // La clave de la contraseña y el paso desde versiones anteriores, en segundo plano (no traba la pantalla).
        Thread({ Boveda.precalentar(this) }, "boveda").apply { isDaemon = true; start() }
        Notifier.createChannels(this)
        // Nada de esto puede impedir que la app abra.
        runCatching { Profiles.all(this).forEach { Store.ensureSeed(this, it.id) } }
        runCatching { Scheduler.schedule(this, replace = false) }
        runCatching { Scheduler.keepAlive(this) }
        runCatching { Scheduler.actualizaciones(this) }
        runCatching { WatchService.sync(this) }
    }
}
