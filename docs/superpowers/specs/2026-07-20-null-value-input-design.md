# NULL 값 입력 기능 설계

작성일: 2026-07-20

## 배경 / 목적

Arcus API 데모 콘솔에서 사용자가 **의도적인 Java `null`** 을 API 인자로 전송할 수 있게 한다.
현재 파이프라인(폼 → `URLSearchParams` → `Map<String,String>` → `Params`)은 모든 값을 문자열로만
다루므로 필드 상태가 두 가지뿐이다:

- **미전송(absent)**: `raw.get(name) == null`
- **빈 문자열("")**: 필드는 왔지만 내용이 빈/공백

여기에 세 번째 상태인 **`NULL`** 을 추가해, 사용자가 null을 명시적으로 골라 보낼 수 있게 한다.
null을 고르면 Arcus 클라이언트가 null 인자를 어떻게 처리하는지(예: NPE, 무시, 에러 응답)를
데모에서 그대로 관찰할 수 있다.

### 핵심 요구사항

사용자가 UI에서 **빈 문자열("")** 과 **NULL** 을 구별해서 보낼 수 있어야 한다.
(폼의 텍스트 입력은 `name`이 있어 비워도 항상 `X=`로 전송되므로, 사용자 관점에서
"미입력 == 빈 문자열"이다. "미전송(absent)"은 사용자가 고르는 상태가 아니라
해당 폼에 아예 없는 필드를 서버의 `Params`가 볼 때의 상태일 뿐이다.)

| 상태 | UI 조작 | 전송 결과 | `Params`가 보는 값 |
|------|---------|-----------|--------------------|
| `NULL` | NULL 토글 ON | `X__null=true`, `X` 미전송 | 진짜 `null` |
| 빈 문자열 (= 미입력) | 토글 OFF + 빈 입력 | `X=""` | `""` |
| (absent) | 폼에 필드 자체가 없음 (사용자 선택 아님) | `X` 없음 | 기존 동작: 기본값 또는 `""` |

빈 문자열 전송은 이미 동작하므로 유지하고, NULL 토글은 그 위에 "" 와 구별되는 `null` 상태만 얹는다.

## 전송 메커니즘 — 컴패니언 파라미터 (A안)

null-가능 필드 `X`에 대해:

- UI에 `NULL` 토글(체크박스)을 추가한다.
- 토글 ON 시:
  - `X`의 입력 요소를 `disabled` 처리한다. (`disabled` 입력은 `FormData`에서 제외됨)
  - 시각적으로 흐리게 표시한다.
  - `X__null=true` 파라미터가 함께 전송된다.
- 토글 OFF 시: 기존과 동일하게 `X`가 그대로(빈 문자열 포함) 전송된다.

`arcus-console.js`는 이미 모든 `FormData` 엔트리를 verbatim으로 전송하므로, JS에는
"토글이 켜지면 짝이 되는 입력을 `disabled`로, 꺼지면 되돌린다"는 배선만 추가한다.

매직 센티널 문자열(B안, 예: `"__NULL__"`)은 실제 값과 충돌할 수 있어 배제한다
("값 그대로 전달"이 이 데모의 원칙). JSON 바디 전환(C안)은 전체 파이프라인을 갈아엎어야 해
과하다(YAGNI).

## 서버 파싱

### 3-상태 도입

- `OperationController`(폼 파라미터를 `Params`로 감싸는 지점)에서 raw map의 `*__null` 키를
  뽑아 `Set<String> nullFields`로 분리하고, 접미사를 제거한 실제 필드명 집합으로 만든다.
  이 companion 키들은 원본 map에서 제거한다.
- `Params`에 `Set<String> nullFields`를 주입하고 `boolean isNull(String name)`를 추가한다.

### 접근자 수정

- `reqRaw` / `reqKey` / `reqRawPresent` / `reqRawList`: `isNull(name)`이면 지금까지
  NPE 방지용으로 `""`(리스트는 빈 리스트)를 반환하던 것을 깨고 **진짜 `null`** 을 반환한다.
  (사용자가 명시적으로 NULL을 고른 경우에만)
- `ValueCodec.parse` / `parseOptional`(`value`): `isNull("value")`이면 required 여부와
  무관하게 `null`을 반환한다(required 예외보다 우선).
- `present(name)`: NULL 토글도 "명시적으로 지정함"으로 간주하여, 객체 빌드 게이트
  (`p.has(...)` / `p.present(...)`)가 의도대로 동작하도록 한다. (필드별 정확한 시맨틱은
  구현 계획에서 오퍼레이션별로 확정)

## NULL 토글 노출 규칙 ("null 못 넣는 타입 제외")

- **노출** — verbatim string/payload 계열(blank `""`·absent·null이 서로 다른 값):
  `key`, `mkey`, `prefix`, `keys` (모두 `reqRaw`/`reqKey`/`reqRawPresent`/`reqRawList`),
  그리고 `value` (value-builder 전용 처리).
- **제외**:
  - Java primitive로 읽는 필수 필드 — `reqInt` / `reqLong` 계열(`by`(incr/decr),
    touch의 `exptime`)처럼 `int`/`long`에 null이 불가능한 것.
  - 이미 "미전송(absent)/blank == null"로 동작하는 필드 — 토글이 중복이므로 제외.
    optional 숫자 필드(`expireTime`, `maxCount`, `default`, `initial`, `to`, `count` …),
    "(기본)/(변경 없음)" 옵션을 가진 enum/boolean select(`overflowAction`, `readable`),
    그리고 `optHex`가 blank/absent에서 이미 `null`을 반환하는 `eflag`·`filterValue`.

## 범위

`kv / set / list / map / btree / attr` 폼 전반. 각 폼별 토글 대상 필드는 구현 계획에서 폼 템플릿과
오퍼레이션 클래스를 하나씩 훑어 위 규칙대로 확정한다.

## 영향 파일 (예상)

- `src/main/resources/static/js/arcus-console.js` — NULL 토글 배선 (또는 공용 JS로 분리)
- `src/main/resources/templates/ops/*.html` — 대상 필드에 NULL 토글 마크업
- `src/main/resources/static/js/value-builder.js` — value 필드에 NULL 토글 통합
- `src/main/java/com/jam2in/demo/operation/Params.java` — `nullFields` / `isNull` / 접근자
- `src/main/java/com/jam2in/demo/web/OperationController.java` — `*__null` 분리 후 `Params` 생성
- `src/main/java/com/jam2in/demo/operation/ValueCodec.java` — value null 처리
- 관련 테스트: `ParamsTest`, `ValueCodecTest`, `ArcusParamsTest`

## 테스트 관점

- `Params`: 같은 필드에 대해 NULL / "" / absent 세 상태가 각각 `null` / `""` / 기본값으로 구분되는지.
- `reqKey`/`reqRaw`가 NULL 토글 시 `null`, 미전송 시 `""`를 반환하는지.
- `ValueCodec`: `value__null` 시 `null` 반환.
- primitive 필드에는 NULL이 개입하지 않는지(토글 미노출이므로 companion 키가 오지 않음).
