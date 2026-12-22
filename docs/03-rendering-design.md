# 렌더링 설계

## 내부 경계

처음에는 `:vivid` Android library와 `:sample`, `:benchmark`로 시작한다. 다음은 library 안의 책임 경계다. 도메인·repository·use case 같은 앱 아키텍처 계층을 기계적으로 넣지 않는다.

```mermaid
flowchart LR
    API[Scene / surface / material] --> Plan[Bounds / geometry / render plan]
    API --> Capture[Background recorder]
    Capture --> Source[Scene source layer]
    Source --> Render[Per-surface renderer]
    Plan --> Render
    Render --> Blur[API 31 blur backend]
    Render --> Liquid[API 33 AGSL backend]
    Render --> Fallback[Tint / rim fallback]
    Render --> Content[Original foreground content]
```

`api/`는 Android graphics 객체를 노출하지 않는다. `geometry/`와 `planning/`은 좌표·여백·기능 선택을 값으로 계산한다. `capture/`는 Compose lifecycle·source 기록을, `render/android/`는 실제 layer·RenderEffect·shader 자원을 다룬다. Android 기능 선택을 effect마다 흩어놓지 않고 내부 capability resolver 한 곳에 둔다.

KMP를 위해 지금 expect/actual 구조를 만들 필요는 없다. 다만 광학 수식·geometry 파라미터와 Android 자원 소유 객체를 분리해 후속 이식 범위를 좁힌다.

## 1. Scene 캡처와 그리기 순서

1. `VividScene`은 두 슬롯을 같은 root 좌표계 안에서 배치한다. 두 슬롯을 합친 부모 전체를 record하지 않는다.
2. 배경 슬롯 전용 recorder가 배경 draw command만 source `GraphicsLayer`에 기록한다.
3. 기록한 source를 화면에 재생한다. 배경 콘텐츠를 다시 직접 그리는 방식으로 두 번 실행하지 않는다.
4. overlay 슬롯의 표면들은 source에서 자기 위치에 해당하는 픽셀을 읽는다.
5. 각 표면은 배경 효과 → tint/rim → 원래 content 순서로 그린다. 초기 rim은 content 뒤에 배치하며 content 위 상호작용 조명은 후속 범위다.

source에는 overlay가 들어갈 수 없도록 구성하므로 같은 Scene source와 output 사이의 RenderNode 순환을 구조적으로 차단한다. 내부 debug 검사에서도 source layer === output layer와 source draw 중 소비를 차단한다. source가 없는 프레임에는 과거 다른 Scene의 layer를 대신 쓰지 않는다.

`GraphicsLayer.record`는 draw 명령 기록이다. 이것만으로 배경이 매 프레임 한 번만 rasterize된다고 보장되지는 않는다. 여러 표면이 source를 재생하면 GPU의 반복 처리 비용이 남을 수 있다. 기본은 `Auto`; 공유 offscreen rasterization은 P0/P4 측정 후 선택한다. 전체 화면 offscreen이 오히려 대역폭과 메모리를 늘릴 수 있다.

## 2. 좌표와 ROI

모든 내부 길이는 px, 공개 길이는 dp로 한다. 좌표를 혼합하지 않으며 density 변경은 geometry 변경이다. 초기 지원은 translation-only이지만 표현은 장래 변환을 위해 matrix 기반으로 준비할 수 있다.

```text
M_sourceRoot = source local → root
M_surfaceRoot = surface local → root
M_surfaceSource = inverse(M_sourceRoot) × M_surfaceRoot

sourcePosition = M_surfaceSource × surfaceLocalPosition
translation-only일 때:
sourcePosition = surfaceLocalPosition + surfaceRootOrigin - sourceRootOrigin
```

좌표는 layout 좌표 변환 API를 사용하고 screen/window/root를 섞지 않는다. 겉으로 같은 window라도 root가 다르면 실패 처리한다. modifier 순서에 따른 위치와 크기는 해당 node의 layout 좌표를 기준으로 한다. clipping된 bounds만 받아 이를 표면의 원래 로컬 크기로 오인하지 않는다.

