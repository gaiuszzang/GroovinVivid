# 호스트 지정 없는 backdrop 검토

작성일: 2026-12-19. 상태: **조사와 Desktop spike 완료. Android, iOS, Web 실기기 검증은 아직 안 함.**

## 질문

공식 Compose `Modifier.backdropBlur`처럼 사용자가 배경(source/host)을 지정하지 않아도, 표면 하나만 꾸미면 뒤에 이미 그려진 픽셀을 처리할 수 있는가? 그 방식으로 liquid 효과도 적용할 수 있는가? Android 말고 iOS, Desktop, Web에서도 되는가?

## 결론 요약

| 플랫폼 | 수단 | 배경 지정 | blur | liquid | 근거 |
| --- | --- | --- | --- | --- | --- |
| Android 31+ | 공식 `GraphicsLayer.backdropRenderEffect` (androidx compose-ui 1.14.0-alpha03+) | 불필요 | API 31+ | API 33+ (RuntimeShader 효과 전달) | androidx 소스 확인. 실기기는 미검증 |
| Android ≤30 | 없음 | — | tint 대체 | tint 대체 | 기존 결정 유지 |
| iOS / Desktop / Web | Skia `Canvas.saveLayer(SaveLayerRec(backdrop = ImageFilter))` | 불필요 | 지원 | 지원 (SkSL runtime shader) | **Desktop에서 실제 렌더링으로 확인**. iOS, Web은 같은 Skia 경로라 동작이 예상되지만 미검증 |

세 질문 모두 답은 "된다"이다. 그래서 01–06의 `VividScene`(배경 슬롯 명시) 모델 대신 **표면 modifier 하나만 쓰는 모델**로 바꾸는 것을 권장한다.

## Android: 공식 backdrop 재사용

