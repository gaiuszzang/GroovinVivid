# 공개 API와 렌더링 구조 (호스트 없는 기본 + 선택형 source)

작성일: 2026-12-19. 상태: **설계 확정, blur·liquid 구현 완료** (2026-12-21 liquid 광학 셰이더 추가). 공개 이름은 아래 '명명' 절에서 확정했다(효과 modifier는 확정, source와 status 타입은 제안).

이 문서는 02의 공개 API(`VividScene` + `vividSurface`)와 06의 Scene, source, 갱신 조정 부분을 대체한다. 근거는 [07](07-hostless-backdrop.md)이다. 03의 처리 영역(ROI)·광학 모델과 06의 source set 구조, 셰이더 이식 규칙은 유지한다.

## 결정

1. **기본은 호스트 없음.** 표면 modifier 하나만 붙이면 그 표면보다 먼저 그려진 픽셀을 처리한다.
2. **선택형 source.** iOS·Desktop·Web(skiko)에서 부모 alpha < 1이면 backdrop이 사라지는 제약(07)이 있다. 이를 피해야 하는 화면에서만 사용자가 배경 source를 지정한다.
3. **source는 skiko 우회책으로 한정한다.** Android에서는 무시한다. skiko가 고쳐지면 deprecate한 뒤 제거한다. 제거해도 호출 코드가 깨지지 않게 설계한다.

## 명명

| 대상 | 이름 | 상태 |
| --- | --- | --- |
| blur 효과 | `Modifier.backgroundBlur(...)` | 확정 |
| liquid glass 효과 | `Modifier.backgroundLiquidGlass(...)` | 확정 |
| 선택형 source | `BackgroundSource`, `rememberBackgroundSource()`, `Modifier.backgroundSource(source)` | 확정 |
| 상태 | `BackgroundEffectStatus`, `BackgroundEffectTier`, `BackgroundEffectFallbackReason` (`SourceUnavailable`, `UnsupportedTransform`은 넣지 않음) | 확정 |

- 공개 이름에 `vivid`를 쓰지 않는다. 패키지와 Maven 좌표(`io.groovin.vivid`, `io.groovin:vivid`)는 라이브러리 이름이라 유지한다.
- 충돌 확인 (2026-12-19):
  - 공식 Compose(ui, foundation, material3, ui-graphics API 파일)에는 `backgroundBlur`, `backgroundLiquidGlass` modifier가 없다.
  - `DialogProperties.backgroundBlurRadius`(다이얼로그 창 뒤 blur)는 프로퍼티라 충돌하지 않는다. "배경을 흐린다"는 의미도 일치한다.
  - 공식 `Modifier.backdropBlur`, Cloudy의 `Modifier.liquidGlass`와도 이름이 다르다.

## 공개 API

```kotlin
// 효과 표면 — 기본 사용법
fun Modifier.backgroundBlur(
    radius: Dp,
    shape: Shape = RectangleShape,
    tint: Color = Color.Unspecified,
    source: BackgroundSource? = null,      // 선택. 부모 alpha가 필요한 skiko 화면에서만
    enabled: Boolean = true,
    onStatusChanged: ((BackgroundEffectStatus) -> Unit)? = null,
): Modifier

fun Modifier.backgroundLiquidGlass(
    shape: Shape,
    blurRadius: Dp = 4.dp,
    refraction: Dp = 8.dp,
    edgeWidth: Dp = 16.dp,
    highlight: Float = 0.35f,
    tint: Color = Color.Unspecified,
    source: BackgroundSource? = null,
    enabled: Boolean = true,
    onStatusChanged: ((BackgroundEffectStatus) -> Unit)? = null,
): Modifier

// 선택형 source — 필요한 화면에서만
@Composable fun rememberBackgroundSource(): BackgroundSource
fun Modifier.backgroundSource(source: BackgroundSource): Modifier
```

사용 예:

```kotlin
// 1) 기본: 아무것도 지정하지 않음
TopBar(Modifier.backgroundBlur(radius = 20.dp, shape = RoundedCornerShape(24.dp)))

// 2) 부모를 페이드하는 화면 (skiko 우회)
val source = rememberBackgroundSource()
Box {
    PhotoFeed(Modifier.fillMaxSize().backgroundSource(source))
    AnimatedVisibility(visible, enter = fadeIn()) {          // 부모 alpha < 1
        Panel(Modifier.backgroundLiquidGlass(shape = CircleShape, source = source))
    }
}
```

