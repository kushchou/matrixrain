# Architecture & System Design: Matrix Rain

* **Domain:** Android System Wallpaper & Graphic Simulation
* **Status:** Implemented & Verified
* **Platform Invariant:** Android 7.0+ (API 24 to 35+), 100% Free & Open Source (F-Droid)
* **License:** MIT

---

## 1. Domain Modeling & Architectural Intent

Matrix Rain is an ultra-low-overhead digital rain simulation engineered for AMOLED and high-refresh Android displays. The system is designed to provide cinema-authentic visual fidelity while enforcing three invariant engineering bounds:

1. **Energy Conservation Invariant (0% Standby CPU Drain)**:
   - Rendering operates strictly on fixed-timestep looper pacing via `StepPacer` and `Handler.postAtTime(...)` (on a dedicated `HandlerThread("MatrixRainRenderer")` for the live wallpaper service, and the view handler when visible for `MatrixRainView`).
   - When the wallpaper surface is obscured by a foreground application or the screen is powered down, all runner callbacks are immediately deregistered (`renderHandler.removeCallbacks(drawRunner)`) and `StepPacer` is reset. Zero CPU wakeups or thread loops execute during standby.
2. **Display Power Invariant (True OLED `#000000` Black)**:
   - The canvas background strictly clears to `#000000`. On AMOLED/OLED displays, pixels with hex value `#000000` draw zero current, yielding maximum battery efficiency and infinite contrast.
   - Phosphorescent glyph decay is achieved via double-buffered alpha blitting: drawing a semi-transparent black rectangle (`Color.BLACK`, $\alpha = 10$) across the offscreen bitmap on each simulation step, allowing trailing characters to naturally fade to pure `#000000`.
3. **Memory Ceiling & Allocation Bounds**:
   - Zero per-frame object allocations in the draw loop.
   - Canvas `Paint` objects, character arrays (`glyphBuf`), and primitive column vectors are pre-allocated during surface/view configuration (`onSurfaceChanged` / `onSizeChanged`).
   - Both `RainRenderer` and `MatrixRainView` render into a half-resolution (`RENDER_SCALE = 0.5f`) `Bitmap.Config.ARGB_8888` offscreen buffer (~2.6 MB at $1080 \times 2400$, vs. ~10.4 MB at full resolution) and scale up onto the target canvas via `dstRect` and `Paint(Paint.FILTER_BITMAP_FLAG)` to minimize CPU rasterization cost and memory bandwidth.
   - Offscreen buffers in `RainRenderer` are guarded by `renderLock` against asynchronous surface teardowns.

---

## 2. Component Architecture

The Android application architecture is structured into decoupled, single-responsibility units:

```mermaid
flowchart TD
    subgraph UI["Application Layer"]
        MainActivity["MainActivity\n(Launcher Entrypoint)"]
        SettingsActivity["SettingsActivity\n(Preference HUD)"]
        MatrixRainView["MatrixRainView\n(Half-Res Live Canvas View)"]
        MainActivity --> MatrixRainView
        SettingsActivity -->|"Live Preview"| MatrixRainView
    end

    subgraph CoreEngine["Matrix Wallpaper Engine"]
        Service["MatrixRainWallpaperService\n(WallpaperService.Engine)"]
        Prefs["RainPreferences\n(SharedPreferences Adapter)"]
        Pacer["StepPacer\n(Fixed-Timestep Pacer)"]
        Simulation["RainSimulation\n(Pure Java POJO Simulation State)"]
        Renderer["RainRenderer\n(Half-Res Double-Buffer Blitter)"]
        
        Service -->|"Reads config"| Prefs
        Service -->|"Paces steps"| Pacer
        Service -->|"Step / Deflect"| Simulation
        Service -->|"renderStep / present"| Renderer
        Renderer -->|"Reads glyph state"| Simulation
        MatrixRainView -->|"Paces steps"| Pacer
        MatrixRainView -->|"Step & Render"| Simulation
    end

    subgraph Platform["Android System Platform"]
        SurfaceHolder["Android SurfaceHolder / Window Canvas"]
        WindowInsets["WindowInsetsCompat (System Bars)"]
        Renderer --> SurfaceHolder
        SettingsActivity --> WindowInsets
        MainActivity --> WindowInsets
    end
```

