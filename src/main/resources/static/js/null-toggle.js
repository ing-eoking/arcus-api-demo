/*
 * NULL toggle for verbatim string fields (key / mkey / prefix / keys).
 * Checking the box disables the field (excluding it from the form submission)
 * and submits a companion "<name>__null=true" so the server sends a real null,
 * distinct from an empty string.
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
    const cell = field.parentNode; // the <label> holding "<name> <input>"

    const toggle = document.createElement('span');
    toggle.className = 'null-toggle-label';

    const box = document.createElement('input');
    box.type = 'checkbox';
    box.className = 'null-toggle';
    box.name = field.name + '__null';
    box.value = 'true';

    toggle.appendChild(box);
    toggle.appendChild(document.createTextNode('(NULL)'));

    box.addEventListener('change', () => {
        field.disabled = box.checked;
        field.classList.toggle('null-disabled', box.checked);
    });

    // Put the field-name text and the toggle on one horizontal header row,
    // leaving the input below it.
    const header = document.createElement('div');
    header.className = 'null-toggle-header';
    while (cell.firstChild && cell.firstChild !== field) {
        header.appendChild(cell.firstChild);
    }
    header.appendChild(toggle);
    cell.insertBefore(header, field);
}