`R`은 표면 로컬 bounds, `D`는 blur filter 지원 범위, `Q`는 최대 굴절 이동, `A`는 AA 여유라 하면:

```text
padding = ceil(D + Q + A)
expandedSurface = inflate(R, padding)
sourceROI = mapToSource(expandedSurface) ∩ sourceBounds
```

출력 clip은 `R ∩ geometry`다. 필터를 적용하기 **전에** `R`로 잘라버리면 가장자리에서 샘플이 부족해진다. ROI를 넓히고 계산한 다음 최종 표면 모양으로 clip한다.

`D`의 초기 실험값은 nativeRadiusPx의 3배 + 2px 여유다. 이는 native radius = sigma라는 선언도, 정확한 native kernel 지원 범위 보장도 아니다. P1에서 고대비 경계 테스트로 충분성·비용을 검증하고 backend별 expansion 함수로 고정한다. 자체 Gaussian을 만든다면 그때 `ceil(3 * sigma)`처럼 sigma 계약을 별도로 명시한다.

source 밖 입력은 투명 RGBA로 명시한다. ROI intersection을 제거한 채 원본을 화면 끝까지 clamp하면 존재하지 않는 이미지가 늘어날 수 있다. native filter의 tile mode와 padding layer의 실제 초기화가 이 계약을 만족하는지 확인한다. 완전히 source 밖인 표면은 tint fallback으로 처리한다.

### ROI layer에 원본을 배치하는 방법

expandedSurface의 왼쪽 위를 `e`, 로컬 표면 좌표를 `p`, 선형 입력 축소율을 `s`라 하면 effect layer 좌표는 `t = s * (p - e)`다. inverse는 `p = t / s + e`다. source를 이 좌표계로 이동·축소해서 ROI layer에 재생하고, effect가 끝난 layer를 표면 위에 `1/s`로 되돌린다. shader에서 geometry 평가에는 복원된 `p`를, sampling에는 `t`를 사용한다.

필터 여백을 포함한 offscreen 크기를 먼저 정해야 한다. 바깥으로 draw만 하고 기본 layer bounds에서 clip되지 않을 것이라고 기대하지 않는다. 필요한 GraphicsLayer 기능과 outsets API가 선택한 Compose 버전에 존재하는지 P0에서 확인한다.

## 3. Frosted 경로

API 31 이상에서 표면별 ROI layer에 source를 기록하고 그 layer에만 native `RenderEffect.createBlurEffect`를 연결한다. blur 후 geometry로 clip해 화면에 합성하고 tint, content를 순서대로 그린다. blur radius 0이면 blur node를 만들지 않는다. API 31 미만에서는 source GPU capture 자체가 불필요하면 생략하고 tint fallback만 그린다.

기본은 full resolution. `Balanced`는 frosted에 한해 선형 scale 0.5를 실험 후보로 두되 강한 blur·충분히 큰 표면에서만 쓰도록 P4에서 기준을 정한다. `s = 0.5`는 가로·세로가 각각 절반, 픽셀 수는 1/4이다. blur radius와 ROI padding도 같은 좌표 변환으로 스케일한다. 축소 후 흐림 강도가 일정하다고 단정하지 않고 시각 비교한다.

작은 표면, blur 0, 낮은 blur 강도, liquid 굴절 경로는 초기 `Balanced`에서도 full resolution을 유지한다. 불필요한 자동 해상도 변화로 경계가 흔들리지 않게 한다.

## 4. Liquid 경로와 독립 광학 모델

API 33 이상의 v1 광학 모델은 둥근 사각형의 거리장으로 가장자리에서만 굴절량을 키우는 **2D 화면 공간 근사**다. 실제 두께·굴절률을 복원하는 물리 시뮬레이터가 아니다. 초기에는 RGB 분산, sharp/blur depth 혼합, 다중 렌즈·융합을 제외해 샘플 수와 입력 수를 제한한다.

### Geometry

중심 기준 위치 `p`, 반 크기 `b`, radius `r`인 rounded rectangle의 signed distance를 직접 구현한다. 아래는 표준적 거리장 정의이며 특정 라이브러리 shader를 가져온 것이 아니다.

