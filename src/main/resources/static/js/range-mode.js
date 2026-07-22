/*
 * Single vs. range selector for list/btree get/delete forms.
 * Each such form has a <select class="range-mode"> (values "single"/"range")
 * plus fields marked .mode-single / .mode-range. Switching the select shows the
 * matching fields and DISABLES the hidden ones so they drop out of the submitted
 * FormData — important because the server infers single vs. range from which
 * params are present (e.g. a leftover bkey forces the single path).
 */
document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('form.op-form select.range-mode').forEach(select => {
        const form = select.closest('form');
        const apply = () => {
            const range = select.value === 'range';
            form.querySelectorAll('.mode-range').forEach(el => setGroup(el, range));
            form.querySelectorAll('.mode-single').forEach(el => setGroup(el, !range));
        };
        select.addEventListener('change', apply);
        apply();
    });
});

function setGroup(el, show) {
    el.classList.toggle('mode-hidden', !show);
    el.querySelectorAll('input, select, textarea').forEach(f => { f.disabled = !show; });
}
