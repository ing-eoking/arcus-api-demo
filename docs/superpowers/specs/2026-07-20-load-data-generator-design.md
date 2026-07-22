# Arcus 부하 데이터 생성기 — 설계 문서

작성일: 2026-07-20

## 1. 개요 / 목적

Arcus API 테스트 콘솔에 **부하 데이터 자동 생성기**를 추가한다. 선택된 클라이언트 풀로
Key-Value / List / Set / Map / B+Tree 타입의 테스트 데이터를 대량(GB 규모)으로 적재한다.

기준 스펙(이미지):

| 타입 | 건수(키 수) | 컬렉션 원소 | 원소/값 크기 |
|------|-------------|-------------|--------------|
| Key-Value | 약 7,000 | — | ≤ 1KB |
| List | 약 7,000 | ≤ 200 | ≤ 1KB |
| Set | 약 7,000 | ≤ 200 | ≤ 1KB |
| Map | 약 7,000 | ≤ 200 | ≤ 1KB |
| B+Tree | 약 7,000 | ≤ 200 | ≤ 1KB |

- 전체 총 용량은 약 GB 규모.
- 시행용 데이터는 테스트 애플리케이션(Arcus Java Client 기반)이 자동 생성.

## 2. 확정된 결정 (브레인스토밍)

| 항목 | 결정 |
|------|------|
| 실행 모델 | **백그라운드 잡 + 진행률 폴링** (UI 논블로킹, 취소 지원) |
| 파라미터 | UI에서 타입별 건수·원소수·원소크기·키접두사 조정 가능, 기본값은 스펙(7000/200/1KB) |
| 동시성 | 클라이언트당 동시 1개 잡만 허용 |
| 적재 API | KV는 `asyncStoreBulk`, 컬렉션은 `async*PipedInsertBulk` |

## 3. 아키텍처

### 3.1 백엔드 (`com.jam2in.demo.loadgen`)

```
LoadGenRequest    // 요청 DTO: 타입별 활성/건수/원소수/원소크기 + keyPrefix/exptime/opTimeoutMs
LoadGenJob        // 잡 상태 스냅샷: jobId, status, 타입별 TypeProgress, 시작/종료시각, message, cancel 플래그
LoadGenJob.TypeProgress  // type, targetKeys, doneKeys, doneElements, errors
LoadGenService    // ExecutorService 단일 워커에서 잡 실행. ConcurrentHashMap<clientId, LoadGenJob>
PayloadFactory    // 지정 바이트 크기 값 생성(출력가능 문자, 크기 정확)
LoadGenController // REST 엔드포인트
```

`LoadGenService`는 기존 `ArcusClientRegistry`로 풀을 조회한다.

### 3.2 REST 엔드포인트 (`/api/clients/{clientId}/loadgen`)

| 메서드 | 경로 | 동작 |
|--------|------|------|
| POST | `/start` | `LoadGenRequest` 수신 → 잡 시작, jobId 반환. 이미 RUNNING이면 409 |
| GET | `/status` | 현재 잡 스냅샷(JSON) 반환. 없으면 `{status:"NONE"}` |
| POST | `/cancel` | 실행 중 잡 취소 요청 |

### 3.3 프런트엔드

```
templates/ops/loadgen.html   // 설정 패널(타입별 행 + 공통 옵션 + 예상용량 + Start/Cancel + 진행 영역)
static/js/loadgen.js         // 예상용량 계산, start POST, 1초 폴링, 진행바 렌더, cancel
client-detail.html           // "데이터 생성" 탭 추가 + loadgen.js include
```

- loadgen 폼은 `op-form` 클래스를 쓰지 않는다(arcus-console.js의 op 인터셉트 대상 제외).
- 탭 전환은 arcus-console.js의 범용 `.tab-button`/`.tab-panel` 로직으로 자동 처리.

## 4. 생성 로직

각 타입은 공통 값 페이로드(`PayloadFactory.of(sizeBytes)`)를 사용한다.

- **KV**: 키 목록을 batch(기본 500개)로 나눠 `asyncStoreBulk(StoreType.set, keys, exptime, value)`.
  진행: batch 성공 시 doneKeys += batch 크기, 실패는 status 맵에서 집계.
- **List**: 키마다 `asyncLopPipedInsertBulk(key, -1, values, attrsForCreate)`.
- **Set**: 키마다 `asyncSopPipedInsertBulk(key, values, attrsForCreate)`.
  Set 원소는 유일해야 하므로 `payload + ":" + 원소index`로 유일성 보장.
- **Map**: 키마다 `asyncMopPipedInsertBulk(key, {"f"+i: value}, attrsForCreate)`.
- **B+Tree**: 키마다 `asyncBopPipedInsertBulk(key, {(long)i: value}, attrsForCreate)`.

`attrsForCreate`: `new CollectionAttributes()`에 exptime, maxCount = max(원소수, 기본 4000) 설정.

원소수 > 500(piped insert 한계)이면 500 단위로 나눠 여러 번 호출한다.

### 동시성 / 진행 관리

- 타입별로 키를 순회하며 async future를 발사, **최대 in-flight window(기본 32)** 유지.
  window 초과 시 가장 오래된 future를 `get(opTimeoutMs)`로 회수하고 진행 갱신.
- 잡의 `cancel` 플래그가 서면 남은 발사를 멈추고 in-flight를 드레인 후 CANCELLED 종료.
- 예외/타임아웃은 해당 타입 errors 증가 후 계속 진행(중단하지 않음), message에 마지막 에러 기록.

## 5. 잡 상태 모델

`status`: `RUNNING` | `COMPLETED` | `CANCELLED` | `FAILED` | (`status`=`NONE`은 잡 없음).

`TypeProgress` 필드: `type`, `targetKeys`, `doneKeys`, `doneElements`, `errors`.
전체: `jobId`, `status`, `message`, `startedAt`, `finishedAt`, `types[]`.

## 6. 에러 / 엣지 처리

- 존재하지 않는 clientId → start 시 404/실패 응답.
- 이미 RUNNING → start 409.
- 개별 적재 실패(NOT_FOUND, OVERFLOWED 등) → errors 집계, 잡은 계속.
- 앱 종료 시 executor shutdown.

## 7. 테스트 전략

- 단위 테스트: `PayloadFactory`(크기 정확성), `LoadGenRequest` 검증(음수/0 처리),
  `LoadGenJob` 진행 집계.
- 실제 적재는 로컬 ZooKeeper+Arcus 필요 → 수동 검증(스펙 명시). 서비스는 풀 주입 형태로
  설계해 향후 통합 테스트 여지를 남긴다.

## 8. 구현 단계

1. `PayloadFactory`, `LoadGenRequest`, `LoadGenJob`.
2. `LoadGenService`(타입별 생성 로직 + 동시성/진행/취소).
3. `LoadGenController`.
4. `ops/loadgen.html` + `loadgen.js` + client-detail 탭/스크립트.
5. 단위 테스트 + 컴파일/부팅 확인.
