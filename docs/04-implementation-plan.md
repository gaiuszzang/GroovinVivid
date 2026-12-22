# 개발 인수인계와 검증 계획

## 개발 에이전트 시작 지침

먼저 [API 계약](02-product-api.md), [렌더링 설계](03-rendering-design.md)를 읽고 P0를 수행한다. 지금 workspace에는 reference checkout과 설계만 있으며 실행 가능한 우리 library·Gradle 프로젝트는 없다. 문서의 클래스 이름과 예제는 구현 제안이다. 분석 단계에서 확인하지 않은 성능 수치나 호환성을 완료 사실로 쓰지 않는다.

Cloudy/Haze는 source browsing용이다. composite build·submodule 의존성·배포 artifact에 포함하지 않는다. 참조 프로젝트의 AGENTS.md는 그 저장소를 수정할 때의 지침이며 우리 프로젝트에 해당 패키지명과 개발 도구 버전을 복사하라는 의미가 아니다.

## P0 — 렌더링 가능성 검증, API 고정 전

이 단계가 설계의 진행/수정 판단 기준이다. 실제 구현이 필요한 위험 검증이며 단순 mock test로 대체하지 않는다.

1. 최소 Android Compose 프로젝트를 만들고 Kotlin/AGP/Compose 조합을 공식 호환 자료로 확인해 version catalog에 고정한다. reference의 최신 버전을 그대로 쓰지 않는다. 선택한 Compose와 graphics API의 최소 SDK를 확인해 제안 minSdk 23을 확정·조정한다.
2. `background/overlay` 두 슬롯을 만들고 source record → 화면 replay → 표면별 ROI replay를 구현한다. 먼저 blur 없이 정렬을 확인한다.
3. 정적 checkerboard, LazyColumn fling, 자손 `graphicsLayer.translationY/alpha` animation, AsyncImage 교체를 각각 검증한다.
4. source/content 갱신과 표면 output 재계산을 연결한다. idle loop 없이 최신 픽셀이 유지되는 coordinator를 증명한다.
5. API 31 blur와 API 33 shader child 입력을 작은 spike로 연결해 ROI 밖 샘플과 chain 순서를 확인한다.
6. 결과를 `docs/spikes/P0-rendering.md`에 실제 버전·장치·trace·스크린샷 경로와 함께 기록한다. 실패한 갱신 방식도 이유를 짧게 남긴다.

**통과 조건:** 글자 선명, 배경 위치 정확, source/output 순환 없음, fling·layer-only animation 갱신 누락 없음, 변경이 없는 10초 구간에서 라이브러리가 지속 frame을 요청하지 않음. 프레임별 테스트 패턴/영상으로 입력과 결과가 같거나 최대 한 frame의 일정한 지연인지 측정한다. 누적되거나 불규칙한 지연은 실패다.

즉시 해결하지 못하면 자동 갱신·지원 transform·지원 SDK 계약을 문서에서 수정한다. P0 실패를 숨긴 채 나머지 API를 출시 수준으로 구현하지 않는다.

## P1 — Frosted 최소 기능

- `:vivid`, `:sample` 구성, Scene과 scope API 구현.
- 불변 material, 세 geometry, ROI expansion, native blur, tint fallback.
- 투명 배경, 일부 source 밖, zero size, offscreen skip, detach/reset 해제.
- fallback status와 debug 진단. draw 도중 사용자 callback 호출 금지.

**완료 조건:** API 30의 fallback, 31–32의 blur, 33 이상의 blur에서 같은 layout 계약을 지키고 label content에 효과가 들어가지 않는다. blur 강도는 density에 따라 dp 의미를 유지한다. native 경로 사이의 픽셀 일치는 요구하지 않는다.

## P2 — Liquid 최소 기능

- 독립 rounded-rectangle SDF, edge-local displacement, fixed light highlight.
- optional blur → optics chain, 표면별 RuntimeShader 소유.
- refraction 0, blur 0, highlight 0의 의미 검증.
- API 31–32의 reduced liquid와 shader 실패 fallback.
- 과한 굴절량·작은 geometry에서 padding과 normal 안정화.

