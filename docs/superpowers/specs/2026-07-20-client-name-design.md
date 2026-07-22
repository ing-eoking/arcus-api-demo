# 클라이언트 이름 지정 기능 설계

작성일: 2026-07-20

## 목적

클라이언트 풀 생성 시 사용자가 **이름**을 직접 지정하게 한다. 이름이 곧 클라이언트
식별자(id)이며, 중복 이름은 막고, 구분하기 쉬운 **랜덤 이름 생성** 버튼을 제공한다.

## 결정 사항

- **이름 = 식별자(id)**: 입력한 이름이 URL(`/clients/{id}`)·맵 키·화면 표시에 그대로 쓰인다.
  기존 `serviceCode-순번` 자동 생성 방식은 폐기. (`serviceCode`는 Arcus 접속용으로 유지)
- **이름 필수**: 비우면 생성 오류.
- **랜덤 버튼**: 프론트에서 즉시 이름을 채움(서버 왕복 없음). 형식은 자유이되 구분이 쉬운
  `형용사-명사-짧은접미`(예: `brave-otter-a3`). 최종 중복 검증은 서버가 한다.

## 변경 사항

### 모델 — `ArcusClientConfig`
- `private String name;` 추가.

### 검증/중복 — `ArcusClientRegistry.create`
순서: **이름 검증 → 중복 검사 → 풀 생성**(비싼 연결 생성 전에 차단).
- 공백/누락 → `IllegalArgumentException("이름을 입력하세요")`
- 형식 → URL-safe 패턴 `[A-Za-z0-9._-]{1,64}` 아니면 오류(id가 URL 경로에 들어감)
- 중복 → `clients.containsKey(name)`이면 오류. 경합 방지로 `putIfAbsent` 재확인,
  실패 시 방금 만든 풀 shutdown 후 오류.
- `AtomicLong sequence` 제거, `id = name`.

### 컨트롤러 — `ClientController.create`
- `IllegalArgumentException`(검증/중복)은 클래스명 없이 **메시지만** flash로 노출.
  그 외 예외는 기존 포맷 유지.

### 프론트 — `clients.html` + 신규 `client-create.js`
- 생성 폼 맨 위에 **이름** 입력(required) + 옆에 **랜덤** 버튼(가로 정렬).
- `client-create.js`: 랜덤 버튼 클릭 시 랜덤 이름을 입력칸에 즉시 채움(수정 가능).
- 카드 표시는 `c.id`(=이름)이라 변경 불필요.

## 테스트 — 신규 `ArcusClientRegistryTest`
스텁 `ArcusPoolFactory`(`config -> null`) 주입:
- 정상 이름 → `id == 이름`, 풀 팩토리 1회 호출.
- 공백/형식오류 → 예외, 풀 팩토리 **미호출**.
- 같은 이름 2회 → 두 번째 예외.
