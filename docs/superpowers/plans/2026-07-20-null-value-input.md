# NULL 값 입력 기능 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 데모 콘솔의 payload/key 필드에서 사용자가 빈 문자열("")·미전송과 구별되는 진짜 Java `null`을 골라 Arcus API 인자로 전송할 수 있게 한다.

**Architecture:** 컴패니언 파라미터 방식. null-가능 필드 `X`는 UI의 "NULL" 체크박스를 켜면 `X` 입력이 `disabled`(폼 전송 제외)되고 `X__null=true`가 함께 전송된다. 서버는 `Params.fromForm`에서 `*__null` 키를 `nullFields` 집합으로 분리하고, verbatim 접근자(`reqRaw`/`reqKey`/`reqRawPresent`/`reqRawList`)와 `ValueCodec`이 `isNull(name)`일 때 `null`을 반환한다.

**Tech Stack:** Spring Boot(REST), Thymeleaf, Vanilla JS, JUnit 5, Gradle(Java 26), arcus-java-client.

## Global Constraints

- Java toolchain: languageVersion 26 (`build.gradle`).
- 테스트 실행: `./gradlew test --tests "<FQCN>"` (프로젝트 루트에서).
- "값 그대로 전달" 원칙 유지: 기존의 빈 문자열("")/공백/verbatim 동작을 절대 깨지 않는다. NULL은 세 번째 상태로만 추가한다.
- null-가능 필드 화이트리스트(이 값만 NULL 토글 노출): **`key`, `mkey`, `prefix`, `keys`** (verbatim string 계열) + **`value`**(value-builder 전용 처리). 그 외(숫자/enum/optional 필드)는 blank·absent로 이미 "미지정"을 표현하므로 제외.
- 기존 `new Params(Map)` 생성자 시그니처는 유지(다수 테스트가 사용). null 지원은 오버로드/정적 팩토리로 추가.

---

### Task 1: `Params` 3-상태 코어 + 컨트롤러 배선

null 플래그를 표현하는 상태(`nullFields` / `isNull` / `present` 갱신)와, 폼 맵에서 `*__null` companion을 분리하는 정적 팩토리 `fromForm`을 만들고 컨트롤러가 이를 쓰게 한다.

**Files:**
- Modify: `src/main/java/com/jam2in/demo/operation/Params.java`
- Modify: `src/main/java/com/jam2in/demo/web/OperationController.java:63`
- Test: `src/test/java/com/jam2in/demo/operation/ParamsTest.java`

**Interfaces:**
- Produces:
  - `Params(Map<String,String> raw)` — 기존 시그니처 유지, `nullFields`는 빈 집합.
  - `Params(Map<String,String> raw, Set<String> nullFields)` — 신규 오버로드.
  - `static Params fromForm(Map<String,String> form)` — `form`에서 `"<name>__null"` 키(값 무관, 존재만으로 true 취급)를 뽑아 `nullFields = {<name>...}`로, 나머지 엔트리를 raw로 하는 `Params` 반환.
  - `boolean isNull(String name)` — `nullFields.contains(name)`.
  - `boolean present(String name)` — 기존 조건 `OR isNull(name)`.

- [ ] **Step 1: Write the failing test**

`ParamsTest.java`에 추가:

```java
    @Test
    void fromFormSplitsNullCompanionKeys() {
        Params p = Params.fromForm(new java.util.HashMap<>(Map.of(
                "key__null", "true", "value", "v")));
        assertTrue(p.isNull("key"));
        assertFalse(p.isNull("value"));
        // companion 키는 raw에서 제거되어 일반 필드로 노출되지 않는다
        assertFalse(p.isNull("key__null"));
        assertEquals("v", p.reqRaw("value"));
    }

    @Test
    void isNullFieldCountsAsPresent() {
        Params p = new Params(Map.of(), java.util.Set.of("key"));
        assertTrue(p.present("key"));
        assertTrue(p.isNull("key"));
        // 일반 absent 필드는 여전히 present=false
        assertFalse(p.present("mkey"));
    }
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.jam2in.demo.operation.ParamsTest"`
Expected: FAIL — `fromForm` / `isNull` / `Params(Map, Set)` 미정의로 컴파일 에러.

- [ ] **Step 3: Write minimal implementation**

`Params.java` 상단 import 추가:

```java
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
```

필드/생성자/메서드 교체:

```java
    private final Map<String, String> raw;
    private final Set<String> nullFields;

    public Params(Map<String, String> raw) {
        this(raw, Set.of());
    }

    public Params(Map<String, String> raw, Set<String> nullFields) {
        this.raw = raw;
        this.nullFields = nullFields;
    }

    /**
     * Splits companion "<name>__null" keys out of the submitted form: their mere
     * presence marks <name> as an explicit NULL, distinct from blank ("") or absent.
     * The companion keys are removed from the raw map so they never surface as fields.
     */
    public static Params fromForm(Map<String, String> form) {
        Map<String, String> raw = new HashMap<>();
        Set<String> nullFields = new HashSet<>();
        for (Map.Entry<String, String> e : form.entrySet()) {
            String name = e.getKey();
            if (name.endsWith("__null")) {
                nullFields.add(name.substring(0, name.length() - "__null".length()));
            } else {
                raw.put(name, e.getValue());
            }
        }
        return new Params(raw, nullFields);
    }

    /** True when the user explicitly marked this field as NULL via its companion toggle. */
    public boolean isNull(String name) {
        return nullFields.contains(name);
    }
```

`present` 교체:

```java
    public boolean present(String name) {
        return raw.get(name) != null || isNull(name);
    }
```

`OperationController.java:63` 교체:

```java
        Params params = Params.fromForm(form);
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.jam2in.demo.operation.ParamsTest"`
Expected: PASS (기존 테스트 포함 전부 통과).

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/jam2in/demo/operation/Params.java \
        src/main/java/com/jam2in/demo/web/OperationController.java \
        src/test/java/com/jam2in/demo/operation/ParamsTest.java
git commit -m "feat: add NULL companion-field parsing to Params (3-state)"
```

---

### Task 2: verbatim 접근자에 null 반환 추가

`isNull(name)`일 때 key/payload 계열 접근자가 `""` 대신 진짜 `null`을 반환하도록 한다.

**Files:**
- Modify: `src/main/java/com/jam2in/demo/operation/Params.java`
- Test: `src/test/java/com/jam2in/demo/operation/ParamsTest.java`

**Interfaces:**
- Consumes: Task 1의 `isNull(String)`.
- Produces (동작 변경): `reqRaw`, `reqKey`, `reqRawPresent`, `reqRawList`가 `isNull(name)`이면 각각 `null` 반환(단, `""`/absent 기존 동작은 유지).

- [ ] **Step 1: Write the failing test**

`ParamsTest.java`에 추가:

```java
    @Test
    void reqRawReturnsNullOnlyWhenExplicitlyNull() {
        assertNull(new Params(Map.of(), java.util.Set.of("value")).reqRaw("value"));
        // 빈 문자열은 여전히 "" (null 아님)
        assertEquals("", params(Map.of("value", "")).reqRaw("value"));
        // absent는 여전히 "" (기존 verbatim 규약)
        assertEquals("", params(Map.of()).reqRaw("value"));
    }

    @Test
    void reqKeyReturnsNullWhenExplicitlyNull() {
        assertNull(new Params(Map.of(), java.util.Set.of("key")).reqKey("key"));
    }

    @Test
    void reqRawPresentReturnsNullWhenExplicitlyNull() {
        assertNull(new Params(Map.of(), java.util.Set.of("prefix")).reqRawPresent("prefix"));
    }

    @Test
    void reqRawListReturnsNullWhenExplicitlyNull() {
        assertNull(new Params(Map.of(), java.util.Set.of("keys")).reqRawList("keys"));
        // absent는 여전히 빈 리스트
        assertEquals(List.of(), params(Map.of()).reqRawList("keys"));
    }
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.jam2in.demo.operation.ParamsTest"`
Expected: FAIL — 접근자들이 `""`/`List.of()`를 반환하여 `assertNull` 실패.

- [ ] **Step 3: Write minimal implementation**

`Params.java` — 각 메서드 첫 줄에 null 게이트 추가:

```java
    public String reqRaw(String name) {
        if (isNull(name)) {
            return null;
        }
        String v = raw.get(name);
        return v == null ? "" : v;
    }
```

```java
    public String reqRawPresent(String name) {
        if (isNull(name)) {
            return null;
        }
        if (!present(name)) {
            throw new ParamException("required parameter missing: '" + name + "'");
        }
        return raw.get(name);
    }
```

```java
    public List<String> reqRawList(String name) {
        if (isNull(name)) {
            return null;
        }
        String v = raw.get(name);
        if (v == null) {
            return List.of();
        }
        return List.of(v.split(",", -1));
    }
```

(`reqKey`는 `reqRaw`에 위임하므로 자동으로 null을 반환한다 — 추가 수정 불필요.)

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.jam2in.demo.operation.ParamsTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/jam2in/demo/operation/Params.java \
        src/test/java/com/jam2in/demo/operation/ParamsTest.java