**완료 조건:** 격자 배경에서 굴절이 실제로 나타나고 표면 밖은 원본과 같다. 텍스트·아이콘은 이동하지 않는다. 서로 다른 광학값의 두 표면을 번갈아 그려도 uniform이 섞이지 않는다. 굴절 최대 범위와 실제 ROI 여백이 일치한다.

## P3 — 수명주기·통합·문서

- lazy item 재사용, navigation detach/re-attach, Scene nested, inset·density·RTL·IME 변화.
- 잘못된 root와 미지원 transform 진단.
- semantics·click·focus 보존, 투명 Material 컨테이너 예제.
- unsupported capture content·대체 표면·실제 effect tier 문서화.

**완료 조건:** Scene/surface 제거 후 layer와 observer 수가 baseline으로 돌아온다. 화면 왕복을 반복해 메모리·구독 수가 계속 늘지 않는다. `enabled=false`에서 라이브러리가 효과용 작업을 중지한다.

## P4 — 성능 검증과 제한된 최적화

먼저 full-resolution baseline을 측정한다. 공유 source의 `Auto`와 `Offscreen`, ROI 크기, blur 강도, 표면 수를 각각 비교한다. `Balanced`를 추가하려면 시각 품질과 실제 frame 이득을 함께 제시한다. 여러 변수를 동시에 바꾼 뒤 원인을 단정하지 않는다.

| 장면 | 변화/목적 |
| --- | --- |
| 전체 화면 사진 + 하단 capsule 하나 | 기본 비용, 작은 ROI |
| LazyColumn + 고정 top/bottom bar | 스크롤 갱신과 캡처 공유 |
| 같은 배경의 1 / 4 / 9 표면 | 반복 rasterization, pass 증가 |
| 화면 대부분을 차지하는 glass panel | expanded layer·메모리 압력 |
| 서로 겹친 두 표면 | 원본 source 계약 및 overdraw |
| 정지 화면 10초 | 라이브러리 자체 지속 invalidation 검출 |
| surface drag / resize | 좌표만 변경될 때 source 재기록 비용 |
| 배경 alpha·translation animation | source recorder draw 없이 바뀌는 layer |

측정은 release에 가까운 profileable 빌드, 실기기 중급/상급 각각에서 한다. API 31/32와 33 이상 실제 백엔드를 최소한 한 번씩 측정한다. 에뮬레이터는 기능 검증에 사용하고 성능 보장 근거로 쓰지 않는다. GPU가 다른 장치의 결과를 합쳐 평균내지 않는다.

Macrobenchmark의 frame timing, 실제 frame deadline 초과, Perfetto의 UI/RenderThread/GPU 관련 구간, allocation·layer 크기를 보관한다. CPU frame timing을 GPU shader 시간으로 표현하지 않는다. `Vivid.SourceRecord`, `Vivid.PrepareROI`, `Vivid.DrawSurface` 등의 trace marker는 CPU 작업만 표시하며 native effect 내부 개별 GPU pass 시간을 나타내지 않는다.

각 후보는 워밍업 후 최소 10회 반복하는 것을 시작 기준으로 하되 표본 변동성이 크면 더 측정한다. 장치·OS·주사율·해상도·density·thermal·버전·iteration·집계 방식을 같이 기록한다. 60Hz의 16.67ms, 120Hz의 8.33ms는 전체 앱 frame 예산이지 library 단독 할당량이 아니다.

**잠정 출시 기준:** 동일 장면 no-effect baseline 대비 P95 frame duration 증가와 jank 비율을 보고해 예산을 확정한다. 첫 목표는 대표 중급 기기 60Hz의 기본 단일 표면 장면에서 P95 frame duration이 한 frame 예산 안에 들어오는 것이다. 이 목표는 아직 달성 결과가 아니며 9표면·전체화면까지 같은 보장을 뜻하지 않는다. 성능 기준을 못 맞추면 기능 제한 또는 quality 계약을 조정한다.