```text
q = abs(p) - (b - r)
d = length(max(q, 0)) + min(max(q.x, q.y), 0) - r
```

`d < 0`이 안쪽이다. radius는 `[0, min(b.x, b.y)]`로 clamp한다. capsule은 `r = min(b.x, b.y)`, rectangle은 `r = 0`으로 같은 geometry 데이터에서 clip과 shader를 만든다. rectangle 코너에서 normal이 불안정한 지점은 epsilon과 이동량 제한으로 안정화한다.

### 굴절과 빛

```text
insideDistance = max(-d, 0)
edgeFactor = 1 - smoothstep(0, max(edgeWidthPx, epsilon), insideDistance)
normal2D = safeNormalize(gradient(d))
displacement = normal2D * refractionDistancePx * edgeFactor^2
samplePosition = currentInputPosition + displacementInInputPixels
```

이 모델의 방향 부호는 우리가 원하는 볼록 렌즈 시각 목표를 기준으로 테스트해서 고정한다. finite-difference gradient는 주변 d 평가가 필요하지만 texture sample은 아니다. 우선 이 방식으로 시작하고 분석적 gradient 최적화는 profiler가 필요성을 보여줄 때 한다.

기본 하이라이트는 고정 2D 광원 방향과 normal의 내적, edgeFactor에 따른 유계 함수로 만든다. 조도·곡률 계수를 프리셋마다 무제한 노출하지 않는다. intensity 0이면 순수 굴절, refractionDistance 0이면 blur/tint/rim 표면이 된다. `NaN`, 무한대, 음수 길이를 public factory에서 거부하고, 허용 최대 이동량을 render plan에 반영한다.

### RenderEffect 연결

```text
source ROI layer
    → optional native blur
    → AGSL optics (child shader = blurred input or original input)
    → final geometry clip + tint/rim
    → original content (별도 draw)
```

`createChainEffect(outer = optics, inner = blur)` 의미가 맞는지 P2 픽셀 테스트로 확인한다. 입력 child shader 이름은 선언과 연결 코드에서 동일한 상수로 관리한다. 굴절을 blur보다 먼저 적용하는 다른 합성은 별도 시각 스타일로 취급하고 암묵적으로 변경하지 않는다.

초기에는 하나의 source 입력과 하나의 effect graph를 사용한다. 하나의 graph라고 실제 GPU pass가 하나라는 뜻은 아니다. 중간 이미지 readback 또는 매 프레임 `toImageBitmap()`을 넣지 않는다. driver의 샘플 영역 제한으로 굴절이 잘리는지 별도로 검증한다.

### 색과 alpha

반투명 source의 premultiplied alpha를 유지한다. RGB를 계산하려고 alpha로 나눌 경우 0 근처를 보호하고 결과를 다시 premultiply한다. tint와 rim도 같은 합성 규칙을 사용한다. Color uniform은 color 전용 API로 전달하는 방안을 우선한다. 투명 픽셀의 RGB가 검은 테두리나 밝은 halo로 새어나오지 않는지 테스트한다. SDR에서도 반투명 배경에 대한 검증이 필요하다.

## 5. 갱신과 프레임 일관성

여기가 **가장 큰 미검증 기술 위험**이다. source의 content draw 재실행만 관찰하면 자손 레이어 translation, lazy list placement, alpha 애니메이션이 빠질 수 있다. 반대로 매 draw에서 snapshot version을 증가시키고 소비자가 이를 읽으면 스스로 다음 frame을 유발할 수 있다.

갱신 계약:

| 변경 | 다시 계산/실행할 대상 |
| --- | --- |
| 배경 픽셀·배경 자손 layer property·스크롤 | 필요한 source 기록 또는 재생 갱신 + 활성 surface output |
| surface 위치만 변경 | 좌표·ROI + 그 표면 output |
| radius·geometry 변경 | padding·effect plan + 그 표면 output |
| tint·highlight 변경 | 그 표면 draw/uniform. source 재기록 요구하지 않음 |
| density·Scene 크기 변경 | 좌표·padding·모든 관련 자원 크기 |
| content 텍스트만 변경 | content draw. source에는 영향 없음 |
| 모든 소비자 offscreen/detach | 캡처 수요·갱신 구독 중단 |

