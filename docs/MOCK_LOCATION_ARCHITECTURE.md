# Android's mock-location architecture

This document explains how location simulation works on Android 12 and newer, what the platform deliberately exposes to other apps, and where the hard limits are. It also maps each part to the code in this repository.

## 1. The location stack in one picture

```
            ┌───────────────────────────── apps ─────────────────────────────┐
            │  LocationManager clients            FusedLocationProviderClient │
            └──────────────┬──────────────────────────────┬──────────────────┘
                           │                              │
                 LocationManagerService          Google Play services
                 (system_server)                 (com.google.android.gms)
                 ├─ "gps"     ← GNSS HAL          └─ fuses GNSS, Wi-Fi, cell, sensors
                 ├─ "network" ← NLP (often GMS)
                 ├─ "fused"   ← platform fused (API 31+)
                 └─ test providers ← addTestProvider()  ◄── mock app
                                                           ◄── setMockMode/setMockLocation (GMS)
```

There are two independent paths apps use, so a simulator has to feed both:

| Path | Who uses it | How it is simulated |
| --- | --- | --- |
| `android.location.LocationManager` | Older apps, AOSP-only devices, some SDKs | `addTestProvider(name, ProviderProperties)`, `setTestProviderEnabled`, `setTestProviderLocation` |
| `com.google.android.gms.location.FusedLocationProviderClient` | Most modern apps | `setMockMode(true)` then `setMockLocation(location)` |

In this repo: `sim/MockLocationEngine.kt` does both.

## 2. How an app is allowed to simulate

There is **no runtime permission dialog** for mock locations. The gate is:

1. The app declares `android.permission.ACCESS_MOCK_LOCATION` in its manifest. This only makes it *eligible*.
2. The user enables Developer options and picks the app under **Select mock location app**. Only one app can be selected at a time.
3. Android records that choice as the AppOps operation `OPSTR_MOCK_LOCATION` = `MODE_ALLOWED` for that package.

Every test-provider call checks this AppOp. If the app is not selected, `addTestProvider` and `setTestProviderLocation` throw `SecurityException`, and Play services' `setMockMode` fails the same way.

In this repo: `sim/MockLocationStatus.isSelectedMockApp()` reads the AppOp with `AppOpsManager.unsafeCheckOpNoThrow`, the setup sheet explains the steps, and `SimulationService` turns a `SecurityException` into a clear error message.

## 3. What the system tells every app

### The mock flag

When a location passes through a test provider or Play services mock mode, the system marks it:

| API | Level | Notes |
| --- | --- | --- |
| `Location.isMock()` | 31+ | The current, authoritative flag |
| `Location.isFromMockProvider()` | 18 to 30, deprecated in 31 | Still works and returns the same value |
| `Location.setMock(boolean)` | 31+ | Exists, but `LocationManagerService` overwrites the flag for test providers, so a simulator cannot clear it |

The mock app does not control this flag. It is applied by the system (and by Play services for fused mock locations) on the way out.

The **Research** tab subscribes to `gps`, `network`, the platform `fused` provider, and Play services fused location, then shows `isMock()`, `isFromMockProvider()`, provider name, accuracy, speed, bearing, fix age and extras for each. Start a simulation and every source reports `isMock = true`.

### Other signals apps commonly use

These are not flags the platform sets on purpose for detection, but they are available to any app:

- **Installed apps requesting `ACCESS_MOCK_LOCATION`**: on Android 11+ package visibility limits this somewhat, but apps that declare `QUERY_ALL_PACKAGES` or the right `<queries>` can still look.
- **Developer options state:** `Settings.Global.DEVELOPMENT_SETTINGS_ENABLED` is readable by anyone.
- **GNSS status:** `registerGnssStatusCallback` and `GnssMeasurement` show real satellites. A test provider produces positions but no satellites, so "fix with zero satellites in view" is a strong tell.
- **Cross-checking sources:** comparing GPS against Wi-Fi/cell-based positioning, IP geolocation, or nearby Wi-Fi BSSIDs.
- **Physics:** impossible speeds or teleports between fixes, perfectly smooth tracks, constant accuracy, identical altitude.
- **Server-side attestation:** Play Integrity API verdicts about the device and app.

