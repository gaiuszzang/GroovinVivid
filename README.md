# Vivid
[![Maven Central](https://img.shields.io/maven-central/v/io.groovin/vivid)](https://central.sonatype.com/artifact/io.groovin/vivid)

Backdrop **blur** and **liquid glass** effects for Compose Multiplatform — Android, iOS, Desktop and Web (wasm).

> Status: **pre-alpha.** Blur works on Android 12+, iOS, Desktop and Web. Liquid glass (blur, edge
> refraction, rim highlight) works on Android 13+, iOS, Desktop and Web.

```kotlin
implementation("io.groovin:vivid:x.x.x")
```

## Usage

No backdrop needs to be declared — whatever is drawn behind the element is used.

```kotlin
TopBar(
    Modifier
        .padding(16.dp)                                   // outside the effect
        .backgroundBlur(radius = 20.dp, shape = RoundedCornerShape(24.dp), tint = Color.White.copy(alpha = 0.2f))
        .padding(horizontal = 24.dp, vertical = 16.dp)    // inside the effect
)

Button(Modifier.backgroundLiquidGlass(shape = CircleShape, refraction = 8.dp))
```

Content placed after the modifier stays sharp.

### Material options

```kotlin
// System-material look: more saturated colors and a little grain.
Modifier.backgroundBlur(radius = 20.dp, saturation = 1.6f, noise = 0.2f)

// Progressive blur: fully blurred at the top, clear at the bottom (e.g. behind the status bar).
Modifier.backgroundBlur(radius = 24.dp, progressive = BlurProgression.vertical(startIntensity = 1f, endIntensity = 0f))

// Liquid glass with prism-like color fringes at the edge.
Modifier.backgroundLiquidGlass(shape = CircleShape, refraction = 12.dp, dispersion = 0.4f)
```

| Option | Range | Default | Applies to |
| --- | --- | --- | --- |
| `saturation` | `0..4` | `1` (unchanged) | both |
| `noise` | `0..1` | `0` | both |
| `progressive` | `BlurProgression.vertical / horizontal` | `null` | `backgroundBlur` |
| `dispersion` | `0..1` | `0` | `backgroundLiquidGlass` |

Progressive blur blends the blurred backdrop with the sharp one along a linear ramp (it does not vary
the blur radius). `horizontal` follows the layout direction.

### Translucent parents on iOS / Desktop / Web

On Skia-based platforms the effect disappears while an ancestor has `alpha < 1` (e.g. a fade
animation). For those screens only, declare the backdrop explicitly:

```kotlin
val source = rememberBackgroundSource()
Box {
    PhotoFeed(Modifier.fillMaxSize().backgroundSource(source))
    AnimatedVisibility(visible, enter = fadeIn()) {
        Panel(Modifier.backgroundBlur(radius = 16.dp, source = source))
    }
}
```

Android ignores `source`. This workaround will be deprecated once Skia/skiko is fixed.

Limitations of `source`: don't place the effect inside its own source (the source is then ignored
and a warning is logged), and only translation between the source and the effect is supported
(rotation or scale misaligns the backdrop).

## Platform support

| Platform | backgroundBlur | backgroundLiquidGlass |
| --- | --- | --- |
| Android 13+ | Blur + all options | Blur + refraction + rim + all options |
| Android 12 | Blur (options ignored, reported as `Reduced`) | Blur + rim |
| Android 7–11 (API 24–30) | Tint only | Tint + rim |
| iOS (arm64, simulator arm64) | Blur + all options | Full |
| Desktop (JVM) | Blur + all options | Full |
| Web (wasmJs) | Blur + all options | Full |

The rendered tier is reported via `onStatusChanged`. Platform views (AndroidView, UIKitView,
SwingPanel, HTML elements) are not part of the backdrop.

On Android this library uses Compose's official `GraphicsLayer.backdropRenderEffect`
(`androidx.compose.ui:ui` / `foundation` 1.14.0-alpha03+, compileSdk 37.2). Apps using Vivid resolve to that
version until Compose Multiplatform ships a release that includes it.

## Project layout

| Path | |
| --- | --- |
| `vivid/` | The library (KMP: `commonMain`, `androidMain`, `skikoMain` for iOS/Desktop/Web) |
| `sample/shared` | Shared demo: a photo gallery (staggered grid) with floating app bar / tab bar and a style picker. Photos from Unsplash, see `sample/shared/PHOTO_CREDITS.md` |
| `sample/android`, `sample/desktop`, `sample/web`, `sample/ios` | Platform sample apps |
| `docs/` | Design documents (Korean). Current design: `docs/08-api-architecture.md` |

## Build & run

Requires JDK 21, Android SDK (compileSdk 37.2), and Xcode for iOS.

```bash
./gradlew :vivid:allTests                    # common tests on desktop + android host (web/iOS opt-in)
./gradlew :sample:desktop:run                # Desktop sample
./gradlew :sample:android:installDebug       # Android sample
./gradlew :sample:web:wasmJsBrowserDevelopmentRun   # Web sample
cd sample/ios && xcodegen && open VividSample.xcodeproj   # iOS sample
```

Opt-in test targets: `-Pvivid.enableWebTests=true` (needs Chrome), `-Pvivid.enableIosTests=true`.

## License

```
Copyright 2026 gaiuszzang (Mincheol Shin)

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

   http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