### P0에서 검증할 방식

`SceneFrameCoordinator`는 같은 root의 실제 draw/pre-draw 신호와 layout/state 관찰을 모아서 활성 소비자를 갱신한다. background를 overlay보다 먼저 처리하고 모든 표면이 같은 committed frame 입력을 보도록 한다. 요청은 frame당 합쳐서 처리하며 recorder·consumer의 draw 안에서 서로가 읽는 snapshot 상태를 왕복 증가시키지 않는다.

단, pre-draw callback 자체는 ‘외부 콘텐츠가 바뀌었다’는 신호가 아니다. 매 pre-draw에서 무조건 invalidate하면 자체 draw가 다시 callback을 만들 수 있다. **pre-draw를 단다는 사실만으로 갱신 문제가 해결됐다고 간주하지 않는다.** 자손 layer 변화 감지 및 root frame scheduling을 실제 spike에서 검증해야 한다. Compose 내부/비공개 API에 의존하지 않는 것을 우선한다.

후보 순서는 (a) source 관찰+좌표 관찰+실제 root draw에 대한 coalesced 소비자 갱신, (b) 부족한 장면에만 bounded refresh 요청이다. public `SceneUpdateSignal` 같은 명시적 갱신 API는 자동 경로가 실패했을 때의 대안이며 기본 API에 조용히 추가하지 않는다. 상시 `withFrameNanos` polling은 초기 해결책으로 채택하지 않는다.

P0에서 스크롤과 layer-only animation을 따라가면서 idle을 유지하는 방법이 성립하지 않으면, 자동 갱신 계약을 축소하거나 갱신 신호 API를 설계한 뒤 진행해야 한다. 나중에 성능 최적화로 미루면 안 된다.

source layer가 참조 방식으로 replay되어 원본의 최신 자손 상태를 반영하는 것과, 이미 필터링한 surface output 픽셀이 새로 계산되는 것은 별개다. `record` 호출 횟수만으로 최신성이나 캐시 유효성을 판단하지 않는다.

## 6. 자원, 캐시, 예외

| 소유자 | 자원 | 해제 조건 |
| --- | --- | --- |
| Scene recorder | source layer, root draw 구독, 소비자 registry | Scene detach/dispose, 마지막 실제 GPU 소비자 제거 시 정책에 따라 |
| Surface node | ROI/output layer, mutable RuntimeShader, effect graph, geometry cache | node detach/reset, Scene 이동, backend 교체 |
| 라이브러리 공통 | shader 문자열, 불변 kernel/geometry 계산 데이터 | 프로세스 범위 가능 |

mutable shader 인스턴스는 표면끼리 공유하지 않는다. 한 표면의 uniform이 다른 표면에 섞이지 않아야 한다. 같은 shader source 문자열을 공유하는 것은 안전하다. reset/reuse되는 Lazy item node에서도 이전 Scene의 source 참조와 observer를 제거한다.

캐시 key는 최소한 source identity, source update epoch, source-to-surface transform, size, density, geometry, material, scale, backend를 포함한다. epoch는 ‘record 횟수’만 의미하지 않도록 P0에서 정의한다. 초기에는 배경이 바뀐 프레임의 output 재계산을 우선하고 공격적인 cross-frame output cache는 후속으로 미룬다.

리소스 예산은 expanded ROI 크기로 계산한다. 한 RGBA8 raster의 근사 bytes는 `width × height × 4`지만 GPU 중간 pass와 포맷·alignment·driver 비용은 별도다. 1080×2400 RGBA8 한 장만 약 9.9MiB다. ‘source layer 하나’가 전체 메모리 비용이라는 설명을 금지한다.

너무 큰 ROI, GPU 최대 크기 초과, source unavailable에는 대체 표면과 reason을 제공한다. 예산 상수는 기기 측정 후 확정하며 GPU OOM을 exception catch로 복구할 수 있다고 가정하지 않는다. shader 생성 실패는 표면 attach/backend 초기화 시 감지해 fallback하고, 매 프레임 재컴파일·로그 반복을 하지 않는다.
