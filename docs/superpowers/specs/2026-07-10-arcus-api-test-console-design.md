# Arcus API 테스트 콘솔 — 설계 문서

작성일: 2026-07-10

## 1. 개요 / 목적

런타임에 여러 개의 ArcusClient 풀 객체를 생성하고, 각 클라이언트로 Arcus의
Key-Value / Collection(List·Set·Map·B+Tree) / Attribute / Prefix Flush API를
버튼으로 호출해 응답을 즉시 확인하는 **개발자용 테스트 플레이그라운드** 웹 애플리케이션.

핵심 흐름:

1. 버튼(폼)으로 ArcusClient 풀 생성 — SASL 인증. 입력: id/password, ZooKeeper 주소,
   서비스 코드, 풀 크기, 프런트 캐시 설정.
2. 생성된 클라이언트 목록에서 하나를 선택 → 상세 페이지 진입.
3. 상세 페이지에서 각 API를 파라미터와 함께 호출 → 응답(성공/실패, 반환값, 소요시간)을
   응답 패널에서 확인.

## 2. 대상 / 비대상 (Non-goals)

- **대상**: 로컬 단일 사용자 개발·QA 테스트 도구.
- **비대상**:
  - 웹 자체의 로그인/인증/권한.
  - 클라이언트 목록의 영속화(앱 재시작 시 목록 소멸 — 인메모리).
  - 다중 사용자/세션 격리.
  - 운영 배포용 보안 하드닝.

## 3. 브레인스토밍에서 확정된 결정

| 항목 | 결정 |
|------|------|
| 프론트/백 구조 | Thymeleaf 페이지 렌더링 + JSON 실행 엔드포인트 + 최소 vanilla JS 응답 패널 (접근 A) |
| 화면 구성 | 목록 페이지 + 클라이언트 상세 페이지 |
| 클라이언트 관리 | 인메모리 `ConcurrentHashMap`, 로컬 단일 사용자, 인증/영속화 없음 |
| 값/타입 | 기본 String, API가 요구하는 곳만 숫자(long/int), byte[] bkey·eflag는 hex 문자열(선택) |
| API 범위 | 아래 카탈로그의 모든 op 포함. 구현은 카테고리 단계별(Key-Value 우선) |
| 프런트 캐시 | on/off + 켰을 때 maxElements·expireTime 노출(기본값 제공) |

## 4. 아키텍처

### 4.1 백엔드 패키지 (`com.jam2in.demo`)

```
client/
  ArcusClientConfig      // 생성 폼 바인딩 DTO
  ManagedArcusClient     // id, 설정(비밀번호 제외 노출용), ArcusClientPool, createdAt
  ArcusClientRegistry    // ConcurrentHashMap<id, ManagedArcusClient>: create/list/get/remove(shutdown)
operation/
  OperationResult        // 실행 결과 표준 DTO
  ParamSupport           // 숫자/hex 파싱 유틸(파싱 실패 시 명확한 메시지)
  KeyValueOperations
  ListOperations
  SetOperations
  MapOperations
  BTreeOperations
  AttributeOperations    // asyncGetAttr / asyncSetAttr / flush(prefix) 포함
web/
  ClientViewController    // Thymeleaf: 목록/상세 렌더링
  ClientController        // 생성/삭제
  KeyValueOpController
  CollectionOpController  // List/Set/Map
  BTreeOpController
  AttributeOpController   // attr + flush
```

파일이 한 책임에 집중되도록 op 서비스/컨트롤러를 카테고리별로 분리한다.
(op 개수가 ~50개이므로 단일 클래스에 몰지 않는다.)

### 4.2 프런트엔드

```
templates/
  clients.html        // 생성 폼 + 생성된 클라이언트 카드 목록
  client-detail.html  // 클라이언트 정보 + 카테고리 탭 + 각 op 폼 + 공용 응답 패널
static/js/
  arcus-console.js    // 폼 submit 가로채기 → fetch(JSON) → 응답 패널 렌더링
static/css/
  arcus-console.css   // 최소 스타일
```

- 페이지 구조/폼은 Thymeleaf가 서버 렌더링.
- 각 op 폼의 submit을 `arcus-console.js`가 가로채 `fetch`로 JSON 엔드포인트 호출,
  응답을 패널에 렌더링(전체 페이지 리로드 없음).

