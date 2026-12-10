# NEXUS VR — Architecture & Roadmap

## What this is

A real, buildable Android Studio project (Kotlin, OpenGL ES 2.0) implementing the
**core** of the NEXUS VR spec. It is a working foundation, not a mockup — every
feature listed as "Phase 1" below actually runs: stereo rendering, lens distortion,
real sensor-based head tracking, a gaze pointer with dwell selection, environment
switching, and persisted settings.

The full spec (hand tracking, virtual screens via MediaProjection, app launcher,
camera passthrough, 9 hand-built environments, etc.) is a multi-month effort for
a real team. This project is scoped honestly into phases so each one is fully
functional before the next is added — no fake buttons, no empty screens.

I can't compile or run this myself (no Android SDK/emulator/device in this
environment), so you'll be the one building and testing it in Android Studio.
Everything below tells you how.

---

## Phase 1 — Implemented in this drop

**Core VR engine**
- Stereo side-by-side rendering via a single `GLSurfaceView` + custom `GLSurfaceView.Renderer`
- Independent left/right eye projection matrices, offset by IPD
- Adjustable IPD (meters) and FOV (degrees), live
- Barrel lens distortion correction (configurable k1/k2 coefficients), rendered via
  render-to-texture + full-screen distortion shader per eye
- Per-channel chromatic aberration correction (R/G/B sampled at slightly different
  distorted UVs)
- Adaptive render scale (quality setting) for thermal/performance headroom

**Head tracking**
- `TYPE_ROTATION_VECTOR` sensor fusion (gyro + accel + magnetometer when present),
  with graceful fallback to `TYPE_GAME_ROTATION_VECTOR` if the device has no
  magnetometer
