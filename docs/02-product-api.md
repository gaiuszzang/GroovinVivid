# 제품 범위와 공개 API 제안

## 기능의 의미

‘자신이 차지하는 영역’은 layout이 정한 표면의 로컬 사각형과 `geometry`의 교집합이다. 블러 계산에 주변 픽셀이 필요하므로 **입력은 영역보다 넓게 읽되 최종 출력만 영역 안에 그린다.** 터치 영역, layout 크기, sibling의 원래 배경은 바꾸지 않는다.

‘뒤’는 같은 Scene의 `background` 슬롯에 그려진 픽셀이다. 화면에 보이는 모든 z-order 하위 콘텐츠를 자동 수집한다는 뜻은 아니다. 효과 표면과 그 안의 텍스트·아이콘, overlay의 일반 sibling은 입력에 포함하지 않는다.

‘리퀴드’는 둥근 표면의 두께·가장자리 곡률을 근사한 배경 굴절, 밝은 rim, 방향성 하이라이트를 뜻한다. 선택적으로 blur를 함께 적용한다. 물리적 유체, 파동 PDE, 인접 표면의 융합은 첫 버전의 범위가 아니다.

## 권장 사용 예

아래는 API 설계 예시다. 모든 함수·타입은 새로 구현해야 한다.

```kotlin
VividScene(
    modifier = Modifier.fillMaxSize(),
    background = {
        // 배경이 투명하면 배경 밖 window 픽셀은 캡처하지 않는다.
        Box(Modifier.fillMaxSize().background(Color.White)) {
            PhotoFeed()
        }
    },
    overlay = {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
                .vividSurface(
                    material = VividMaterial.frosted(blurRadius = 20.dp),
                    geometry = SurfaceGeometry.rounded(24.dp),
                )
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Text("원래대로 선명한 콘텐츠")
        }
    },
)
```

`overlay`는 `VividOverlayScope` receiver이며 `BoxScope`의 배치 기능과 scope 한정 `Modifier.vividSurface`를 제공한다. 따라서 기본 API는 사용자가 별도 state를 연결하지 않아도 올바른 source를 선택한다. scope 밖 modifier 호출은 제공하지 않는다. scope를 외부로 저장하거나 다른 root에서 재사용하는 것은 지원하지 않는다.

```kotlin
// 같은 Scene 안에서 material만 바꾸면 입력 및 영역 계약은 같다.
Modifier.vividSurface(
    material = VividMaterial.liquid(
        blurRadius = 8.dp,
        refractionDistance = 6.dp,
        edgeWidth = 12.dp,
        highlight = 0.35f,
    ),
    geometry = SurfaceGeometry.capsule,
)
```

공개 blurRadius는 ‘native blur에 전달할 dp 기반 강도’다. backend 경로 간 동일한 sigma나 픽셀 일치는 약속하지 않는다. 샘플의 값은 초기 튜닝 시작값이며 최종 preset은 시각 검증 후 정한다.

## 공개 표면 최소화

| API | 역할 |
| --- | --- |
| `VividScene` | 배경 슬롯 먼저, overlay 슬롯 나중에 배치·그리기. 배경 공유 리소스 소유 |
| `VividOverlayScope` | 같은 Scene에 대한 표면 적용 및 Box 배치 제공 |
| `Modifier.vividSurface(material, geometry, enabled, onStatusChanged)` | 측정된 영역 뒤에 효과를 그리고 원래 content를 그림 |
| `VividMaterial.frosted(...)` | blur radius, tint |
| `VividMaterial.liquid(...)` | blur radius, tint, 굴절 거리, 가장자리 폭, 하이라이트 |
| `SurfaceGeometry` | `rectangle`, `rounded(radius)`, `capsule`. clip과 광학 계산의 단일 기준 |
| `VividQuality` | Scene의 `Full` / `Balanced`. 기본 `Full`, 자동 기기 추정은 초기 제외 |
| `VividRenderStatus` | 실제 경로와 대체 이유를 전이 시 알림 |

일반 Compose `Shape`는 초기 광학 API로 받지 않는다. arbitrary path에서 정확한 normal·distance를 얻는 문제를 숨기지 않기 위해서다. 향후 mask 기반 geometry를 추가하더라도 기존 타입을 변경하지 않는다.

설정 객체는 불변이며 값 비교가 가능해야 한다. 공개 data class의 생성자·copy를 무분별하게 확장하면 ABI가 바뀔 수 있으므로 비공개 생성자와 factory 방식, 명시적인 ABI 검사를 우선 검토한다. `@Immutable`은 실제 불변성이 충족될 때만 사용한다. GPU layer와 shader는 공개하지 않는다.

