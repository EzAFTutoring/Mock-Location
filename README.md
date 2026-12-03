# GPS Sim Lab

A native Android app (Kotlin, Jetpack Compose, Material 3) for simulating device location and studying how Android exposes simulated locations to other apps.

Use it to test location-aware apps you are building, demo geofencing or navigation flows at your desk, and see first-hand which signals reveal a simulated position.

[![Build APK](../../actions/workflows/android.yml/badge.svg)](../../actions/workflows/android.yml)

## Features

**Simulation**
- Pick a point by tapping the OpenStreetMap map, searching (place, address, or `lat, lng`), or typing coordinates.
- Build multi-waypoint routes by tapping the map; optionally **snap to roads** (walking, cycling, or driving profile via OSRM).
- Walk, cycle, and drive presets with an adjustable speed slider; speed changes apply live mid-route.
- Configurable altitude, horizontal accuracy, fixed or route-following bearing, update interval, route looping, and optional realistic GPS scatter.
- Start, pause, resume, stop. Pausing (or reaching the end of a route) **holds** the position instead of letting the device snap back to its real fix.
- Runs in a foreground service with a progress notification and Pause/Stop actions, so it continues while the app is minimised.
- Feeds both LocationManager test providers (`gps`, optionally `network`) and Google Play services fused location, so apps using either API receive the simulated position.
- If the process dies mid-session (crash, reboot, force stop, permission revoked), the app offers to restart that session on next launch.

**Library**
- Saved locations and saved routes (Room database), with rename, delete, open on map, and one-tap simulate.

**Research tab**
- Live readback from `LocationManager` (`gps`, `network`, `fused`) and Play services `FusedLocationProviderClient`, showing exactly what any app receives: position, accuracy, speed, bearing, fix age, extras, `isMock()` and the legacy `isFromMockProvider()`.
- Device readiness checks (Developer options, mock-app selection via AppOps, permissions, location services).
- A plain-language summary of how apps detect simulated locations. The full write-up is in [`docs/MOCK_LOCATION_ARCHITECTURE.md`](docs/MOCK_LOCATION_ARCHITECTURE.md).

**Interface**
- Full-screen map, floating search bar, simulation status pill, floating control panel, bottom navigation (Map, Routes, Saved, Research, Settings).
- Light, dark, and system themes; optional Material You dynamic colour; map tiles dim in dark mode.

## What it deliberately does not do

The app never tries to hide that a location is simulated. Android stamps every fix delivered through the mock-location APIs with `isMock() == true`, and a normal app cannot clear that flag, hide itself from other apps, or fabricate GNSS satellite data. Those would need root, a modified system image, or privileged system permissions. That is out of scope here; [`docs/MOCK_LOCATION_ARCHITECTURE.md`](docs/MOCK_LOCATION_ARCHITECTURE.md) explains the boundary in detail. Apps that refuse simulated locations (banking, ride-share, games with anti-cheat) are working as designed.

## Getting the APK

### Option A: download from GitHub (no tools needed)
Every push to `main` is built by GitHub Actions:
1. Open the repository's **Releases** page and download `GPS-Sim-Lab.apk` from the **Latest build** pre-release. (Alternatively: **Actions** tab › latest successful run › **Artifacts**, which requires being signed in.)
2. Open the file on your phone and allow "Install unknown apps" for your browser or file manager when prompted.

### Option B: build it yourself
Requirements: Android Studio Ladybug (2024.2) or newer, or JDK 17 plus the Android SDK (platform 35).

```bash
git clone <this repo>
cd gps-sim-lab
./gradlew assembleRelease        # -> app/build/outputs/apk/release/app-release.apk
./gradlew assembleDebug          # -> app/build/outputs/apk/debug/app-debug.apk (installs alongside, id suffix .debug)
./gradlew testDebugUnitTest      # geometry and route-playback unit tests
```

Or open the folder in Android Studio and press Run.

**Signing:** `app/debug.keystore` is committed on purpose so every CI build has the same signature and updates install over each other. It is a public development key with the standard `android` passwords. Replace it with your own keystore before giving the app to anyone else.

## Setting up the phone (one time)

1. **Enable Developer options:** Settings › About phone › (Software information) › tap **Build number** seven times.
2. **Select the mock app:** Settings › System › Developer options › **Select mock location app** › **GPS Sim Lab**.
3. Open the app and tap **Simulate here**. It asks for location (required for a location foreground service on Android 14+) and notifications (recommended).

The app's setup sheet walks through these steps and deep-links to the right settings screens; the Research tab shows which ones are done.

**Tips**
- For the most consistent results, turn on Settings › Location and keep "Simulate network provider" and "Simulate Play services fused location" enabled.
- Some OEM skins (notably Xiaomi/MIUI) add their own "location" toggles or kill background services aggressively; exempt the app from battery optimisation if the simulation stops when the screen is off.
- When you press Stop, the test providers are removed and the device returns to real positioning within a few seconds.

## Requirements and permissions

| Item | Why |
| --- | --- |
| Android 12+ (API 31) | Uses `ProviderProperties`, `Location.isMock()`, and modern foreground-service rules |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Mandatory for a `location`-type foreground service on Android 14+; also used by the Research tab |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION` | Keep simulating while minimised |
| `POST_NOTIFICATIONS` | Show the ongoing simulation notification (Android 13+) |
| `ACCESS_MOCK_LOCATION` | Declared so the app appears in "Select mock location app"; granted only by that user choice |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Map tiles, search, and road snapping |

## Dependencies and external services

| Library / service | Purpose | Notes |
| --- | --- | --- |
| Jetpack Compose (BOM 2024.12), Material 3, Navigation Compose | UI | |
| Lifecycle (ViewModel, runtime-compose, service) | State, lifecycle-aware service | |
| Room 2.6 + KSP | Saved locations and routes | |
| DataStore Preferences | Settings and session restore | |
| Play services location 21.3 | Fused provider mock mode and readback | Optional at runtime: if Play services is missing, LocationManager simulation still works |
| osmdroid 6.1 | OpenStreetMap map view | No API key. Follow the [OSM tile usage policy](https://operations.osmfoundation.org/policies/tiles/): fine for personal use, not for heavy traffic |
| Android `Geocoder` + Nominatim | Search and reverse geocoding | Nominatim is a fallback; its policy allows light use only |
| OSRM at routing.openstreetmap.de | Snap to roads | Free community server with rate limits; failures fall back to straight lines |

No API keys or accounts are required.

## Project structure

```
app/src/main/java/com/gpssimlab/
├── GpsSimApp.kt, AppContainer.kt, MainActivity.kt   app entry, manual DI, osmdroid + notification setup
├── domain/        LatLng, GeoMath, RoutePath (distance-based playback), models, codecs
├── data/          Room DB, DataStore settings, geocoding, routing, repositories
├── sim/           MockLocationEngine, SimulationService (foreground), SimulationController, readiness checks
├── research/      LocationProbe (reads fixes back like a third-party app)
└── ui/            Compose screens: map, routes, saved, research, settings, theme, shared components
```

Data flows one way: screens send commands to `SimulationController`; `SimulationService` does the work and publishes `SimulationState`, which every screen observes.

## Responsible use

Use simulated locations on your own device for development, testing, research, and privacy experiments. Using them to deceive a service, for example to cheat location-based games, fake attendance or delivery check-ins, or get around regional restrictions, can break terms of service or the law, and those services are built to detect it.

## License

MIT. See [LICENSE](LICENSE).
