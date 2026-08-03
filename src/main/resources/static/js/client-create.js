/*
 * Auto-fills the client-name field with an easy-to-distinguish random name
 * (adjective-noun-<2 hex>) on page load, avoiding names that collide with
 * already-created clients. The name shows next to the panel title as plain text
 * and is read-only by default; the pen (✎) button unlocks it so the user can
 * type a custom name. The server still validates format and uniqueness on submit.
 */
const NAME_ADJECTIVES = [
    'brave', 'calm', 'clever', 'eager', 'fuzzy', 'gentle', 'happy', 'jolly',
    'keen', 'lucky', 'mighty', 'nimble', 'proud', 'quick', 'shiny', 'witty',
];
const NAME_NOUNS = [
    'otter', 'falcon', 'panda', 'tiger', 'koala', 'lynx', 'heron', 'gecko',
    'walrus', 'moose', 'raven', 'ferret', 'badger', 'marten', 'quokka', 'shark',
];

document.addEventListener('DOMContentLoaded', () => {
    const input = document.getElementById('client-name');
    const editButton = document.getElementById('edit-name');
    if (!input) return;

    // Pre-fill a unique random name unless the server bounced back a value
    // (e.g. after a validation error, keep what the user submitted).
    if (!input.value) {
        input.value = uniqueRandomName();
    }

    if (editButton) {
        editButton.addEventListener('click', () => {
            input.readOnly = false;
            input.focus();
            input.select();
        });
    }
});

// SASL "사용 안 함"(NONE) 선택 시 아이디/비밀번호 입력을 비활성화한다.
// 비활성 입력은 폼 전송에서 제외되므로 인증 미사용 의도와도 일치한다.
document.addEventListener('DOMContentLoaded', () => {
    const sasl = document.getElementById('saslMechanism');
    const username = document.getElementById('username');
    const password = document.getElementById('password');
    if (!sasl || !username || !password) return;

    const sync = () => {
        const disabled = sasl.value === 'NONE';
        [username, password].forEach((el) => {
            el.disabled = disabled;
            el.closest('label')?.classList.toggle('attr-disabled', disabled);
        });
    };

    sasl.addEventListener('change', sync);
    sync();
});

// Collect ids (= names) of already-created clients rendered on the page.
function existingNames() {
    return new Set(
        Array.from(document.querySelectorAll('.client-id'))
            .map((el) => el.textContent.trim())
            .filter(Boolean)
    );
}

function uniqueRandomName() {
    const taken = existingNames();
    // Try a bounded number of times, then fall back to a longer suffix so we
    // never loop forever if the small name space fills up.
    for (let i = 0; i < 50; i += 1) {
        const name = randomName();
        if (!taken.has(name)) return name;
    }
    return `${randomName()}-${Math.floor(Math.random() * 65536).toString(16).padStart(4, '0')}`;
}

function randomName() {
    const adj = NAME_ADJECTIVES[Math.floor(Math.random() * NAME_ADJECTIVES.length)];
    const noun = NAME_NOUNS[Math.floor(Math.random() * NAME_NOUNS.length)];
    const suffix = Math.floor(Math.random() * 256).toString(16).padStart(2, '0');
    return `${adj}-${noun}-${suffix}`;
}