## Modifier 순서와 콘텐츠

`padding(outer).vividSurface(...).padding(inner)`이면 outer padding은 효과 밖, inner padding은 효과 안이다. 개발 샘플은 이 순서를 고정해서 설명한다. 뒤에 붙인 불투명 `background` 또는 기본 불투명 Material Surface가 효과를 덮을 수 있으므로 투명 컨테이너 예제를 제공한다.

`vividSurface`는 자기의 후속 content에 renderEffect를 걸지 않는다. 배경 효과를 위한 내부 layer만 필터링하고 content를 별도로 그린다. geometry는 배경 효과의 clip을 결정한다. 자식의 overflow clipping이나 클릭 모양은 사용자가 `.clip(...)`/상호작용 modifier로 선택한다. modifier는 자체적으로 click·semantics·focus·최소 터치 크기를 만들지 않는다.

## 지원 표와 실패 동작

| 조건 | Frosted | Liquid |
| --- | --- | --- |
| API 33+, HW canvas, 지원 geometry | native blur | blur + AGSL 굴절 + rim |
| API 31–32, HW canvas | native blur | blur + tint + 단순 rim. 굴절 없음 |
| API 23–30 또는 SW canvas | tint 기반 대체 | tint + 단순 rim. blur·굴절 없음 |
| shader 컴파일/생성 실패 | 영향 없는 blur 경로 유지 | 가능한 blur + tint + rim으로 대체 |
| source 없음/첫 프레임/다른 root | tint 기반 대체, 진단 상태 | 동일 |
| source 일부 밖 | 교차 영역 캡처, 바깥은 명시적 투명 입력 | 동일. 검은색 padding 금지 |
| 표면 크기 0, 완전히 화면 밖 | 효과 작업 생략 | 동일 |
| `enabled = false` | 원래 content만 그림 | 동일 |

상태 모델은 `FullBlur`, `FullLiquid`, `ReducedLiquid`, `Fallback`, `Disabled`, `NotVisible` 등의 의미와 reason을 표현하되 enum/sealed 구현 형태는 ABI 검토에서 확정한다. 원인에는 `UnsupportedApi`, `SoftwareCanvas`, `SourceUnavailable`, `ShaderFailure`, `UnsupportedTransform`, `ResourceLimit`을 구분한다. callback은 렌더링 도중 동기 실행하지 않으며 같은 상태를 매 프레임 발행하지 않는다.

## 명시적 경계

- 여러 표면이 겹쳐도 둘 다 원본 배경을 샘플링한다. 앞 표면이 뒤 표면의 굴절 결과를 다시 굴절시키지 않는다. 마지막 compositing은 일반 Compose 그리기 순서를 따른다.
- 중첩 Scene은 가장 가까운 overlay scope의 배경을 사용한다. 부모 Scene의 레이어를 child source로 자동 연결하지 않는다. source 안에 다른 Scene은 둘 수 있지만 같은 Scene 핸들의 역참조는 금지한다.
- Dialog/Popup는 새 root이므로 그 안에 별도 Scene을 둔다. 원래 화면을 자동으로 배경 입력으로 쓰지 않는다.
- MVP는 같은 root의 평행이동 및 density·insets·scroll을 지원한다. rotation/scale/perspective는 좌표 변환 검증 전까지 미지원 상태로 대체한다. position 차이만으로 지원된다고 주장하지 않는다.
- SurfaceView 기반 영상·카메라·지도, secure surface, 별도 window는 초기 입력 지원 대상이 아니다. AndroidView·TextureView는 자동 지원을 약속하지 않고 별도 호환성 장면으로 조사한다.
- 첫 버전의 색 공간 목표는 SDR sRGB. HDR·wide gamut에 대한 일치 보장은 후속 검증 범위다.

## 접근성과 사용자 제어

Scene 옵션으로 `effectsEnabled`와 `motionEnabled`를 제공한다. 효과 off 시 content는 그대로 남고 제품이 정한 읽기 쉬운 fallback 표면을 쓸 수 있다. 전역 off는 개별 enabled보다 우선한다. 초기 버전에는 시간 기반 물결이나 센서 사용을 넣지 않으므로 상시 animation clock도 필요하지 않다.

tint만으로 모든 배경에서 대비를 보장할 수 없다. 샘플은 밝고 어두운 복잡한 배경에서 텍스트를 확인하고 앱이 불투명 대체 표면을 선택하는 예를 제공한다. 시스템에 일관된 ‘투명도 감소’ 설정이 있다고 가정하지 않는다.
