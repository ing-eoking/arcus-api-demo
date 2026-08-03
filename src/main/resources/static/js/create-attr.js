/*
 * In insert/upsert forms, the "생성 시" collection attributes
 * (expireTime / maxCount / overflowAction / unreadable) apply only when the
 * "없으면 생성" (createIfMissing) checkbox is on. Keep those fields disabled —
 * and thus excluded from the submitted FormData — until it is checked.
 * Scoped to forms that HAVE a createIfMissing box, so the standalone *Create
 * forms (same field names, no checkbox) are untouched.
 */
const CREATE_ATTR_NAMES = ['expireTime', 'maxCount', 'overflowAction', 'unreadable'];

document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('form.op-form input[name="createIfMissing"]').forEach(box => {
        const form = box.closest('form');
        const fields = [];
        CREATE_ATTR_NAMES.forEach(name => {
            form.querySelectorAll(`[name="${name}"]`).forEach(f => fields.push(f));
        });
        const apply = () => fields.forEach(f => {
            f.disabled = !box.checked;
            const label = f.closest('label');
            if (label) {
                label.classList.toggle('attr-disabled', !box.checked);
            }
        });
        box.addEventListener('change', apply);
        apply();
    });
});