- `shape`는 Compose 표준 `Shape`를 받는다.
  - blur는 모든 shape를 지원한다.
  - liquid 굴절은 거리장(SDF)을 계산할 수 있는 shape(사각형, `RoundedCornerShape`, `CircleShape`/캡슐)에서만 적용한다. 그 밖의 shape는 굴절 없이 `Reduced`로 동작하고 status로 알린다.
- 표면 자신의 페이드는 효과 결과에 alpha를 곱해 처리한다. 이 경우는 source가 필요 없다. 내부 처리로 충분한지 P1에서 확인하고, 부족하면 `alpha` 파라미터 추가를 검토한다.
- `BackgroundEffectStatus` / `VividRenderTier` / `VividFallbackReason`은 기존 정의를 유지한다.

## 플랫폼 × source 동작표

| 플랫폼 | `source = null` (기본) | `source` 지정 |
| --- | --- | --- |
| Android 33+ | 공식 `backdropRenderEffect`: blur + 굴절 셰이더 | **무시**. 기본과 같음 (공식 구현이 부모 alpha 지원) |
| Android 31–32 | 공식 backdrop: blur만. liquid는 `Reduced` | 무시 |
| Android ≤30 | tint 대체 (`Fallback / UnsupportedApi`) | 무시 |
| iOS / Desktop / Web | Skia `saveLayer(backdrop)`. 부모 alpha < 1이면 backdrop이 사라지는 알려진 제약 | source 레이어를 다시 그리고 같은 효과 체인 적용. 부모 alpha 정상 |

source 지정 시 skiko의 의미 차이(문서화): 입력이 "표면보다 먼저 그려진 모든 것"에서 "source에 그려진 것"으로 좁아진다. source와 표면 사이에 그려진 형제 요소는 효과 입력에서 빠진다.

## source 모드의 오류와 대체 처리

2026-12-21 결정: source는 나중에 지울 임시 기능이므로 공개 API(status reason)를 늘리지 않는다. 사용 실수인 순환만 로그로 알리고, 나머지는 `BackgroundSource` KDoc에 제약으로 적는다.

| 상황 | 동작 |
| --- | --- |
| source가 아직 그려지지 않음(첫 프레임), detach됨, 다른 window/root | 호스트 없는 backdrop으로 대체. status로 알리지 않음 |
| 표면이 source의 자손 (순환) | source 무시, 호스트 없는 backdrop 사용. 표면마다 경고 로그 1회 (`VividLog`, Android `Log.w`, 그 외 stdout). `SourceCycleTest` |
| 표면이 source 밖으로 일부 벗어남 | 교차 영역만 입력. 바깥은 투명 (03 §2 계약 유지) |
| 회전/스케일 변환 | 지원하지 않고 감지도 하지 않음. 배경이 어긋나게 그려진다는 제약을 문서화 |

## 내부 구조

```
commonMain
  api/        backgroundBlur, backgroundLiquidGlass, BackgroundSource, status 타입
  surface/    SurfaceNode (Modifier.Node: Draw/LayoutAware/GlobalPosition)
                ├ EffectSpec      — 측정 크기, shape, 파라미터 → 불변 효과 명세 (SDF 가능 여부, outsets)
                └ BackdropStrategy (interface)
                    ├ PlatformBackdrop   — expect/actual (기본 경로)
                    └ SourceReplay       — common: source GraphicsLayer를 표면 좌표로 다시 그림 + renderEffect
  source/     BackgroundSource (GraphicsLayer 소유, 좌표, attach 상태), SourceNode
  plan/       CapabilityResolver, outsets/ROI 계산 (03 재사용)
  shader/     SkSL/AGSL 공통 문자열

androidMain   PlatformBackdrop = graphicsLayer.backdropRenderEffect (+ outsets, clip=shape)
              SourceReplay는 사용하지 않음
              effect = BlurEffect 또는 RuntimeShader 체인(API 33+).asComposeRenderEffect()

skikoMain     PlatformBackdrop = drawWithContent { clip(shape); saveLayer(SaveLayerRec(backdrop = ImageFilter)); restore; drawContent }
              effect = ImageFilter.makeBlur → makeRuntimeShader 체인
              SourceReplay가 쓸 Compose RenderEffect는 같은 ImageFilter.asComposeRenderEffect()
```

- 전략 선택은 `SurfaceNode` 한 곳에서 한다: `if (platform == skiko && source?.isUsableFor(this)) SourceReplay else PlatformBackdrop`. 나중에 제거할 때 이 분기와 `SourceReplay`, `source/` 패키지만 지우면 된다.
- 효과 체인(blur → 굴절 셰이더)은 두 전략이 같은 `EffectSpec`을 공유한다. source 유무에 따라 시각 결과가 달라지지 않게 하기 위해서다.
- 갱신:
  - PlatformBackdrop: Android는 공식 구현, skiko는 재생 시점 평가라 별도 조정이 필요 없다.
  - SourceReplay: skiko RenderNode의 관찰자 무효화(source 레이어가 다시 기록되면 그것을 참조하는 스냅샷이 무효화됨)에 의존한다. 스크롤과 자손 레이어 애니메이션에서 P0로 확인한다.

