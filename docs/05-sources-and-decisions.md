# 출처와 설계 결정

## 분석 snapshot

분석일 2026-12-19. 아래 커밋의 로컬 체크아웃을 읽었다. upstream main의 향후 변경과 이 문서 내용을 혼동하지 않는다.

| 프로젝트 | 고정 커밋 | 로컬 | 라이선스 |
| --- | --- | --- | --- |
| Cloudy | `552bc73067ea367eb4d78e1462af66509adc749f` | [references/Cloudy](../references/Cloudy) | [Apache-2.0](../references/Cloudy/LICENSE) |
| Haze | `e580f84496eb441340fa765a9e993cfca4bdb259` | [references/Haze](../references/Haze) | [Apache-2.0](../references/Haze/LICENSE) |

고정 원문: [Cloudy tree](https://github.com/skydoves/Cloudy/tree/552bc73067ea367eb4d78e1462af66509adc749f), [Haze tree](https://github.com/chrisbanes/haze/tree/e580f84496eb441340fa765a9e993cfca4bdb259).

로컬 소스별 상세 링크는 [레퍼런스 분석](01-reference-analysis.md)에 있다. 외부 페이지는 아래 확인 범위에 한해 참고했으며 코드 전체나 모든 의존성을 감사한 것은 아니다.

## 외부 기술 자료

| ID | 원문 | 이번 설계에 사용하는 근거 |
| --- | --- | --- |
| S1 | [Compose graphics modifiers](https://developer.android.com/develop/ui/compose/graphics/draw/modifiers) | content 앞뒤 draw 순서, layer 기록·재생의 공식 예 |
| S2 | [GraphicsLayer API](https://developer.android.com/reference/kotlin/androidx/compose/ui/graphics/layer/GraphicsLayer) | record·renderEffect·offscreen 기능. 사용 버전에서 실제 지원 여부 재확인 필요 |
| S3 | [Android RenderEffect](https://developer.android.com/reference/android/graphics/RenderEffect) | API 31 blur, effect chain |
| S4 | [Android RuntimeShader](https://developer.android.com/reference/android/graphics/RuntimeShader) | API 33 shader와 uniform, color/alpha 관련 계약 |
| S5 | [Using AGSL](https://developer.android.com/develop/ui/views/graphics/agsl/using-agsl) | child shader를 RenderEffect 입력으로 연결하는 방식 |
| S6 | [DrawModifierNode](https://developer.android.com/reference/kotlin/androidx/compose/ui/node/DrawModifierNode) | modifier node 기반 draw 구현의 공식 API |
| S7 | [RenderScript migration](https://developer.android.com/guide/topics/renderscript/migrate) | RenderScript 신규 도입을 피하고 native graphics 경로를 선택하는 근거 |
| S8 | [Backdrop / AndroidLiquidGlass README](https://github.com/Kyant0/AndroidLiquidGlass/blob/kmp/README.md) | 효과 primitive와 sample component를 나누는 제품 구성 참고. 내부 렌더러 미분석 |
| S9 | [BlurView README](https://github.com/Dimezis/BlurView#readme) | target 분리, SurfaceView 등 입력 제한을 명시하는 방식. Compose 호환성 증거는 아님 |

셰이더의 rounded-rectangle distance 식은 표준 거리장 수학을 바탕으로 한 설계식이다. 원본 library의 AGSL 문자열이나 tuned optics를 재배포하지 않았다. 추가적인 수학 자료가 필요하면 구현 단계에서 검증한 원문을 여기에 추가한다.

## ADR-001 — 두 슬롯 Scene을 기본 입력 모델로 사용

**상태:** 권장 채택, P0 구현 검증 필요.

문제: 임의 sibling의 ‘뒤’는 draw 순서와 root마다 의미가 달라지고 자기 캡처가 순환을 만들 수 있다.

결정: background 슬롯을 record하고 overlay 슬롯은 입력에서 제외한다. 효과는 같은 Scene scope에서만 적용한다.

대안: root 전체 캡처 후 effect 숨기기, 다중 source registry, window-native backdrop. 첫 번째는 캡처 모드와 draw 재진입을 관리해야 하고, 두 번째는 입력 선택과 z-order 계약이 늘어나며, 세 번째는 지원 API와 window 범위를 따로 정의해야 한다.

결과: 단일 배경·여러 표면의 동작이 단순해진다. overlay sibling과 다른 effect는 배경 입력에서 제외되므로 화면상 모든 뒤쪽 콘텐츠를 자동 굴절시키는 기능과는 범위가 다르다.

## ADR-002 — API 수준에 따른 명시적 품질 단계

**상태:** 권장 채택.

결정: API 31+ native blur, API 33+ AGSL liquid, 나머지는 tint/rim fallback. 실제 경로와 reason을 조회한다. 근거: S3–S5, S7과 로컬 renderer 분기.

결과: CPU readback·NDK·GLES 파이프라인을 초기 배포에서 운영하지 않는다. API 30 이하에서 실제 blur가 필수면 이 결정을 다시 검토해야 한다. Android 최소 SDK 자체는 fallback 가능 여부와 별개로 dependency 호환성이 결정한다.

## ADR-003 — 입력 여백과 출력 clip 분리

**상태:** 권장 채택, padding 상수는 P1 검증 필요.

결정: geometry 밖의 입력을 padding으로 확보하고 최종 효과만 geometry 안에 합성한다. blur와 refraction의 최대 이동을 합산한 bounds를 사용한다.

결과: 내부 ROI 자원은 컴포넌트보다 클 수 있다. ‘영역만큼 처리’는 출력 계약이며 계산 픽셀 수가 정확히 컴포넌트 면적과 같다는 뜻이 아니다.

## ADR-004 — 한 library 내부의 명확한 소유권

**상태:** 권장 채택.

결정: 설정·geometry 계획은 불변 값, source는 Scene 소유, shader/output은 표면 소유다. 처음부터 Haze의 모듈/extension 시스템이나 Cloudy의 shader DSL을 재현하지 않는다.

결과: 단순 소비 경험을 유지한다. 백엔드 교체 seam과 테스트 가능성은 내부에서 확보하고 독립 배포 필요가 확인될 때 모듈화한다.

## ADR-005 — 단순 광학 모델로 시작

**상태:** 제안, P2 시각 승인 필요.

결정: 표면 SDF에 따른 가장자리 굴절 + native blur + fixed-light rim. sharp/blur 다중 입력, RGB 분산, 실제 유체는 초기 제외.

결과: 레퍼런스의 광학 모델과 프리셋을 그대로 복제하지 않고 우리 시각 목표를 튜닝한다. 완전한 물리 렌즈나 특정 OS의 glass와 동일한 외형을 약속하지 않는다.

## ADR-006 — 갱신 정확성을 최적화보다 먼저 검증

**상태:** P0 통과 전 미확정.

결정: 정적 배경만 되는 데모를 MVP 성공으로 취급하지 않는다. lazy scroll과 layer-only animation, idle zero-loop를 함께 검증한 뒤 scheduler를 확정한다.

결과: 현재 문서가 자동 갱신 구현까지 해결했다는 뜻은 아니다. pre-draw 관찰만으로 보장되지 않는 부분이 있으며 spike 결과에 따라 API와 범위를 수정할 수 있다.

## 개발팀이 남겨야 할 후속 기록

`docs/spikes/`에 검증 결과를 쓰고, 본문의 ‘제안’이 실제 구현으로 확정됐을 때만 상태를 변경한다. 최종 minSdk/Compose/toolchain, coordinator 전략, blur padding, resource cap, quality threshold, 실기기 성능 목표의 달성 여부를 기록한다. 제품 범위가 바뀌면 예제·지원표·테스트를 함께 수정한다.