## 검증 행렬

| 종류 | 필수 사례 | 판정 |
| --- | --- | --- |
| 순수 계산 unit | source/surface offset, ROI intersection·padding, radius clamp, density, finite 입력 | 계산 기대값·경계 조건 |
| 픽셀/스크린샷 | 격자, 빨강/파랑 경계, 반투명 gradient, 밝고 어두운 배경 | 정렬·clip·halo·검정 fringe 확인 |
| 시계열 instrumentation | fling, layer-only animation, async image, resize, idle | 갱신 누락·지연·자체 루프 검출 |
| 기능 수준 | API 23 또는 확정 minSdk, 30, 31/32, 33, 최신 안정 API | capability 분기와 fallback reason |
| 자원 회귀 | attach/detach·lazy reuse·nested Scene 반복 | layer/observer 누수·다른 Scene 참조 없음 |
| 통합 | 클릭·focus·semantics, modifier padding, 불투명 background | 앱 기능 보존과 예제 정확성 |
| ABI/배포 | public API dump, 샘플 artifact resolve, 의존성 검사 | 공개 타입 누락·참조 repo 유입 없음 |

불변성 테스트 예:

1. 표면 밖 픽셀은 효과 없는 기준과 같아야 한다. AA 경계 1px는 별도 허용 오차로 취급한다.
2. 텍스트 위치와 글리프 모양은 material 전환 전후 같다.
3. 표면을 움직여도 배경의 체크무늬가 표면 내부 좌표에 고정돼 끌려오지 않는다.
4. radius 0 / refraction 0 / tint transparent / highlight 0 조합은 원본 배경 재생과 시각적으로 같다.
5. 서로 다른 surface 설정 순서를 바꿔도 각 표면의 광학 파라미터가 바뀌지 않는다.

GPU 간 golden의 완전 픽셀 일치를 강제하지 않는다. 장치/백엔드별 baseline, 경계·기하학 불변성, 적절한 허용 오차를 결합하고 처음에는 사람이 검토한 결과를 보관한다. upstream golden은 복사하지 않는다.

## 오픈소스 출시 준비

README의 실제 지원표와 fallback 예, 최소 Compose 버전, API 문서, sample, CHANGELOG, LICENSE, CONTRIBUTING, CI를 준비한다. 공개 artifact에 reference repo와 데모 미디어가 들어가지 않도록 검사한다. CI는 순수 계산/ABI와 지원 가능한 device 테스트를 분리한다. Maven groupId·서명·배포 계정은 실제 프로젝트 소유 정보를 받은 시점에 정하며 설계 단계에서 임의 계정으로 배포하지 않는다.

라이선스 선택은 배포 전 결정한다. Apache-2.0은 후보지만 로컬 레퍼런스가 같은 라이선스라는 이유만으로 우리 프로젝트의 라이선스가 자동 결정되지는 않는다.

## 후속 범위와 진입 조건

| 기능 | 다시 검토할 조건 |
| --- | --- |
| API 30 이하 CPU/GLES blur | 해당 기기 사용 요구가 있고 갱신 지연·전력·바이너리 크기 예산이 정해짐 |
| KMP | Android MVP 완료 후 Skia/RuntimeEffect·Compose 버전 호환을 별도 spike로 증명 |
| RGB dispersion / sharp depth input | 기본 liquid의 성능·halo 문제가 해결되고 다중 입력 비용 측정 완료 |
| 인접 표면의 liquid merge | 단일 geometry를 넘는 field 모델·group 좌표·hit target 계약 설계 |
| 물결·터치 반응 | reduced-motion과 invalidation 스케줄을 포함한 별도 사양 |
| 여러 source / native window backdrop | 선택·z-order·root·지원 API 의미가 정의되고 테스트 장면 존재 |
| rotation/scale | 올바른 matrix mapping, sampling padding, shader normal 변환 검증 |