## 의존성

- Android 공식 backdrop은 androidx `compose-ui 1.14.0-alpha03`부터 있다.
  - `androidMain`에 `androidx.compose.ui:ui`와 `androidx.compose.foundation:foundation`을 `1.14.0-alpha03`으로 직접 선언한다. 그래서 Vivid를 쓰는 앱도 이 버전으로 올라가고 compileSdk 37.2가 필요하다.
  - `ui`만 올리면 `foundation`이 1.13에 남아 터치 시 `NoSuchFieldError: ComposeUiFlags.isTrackpadPanHoverFixEnabled`로 죽는다(2026-12-21 실기기에서 발생). Compose androidx 모듈은 항상 같은 버전으로 맞춘다.
  - CMP가 이를 포함하는 stable 버전을 내면 이 선언을 지우고 CMP 버전 갱신으로 대체한다.
- 공식 구현을 라이브러리 안으로 옮겨 오는 방안(D안)은 검토 후 포기했다(2026-12-19). 공식 코드(`ui-graphics/.../layer/backdrop/`, 약 4,000줄, 커밋 `cfe5777`)는 `AndroidGraphicsContext`·`GraphicsLayer` 내부 훅(window별 `BackdropHost`, 레이어 record/draw 추적, 조상 레이어 재생)에 묶여 있다. Compose 1.13에서는 라이브러리가 이 구현을 바꿀 수 없어 그대로 가져올 수 없다.
- Vivid 0.x는 alpha 의존을 허용한다. 1.0은 Compose 1.14 stable 이후에 낸다.

## 제거 계획 (skiko가 수정되면)

1. 수정된 skiko/CMP 버전에서 `AlphaParentComparisonSpikeTest`의 호스트 없는 경우가 통과하는지 확인한다.
2. minor 릴리스에서 다음을 한다.
   - `source` 파라미터, `rememberBackgroundSource`, `Modifier.backgroundSource`에 `@Deprecated(WARNING, "No longer needed")`를 단다.
   - 구현은 source를 무시한다. 호출 코드는 그대로 컴파일되고 동작한다.
3. 다음 major에서 삭제한다. 내부에서는 `SourceReplay`와 `source/` 패키지를 삭제한다.

## 02·06에서 바뀌는 것

| 항목 | 이전 | 이후 |
| --- | --- | --- |
| 진입점 | `VividScene(background, overlay)` | 표면 modifier만. Scene 없음 |
| shape | `SurfaceGeometry`(전용 타입) | Compose `Shape`. 굴절은 SDF 가능한 shape만 |
| material | `VividMaterial.frosted/liquid` 객체 | modifier별 파라미터 (blur / liquid) |
| 배경 입력 | background 슬롯만 | 기본 호스트 없음 + skiko 선택형 source |
| 갱신 조정 | SceneFrameCoordinator (최대 위험) | 불필요. source 모드만 P0 확인 |
| 효과 영역 여백 | ROI layer | Android는 `outsets`, skiko는 saveLayer bounds와 필터 bounds |

## 구현 현황 (2026-12-19)

| 항목 | 상태 | 검증 |
| --- | --- | --- |
| `backgroundBlur` (기본 경로) | 동작 | Desktop 렌더 테스트(`BackgroundEffectRenderTest`), Android API 35 에뮬레이터 샘플 화면 |
| `BackgroundSource` (skiko) | 동작 | Desktop: 부모 alpha 0.5에서 blur가 반투명 합성됨 |
| `backgroundLiquidGlass` | blur + 가장자리 굴절 + 하이라이트 (03 §4 모델) + 머티리얼 옵션, status `Full` | Android 실기기(API 37) 샘플 화면. Desktop `LiquidGlassRenderTest`: 굴절 방향(안쪽), 하이라이트 위치를 루트·이동된 레이어·source·반투명 부모 경로에서 확인 |
| iOS | blur·liquid·source 동작, status `Full` | 2026-12-21 iPhone 17 Pro 시뮬레이터 샘플 화면, iPhone 12 mini 실기기에서 사용자 확인 |
| Web | blur·liquid·source 동작, status `Full` | 2026-12-21 Chrome(headless, WebGL SwiftShader) 샘플 화면. 실제 GPU 브라우저와 스크롤 입력은 미확인 |
| Android compileSdk | 37.2 (androidx compose-ui 1.14.0-alpha03 요구) | |