`gpsNoise` (realistic scatter), speed limits per movement mode, and network-provider accuracy scaling in this app exist to make *testing* more realistic for your own apps. They do not and cannot remove the mock flag or the other signals above.

## 4. Version differences that matter

| Version | Change | Effect here |
| --- | --- | --- |
| 12 (API 31) | `ProviderProperties` class; `Location.isMock()`; platform `fused` provider; foreground-service start restrictions from background; approximate-location option in the permission dialog | Minimum supported version; uses the new APIs directly |
| 13 (API 33) | `POST_NOTIFICATIONS` runtime permission; async `Geocoder` callbacks | Requests notification permission; uses `GeocodeListener` |
| 14 (API 34) | Foreground services must declare a type, and type `location` requires a granted location permission at start | Manifest declares `foregroundServiceType="location"`; the app requests location before starting |
| 14 (API 34) | Location FGS cannot be (re)started from the background | Service is `START_NOT_STICKY`; the controller persists the session and the UI offers to restart it |
| 15 (API 35) | Target SDK 35, edge-to-edge enforced | UI draws edge-to-edge with proper insets |

OEM builds can add their own behaviour, for example extra location toggles or aggressive background killing.

## 5. What is supported, what needs more, what is impossible

| Capability | Status |
| --- | --- |
| Simulate `gps` / `network` providers | **Supported** with the mock-app selection |
| Simulate Play services fused location | **Supported** with the mock-app selection (needs Play services) |
| Set latitude, longitude, altitude, accuracy, bearing, speed, time | **Supported** |
| Keep simulating in the background | **Supported** via a `location` foreground service and a visible notification |
| Read back what other apps receive, including `isMock()` | **Supported** (Research tab) |
| Run without Developer options / mock-app selection | **Not possible** for a normal app. This is the platform's consent mechanism |
| Restart automatically after reboot or from the background on 14+ | **Restricted** by the platform. The app offers a manual restart instead |
| Clear `isMock()` / `isFromMockProvider()` | **Not possible** without root or a modified system. Not implemented |
| Hide the mock app from other apps, or hide Developer options | **Not possible** for a normal app. Not implemented |
| Fake GNSS satellites / raw measurements | **Not possible** through public APIs. Not implemented |
| Change what Play Integrity reports | **Not possible**, and attempting it is outside legitimate use |
| Replace the platform location provider entirely | Requires `INSTALL_LOCATION_PROVIDER`, a signature/privileged permission available only to system-image apps |

Closest legitimate alternative for the "not possible" rows: if you are testing your **own** app, make it accept mock locations in debug builds (for example, skip your `isMock()` check behind a `BuildConfig.DEBUG` switch) or inject locations directly through your location abstraction in tests. For automated tests, the Android emulator's extended controls and `adb emu geo fix <lng> <lat>` provide locations through the emulator's virtual GNSS.

## 6. Privacy notes

- Location is among the most sensitive data a phone produces. Android's model is: apps that receive a location are told honestly whether it was simulated. A simulator therefore helps you **test** privacy behaviour (what an app does with your location, how it reacts to unusual input) rather than *hide* from apps that genuinely require true location.
- Real privacy controls available to users are: denying location, granting only **approximate** location (API 31+), "only while using the app", the location indicator and privacy dashboard (API 31+), and turning off location entirely. Use the Research tab with approximate-only permission to see the coarsened coordinates apps receive.
- This app stores saved places and routes only on the device (Room database, no backup). Search queries go to the platform geocoder (Google on most devices) or Nominatim; road snapping sends waypoints to routing.openstreetmap.de; map tiles come from tile.openstreetmap.org.

## 7. Code map

| Concern | File |
| --- | --- |
| Test providers and Play services mock mode | `sim/MockLocationEngine.kt` |
| Mock-app (AppOps) and permission checks | `sim/MockLocationStatus.kt` |
| Foreground service, tick loop, pause/hold, notification | `sim/SimulationService.kt` |
| Shared state, commands, session persistence | `sim/SimulationController.kt` |
| Readback probe used by the Research tab | `research/LocationProbe.kt` |
| Distance-based route playback | `domain/RoutePath.kt`, `domain/GeoMath.kt` |
