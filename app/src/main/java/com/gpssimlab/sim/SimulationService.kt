package com.gpssimlab.sim

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.gpssimlab.GpsSimApp
import com.gpssimlab.MainActivity
import com.gpssimlab.R
import com.gpssimlab.domain.Formatters
import com.gpssimlab.domain.GeoMath
import com.gpssimlab.domain.LatLng
import com.gpssimlab.domain.RoutePath
import com.gpssimlab.domain.SimulationSettings
import com.gpssimlab.domain.SimulationState
import com.gpssimlab.domain.SimulationStatus
import com.gpssimlab.domain.SimulationTarget
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Random

/**
 * Foreground service (type "location") that keeps pushing simulated fixes while the app is minimised.
 *
 * Lifecycle notes:
 *  - START_NOT_STICKY: Android 14+ forbids restarting a location FGS from the background, so instead of
 *    relying on a sticky restart the controller persists the session and the UI offers to resume it.
 *  - While paused or after reaching the end of a route, the last position keeps being pushed. Otherwise
 *    the device would fall back to the real GPS fix and "jump".
 */
class SimulationService : LifecycleService() {

    private val controller: SimulationController
        get() = (application as GpsSimApp).container.simulationController

    private var engine: MockLocationEngine? = null
    private var loopJob: Job? = null
    private var target: SimulationTarget? = null
    private var path: RoutePath? = null
    private var distance = 0.0
    private var paused = false
    private var lastNotificationAt = 0L
    private val random = Random()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> handleStart()
            ACTION_PAUSE -> setPaused(true)
            ACTION_RESUME -> setPaused(false)
            ACTION_STOP -> shutdown(error = null)
            else -> if (loopJob == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun handleStart() {
        val newTarget = controller.pendingTarget
        if (!promoteToForeground(newTarget?.label ?: "Starting")) return
        if (newTarget == null) {
            shutdown("Nothing to simulate")
            return
        }

        loopJob?.cancel()
        engine?.stop()

        target = newTarget
        paused = false
        distance = 0.0
        path = (newTarget as? SimulationTarget.Route)?.let { RoutePath(it.path) }

        val newEngine = MockLocationEngine(this)
        engine = newEngine
        loopJob = lifecycleScope.launch {
            try {
                newEngine.start(controller.settings.value)
            } catch (e: SecurityException) {
                controller.discardInterruptedSession()
                shutdown(
                    "Android refused mock locations. Open Developer options > Select mock location app " +
                        "and choose GPS Sim Lab."
                )
                return@launch
            } catch (e: Exception) {
                Log.e(TAG, "Engine start failed", e)
                shutdown("Could not start simulation: ${e.message ?: e.javaClass.simpleName}")
                return@launch
            }
            controller.publish {
                SimulationState(
                    status = SimulationStatus.RUNNING,
                    target = newTarget,
                    totalDistanceMeters = path?.totalLength ?: 0.0,
                    warning = newEngine.warning,
                    startedAtMillis = System.currentTimeMillis(),
                )
            }
            runLoop(newEngine)
        }
    }

    private suspend fun runLoop(engine: MockLocationEngine) {
        var lastTick = SystemClock.elapsedRealtime()
        while (currentCoroutineContext().isActive) {
            val settings = controller.settings.value
            val now = SystemClock.elapsedRealtime()
            val dt = (now - lastTick) / 1000.0
            lastTick = now

            val t = target ?: return
            val speedMps = settings.speedMps
            var arrived = false

            val position: LatLng
            val routeBearing: Double?
            when (t) {
                is SimulationTarget.Point -> {
                    position = t.position
                    routeBearing = null
                }
                is SimulationTarget.Route -> {
                    val p = path ?: return
                    if (!paused) distance += speedMps * dt
                    if (distance >= p.totalLength) {
                        if (settings.loopRoute && p.totalLength > 0) {
                            distance %= p.totalLength
                        } else {
                            distance = p.totalLength
                            arrived = true
                        }
                    }
                    val at = p.positionAt(distance)
                    position = at.position
                    routeBearing = at.bearingDegrees
                }
            }

            val moving = t is SimulationTarget.Route && !paused && !arrived
            val bearing = if (settings.followRouteBearing && routeBearing != null) routeBearing.toFloat()
            else settings.fixedBearingDegrees
            val reported = if (settings.gpsNoise) jitter(position, settings) else position
            val reportedSpeed = if (moving) speedMps.toFloat() else 0f

            try {
                engine.push(reported, settings, bearing, reportedSpeed)
            } catch (e: SecurityException) {
                shutdown("Mock location access was withdrawn (mock app setting or location permission changed).")
                return
            } catch (e: IllegalArgumentException) {
                shutdown("The system removed the test provider: ${e.message}")
                return
            }

            val status = when {
                paused -> SimulationStatus.PAUSED
                arrived -> SimulationStatus.ARRIVED
                else -> SimulationStatus.RUNNING
            }
            controller.publish {
                it.copy(
                    status = status,
                    target = t,
                    current = position,
                    bearingDegrees = bearing,
                    speedMps = if (moving) speedMps else 0.0,
                    distanceTravelledMeters = distance,
                    totalDistanceMeters = path?.totalLength ?: 0.0,
                )
            }
            maybeUpdateNotification(force = false)
            delay(settings.updateIntervalMs.coerceIn(200L, 5_000L))
        }
    }

    /** Gaussian scatter scaled to the configured accuracy, so consumers see realistic wander. */
    private fun jitter(p: LatLng, s: SimulationSettings): LatLng {
        val sigma = (s.accuracyMeters / 2.0).coerceAtLeast(0.5)
        val d = kotlin.math.abs(random.nextGaussian()) * sigma
        return GeoMath.offset(p, d, random.nextDouble() * 360.0)
    }

    private fun setPaused(value: Boolean) {
        if (loopJob == null) {
            stopSelf()
            return
        }
        paused = value
        controller.publish { it.copy(status = if (value) SimulationStatus.PAUSED else SimulationStatus.RUNNING) }
        maybeUpdateNotification(force = true)
    }

    private fun promoteToForeground(label: String): Boolean = try {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(label, SimulationStatus.STARTING, null),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
        )
        true
    } catch (e: Exception) {
        // SecurityException when location permission is missing (Android 14+ enforces it for this FGS type),
        // or ForegroundServiceStartNotAllowedException if somehow started from the background.
        Log.e(TAG, "startForeground failed", e)
        controller.publish {
            SimulationState(lastError = "Couldn't start the foreground service. Grant location permission and try again. (${e.javaClass.simpleName})")
        }
        stopSelf()
        false
    }

