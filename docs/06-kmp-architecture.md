# KMP 아키텍처 설계 (io.groovin.vivid)

작성일: 2026-12-19. 상태: **골격 구현 완료(4개 타깃 빌드 확인), P0 spike 전**.

이 문서는 01–05의 "Android 먼저, KMP 후속" 전제를 **처음부터 KMP(Android · iOS · Desktop · Wasm)** 로 바꾼 개정안이다. 02의 공개 API 형태(`VividScene` + `Modifier.vividSurface`), 03의 ROI·광학·갱신 계약은 그대로 유지하고, 플랫폼 분리·백엔드·검증 계획만 재정의한다. 충돌 시 이 문서가 우선한다.

## 1. 확정 사항

| 항목 | 결정 |
| --- | --- |
| 패키지 / 좌표 | 패키지 `io.groovin.vivid`, Maven `io.groovin:vivid` |
| 라이선스 | Apache-2.0 (기존 Groovin 라이브러리와 동일) |
| Android minSdk | **24** — CMP 1.13의 `animation-core-android`가 minSdk 24를 선언해 23은 manifest merge 실패 (골격 빌드에서 확인) |
| 타깃 | Android, iOS(`iosArm64`, `iosSimulatorArm64`), Desktop(`jvm("desktop")`), Web(`wasmJs { browser() }`) |
| 미포함 타깃 | `js()`(Kotlin/JS), macOS native, `iosX64` — **확정**. iOS 샘플은 시뮬레이터 x86_64를 EXCLUDED_ARCHS로 제외 |
| UI 프레임워크 | Compose Multiplatform (Android는 Jetpack Compose artifact로 resolve) |
| 첫 기능 | Frosted(blur), Liquid(굴절 + rim + 선택적 blur) |
| 모듈 | 단일 `:vivid` KMP library로 시작 (05 ADR-004 유지) |

## 2. 핵심 아이디어: 파이프라인은 common, "효과 객체 생성"만 플랫폼별

Compose Multiplatform은 `GraphicsLayer`(record / drawLayer / renderEffect)와 `RenderEffect`, `BlurEffect`를 **commonMain에서 제공**한다. Android에서는 RenderNode + `android.graphics.RenderEffect`, 나머지(iOS·Desktop·Wasm)에서는 Skia(skiko) `Picture` + `ImageFilter`로 구현된다.

따라서:

- Scene 캡처, 표면별 ROI layer 기록, clip, tint/rim, content 그리기 → **전부 commonMain**.
- Frosted blur → common `BlurEffect(r, r, TileMode.Decal)` 로 대부분 해결 가능. (Android는 API 31+에서만 실제 동작.)
- Liquid의 **runtime shader 효과**만 common API가 없다 → `expect`/`actual` 하나로 격리.
  - Android: `RuntimeShader` + `RenderEffect.createRuntimeShaderEffect` + `createChainEffect(optics, blur)` → `asComposeRenderEffect()`
  - skiko: `RuntimeEffect.makeForShader` + `RuntimeShaderBuilder` + `ImageFilter.makeRuntimeShader(builder, "content", blurFilter)` → `asComposeRenderEffect()`

(Haze `haze-utils/.../RenderEffect.skiko.kt`, Cloudy `LiquidGlass.skiko.kt`가 같은 skiko API 조합을 사용하는 것을 로컬 소스로 확인. 코드 복사는 하지 않는다.)

```mermaid
flowchart LR
    subgraph commonMain
      API[VividScene / vividSurface / Material / Geometry] --> Plan[RoiPlanner · CapabilityResolver]
      API --> Rec[SceneSourceRecorder]
      Rec --> Node[SurfaceNode: ROI layer · clip · tint/rim · content]
      Plan --> Node
      Node --> Fx{{expect PlatformEffectFactory}}
      Shader[LiquidShader.sksl 문자열] --> Fx
    end
    Fx --> A[androidMain: RuntimeShader / RenderEffect]
    Fx --> S[skikoMain: RuntimeEffect / ImageFilter]
    S --> iOS[iosMain]
    S --> Desk[desktopMain]
    S --> Web[wasmJsMain]
```

## 3. Source set 구조