## 5. 클라이언트 생성 흐름

`ArcusClientConfig` 필드:

| 필드 | 타입 | 설명 |
|------|------|------|
| zkAddress | String | ZooKeeper 접속 문자열 (host:port[,host:port...]) |
| serviceCode | String | 서비스 코드 |
| username | String | SASL 사용자 |
| password | String | SASL 비밀번호 (표시/로그 제외) |
| poolSize | int | 풀 크기 (기본값 예: 4) |
| frontCacheEnabled | boolean | 프런트 캐시 사용 여부 |
| frontCacheMaxElements | int | 활성 시 최대 엘리먼트 수 (기본값 제공) |
| frontCacheExpireTime | int | 활성 시 만료(초) (기본값 제공) |

생성 로직:

1. `ConnectionFactoryBuilder cfb = new ConnectionFactoryBuilder();`
2. SASL 인증: PLAIN 메커니즘 + username/password 로 `AuthDescriptor` 구성 후
   `cfb.setAuthDescriptor(...)`.
3. 프런트 캐시 활성 시 `cfb.setMaxFrontCacheElements(maxElements)`(>0이면 활성),
   `cfb.setFrontCacheExpireTime(expireTime)`.
4. `ArcusClient.createArcusClientPool(zkAddress, serviceCode, cfb, poolSize)` 로 풀 생성.
5. 고유 id 부여(예: serviceCode + 순번) 후 registry에 저장.

> 정확한 SASL API 형태(`AuthDescriptor.typical` vs `new AuthDescriptor(new String[]{"PLAIN"}, new PlainCallbackHandler(...))`)와
> 프런트 캐시 세터 시그니처는 사용하는 arcus-java-client 버전 기준으로 구현 시 확정.

## 6. op 실행 모델

모든 op 실행의 공통 규칙:

1. `clientId`로 registry에서 풀 조회 (없으면 실패 결과 반환).
2. 폼 파라미터를 타입에 맞게 파싱 (숫자/hex 파싱 실패 시 실패 결과 반환).
3. 해당 async 메서드 호출 → `future.get(timeout, TimeUnit.MILLISECONDS)`.
   - timeout 기본값 제공, 폼에서 조정 가능.
4. 결과·예외·소요시간을 `OperationResult`로 래핑해 JSON 반환.

`OperationResult` 필드:

| 필드 | 설명 |
|------|------|
| operation | 호출한 op 이름 |
| success | 성공 여부 |
| value | 반환값을 문자열/JSON으로 직렬화 |
| resultType | 반환 타입 이름(예: `Boolean`, `Map<Long, Element<Object>>`) |
| error | 실패 시 메시지 |
| elapsedMs | 소요 시간(ms) |

컬렉션 반환값(Map/List/Set, `Element`, `CASValue`, `CollectionAttributes` 등)은
사람이 읽기 쉬운 문자열/JSON으로 직렬화해 표시한다.

## 7. API op 카탈로그

모든 op은 선택된 클라이언트 풀의 해당 메서드를 호출한다. (반환은 async future → get)

### Key-Value
`set`, `add`, `replace`, `prepend`, `append`, `asyncStoreBulk`, `asyncGet`,
`asyncGetBulk`, `asyncGets`, `asyncGetsBulk`, `asyncIncr`, `asyncDecr`,
`delete`, `touch`, `asyncGetAndTouch`

### List (Lop)
`asyncLopCreate`, `asyncLopInsert`, `asyncLopGet`, `asyncLopDelete`

### Set (Sop)
`asyncSopCreate`, `asyncSopInsert`, `asyncSopGet`, `asyncSopExist`, `asyncSopDelete`

### Map (Mop)
`asyncMopCreate`, `asyncMopInsert`, `asyncMopUpsert`, `asyncMopUpdate`, `asyncMopGet`, `asyncMopDelete`

### B+Tree (Bop)
`asyncBopCreate`, `asyncBopInsert`, `asyncBopUpsert`,
`asyncBopUpdate`, `asyncBopIncr`, `asyncBopDecr`, `asyncBopGet`, `asyncBopGetItemCount`,
`asyncBopGetBulk`, `asyncBopSortMergeGet`, `asyncBopFindPosition`, `asyncBopGetByPosition`,
`asyncBopFindPositionWithGet`, `asyncBopDelete`