    private fun shutdown(error: String?) {
        loopJob?.cancel()
        loopJob = null
        engine?.stop()
        engine = null
        target = null
        path = null
        controller.publish { SimulationState(lastError = error) }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        loopJob?.cancel()
        if (engine != null) {
            engine?.stop()
            engine = null
            controller.publish { SimulationState(lastError = "Simulation service was stopped by the system.") }
        }
        super.onDestroy()
    }

    // ---------------- Notification ----------------

    private fun maybeUpdateNotification(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastNotificationAt < 2_000) return
        lastNotificationAt = now
        val s = controller.state.value
        val notification = buildNotification(s.target?.label ?: "Simulation", s.status, s)
        try {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS denied: the FGS keeps running; the notification just isn't refreshed.
        }
    }

    private fun buildNotification(label: String, status: SimulationStatus, state: SimulationState?): Notification {
        val title = getString(
            when (status) {
                SimulationStatus.PAUSED -> R.string.notif_title_paused
                SimulationStatus.ARRIVED -> R.string.notif_title_arrived
                else -> R.string.notif_title_running
            }
        )
        val detail = buildString {
            append(label)
            state?.current?.let { append(" · ").append(it.format(5)) }
            if (state != null && state.totalDistanceMeters > 0) {
                append(" · ").append(Formatters.distance(state.distanceTravelledMeters))
                append(" / ").append(Formatters.distance(state.totalDistanceMeters))
            }
        }
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val toggle = if (status == SimulationStatus.PAUSED) {
            NotificationCompat.Action(0, getString(R.string.action_resume), servicePending(ACTION_RESUME, 2))
        } else {
            NotificationCompat.Action(0, getString(R.string.action_pause), servicePending(ACTION_PAUSE, 1))
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp)
            .addAction(NotificationCompat.Action(0, getString(R.string.action_stop), servicePending(ACTION_STOP, 3)))
        if (status != SimulationStatus.STARTING) builder.addAction(toggle)
        if (state != null && state.totalDistanceMeters > 0) {
            builder.setProgress(1000, (state.progress * 1000).toInt(), false)
        }
        return builder.build()
    }

    private fun servicePending(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this, requestCode, intent(this, action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    companion object {
        private const val TAG = "SimulationService"
        const val CHANNEL_ID = "simulation"
        const val NOTIFICATION_ID = 42
        const val ACTION_START = "com.gpssimlab.action.START"
        const val ACTION_PAUSE = "com.gpssimlab.action.PAUSE"
        const val ACTION_RESUME = "com.gpssimlab.action.RESUME"
        const val ACTION_STOP = "com.gpssimlab.action.STOP"

        fun intent(context: Context, action: String): Intent =
            Intent(context, SimulationService::class.java).setAction(action)
    }
}