### Component Boundaries

#### `RainSimulation` (Pure Java Domain Model)
* **Constraints**: Zero Android framework dependencies (`java.util.Random` only). Runs deterministically on standard JVM runtimes without emulators.
* **State Vectors**:
  - `dropY`: Vertical row head positions for each active column.
  - `speeds`: Frame delay divisor per column ($1 \le s \le 3$).
  - `frameCounts`: Countdown timer before advancing a drop to the next row.
  - `previousChars`: Trailing glyph character cache.
  - `columnType`: Stream taxonomy (`0 = Standard`, `1 = Background Depth`, `2 = Crimson Virus`, `3 = Gold Neo`).
  - `wordActiveIndex`: Position index within active easter-egg messages (`"MATRIX"`, `"SYSTEM"`, `"HACK"`, `"WAKE UP"`, `"NEO"`).
* **Glyph Distribution**:
  - 60% Japanese Half-width Katakana (`0xFF66` to `0xFF9D`).
  - 25% Decimal Digits (`0`–`9`).
  - 15% ASCII Operator and Punctuation symbols (`0x21` to `0x7A`).

#### `StepPacer` (Fixed-Timestep Pacer)
* **Constraints**: Pure Java timing accumulator with zero Android framework dependencies, testable directly on JVM.
* **Cadence & Bounds**:
  - Accumulates frame deltas clamped to `MAX_DELTA_MS = 250` ms and emits at most `MAX_STEPS_PER_FRAME = 4` simulation steps per frame (`advance(nowMs, stepIntervalMs)`), discarding excess backlog after long pauses.
  - `nextFrameDelayMs(afterRenderMs, stepIntervalMs)` subtracts render elapsed time since the frame baseline so step cadence stays independent of frame render duration and display refresh rate (60Hz / 90Hz / 120Hz).
  - `onIntervalChanged(nowMs, newStepIntervalMs)` advances carry-over to `nowMs` and clamps the accumulator against the new interval so sudden slow-to-fast slider or power-mode transitions do not cause catch-up bursts.

#### `RainRenderer` (Half-Resolution Double-Buffered Canvas Blitter)
* **Constraints**: Pre-allocates all `Paint` instances and offscreen buffers (`RENDER_SCALE = 0.5f`, `ARGB_8888`, upscaled via `dstRect` and `Paint.FILTER_BITMAP_FLAG`).
* **Two-Phase Render & Thread Safety**:
  - Splits rendering into `renderStep(sim, prefs)` (updates the offscreen buffer once per simulation step) and `present(holder)` (locks the hardware/software surface once per frame and blits the buffer), avoiding redundant surface locks during multi-step frames.
  - Employs an internal `renderLock` object to prevent `bufferBitmap.recycle()` from racing with active frame blits during screen rotation or surface teardown.
* **Paint Cache**:
  - `textPaint`: Base stream glyph color (Classic `#00FF00`).
  - `backgroundPaint`: Dimmed depth layer color (Classic `#004400`).
  - `headGlowPaint`: Bloom aura paint (`#00FF00` with `16f` blur shadow).
  - `headCorePaint`: Crisp foreground core glyph (`#EEFFEE`).
  - `virusPaint`: Crimson stream (`#FFFF0000` with `12f` blur shadow).
  - `goldPaint`: Amber Neo stream (`#FFFFD700` with `12f` blur shadow).
  - `fadePaint`: OLED decay mask (`#000000`, $\alpha = 10$).

