package com.gpssimlab

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.gpssimlab.sim.SimulationService
import org.osmdroid.config.Configuration
import java.io.File

class GpsSimApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        configureOsmdroid()
        createNotificationChannel()
    }

    private fun configureOsmdroid() {
        val config = Configuration.getInstance()
        config.load(this, getSharedPreferences("osmdroid", MODE_PRIVATE))
        // OSM tile servers block requests without a real, app-specific User-Agent.
        config.userAgentValue = "${BuildConfig.APPLICATION_ID}/${BuildConfig.VERSION_NAME}"
        // App-private cache: no storage permission needed.
        val base = File(cacheDir, "osmdroid")
        config.osmdroidBasePath = base
        config.osmdroidTileCache = File(base, "tiles")
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            SimulationService.CHANNEL_ID,
            getString(R.string.channel_simulation),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.channel_simulation_desc)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}