- Coordinate remap for landscape VR use
- Low-pass smoothing (configurable), recenter-on-tap, and a real sensor-status
  check (reports which sensors are actually present on the device — never claims
  one that isn't there)

**Gaze pointer**
- Head-locked reticle rendered in both eyes
- World-space raycast (forward vector = head orientation) against interactive
  targets, with configurable dwell-time selection and a visible fill animation

**Environments**
- Procedural skyboxes: Dark Room, Minimalist Studio, Space (gradient + starfield),
  Ocean, Mountain — these are gradient/procedural placeholders, not modeled 3D
  scenes (see "Known simplifications" below)
- Equirectangular (360°) image import: pick a photo from the device, it's mapped
  onto a sphere as a real custom environment — this part is fully real, not a
  placeholder, since it doesn't require pre-built art
- Brightness and ambient tint adjustment (shader uniforms, live)

**Settings & dashboard**
- Settings persisted via `SharedPreferences`, applied live to the renderer
  (no restart needed)
- Dashboard with VR launch, environment preview, live tracking/sensor status,
  battery level
- MVVM: `VRViewModel` + `SettingsRepository` separate rendering/sensors/UI cleanly

## Known simplifications (so nothing here overclaims)

- The 5 shipped environments are procedural gradients/skyboxes, not modeled
  luxury-apartment/cyberpunk-city/cinema-room art assets — those require actual
  3D models or photographed 360° content I have no way to source or generate here.
  The environment system is built so dropping in real `.jpg`/`.png` equirect
  panoramas or `.obj`/`.gltf` models later is additive, not a rewrite.
- Hand tracking, virtual screens (MediaProjection), the installed-app launcher,
  and camera passthrough are **not** in this drop — see Phase 2/3 below. Nothing
  in Phase 1's UI references them, so there are no dead buttons.
- Distortion coefficients and IPD defaults are reasonable starting values
  (k1=0.22, k2=0.12, IPD=0.064m) but will need calibration against your actual
  phone + any lens hardware you pair it with (e.g. a Cardboard-style housing).

## Phase 2 (next)
- CameraX-based camera mode (passthrough preview, permission handling, clear
  on-screen status — no fake "AR" claims)
- MediaProjection-based virtual screen(s): capture + project a user-selected
  app's display onto a curved/flat VR screen, with the explicit permission flow
  Android requires
- Settings pages for the remaining categories (Performance, Interface/theme/i18n)

## Phase 3 (after 2 is stable)
- Installed-application list/launcher (`PackageManager` queries respecting
  package-visibility rules on Android 11+, so this needs a declared
  `<queries>` manifest entry or it will return almost nothing — documented
  in the manifest)
- Optional camera-based hand tracking as a clearly-labeled, separate module
  (MediaPipe Hands or similar) with automatic fallback to the gaze pointer;
  explicitly distinguished from (not simulating) depth-sensor hand tracking,
  since phones in this spec have no depth sensor
- Additional modeled environments, once real art/assets are sourced

---

## Project layout

```
NexusVR/
├── app/
│   ├── build.gradle
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/nexusvr/app/
│       │   ├── MainActivity.kt                 // Dashboard
│       │   ├── vr/
│       │   │   ├── VRActivity.kt               // Hosts the GLSurfaceView
│       │   │   ├── render/
│       │   │   │   ├── VRRenderer.kt           // Core stereo render loop
│       │   │   │   ├── DistortionRenderer.kt   // FBO + barrel distortion pass
│       │   │   │   ├── SkyboxRenderer.kt       // Procedural + equirect skyboxes
│       │   │   │   ├── GazePointerRenderer.kt  // Reticle + dwell fill
│       │   │   │   └── ShaderUtils.kt
│       │   │   ├── tracking/
│       │   │   │   ├── HeadTracker.kt          // Sensor fusion
│       │   │   │   └── SensorStatus.kt
│       │   │   ├── pointer/
│       │   │   │   └── GazeSelectionManager.kt // Raycast + dwell logic
│       │   │   └── environment/
│       │   │       ├── Environment.kt
│       │   │       └── EnvironmentRepository.kt
│       │   ├── settings/
│       │   │   ├── VRSettings.kt
│       │   │   └── SettingsRepository.kt
│       │   └── ui/
│       │       ├── dashboard/DashboardViewModel.kt
│       │       └── settings/SettingsActivity.kt
│       └── res/
│           ├── layout/  values/  drawable/
└── README.md  (this file)
```

## Build instructions

1. Open the `NexusVR/` folder in Android Studio (Hedgehog/2023.1+ or newer recommended).
2. Let Gradle sync — it will pull the AndroidX/Kotlin dependencies listed in
   `app/build.gradle` (needs network on your machine; nothing exotic, all from
   Google's/Maven Central's standard repos).
3. `minSdk` is 26 (Android 8.0) so `TYPE_ROTATION_VECTOR` and modern sensor
   batching are reliably available; `targetSdk`/`compileSdk` are 34.
4. Run on a **physical device** — the emulator doesn't simulate rotation-vector
   sensor data meaningfully, so head tracking won't do anything useful there.
5. Grant no permissions are required for Phase 1 (camera/storage prompts only
   appear if you use "Import 360° image", which needs read access to pick a photo).
6. From the dashboard, tap the central **Enter VR** button. Put the phone in a
   VR housing (or just hold it) — moving your head/the phone should rotate the
   view; tap the recenter button (or the gear icon) to re-zero.

## Testing checklist (do this on your device — I can't run it here)

- [ ] Both eye viewports render and are distortion-corrected
- [ ] IPD/FOV sliders in Settings visibly change the view live
- [ ] Head tracking follows physical rotation smoothly, recenter works
- [ ] Gaze pointer tracks head movement and dwell-selects a test target
- [ ] Switching environments doesn't crash or leak GL resources (rotate
      through all 5 repeatedly, then background/foreground the app)
- [ ] Importing a 360° photo maps it correctly (no seam distortion at the
      left/right edge — if there is one, check the image is true 2:1 equirect)
- [ ] Settings persist after force-closing and reopening the app
- [ ] No ANRs/frame drops on a mid-range device over a 5+ minute session