```
vivid/src/
  commonMain/kotlin/io/groovin/vivid/
    VividScene.kt                 // 공개: Scene composable
    VividOverlayScope.kt          // 공개: BoxScope + vividSurface
    VividMaterial.kt              // 공개: frosted(), liquid() — private ctor + factory
    SurfaceGeometry.kt            // 공개: rectangle, rounded(dp), capsule
    VividQuality.kt               // 공개: Full / Balanced
    VividRenderStatus.kt          // 공개: tier + reason
    internal/scene/               // SceneState, SourceRecorder, SceneFrameCoordinator
    internal/surface/             // SurfaceModifierNode(LayoutAware/Draw/ObserverModifierNode), SurfaceRenderer
    internal/plan/                // RoiPlanner, RenderPlan, CapabilityResolver
    internal/geometry/            // RoundedRectSdf (Kotlin 미러 — 테스트·padding 계산용)
    internal/shader/              // LiquidShaderSource (AGSL/SkSL 공통 문자열), UniformNames
    internal/platform/            // expect PlatformEffectFactory, expect platformCapabilities()
  commonTest/                     // 순수 계산 테스트 (모든 타깃에서 실행)

  androidMain/   PlatformEffectFactory.android.kt   // SDK_INT 분기, HW canvas 확인, RuntimeShader
  skikoMain/     PlatformEffectFactory.skiko.kt     // RuntimeEffect 캐시, RuntimeShaderBuilder
  iosMain/       // 메모리 경고 → 자원 trim (필요 시)
  desktopMain/   // 특이사항 없음 예상. 소프트웨어 렌더러 진단만
  wasmJsMain/    // 특이사항 없음 예상. 성능 기본값만 검토

  desktopTest/   // 스크린샷/픽셀 테스트의 1차 무대 (가장 빠르고 CI 친화적)
  androidDeviceTest/ (또는 instrumented) // API 30 / 31 / 33+ 경로 검증
```

`skikoMain`은 default hierarchy template에 없으므로 직접 만든다: `skikoMain dependsOn commonMain`, `iosMain`·`desktopMain`·`wasmJsMain` `dependsOn skikoMain`. (Haze `KotlinMultiplatformConventionPlugin.kt`가 같은 방식.)

## 4. 플랫폼 경계 (expect/actual 최소화)

expect 선언은 아래 두 개만 둔다. Android graphics / skia 타입은 공개 API는 물론 commonMain 시그니처에도 노출하지 않는다.

```kotlin
// commonMain — 의사 코드
internal expect fun platformCapabilities(drawScope: DrawScope): PlatformCapabilities

internal expect class PlatformEffectFactory() {
    /** 결과는 표면이 소유. 공유 금지. */
    fun frosted(blurRadiusPx: Float): RenderEffect?          // 기본 구현은 BlurEffect, 0이면 null
    fun liquid(params: LiquidUniforms, blurRadiusPx: Float): LiquidEffectResult
    fun release()
}

internal data class PlatformCapabilities(
    val blur: Boolean,          // 실제 blur 가능 여부
    val runtimeShader: Boolean, // 굴절 shader 가능 여부
    val reason: VividFallbackReason?, // 불가 사유
)
```

`LiquidEffectResult`는 `Ok(effect)` / `ShaderFailure` 구분. shader 컴파일 실패는 프로세스에서 1회 감지 후 캐시하고 매 프레임 재시도하지 않는다.

### 셰이더 소스 공유 규칙

AGSL은 SkSL 기반이라 하나의 문자열을 공유한다. 이식성을 위해:

- 진입점 `half4 main(float2 coord)`, 입력은 `uniform shader content;` + `content.eval(p)`.
- 좌표·거리 계산은 `float`(WebGL/모바일 mediump 정밀도 문제 회피), 색만 `half`.
- 색 uniform은 `layout(color) uniform half4` (양쪽 지원, 색공간 변환을 플랫폼에 맡김).
- `#version`, 확장, 플랫폼 전용 intrinsic, uniform 배열 사용 금지 (초기).
- uniform·child 이름은 `UniformNames` 상수 하나로 선언과 setter 양쪽에서 사용.
- CI에서 `commonTest`로는 문자열만 검사 가능하므로, 실제 컴파일은 desktopTest(Skia)와 Android device test(AGSL) 각각에서 확인.

### Uniform 갱신 규칙 (양 플랫폼 공통 제약)

Android의 `createRuntimeShaderEffect`, skiko의 `makeRuntimeShader` 모두 생성 시점의 uniform을 스냅샷한다. 그러므로:

| 변경 | 효과 객체 재생성 |
| --- | --- |
| material(굴절·rim·blur), geometry, 표면 크기, density | 필요 (값 비교로 dirty 판정 후 1회) |
| 표면 **위치만** 변경, 배경 스크롤 | **불필요** — ROI layer에 source를 다른 offset으로 재생할 뿐, shader는 layer-local 좌표 사용 |
| tint 변경 | 불필요 — tint는 effect 밖 draw로 그림 |