- `GraphicsLayerScope.backdropRenderEffect`와 `GraphicsLayer.backdropRenderEffect`는 Compose 공통 API다. Android 구현은 `ui-graphics/src/androidMain/.../layer/backdrop/` 아래에 있다.
- 동작 방식: 창마다 `BackdropHost`가 있고, draw pass가 끝날 때 대상 레이어보다 **먼저 그려진 창의 레이어들을 scene layer에 다시 그린다(replay)**. 그 결과를 capture layer에 대상 좌표로 매핑하고 effect를 적용한다. 순환 방지와 중첩 4단계 제한도 프레임워크가 처리한다.
- **임의의 effect 허용**: `RenderEffect.forBackdropCapture()`의 기본 구현은 `this`를 반환한다. 그래서 `AndroidRenderEffect`(플랫폼 `RenderEffect`를 감싼 것)로 감싼 `RuntimeShader` 체인도 그대로 전달된다. 근거 파일: `AndroidRenderEffect.android.kt`, `BackdropCapture.android.kt`.
- **샘플링 범위**: 커스텀 effect의 margin은 0이다. 따라서 레이어 bounds에 `outsets`를 더한 범위까지만 읽는다. 굴절과 blur에 필요한 여백은 `graphicsLayer(outsets = …)`로 확보한다(03 §2의 padding 계산 재사용).
- **의존성**: 공식 API는 androidx `1.14.0-alpha03`(2026-12-16)에 들어왔다. CMP `1.14.0-alpha01`은 androidx `1.14.0-alpha02`에 묶여 있어서 아직 없다. 선택지는 두 가지다.
  1. `androidMain`에 `androidx.compose.ui:ui:1.14.0-alpha03` 이상을 직접 선언한다(소비자도 alpha로 올라감).
  2. CMP가 이를 포함하는 버전을 낼 때까지 기다린다.
  - 결정: Vivid 0.x 동안은 1번으로 개발하고, 1.0은 Compose 1.14 stable 이후 출시한다. 공식 구현 이식은 불가([08 '의존성'](08-api-architecture.md#의존성)).
- 미검증 항목(P0): RuntimeShader 효과의 좌표 원점이 대상 레이어의 좌상단인지(outsets와 함께 확인), 실기기 성능.

## iOS / Desktop / Web: Skia backdrop filter

- skiko는 `org.jetbrains.skia.Canvas.SaveLayerRec(bounds, paint, backdrop: ImageFilter?)`를 공개한다. Flutter의 `BackdropFilter`와 같은 원리로, 새 레이어를 **현재 디바이스에 이미 그려진 픽셀을 필터링한 결과**로 초기화한다.
- skiko `RenderNode::onDraw`(skiko `node/RenderNode.cpp`)는 `layerPaint`(renderEffect, colorFilter, blendMode, Offscreen)가 있을 때만 `saveLayer`를 쓴다. 그 외에는 부모 canvas에 picture를 직접 재생한다. 그래서 일반적인 레이어 안에서도 창 전체의 이전 픽셀이 보인다.
- backdrop은 picture에 기록되었다가 **재생 시점에 평가**된다. 그래서 배경이 스크롤되거나 애니메이션되어도 표면을 따로 다시 그리지 않고 최신 픽셀을 읽는다. skiko는 변경이 있으면 scene 전체를 다시 그리므로, 06에서 가장 큰 위험으로 꼽았던 갱신 조정(SceneFrameCoordinator) 문제가 skiko에서는 사라진다.
- 비용: 표면마다 디바이스 영역 copy 1회와 필터 1회가 든다. source를 다시 그리는 방식(배경 draw를 N+1회 실행)보다 유리할 가능성이 높다. 실측은 P4.

### Desktop spike 결과 (`vivid/src/desktopTest/.../spike/SkiaBackdropSpikeTest.kt`)

장면: 200×100 px, 왼쪽 빨강과 오른쪽 파랑, 표면은 x 50..150, y 25..75, `ImageComposeScene` raster.

| 케이스 | 결과 |
| --- | --- |
| 배경 지정 없이 blur | 경계(100,50)가 r=122 b=133으로 섞임. 표면 밖은 원본 그대로 ✅ |
| 빈 `graphicsLayer{}` 조상 | ✅ |
| `translationX` 조상 | ✅ |
| `clip = true` 조상 | ✅ |
| 표면 자신이 graphicsLayer | ✅ |
| LazyColumn item 안 | ✅ |
| **alpha < 1 조상** | ❌ backdrop 없음. skiko가 alpha를 `SkPaintFilterCanvas`로 펼쳐 그리는 경로 |
| **Offscreen / renderEffect 조상** | ❌ 예상대로. 조상 레이어 안쪽만 보임 |
| runtime shader 좌표 | **표면 로컬 좌표**(표면 좌상단 = 0,0). SDF를 그대로 쓸 수 있음 ✅ |
| blur → runtime shader 체인을 backdrop으로 | ✅ |

### alpha 부모 비교 (`AlphaParentComparisonSpikeTest`)

부모에 `graphicsLayer { alpha = … }`를 준 상태에서 경계 픽셀(100,50)을 비교했다. 효과가 정상이면 alpha 1일 때 보라색, alpha 0.5일 때 보라색 절반이 파랑 위에 합성된 색(r≈60, b≈194)이 나와야 한다.

| 방식 | alpha 1 | alpha 0.999 | alpha 0.5 |
| --- | --- | --- | --- |
| 호스트 없는 Skia backdrop (우리 방식) | r122 b133 ✅ | r0 b255 ❌ | r0 b255 ❌ |
| 명시적 source 기록·재생 (Haze `HazeInput.Sources`, Cloudy `Sky` 방식) | r120 b135 ✅ | r120 b135 ✅ | r60 b194 ✅ |

- 호스트 없는 방식에서도 표면 자체(marker)는 alpha에 맞게 그려진다. 사라지는 건 backdrop 필터 결과뿐이다.
- 명시적 source 방식은 배경을 자기가 가진 레이어로 다시 그리므로, 부모 alpha가 최종 결과에 정상적으로 곱해진다. 그 대신 사용자가 source를 지정해야 하고, 배경을 다시 그리는 비용이 든다.
- Android 공식 backdrop은 문서상 "ancestor layer properties all apply"라고 되어 있어 alpha 부모를 지원한다. 실기기 검증은 아직 안 했다.
- 원인은 아직 확정하지 못했다. skiko는 alpha < 1일 때 `AlphaModulateFilterCanvas`(`SkPaintFilterCanvas`)로 내용을 펼쳐 그린다. Skia `SkNWayCanvas::getSaveLayerStrategy`는 backdrop을 포함한 rec를 그대로 넘기므로 단순 누락으로 보이지는 않는다. P0에서 skiko를 대상으로 최소 재현을 만들 것.

### skiko 제한 (문서화 대상)

- alpha < 1 조상이 있으면 backdrop이 사라진다. 페이드 애니메이션 중에 문제가 된다. 대응 후보:
  - 표면 자신의 alpha 파라미터로 대체를 안내한다.
  - skiko에 이슈를 제보한다.
  - P0에서 `SkPaintFilterCanvas`의 saveLayer 처리를 더 조사한다.
- renderEffect, colorFilter, blendMode, Offscreen 조상 아래에서는 그 조상 안에 그려진 것만 보인다. Android 공식 구현에도 비슷한 범위 제약이 있다.
- 같은 창의 Popup이나 Dialog가 같은 scene canvas에 그려지는 경우에는 뒤의 메인 콘텐츠도 보일 수 있다. 플랫폼마다 다르니 확인이 필요하다.

## 제안 아키텍처 (06 개정안)

```
Modifier.<blur|liquid>(params, shape)        ← 공개 API는 이것만. Scene/source 없음
  └ SurfaceNode (commonMain): 측정, shape, 파라미터 → 효과 계획
      ├ androidMain: graphicsLayer { backdropRenderEffect = blur 또는 RuntimeShader 체인; outsets; clip }
      └ skikoMain:   drawWithContent { clip(shape); saveLayer(backdrop = ImageFilter 체인); restore; drawContent }
```

- 유지: 03의 ROI padding(→ outsets), 광학 모델과 SDF, 셰이더 이식 규칙, capability resolver와 status.
- 제거: `VividScene`, `VividOverlayScope`, source recorder, frame coordinator. 사용자가 원한 modifier 형태와 맞는다.
- 선택 기능(후속): 특정 배경만 쓰고 싶은 경우를 위한 명시적 source 모드. 기본 API에는 넣지 않는다.

## 다음 확인 항목 (P0 재정의)

1. Android: `androidx.compose.ui:ui:1.14.0-alpha03`으로 spike. blur와 RuntimeShader backdrop의 좌표와 outsets를 확인하고, API 31/33 실기기 또는 에뮬레이터에서 돌린다.
2. iOS 시뮬레이터와 Web(Chrome)에서 Desktop과 같은 spike 장면이 동작하는지 확인한다.
3. alpha 조상 제한의 원인을 확정하고 우회책을 정한다.
4. 표면 1/4/9개일 때 skiko backdrop 비용을 측정한다.
