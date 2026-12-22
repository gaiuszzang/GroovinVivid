# 레퍼런스 분석

## 분석 기준과 한계

로컬 소스의 핵심 캡처·렌더링 파일과 아키텍처 문서를 읽었다. 두 프로젝트를 빌드하거나 데모를 실행하지 않았으며 upstream 성능 수치는 우리 구현의 성능 근거로 사용하지 않는다. 파일 링크는 현재 체크아웃 기준이다. 고정 커밋과 외부 자료는 [출처 문서](05-sources-and-decisions.md)에 정리했다.

**관찰**은 실제 소스·문서에서 확인한 내용, **제안**은 이를 바탕으로 우리 프로젝트에서 선택한 내용이다. 서로 구분해서 읽어야 한다.

## Cloudy에서 확인한 구조

| 관찰 | 근거 파일 | 설계에 주는 의미 |
| --- | --- | --- |
| `Sky`가 캡처 레이어, 원본 좌표, 캡처 상태와 갱신 드라이버를 보유한다 | [Sky.kt](../references/Cloudy/cloudy/src/commonMain/kotlin/com/skydoves/cloudy/Sky.kt) | 배경 공유 객체와 표면 상태를 분리해야 한다 |
| `sky`가 `GraphicsLayer.record`로 배경을 기록하고 `cloudy(sky)`가 이를 입력으로 사용한다 | [CloudyBackground.android.kt](../references/Cloudy/cloudy/src/androidMain/kotlin/com/skydoves/cloudy/CloudyBackground.android.kt) | 일반 content blur와 backdrop blur는 입력부터 다르다 |
| 캡처 도중 같은 Sky를 소비하는 자손 효과를 막는다. 코드 주석은 순환 RenderNode로 인한 문제를 설명한다 | [Sky.kt](../references/Cloudy/cloudy/src/commonMain/kotlin/com/skydoves/cloudy/Sky.kt), [회귀 테스트](../references/Cloudy/cloudy/src/androidDeviceTest/kotlin/com/skydoves/cloudy/BackdropCaptureCrashRegressionTest.kt) | 자기 캡처는 단순한 시각 오류를 넘어 안정성 문제다 |
| 스크롤 활동을 frame driver에 전달한다. 원본 기록·소비자 그리기 중 snapshot 갱신이 idle redraw loop를 만든 경험이 기록되어 있다 | [SkyFrameDriver.kt](../references/Cloudy/cloudy/src/commonMain/kotlin/com/skydoves/cloudy/SkyFrameDriver.kt), Sky.kt | 스크롤·레이어 속성 변화는 상위 draw 재실행만으로 처리된다고 가정하면 안 된다 |
| Android blur는 GPU / CPU / scrim tier로 나뉜다 | [BlurTier.android.kt](../references/Cloudy/cloudy/src/androidMain/kotlin/com/skydoves/cloudy/internal/BlurTier.android.kt) | 구형 기기의 대체 동작을 API 계약으로 드러내야 한다 |
| `liquidGlass`의 Android 33 이상 경로는 `RuntimeShader`를 layer content에 적용하며, blur는 별도 사용하도록 안내한다 | [LiquidGlass.android.kt](../references/Cloudy/cloudy/src/androidMain/kotlin/com/skydoves/cloudy/LiquidGlass.android.kt) | 이 modifier 하나가 자동으로 모든 뒤쪽 픽셀을 얻는다고 해석하면 안 된다 |

이 분석은 위 진입점의 동작에 한정한다. 현재 Cloudy 전체가 단순 blur modifier 하나로 구성됐다는 뜻은 아니다. 내부에는 별도의 효과·컴파일·백엔드 계층도 존재한다.

**채택할 원리:** 캡처 레이어 재사용, API 수준별 기능 분리, 명시적 dispose, draw 단계의 고빈도 값 읽기.

**우리 선택:** source 안에 effect를 넣고 캡처 중 숨기는 구조 대신, 처음부터 배경 슬롯과 overlay 슬롯을 분리한다. public API에서 lensCenter/lensSize를 받지 않고 layout에서 계산한다. CPU 경로와 범용 셰이더 DSL은 초기 제품에 넣지 않는다.

## Haze에서 확인한 구조

