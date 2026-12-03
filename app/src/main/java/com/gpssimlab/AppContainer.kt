package com.gpssimlab

import android.content.Context
import com.gpssimlab.data.GeocodingRepository
import com.gpssimlab.data.RouteRepository
import com.gpssimlab.data.RoutingRepository
import com.gpssimlab.data.SavedLocationRepository
import com.gpssimlab.data.SettingsRepository
import com.gpssimlab.data.db.AppDatabase
import com.gpssimlab.research.LocationProbe
import com.gpssimlab.sim.SimulationController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Manual dependency container. Small enough that a DI framework would add more than it saves. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database by lazy { AppDatabase.build(appContext) }

    val settingsRepository by lazy { SettingsRepository(appContext) }
    val savedLocationRepository by lazy { SavedLocationRepository(database.savedLocationDao()) }
    val routeRepository by lazy { RouteRepository(database.routeDao()) }
    val geocodingRepository by lazy { GeocodingRepository(appContext) }
    val routingRepository by lazy { RoutingRepository() }
    val locationProbe by lazy { LocationProbe(appContext) }

    val simulationController by lazy {
        SimulationController(appContext, settingsRepository, applicationScope)
    }
}
