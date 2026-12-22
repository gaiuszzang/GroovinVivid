# Vivid Compose 효과 라이브러리 설계

작성일: 2026-12-19. 상태: **분석 및 구현 제안, 구현·성능 검증 전**.

목표는 컴포넌트가 차지하는 영역 안에서 배경만 블러 또는 리퀴드 글라스로 처리하는 Compose Multiplatform(Android · iOS · Desktop · Wasm) 오픈소스 라이브러리다. 패키지는 `io.groovin.vivid`. **KMP 관련 결정은 [06-kmp-architecture.md](06-kmp-architecture.md)가 01–05보다 우선한다.** 개발은 별도 에이전트가 담당한다. 이 문서에 있는 Kotlin과 셰이더 의사 코드는 계약을 설명하기 위한 것이며 컴파일되는 구현물이 아니다.

## 읽는 순서

1. [레퍼런스 분석](01-reference-analysis.md): 실제로 확인한 구조, 근거 파일, 재사용할 원리와 채택하지 않을 구조.
2. [제품 범위와 공개 API](02-product-api.md): 사용자 경험, 적용 예, 중첩·좌표·호환성 계약.
3. [렌더링 설계](03-rendering-design.md): 캡처, ROI, 블러, 광학 모델, 갱신·캐시·리소스 소유권.
4. [개발 인수인계와 검증](04-implementation-plan.md): 먼저 검증할 기술 위험, 구현 순서, 완료 조건.
5. [기술 자료와 결정 기록](05-sources-and-decisions.md): 외부 원문, 로컬 분석 버전, 주요 선택의 이유.
6. [KMP 아키텍처](06-kmp-architecture.md): 4개 타깃 source set, expect/actual 경계, 플랫폼별 지원표, 수정된 P0–P4.
7. [호스트 지정 없는 backdrop](07-hostless-backdrop.md): 공식 Android backdrop + Skia backdrop filter 조사와 Desktop spike 결과. Scene/source 모델을 대체하는 근거.
8. [공개 API와 렌더링 구조](08-api-architecture.md): **현재 확정 설계.** 기본은 호스트 없음, skiko에서 부모 alpha가 필요할 때만 선택형 source. 02·06의 Scene 모델을 대체한다.

## 결정 요약

| 항목 | 제안 |
| --- | --- |
| 첫 지원 대상 | KMP: Android, iOS, Desktop(JVM), Web(wasmJs) — [06](06-kmp-architecture.md) |
| 패키지 | `io.groovin.vivid` |
| 최소 SDK | 24 (Compose Multiplatform 1.13 요구사항) |
| 실제 배경 블러 | API 31 이상 `RenderEffect` |
| 실제 굴절 | Android API 33+ `RuntimeShader`(AGSL), iOS/Desktop/Web은 Skia `RuntimeEffect`(SkSL). shader 문자열 공통 |
| Android API 24–30 | 명시적인 tint 기반 대체 표면. 실시간 CPU 블러는 제외 |
| 기본 입력 | 표면보다 먼저 그려진 픽셀 (Android 공식 backdrop / Skia backdrop filter) |
| 효과 영역 | 표면의 측정 크기 + 표면 모양. 출력은 표면 안으로 제한 |
| 컴포넌트 내용 | 텍스트·아이콘은 블러와 굴절을 적용하지 않고 마지막에 그림 |
| API 형태 | 표면 modifier 하나 (기본 호스트 없음) + 선택형 source — [08](08-api-architecture.md). 이름은 미정 |
| 기본 리퀴드 | 가장자리 곡률에 따른 굴절 + 하이라이트 + 선택적 블러 |
| 초기 제외 | 임의 윈도우 캡처, 여러 source 합성, 글라스 간 자동 융합, 유체 시뮬레이션 |

이 범위는 분석팀의 권장안이다. Android 하위 버전의 실제 블러, 표면 융합까지 제품 필수 조건으로 바뀌면 별도 설계 결정이 필요하다(KMP는 06에서 이미 결정함). 기본 기능을 구현하면서 조용히 지원 범위를 확대하지 않는다.

## 우리가 제공할 가치

사용자가 렌즈 좌표를 계산하지 않아도 자기 크기에 맞는 효과를 얻도록 한다. 하나의 배경 캡처를 여러 표면이 사용하되, 표면별 광학 설정과 리소스는 분리한다. 동일한 배경이 모든 표면의 기준이므로 효과 순서에 따른 재귀 캡처를 피하고, 실제 제공 중인 효과 수준을 조회할 수 있게 한다.

이는 Cloudy/Haze보다 빠르거나 우수하다는 결론이 아니다. 차별화하려는 **API 및 지원 범위 선택**이며 성능과 시각 품질은 개발 단계에서 측정해야 한다.