| 관찰 | 근거 파일 | 설계에 주는 의미 |
| --- | --- | --- |
| core와 blur/glass 효과가 나뉘고 style과 modifier별 renderer를 분리한다 | [architecture.md](../references/Haze/docs/architecture.md) | 설정값은 공유 가능하지만 mutable renderer 소유권은 표면별이어야 한다 |
| source node는 캡처 수요, 좌표, 레이어, pre-draw·snapshot 관찰과 수명주기를 관리한다 | [HazeSourceNode.kt](../references/Haze/haze/src/commonMain/kotlin/dev/chrisbanes/haze/HazeSourceNode.kt) | 캡처보다 갱신·해제·레이어 이동이 더 복잡할 수 있다 |
| `HazeInput`은 source/content/backdrop 등 입력 종류를 구분한다 | [HazeInput.kt](../references/Haze/haze/src/commonMain/kotlin/dev/chrisbanes/haze/HazeInput.kt) | 픽셀 입력의 범위를 계약으로 정의해야 한다 |
| Android glass는 retained layer와 composed RenderEffect graph를 사용하는 fused 경로가 있다 | [FusedGlassDelegate.kt](../references/Haze/haze-glass/src/androidMain/kotlin/dev/chrisbanes/haze/glass/FusedGlassDelegate.kt), [ADR-0003](../references/Haze/docs/adr/0003-use-one-android-fused-glass-renderer.md) | pass를 무조건 많이 분리하는 것이 유지보수·성능의 최선은 아니다 |
| blur의 입력 축소 정책에는 품질 조건과 hysteresis가 있다 | [ADR-0004](../references/Haze/docs/adr/0004-use-quality-gated-adaptive-input-scaling-for-blur.md) | 작은 렌즈의 굴절과 큰 흐림 표면을 같은 해상도로 처리할 필요는 없다 |

**채택할 원리:** 설정과 리소스 분리, 수요 기반 캡처, 입력 여백 계산, 프레임 단계별 무효화, 실기기 trace를 통한 렌더 경로 선택.

**우리 선택:** 여러 입력 종류, 임의 custom-effect factory, 다중 source 선택, merged-glass 컨테이너를 public API에 노출하지 않는다. 단일 Scene의 배경 하나를 모든 표면이 소비한다. 한 AAR 안의 내부 경계로 시작하고 실제 배포·플랫폼 필요가 생길 때 모듈을 분리한다.

## 추가 자료와 대안

| 자료 | 확인 범위 | 활용과 한계 |
| --- | --- | --- |
| [Android Graphics modifiers](https://developer.android.com/develop/ui/compose/graphics/draw/modifiers) | 공식 draw 순서 및 `GraphicsLayer.record/drawLayer` 예제 | 캡처·재생의 기본 수단. 자동 backdrop 기능을 제공하는 예제는 아니다 |
| [RuntimeShader](https://developer.android.com/reference/android/graphics/RuntimeShader), [AGSL 사용법](https://developer.android.com/develop/ui/views/graphics/agsl/using-agsl) | API와 child shader 입력 방식 | API 33 이상 굴절 백엔드의 근거. shader 자체로 sibling 배경을 읽을 수 없다 |
| [RenderEffect](https://developer.android.com/reference/android/graphics/RenderEffect) | blur·chain·runtime shader effect API | API 31 이상의 blur 경로. native blur radius와 수학적 sigma를 같은 값으로 단정하지 않는다 |
| [Kyant0/AndroidLiquidGlass README](https://github.com/Kyant0/AndroidLiquidGlass/blob/kmp/README.md) | README와 예제 컴포넌트 링크 | low-level 효과와 완성형 UI 컴포넌트를 나누는 제품 구성 참고. 내부 shader 구현은 이번 분석에서 검증하지 않았다 |
| [Dimezis/BlurView README](https://github.com/Dimezis/BlurView#readme) | target 기반 배경 blur, SurfaceView 제한, 경로별 kernel 차이 설명 | 캡처 대상 분리와 미지원 콘텐츠 문서화 참고. View 라이브러리의 동작을 Compose에서 보장하는 근거로 쓰지 않는다 |
| [RenderScript 이전 안내](https://developer.android.com/guide/topics/renderscript/migrate) | 공식 deprecation·대체 경로 안내 | 새 RenderScript 의존성을 추가하지 않는 판단의 근거 |

## 독립 구현 기준

기술 원리는 참조하되 API 이름만 바꾼 fork를 만들지 않는다. Scene의 두 슬롯, 단일 배경 계약, 출력 영역 자동 산정, 단순화한 광학 모델을 먼저 명세하고 그 명세로 구현한다. 원본 shader 문자열, 광학 상수 묶음, DSL, 테스트 golden을 복사하지 않는다. 시각 목표도 원본 스크린샷과 픽셀 일치가 아니라 우리 테스트 장면의 정렬·안정성·가독성이다.

두 로컬 저장소의 LICENSE는 Apache-2.0이다. 독립 작성이 기본이며, 코드·샘플을 가져오게 되면 해당 파일의 출처·커밋·수정 내역과 라이선스/NOTICE 의무를 검토해 기록한다. 현재 설계 작성 단계에서 레퍼런스 소스 수정이나 라이브러리 코드 복사는 하지 않았다.
