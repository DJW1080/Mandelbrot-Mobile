# Mandelbrot for Android

Each fresh launch opens in full screen with the whole Mandelbrot set at 1×.
**Hold to zoom in. Slide your finger to steer. Lift to stop.**
Tap once to bring up the controls and all 16 presets in **Places**.
Tap the fractal again to hide the controls.

[Download the Android APK](https://github.com/DJW1080/Mandelbrot-Mobile/releases/download/v0.6.0/Mandelbrot-0.6.0-Android.apk) · [Release notes](https://github.com/DJW1080/Mandelbrot-Mobile/releases/tag/v0.6.0)

![Whole Mandelbrot set on launch in full screen](docs/FullScreen.png)

[Hold to zoom](docs/HoldZoom.png) · [Controls and presets](docs/Landscape.png) · [Portrait view](docs/Explorer.png) · [Studio controls](docs/Studio.png) · [Deep zoom](docs/DeepZoom.png) · [Julia picker](docs/Julia.png)

## Install version 0.6.0

Open `Mandelbrot-0.6.0-Android.apk` on an Android 8.0 or newer device.
If you have the previous test APK, install this update over it to keep
your bookmarks and last view.
Android may ask you to allow installation from the app opening the file.
This preview uses the same development signing key as versions 0.1.0 through 0.5.0.

The app works offline. It needs no account or storage permission. The current
view and named bookmarks live in the app's private preferences. Uninstalling
the app removes them. Exported images stay in the location you choose.

## Explore

- Hold a point on the fractal until the zoom starts. Slide your finger
  along an edge to follow it as new details appear. Stop moving your
  finger and the zoom continues at that spot. Lift to stop or put a second
  finger down to pinch. Magnification doubles about once per second and
  appears at the top of the screen during a full-screen hold.
- Drag straight away to pan. Pinch or double tap to zoom around your fingers.
  In **Free view**, slide right to zoom in or left to zoom out. Each full
  stroke from the middle changes magnification by a factor of 10,000.
  Release to recentre the slider and repeat as often as you like. The side
  buttons halve or double magnification.
- Tap the house icon or choose **Places → Whole set** to start again.
  **Saved → Last view** takes you back to the point you left. Rotating the
  screen or switching apps keeps the current view in an active session.
- Pick a location in **Places** to jump straight to it. On the whole set,
  **Play** starts the tour along the antenna. The arrows change destinations.
  Drag the timeline to stop at a specific point. Pinch to take over, then
  tap the centre arrow to return to the tour. A full tour at 1× speed
  lasts 8 minutes 32 seconds.
- For a specific view, open **Studio → Coordinates & zoom**. Enter real
  and imaginary coordinates and a magnification, then tap **Explore**.
  Standard decimal and scientific notation both work. Try real `0`,
  imaginary `1` and zoom `1e400` for a branching filament. Try
  `-0.743643887037151`, `0.13182590420533` and `1e14` for Seahorse Valley.
  Use **Copy view details** to get all the digits of the current centre.
- To preview a **Julia set**, centre the Mandelbrot view on a point and open
  **Studio → Pick Julia parameter**. Drag the crosshair on the map to
  change the parameter and tap **Explore**.
  **Studio** also offers Burning Ship and Tricorn.
- Tap the bookmark to name the current view. Open **Saved** to restore its
  camera, palette, Julia parameter and Studio settings.
- Tap the download arrow to render a clean PNG with a 2,160-pixel long edge.
  Choose the destination in Android's file picker. The picture uses the
  preview aspect ratio and the selected sampling quality.
- The expand icon also hides the controls. Tap the fractal once or press
  Back to reveal the controls and presets without resetting your zoom.

## Studio and screen saver

Choose among 13 palettes, including **Cobalt & gold** and **Aurora**.
Colour cycling follows the moving tour. Use the logarithmic speed slider
from 0.01× to 2.00× or repeat one place. The interface keeps its Northern
Lights colours when the fractal palette changes.

**Eco** and **Balanced** use one sample per pixel with different iteration
budgets. **High** uses two samples and **Ultra** uses four. Keep **Iterations**
on **Automatic** to grow the calculation budget with zoom. For difficult
boundaries, try a higher manual value up to 262,144. Deep tour locations
enforce a minimum for their initial detail. The preview reuses the last image
during motion and refines to screen resolution when still.

Open **Studio → Android screen saver** and select **Mandelbrot tour** if
your device offers the feature. The saver starts at the beginning of the last
selected tour location with the saved Studio settings. Android controls when
it starts and stops. The app leaves the system's lock and idle settings alone.

## Rendering and limits

The Java interface sends immutable camera snapshots to a multithreaded C++17
renderer via JNI. Escape-time colouring uses smooth cyclic gradients.
Subpixel colours are averaged in linear light. Rapid gestures replace pending
camera requests and cancel obsolete detail passes.

The camera stores decimal centre coordinates and widths, including in
bookmarks and exports. For deep free views, the app calculates a new
reference orbit at the actual centre using arbitrary-precision integers.
The native renderer tracks pixel offsets from that orbit with a separate
binary exponent and skips common steps where possible. The six deepest
tour stops use a faster analytic path during playback. Their algebraic
centres gain more digits as you zoom in manually.

There is no fixed magnification ceiling or preset boundary. Time and memory
on your device determine the practical depth. Mandelbrot, Julia, Burning
Ship and Tricorn support deep zoom. The Julia parameter picker still uses
double precision. Extremely sensitive boundaries can show numerical artefacts.
For fresh detail, follow an edge as you zoom. Large areas inside the set
are solid black, and distant exterior regions can have uniform colour.

## Build and verify

Open the project in Android Studio or use the included Gradle wrapper with
JDK 17, Android SDK platform 35, Build Tools 35.0.0, NDK 27.2.12479018 and
CMake 3.22.1. Set `ANDROID_HOME` to the SDK path or configure
`sdk.dir` in `local.properties`.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Install `app/build/outputs/apk/debug/app-debug.apk` on a test device.
The project builds arm64-v8a, armeabi-v7a and x86_64. For an unsigned
release build use `./gradlew assembleRelease`.

Run `./gradlew connectedDebugAndroidTest` on an unlocked test device to
check steering, release and ordinary panning. If Android shows its
full-screen tip on first launch, dismiss it before running the tests.

On Linux, `./verify.sh` also compiles and runs the portable native tests
with a host C++17 compiler and builds both APK variants. It picks up
`.tools/env.sh` if the local SDK setup is present. The source archive
excludes local tools, credentials, caches and build outputs.

The Android 15 x86_64 emulator checks covered portrait and landscape layouts,
touch navigation, playback, the Julia picker, saved views, PNG export,
rotation and the system screen saver preview. Deep zoom checks included
entering a point away from the presets, panning and saving at 10⁴⁰⁰×,
repeated zoom strokes beyond 10¹⁰⁰⁰× and loading a 0.1.0 bookmark.
The [panned view](docs/DeepZoom.png) at 2 × 10¹⁰⁰⁸× exported as a
2,160 × 1,707 PNG. Upgrading from 0.2.0 to 0.3.0 opened the whole set
and kept the previous 10⁴⁰⁰× view and bookmark in **Saved**.

Version 0.4.0 opened full screen in portrait and landscape. One tap revealed
the controls and presets, and a double tap zoomed while staying full screen.
Version 0.5.0 added continuous zoom. Version 0.6.0 lets you change the
target during a hold. The Android gesture test checks that a single hold
can move the zoom target twice, then stop on release. A separate test
checks that dragging immediately still pans.

All 31 JVM tests and the native suite passed. Android lint reported no
issues. JVM tests cover camera motion, framing, timing, reference orbits and
coordinates with more than 1,000 decimal places. Native tests check the four
formulas, 13 palettes, reference escape counts, rebasing, sampling and row
assembly. Physical ARM hardware, sustained battery use and actual idle
activation still need device testing.

## Origins

The feature reference was Dmitry Brant's
[mandelbrot-android](https://github.com/dbrant/mandelbrot-android).
This is a separate Android implementation. No code or linked libraries from
that repository are bundled.

The Northern Lights artwork, tour, palette definitions and deep reference
technique are adapted from
[Mandelbrot for Windows](https://github.com/DJW1080/Mandelbrot-Windows/tree/5ac1637319e80fee7a468b1ac3be0f07f9cf9215)
and [Mandelbrot for Linux Mint](https://github.com/DJW1080/Mandelbrot-LinuxMint/tree/8783a525e55bf28670a299eb2b4c89272233b054).
See the [MIT licence](LICENSE). The artwork generators in `artwork/` document
how to reproduce the header and Android screen saver thumbnail.