### liquid 구현 메모 (2026-12-21)

- 셰이더는 `VividShaders.LIQUID_GLASS` 하나를 AGSL/SkSL 공통으로 쓴다. uniform: `origin`, `size`, `radius`, `refraction`, `edgeWidth`, `highlight`.
- 굴절은 안쪽으로 샘플링한다(`coord - normal * refraction * edge²`). 표면 안쪽 픽셀만 읽으므로 입력 여백(outsets/ROI)이 필요 없다. Android 공식 backdrop의 커스텀 effect margin 0 제약에도 맞는다.
- 효과 입력 좌표는 모든 경로에서 표면 로컬이다(`origin = 0`). skiko backdrop 필터도 레이어 로컬 좌표로 평가됨을 이동된 레이어에서 확인했다. 그래서 표면이 움직여도 효과를 다시 만들지 않는다.
- 하이라이트는 셰이더 안에서 premultiplied로 섞는다. 광학이 적용되지 않을 때(`Reduced`/`Fallback`)만 1dp 평면 rim을 대신 그린다.
- 셰이더 컴파일 실패 시 blur만 그리고 `Reduced / ShaderFailure`를 보고한다.
- 03 §2의 ROI/padding 계획(`RoiPlanner`)은 안쪽 샘플링 때문에 현재 쓰지 않는다. 바깥 샘플링 스타일을 추가할 때 사용한다.

### 머티리얼 옵션 (2026-12-22)

추가한 공개 API:

| 이름 | 위치 | 내용 |
| --- | --- | --- |
| `saturation: Float = 1f` (`0..4`) | blur, liquid | 배경 채도. Rec. 709 luma 기준 |
| `noise: Float = 0f` (`0..1`) | blur, liquid | 픽셀 해시 기반 고정 입자. 진폭 `0.2 * noise` |
| `progressive: BlurProgression? = null` | blur | `BlurProgression.vertical/horizontal(startIntensity, endIntensity)`. horizontal은 레이아웃 방향을 따름 |
| `dispersion: Float = 0f` (`0..1`) | liquid | 빨강·파랑을 `1 ± dispersion` 배 이동해 샘플 (샘플 3회) |

구현:

- 효과 체인을 `blur → 셰이더 단계(RuntimeStage)` 하나로 일반화했다. `RuntimeStage`는 셰이더 소스와 uniform 목록이고, 플랫폼 코드(`BackdropEffectFactory`, skiko `SkiaEffectFactory`)는 효과 종류를 모른다.
  - blur: 옵션이 하나라도 있으면 `VividShaders.BLUR_MATERIAL`(채도·입자·마스크), 없으면 기존처럼 순수 `BlurEffect`.
  - liquid: SDF shape이면 `LIQUID_GLASS`(굴절·분산·채도·입자·하이라이트). SDF가 안 되는 shape이면 옵션이 있을 때 `BLUR_MATERIAL`.
- progressive는 blur 반경을 바꾸지 않고 출력 전체(premultiplied)에 선형 강도를 곱한다. 아래에 이미 그려진 선명한 배경이 비쳐 보이는 방식이다. tint도 같은 기울기의 그라데이션 brush로 그린다.
- Android 12(API 31–32)는 셰이더를 못 쓰므로 blur 옵션이 있으면 순수 blur를 그리고 `Reduced / UnsupportedApi`를 보고한다.
- 순수 빨강/파랑 경계에서 dispersion은 채널이 갈려 검은 띠가 생길 수 있다. RGB 분산의 특성으로 보고 그대로 둔다.
- 검증: Desktop `MaterialRenderTest`(기본 경로와 source 경로), Galaxy S23 실기기(API 37)에서 status `Full`, 스크롤 시 크래시 없음.

## 다음 단계 (P0 재정의)

1. ~~공개 API 이름 확정~~ 완료.
2. ~~골격 코드 교체~~ 완료.
3. Android: ~~liquid 광학 셰이더 확인~~ 2026-12-21 Galaxy S23(API 37) 실기기에서 AGSL 컴파일과 공식 backdrop 좌표(레이어 로컬) 확인, status `Full`. 남은 것: API 31/32 blur-only 경로.
4. ~~iOS 시뮬레이터와 Chrome 실행 확인~~ 2026-12-21 완료(정지 화면). 남은 것: 두 플랫폼에서 스크롤 중 갱신, 실제 GPU 브라우저.
5. skiko alpha 제약의 최소 재현을 만들어 제보한다.