git commit -m "feat: return real null from verbatim Params accessors when field is NULL-flagged"
```

---

### Task 3: `ValueCodec`의 value NULL 처리

`value__null` 플래그 시 `parse`/`parseOptional`이 (required 여부와 무관하게) `null`을 반환하도록 한다.

**Files:**
- Modify: `src/main/java/com/jam2in/demo/operation/ValueCodec.java:36-46`
- Test: `src/test/java/com/jam2in/demo/operation/ValueCodecTest.java`

**Interfaces:**
- Consumes: Task 1의 `Params.isNull("value")`.
- Produces (동작 변경): `parse(p)`·`parseOptional(p)`는 `p.isNull("value")`이면 `null` 반환(required 예외보다 우선).

- [ ] **Step 1: Write the failing test**

`ValueCodecTest.java`에 추가:

```java
    @Test
    void returnsNullWhenValueExplicitlyNull() {
        // required parse도 NULL 플래그면 예외 없이 null
        assertNull(codec.parse(new Params(Map.of("valueType", "STRING"), java.util.Set.of("value"))));
        assertNull(codec.parseOptional(new Params(Map.of(), java.util.Set.of("value"))));
    }
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.jam2in.demo.operation.ValueCodecTest"`
Expected: FAIL — required `parse`가 `ParamException`을 던짐.

- [ ] **Step 3: Write minimal implementation**

`ValueCodec.java`의 `parse(Params p, boolean required)` 첫 줄에 게이트 추가:

```java
    private Object parse(Params p, boolean required) {
        if (p.isNull("value")) {
            return null;
        }
        if (!p.present("value")) {
            if (required) {
                throw new ParamException("required parameter missing: 'value'");
            }
            return null;
        }
        return convert(p.optString("valueType", "STRING").toUpperCase(), p.reqRaw("value"));
    }
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.jam2in.demo.operation.ValueCodecTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/jam2in/demo/operation/ValueCodec.java \
        src/test/java/com/jam2in/demo/operation/ValueCodecTest.java
git commit -m "feat: ValueCodec returns null when value is NULL-flagged"
```

---

### Task 4: 프론트 NULL 토글 모듈 (일반 필드)

이름이 화이트리스트(`key`/`mkey`/`prefix`/`keys`)인 폼 입력마다 "NULL" 체크박스를 자동 부착한다. 체크 시 입력을 `disabled`(→ 전송 제외)하고 companion `<name>__null`이 전송된다.

**Files:**
- Create: `src/main/resources/static/js/null-toggle.js`
- Modify: `src/main/resources/templates/client-detail.html:69` (스크립트 포함)
- Modify: `src/main/resources/static/css/arcus-console.css` (토글 스타일)

**Interfaces:**
- Produces (DOM 규약): 화이트리스트 입력마다 형제로 `<input type="checkbox" class="null-toggle" name="<field>__null" value="true">`가 추가됨. 체크 시 대상 입력에 `disabled` 및 `null-disabled` 클래스 부여.

- [ ] **Step 1: Create `null-toggle.js`**

```javascript
/*
 * NULL toggle for verbatim string fields (key / mkey / prefix / keys).
 * Checking the box disables the field (excluding it from the form submission)
 * and submits a companion "<name>__null=true" so the server sends a real null,
 * distinct from an empty string or an absent field.
 */
const NULL_TOGGLE_NAMES = new Set(['key', 'mkey', 'prefix', 'keys']);

document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('form.op-form [name]').forEach(field => {
        if (field.type === 'hidden' || field.type === 'checkbox') return;
        if (!NULL_TOGGLE_NAMES.has(field.name)) return;
        attachNullToggle(field);
    });
});

function attachNullToggle(field) {
    const label = document.createElement('label');
    label.className = 'null-toggle-label';

    const box = document.createElement('input');
    box.type = 'checkbox';
    box.className = 'null-toggle';
    box.name = field.name + '__null';
    box.value = 'true';

    label.appendChild(box);
    label.appendChild(document.createTextNode(' NULL'));

    box.addEventListener('change', () => {
        field.disabled = box.checked;
        field.classList.toggle('null-disabled', box.checked);
    });

    field.insertAdjacentElement('afterend', label);
}
```

- [ ] **Step 2: Include the script in `client-detail.html`**

`:69` `arcus-console.js` 라인 바로 뒤에 추가:

```html
<script th:src="@{/js/null-toggle.js}"></script>
```

- [ ] **Step 3: Add CSS to `arcus-console.css`**

파일 끝에 추가:

```css
.null-toggle-label {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    margin-left: 8px;
    font-size: 12px;
    color: #a33;
    white-space: nowrap;
}
.null-toggle-label .null-toggle {
    accent-color: #a33;
}
input.null-disabled,
select.null-disabled,
textarea.null-disabled {
    opacity: 0.4;
}
```

- [ ] **Step 4: Manual verification**