이 규칙 덕분에 스크롤/드래그 같은 고빈도 변화가 shader 객체 할당을 유발하지 않는다. P1에서 allocation 측정으로 확인한다.

## 5. 플랫폼별 지원 표 (02의 표를 대체)

| 플랫폼 / 조건 | Frosted | Liquid | 비고 |
| --- | --- | --- | --- |
| Android 33+, HW canvas | Full blur | Full (blur + 굴절 + rim) | |
| Android 31–32 | Full blur | Reduced (blur + tint + rim, 굴절 없음) | `UnsupportedApi` |
| Android 24–30, SW canvas | Fallback (tint) | Fallback (tint + rim) | 확정: 실제 blur 없이 tint 대체 |
| iOS (Skia/Metal) | Full | Full | |
| Desktop JVM (Skia: Metal/D3D/OpenGL) | Full | Full | `SKIKO_RENDER_API=SOFTWARE`에서도 동작하지만 성능 비보장 |
| Web wasmJs (Skia/WebGL2) | Full | Full | 가장 큰 성능 리스크. `Balanced` 기본값 후보 (P4에서 결정) |
| shader 생성 실패 (모든 플랫폼) | 영향 없음 | Reduced로 대체 | `ShaderFailure` |

**캡처 불가 콘텐츠** (플랫폼별로 문서화): Android `AndroidView`·`SurfaceView`, iOS `UIKitView`/`UIKitViewController`, Desktop `SwingPanel`, Web HTML interop 요소. 이들은 Compose draw 명령이 아니므로 source layer에 들어오지 않는다.

`VividFallbackReason`에 `UnsupportedApi`, `SoftwareCanvas`, `SourceUnavailable`, `ShaderFailure`, `UnsupportedTransform`, `ResourceLimit` 유지. 플랫폼 이름 자체를 reason으로 쓰지 않는다 (iOS/Desktop/Web은 기본적으로 Full).

## 6. 플랫폼별 렌더링 차이와 리스크

| 주제 | Android | skiko (iOS/Desktop/Wasm) | 설계 대응 |
| --- | --- | --- | --- |
| Layer 재생 | RenderNode 참조 재생, 자손 property 변경이 재기록 없이 반영될 수 있음 | layer는 Picture를 `saveLayer`로 **매 draw 재실행** | 표면 수 N이면 배경 draw가 N+1회 실행될 수 있음. P0에서 skiko 비용 측정, 필요 시 skiko 전용 "source를 1회 offscreen raster" 경로 검토 |
| Blur 반경 | `createBlurEffect(radius)` → 내부 sigma 변환 | Compose `BlurEffect`가 같은 radius→sigma 근사 사용 | 공개 `blurRadius`를 같은 의미로 사용. 픽셀 일치는 약속 안 함 (02 유지) |
| TileMode.Decal | API 31+ | 지원 | source 밖 = 투명 계약(03) 충족 |
| 갱신 신호 | 자손 layer 변화가 상위 draw 없이 일어날 수 있음 | 재합성/재기록 빈도가 Android와 다름 | **P0 갱신 spike를 플랫폼마다** 수행 (03 §5 계약은 공통) |
| 프레임 구동 | Choreographer | iOS CADisplayLink / Desktop AWT·skiko / Web rAF | 상시 `withFrameNanos` 폴링 금지는 모든 플랫폼 공통 |
| 메모리 | trim callback | iOS 메모리 경고, 나머지는 detach 시 해제 | Surface ROI layer는 detach 즉시 release |
| 정밀도 | AGSL GPU float | WebGL mediump 가능성 | 좌표 계산 `float` 강제, 큰 화면 좌표에서 픽셀 검증 |

## 7. 빌드 구성 (골격에서 확정)

| 항목 | 값 |
| --- | --- |
| Gradle | 9.9.4 (wrapper) |
| Kotlin | 2.4.21 |
| AGP | 9.5.3 — KMP library는 `com.android.kotlin.multiplatform.library` (`kotlin { android { … } }`) |
| Compose Multiplatform | 1.13.0 |
| compileSdk / minSdk | 37.1 / 24 |
| JDK | toolchain 21, 산출물 jvmTarget 11 (Android·Desktop) |
| 퍼블리싱 | vanniktech maven-publish 0.37.0. 좌표는 `GROUP`/`POM_ARTIFACT_ID`/`VERSION_NAME` gradle property (스크립트에서 `coordinates()`를 다시 호출하면 final 값 충돌) |

