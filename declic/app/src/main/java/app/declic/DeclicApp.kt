package app.declic

import android.app.Application
import app.declic.data.Services
import app.declic.work.Maintenance
import app.declic.work.Notifier

class DeclicApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Services.init(this)
        Notifier.createChannels(this)
        Maintenance.schedule(this)
        app.declic.service.VpnWatch.register(this)
    }
}