### Attribute
`asyncGetAttr`, `asyncSetAttr`

### Prefix Flush
`flush(prefix)`

### 부가 기능
Front Cache — 클라이언트 생성 시 옵션으로 활성화(별도 op 아님). 활성 시
`asyncGet` 등에서 프런트 캐시 경유 동작을 확인.

각 op의 폼 파라미터(key, exptime, value, index/from/to, bkey/eflag, mkey, count,
withDelete, dropIfEmpty, order, position 등)는 카테고리 구현 단계에서 op별로 확정한다.
숫자 요구 필드는 long/int로 파싱, bkey/eflag의 byte[] 입력은 hex 문자열로 받는다.

## 8. 에러 / 엣지 처리

- 존재하지 않는 clientId → 실패 결과("client not found").
- 미연결/타임아웃 → future.get 타임아웃을 잡아 실패 결과 + 소요시간.
- 파라미터 파싱 실패(숫자/hex) → 호출 전에 실패 결과 + 어떤 필드인지 메시지.
- 컬렉션 op의 상태 코드(NOT_FOUND, ELEMENT_EXISTS 등)는 예외/상태를 그대로 메시지에 노출.
- 앱 종료 시 등록된 모든 풀 shutdown(선택적 정리).

## 9. 테스트 전략

- 단위 테스트: `ArcusClientRegistry`(create/get/remove, 중복 id, shutdown),
  `ParamSupport`(숫자·hex 파싱 성공/실패 케이스).
- 실제 Arcus 연동(op 실행)은 로컬 ZooKeeper + Arcus 서버가 필요하므로 자동 테스트 대신
  수동 검증으로 확인(스펙에 명시). 가능하면 op 서비스는 풀 의존을 주입받는 형태로 설계해
  향후 통합 테스트 여지를 남긴다.

## 10. 구현 단계 (계획 시 세분화)

1. **기반**: build.gradle에 arcus-java-client 추가(버전 확정), 깨진 stub 정리
   (`TestController`, 빈 `index.html`).
2. **클라이언트 라이프사이클**: `ArcusClientConfig`, `ManagedArcusClient`,
   `ArcusClientRegistry`, 목록/생성/삭제 컨트롤러 + `clients.html`.
3. **Key-Value 슬라이스**: `OperationResult`, `ParamSupport`, `KeyValueOperations`,
   `KeyValueOpController`, `client-detail.html`의 KV 탭 + `arcus-console.js` 응답 패널.
   → 여기서 "폼→fetch→응답 패널" 전체 패턴을 검증.
4. **컬렉션 확장**: List/Set/Map → B+Tree → Attribute/Flush 순으로 op 추가.
5. **정리**: 에러 메시지 다듬기, 프런트 캐시 확인 시나리오, 수동 검증 체크리스트.

## 11. 확인 필요 항목 (구현 시 확정됨)

- **의존성**: `com.github.naver:arcus-java-client:1.16.1` (JitPack). Maven Central은
  `com.navercorp.arcus` 1.13.2 / `com.jam2in.arcus` 1.14.1이 최신인데, `touch`는 1.15.0,
  `asyncGetAndTouch`(GAT)는 1.16.0에 추가되어 JitPack의 GitHub 릴리스 빌드를 사용.
- **SASL**: PLAIN은 `new AuthDescriptor(new String[]{"PLAIN"}, new PlainCallbackHandler(u, p))`,
  SCRAM-SHA-256은 `AuthDescriptor.scramSha256(u, p)`. UI에서 PLAIN(기본)/SCRAM/미사용 선택.
- **프런트 캐시**: `setMaxFrontCacheElements(int)`(>0 활성) + `setFrontCacheExpireTime(int)`.
- **호환성**: Spring Boot 4.0.7 / Java 26에서 컴파일·부팅·페이지 렌더링 확인.
- `asyncBopUpsertAndGetTrimmed`는 1.16.1에 실재함(javap 검증). 반환은
  `BTreeStoreAndGetFuture`이며 trimmed element는 `getElement()`로 함께 표시.