- 모듈이 적어 `build-logic` convention plugin 없이 모듈별 `build.gradle.kts`로 시작한다. 중복이 커지면 그때 추출한다.
- 루트 프로젝트 이름은 `VividRoot`. `Vivid`로 하면 `projects.vivid` 접근자와 충돌한다.
- `explicitApi()` 적용. ABI 검사 도구(Kotlin ABI validation vs BCV)는 첫 공개 API 동결 전(P1 말)에 추가.
- wasmJs 브라우저 테스트(`-Pvivid.enableWebTests`)와 iOS 시뮬레이터 테스트(`-Pvivid.enableIosTests`)는 기본 비활성.
- 샘플: `:sample:shared`(공통 데모 UI, iOS 프레임워크 `SampleShared`) + `:sample:android`, `:sample:desktop`, `:sample:web`, `sample/ios`(xcodegen `project.yml`, 생성된 xcodeproj는 git 제외).

## 8. 테스트 전략 (04 검증 행렬의 KMP 배치)

| 층 | 위치 | 내용 |
| --- | --- | --- |
| 순수 계산 | `commonTest` (전 타깃 실행) | ROI padding/intersection, 좌표 변환, SDF 미러, radius clamp, factory 입력 검증(NaN/음수), capability 해석, status 중복 발행 억제 |
| 셰이더 컴파일 | `desktopTest` + Android device test | 공통 shader 문자열이 Skia·AGSL 양쪽에서 컴파일되는지 |
| 픽셀/스크린샷 | `desktopTest` 우선 (`runComposeUiTest` + `captureToImage`) | 04의 불변성 테스트 5종. 가장 빠른 피드백 루프 |
| Android 경로 | instrumented (API 30 / 31 / 33+) | tier 분기, fallback reason, RenderNode 갱신 |
| iOS | `iosSimulatorArm64Test` | 최소 스모크 + 정렬 확인. 실기기 성능은 수동 |
| Web | 브라우저 수동 + 가능하면 headless 스모크 | 기능 확인 중심. 성능은 수동 측정 |

GPU 간 golden 픽셀 일치 강제 안 함(04 유지). golden은 플랫폼별 baseline으로 분리 저장.

## 9. 수정된 단계 계획 (04의 P0–P2 대체, P3–P4는 플랫폼 확장만)

**P0 — 프로젝트 골격 + 렌더링 가능성 spike**

1. KMP 프로젝트 골격(`:vivid`, `:sample:*`, `build-logic`), 4개 타깃 빌드 통과, 버전 고정.
2. common `VividScene`의 background record → replay → 표면 ROI replay (효과 없이 정렬만). **Desktop에서 먼저**, 같은 코드로 Android/iOS/Web 확인.
3. `BlurEffect(Decal)`을 ROI layer에 연결 — Android 31+, Desktop, iOS, Web.
4. 공통 shader 1개(단색 tint 정도)를 `PlatformEffectFactory`로 Android 33 / skiko 양쪽 연결, blur chain 순서 확인.
5. 갱신 spike를 Android + Desktop 최소 2개 플랫폼에서: LazyColumn fling, 자손 `graphicsLayer` animation, 정지 10초 idle 무루프.
6. skiko의 N표면 × 배경 재실행 비용을 1/4/9 표면으로 측정(Desktop, Web).
7. `docs/spikes/P0-rendering.md`에 플랫폼별 결과 기록.

통과 조건은 04 P0 조건을 **모든 타깃에서** 만족. 특정 플랫폼만 실패하면 해당 플랫폼 tier를 낮추는 방향으로 지원표를 수정하고 진행한다 (전체 중단 대신).

**P1 — Frosted**: 04 P1 내용 + 4개 플랫폼 샘플 화면 동작, desktop 스크린샷 테스트.

**P2 — Liquid**: 04 P2 내용 + 공통 shader의 AGSL/SkSL 양쪽 시각 검증, Android 31–32 Reduced 경로.

**P3 — 수명주기·통합**: 04 P3 + iOS 메모리 경고, Web 탭 비활성/복귀, Desktop 창 리사이즈·모니터 간 density 변경.

**P4 — 성능**: 04 P4 장면을 플랫폼별로. 플랫폼 간 수치를 합쳐 평균내지 않는다. Web의 `Balanced` 기본값 여부 결정.

## 10. 결정 기록

1. `iosX64` 미지원 — 확정.
2. Kotlin/JS(`js()`) 미지원 — 확정.
3. Android 30 이하는 tint 대체 — 확정 (05 ADR-002 유지).
4. 라이선스 Apache-2.0, 좌표 `io.groovin:vivid` — 확정.
5. minSdk 24 — 의존성 제약으로 확정.
