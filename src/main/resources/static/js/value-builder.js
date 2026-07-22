/*
 * Typed value editor. Two placeholders:
 *   .value-field      -> full value editor; keeps hidden inputs name="value" + name="valueType" in sync.
 *                        value is scalar text, epoch millis (DATE), a hex string (BYTEARRAY), or JSON (OTHERS).
 *   .value-type-field -> just a type <select name="valueType"> for collection create ops,
 *                        using the SAME type list as .value-field.
 */
document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('.value-field').forEach(buildValueField);
    document.querySelectorAll('.value-type-field').forEach(buildValueTypeField);
});

const VB_SCALAR_TYPES = ['STRING', 'INTEGER', 'LONG', 'BOOLEAN', 'DOUBLE', 'DATE'];
const VB_ALL_TYPES = [...VB_SCALAR_TYPES, 'BYTEARRAY', 'OTHERS'];

function buildValueTypeField(field) {
    field.appendChild(vbLabel(field.dataset.label || 'valueType'));
    const select = document.createElement('select');
    select.name = field.dataset.name || 'valueType';
    select.className = 'vb-type';
    VB_ALL_TYPES.forEach(t => select.appendChild(vbOption(t, t)));
    field.appendChild(select);
}

function buildValueField(field) {
    const required = field.dataset.required === 'true';

    const hiddenValue = vbHidden('value');
    const hiddenType = vbHidden('valueType');
    field.appendChild(hiddenValue);
    field.appendChild(hiddenType);

    const nullLabel = document.createElement('label');
    nullLabel.className = 'null-toggle-label';
    const nullBox = document.createElement('input');
    nullBox.type = 'checkbox';
    nullBox.className = 'null-toggle';
    nullBox.name = 'value__null';
    nullBox.value = 'true';
    nullLabel.appendChild(nullBox);
    nullLabel.appendChild(document.createTextNode('(NULL)'));

    const header = document.createElement('div');
    header.className = 'vb-header';
    header.appendChild(vbLabel('value' + (required ? '' : ' (선택)')));
    header.appendChild(nullLabel);
    field.appendChild(header);

    const typeSelect = document.createElement('select');
    typeSelect.className = 'vb-type';
    VB_ALL_TYPES.forEach(t => typeSelect.appendChild(vbOption(t, t)));
    field.appendChild(typeSelect);

    const body = document.createElement('div');
    body.className = 'vb-body';
    field.appendChild(body);

    const sync = () => syncValueField(typeSelect.value, body, hiddenValue, hiddenType);

    typeSelect.addEventListener('change', () => { renderBody(typeSelect.value, body, sync); sync(); });
    field.addEventListener('input', e => {
        if (e.target.classList.contains('vb-hex')) validateHex(e.target);
        if (e.target.classList.contains('vb-json')) validateJson(e.target);
        sync();
    });

    nullBox.addEventListener('change', () => {
        const on = nullBox.checked;
        // disabled 입력은 폼 전송에서 제외되므로 value/valueType가 빠지고 value__null만 전송된다
        hiddenValue.disabled = on;
        hiddenType.disabled = on;
        typeSelect.disabled = on;
        body.querySelectorAll('input, select, textarea, button').forEach(el => { el.disabled = on; });
        field.classList.toggle('null-active', on);
    });

    renderBody(typeSelect.value, body, sync);
    sync();
}

function renderBody(type, body, sync) {
    body.innerHTML = '';
    if (type === 'BOOLEAN') {
        const sel = document.createElement('select');
        sel.className = 'vb-scalar';
        sel.appendChild(vbOption('true', 'true'));
        sel.appendChild(vbOption('false', 'false'));
        body.appendChild(sel);
    } else if (type === 'DATE') {
        const input = document.createElement('input');
        input.className = 'vb-scalar';
        input.type = 'datetime-local';
        input.step = '1';
        body.appendChild(input);
    } else if (VB_SCALAR_TYPES.includes(type)) {
        const input = document.createElement('input');
        input.className = 'vb-scalar';
        input.type = 'text';
        input.placeholder = type.toLowerCase();
        body.appendChild(input);
    } else if (type === 'BYTEARRAY') {
        buildByteArray(body);
    } else if (type === 'OTHERS') {
        const area = document.createElement('textarea');
        area.className = 'vb-scalar vb-json';
        area.rows = 4;
        area.placeholder = '{\n  "name": "kim",\n  "age": 30\n}';
        body.appendChild(area);
    }
}

function buildByteArray(body) {
    const input = document.createElement('input');
    input.className = 'vb-scalar vb-hex';
    input.type = 'text';
    input.placeholder = 'FE0E 또는 0xFE0E';
    body.appendChild(input);
}

function syncValueField(type, body, hiddenValue, hiddenType) {
    hiddenType.value = type;
    if (type === 'BYTEARRAY') {
        const input = body.querySelector('.vb-hex');
        hiddenValue.value = input ? input.value.trim() : '';
    } else if (type === 'OTHERS') {
        const area = body.querySelector('.vb-json');
        hiddenValue.value = area ? area.value : '';
    } else if (type === 'DATE') {
        const input = body.querySelector('.vb-scalar');
        hiddenValue.value = input && input.value ? String(new Date(input.value).getTime()) : '';
    } else {
        const scalar = body.querySelector('.vb-scalar');
        hiddenValue.value = scalar ? scalar.value : '';
    }
}

/** Accepts a hex string ("FE0E" / "0xFE0E", spaces allowed): even number of hex digits. */
function validateHex(input) {
    const v = input.value.trim().replace(/^0[xX]/, '').replace(/\s+/g, '');
    const ok = v === '' || (/^[0-9a-fA-F]+$/.test(v) && v.length % 2 === 0);
    input.setCustomValidity(ok ? '' : 'hex 코드만 입력하세요 (예: FE0E, 짝수 자리)');
    input.classList.toggle('invalid', !ok);
}

function validateJson(area) {
    const v = area.value.trim();
    let ok = true;
    if (v !== '') {
        try {
            JSON.parse(v);
        } catch (e) {
            ok = false;
        }
    }
    area.setCustomValidity(ok ? '' : '유효한 JSON을 입력하세요');
    area.classList.toggle('invalid', !ok);
}

function vbHidden(name) {
    const el = document.createElement('input');
    el.type = 'hidden';
    el.name = name;
    return el;
}

function vbLabel(text) {
    const el = document.createElement('div');
    el.className = 'vb-label';
    el.textContent = text;
    return el;
}

function vbOption(value, text) {
    const opt = document.createElement('option');
    opt.value = value;
    opt.textContent = text;
    return opt;
}