#### `RainPreferences` (Configuration Adapter)
* **Constraints**: Centralized contract between `SharedPreferences` and execution components.
* **Metric Conversions**:
  - Exponential step interval (`calculateStepIntervalMs`): $\tau(p) = 180 \times (15 / 180)^{p / 100}$ for $p \in [0, 100]$ (`180.0ms` at 0%, `~52ms` at 50%, `~32ms` at 70% default, `15.0ms` at 100%), providing uniform perceptual speed steps across the slider.
  - Battery Saver scaling (`calculateEffectiveStepIntervalMs`): doubles the base interval (`2x`, i.e. `0.5x` cadence) when Power Saver is active while keeping the full slider curve strictly monotonic.
  - Speed multiplier (`calculateSpeedMultiplier`): relative multiplier anchored at `1.0x` for `DEFAULT_SPEED_PROGRESS = 70`.
  - Font size (Glyph Size): $\phi = 28 + \lfloor (\text{glyphSizeProgress} \times 28) / 100 \rfloor$ (28px to 56px unscaled base range, scaled by display density multiplier).
  - Feature toggles: Red Virus drops, Gold Neo drops, Hidden Messages, Background Depth, Glitch Effects, Touch Interaction.

#### `MatrixRainView` (Interactive View Component)
* Extends `android.view.View` to provide real-time interactive Matrix rain in `MainActivity` and the live preview header in `SettingsActivity` (`setPreviewScale(0.7f)`).
* Shares the `RENDER_SCALE = 0.5f` `ARGB_8888` offscreen buffer + filtered blit pipeline and `StepPacer` cadence with `RainRenderer`.
* Supports live parameter updates (`setSpeedProgress`, `setDensityProgress`, `setThemeKey`) and immediately rebuilds the preview simulation when Virus, Gold, or Depth toggles are turned off.
* Integrates touch listeners to calculate screen column coordinate ($x / \phi$) and invoke `simulation.deflect(col)`.
* Adheres to lifecycle visibility checks (`onWindowVisibilityChanged`) to guarantee 0% idle battery consumption when the parent activity is not active.

---

## 3. System Inset & Theming Specification

To ensure compatibility with modern Android edge-to-edge system standards (Android 14, 15+ / `targetSdk 35`):

1. **Theme Root**:
   - The application window theme is anchored to `Theme.MaterialComponents.NoActionBar`.
   - `android:windowBackground`, `android:statusBarColor`, and `android:navigationBarColor` are set to `#000000`.
   - System bar icons are styled light (`android:windowLightStatusBar = false`, `android:windowLightNavigationBar = false`) to guarantee high contrast over the pitch-black header and footer.
   - System contrast enforcement is disabled (`enforceStatusBarContrast = false`, `enforceNavigationBarContrast = false`) to eliminate OS-injected translucent gray or white scrims.
2. **Safe-Area Insets**:
   - Activity layouts pad content dynamically via `ViewCompat.setOnApplyWindowInsetsListener` targeting `WindowInsetsCompat.Type.systemBars()`.
   - Content bounds are offset beneath the status bar clock and camera punch-hole while the underlying canvas extends completely edge-to-edge behind the system bars.

---

## 4. Verification & Testing Strategy

| Boundary | Verification Method | Pass Criteria |
| :--- | :--- | :--- |
| **Glyph Simulation** | JUnit 4 JVM Unit Tests (`RainSimulationTest`) | 100% pass on state bounds, Katakana codepoints, feature toggles, and deflection resets without Android runtime. |
| **Timestep Pacing** | JUnit 4 JVM Unit Tests (`StepPacerTest`) | 100% pass on 60Hz VSYNC/render-time independence, mid-wait interval transitions, clamping, and reset. |
| **Preferences & Speed Curve** | JUnit 4 JVM Unit Tests (`RainPreferencesTest`) | 100% pass on exponential curve monotonicity, Power Save 2× scaling, glyph sizing, and theme palettes. |
| **Build Stability** | Gradle Compiler (`./gradlew assembleRelease`) | Clean compilation with zero non-free SDK dependencies. |
| **CI Asset Integrity** | Python Suite (`scripts/ci.sh`) | Manifest XML, web files, and Fastlane store graphics validated. |
| **Visual Invariants** | On-Device Hand Testing via `adb` | Seamless `#000000` status bar, zero standby battery drain, responsive touch ripples. |