Run: 앱 실행(`./gradlew bootRun`) 후 클라이언트 상세 페이지 열기.
확인:
1. kv `set` 폼의 `key` 입력 옆에 "NULL" 체크박스가 보인다.
2. 체크 → key 입력이 흐려지고 비활성화된다.
3. 브라우저 DevTools Network 탭에서 `set` 실행 시 요청 body에 `key__null=true`가 있고 `key`는 없다.
4. 체크 해제 → key 입력이 정상 복구되고 `key`가 다시 전송된다.

Expected: 위 4가지 모두 관찰됨.

- [ ] **Step 5: Commit**

```bash
git add src/main/resources/static/js/null-toggle.js \
        src/main/resources/templates/client-detail.html \
        src/main/resources/static/css/arcus-console.css
git commit -m "feat: add NULL toggle UI for key/mkey/prefix/keys fields"
```

---

### Task 5: value-builder에 NULL 토글 통합

value 입력(`.value-field`)에 NULL 토글을 넣어, 체크 시 타입/값 입력을 비활성화하고 `value__null`을 전송한다.

**Files:**
- Modify: `src/main/resources/static/js/value-builder.js:25-55` (`buildValueField`)

**Interfaces:**
- Consumes: Task 3의 서버측 `value__null` 처리.
- Produces (DOM 규약): 각 `.value-field`에 `<input type="checkbox" class="null-toggle" name="value__null" value="true">`가 추가됨. 체크 시 `hiddenValue`/`hiddenType`/타입 select/본문 입력이 모두 `disabled`.

- [ ] **Step 1: Modify `buildValueField`**

`buildValueField`의 `renderBody(...); sync();` (현재 마지막 두 줄) **직전**에 다음을 추가:

```javascript
    const nullLabel = document.createElement('label');
    nullLabel.className = 'null-toggle-label';
    const nullBox = document.createElement('input');
    nullBox.type = 'checkbox';
    nullBox.className = 'null-toggle';
    nullBox.name = 'value__null';
    nullBox.value = 'true';
    nullLabel.appendChild(nullBox);
    nullLabel.appendChild(document.createTextNode(' NULL'));
    field.appendChild(nullLabel);

    nullBox.addEventListener('change', () => {
        const on = nullBox.checked;
        // disabled 입력은 폼 전송에서 제외되므로 value/valueType가 빠지고 value__null만 전송된다
        hiddenValue.disabled = on;
        hiddenType.disabled = on;
        typeSelect.disabled = on;
        body.querySelectorAll('input, select, textarea, button').forEach(el => { el.disabled = on; });
        field.classList.toggle('null-active', on);
    });
```

- [ ] **Step 2: Manual verification**

Run: 앱 실행 후 kv `set` 폼 확인.
확인:
1. value 편집기 안에 "NULL" 체크박스가 보인다.
2. 체크 → 타입 select와 값 입력이 비활성화된다.
3. DevTools에서 `set` 실행 시 body에 `value__null=true`가 있고 `value`/`valueType`는 없다.
4. 체크 해제 → 값 입력이 복구되고 정상적으로 `value`가 전송된다.
5. 체크 없이 값을 비워 실행하면 여전히 `value=`(빈 문자열)이 전송된다 — 빈 문자열과 NULL이 구분됨.

Expected: 위 모두 관찰됨.

- [ ] **Step 3: Commit**

```bash
git add src/main/resources/static/js/value-builder.js
git commit -m "feat: integrate NULL toggle into value-builder value field"
```

---

### Task 6: 회귀 검증 (전체 테스트 + 문서화된 한계)

**Files:**
- (코드 변경 없음) 전체 테스트 실행 및 알려진 한계 확인.

- [ ] **Step 1: Run full test suite**

Run: `./gradlew test`
Expected: 전체 PASS (기존 + 신규 `ParamsTest`/`ValueCodecTest`).

- [ ] **Step 2: 알려진 한계 확인 (코드 리뷰)**

다음 동작이 의도된 것임을 확인(수정 아님, 인지용):
- `map` `asyncMopGet`/`asyncMopDelete`는 `p.has("mkey")`로 분기하므로, `mkey`에 NULL 토글을 켜면(=raw에 mkey 없음) "전체 조회/삭제" 경로로 동작한다. insert/upsert/update에서는 `reqRaw("mkey")`가 진짜 `null`을 전달한다. → 기존 "mkey 미입력 = 전체" 규약과 일관되므로 의도된 동작.
- 숫자/enum/optional 필드(`exptime`, `by`, `expireTime`, `maxCount`, `overflowAction`, `readable`, `eflag`, `filterValue`, `from`, `to`, `count` 등)에는 NULL 토글이 없다. 이들은 blank/absent 또는 "(기본)" 옵션으로 이미 "미지정"을 표현하며, primitive 인자는 null이 불가능하기 때문(스펙의 제외 규칙).

- [ ] **Step 3: Commit (문서 갱신이 있을 경우에만)**

변경이 없으면 커밋 생략.

---
```
