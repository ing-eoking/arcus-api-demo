/*
 * Keeps exptime/expireTime number fields (marked .exptime-guard) from ever
 * being left empty. They default to 0; if the user clears the field, it snaps
 * back to "0" (selected, so the next digit replaces it). `required` on the
 * inputs is the form-submit backstop.
 */
document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('input.exptime-guard').forEach((el) => {
        el.addEventListener('input', () => {
            if (el.value === '') {
                el.value = '0';
                el.select();
            }
        });
        el.addEventListener('blur', () => {
            if (el.value === '') {
                el.value = '0';
            }
        });
    });
});
