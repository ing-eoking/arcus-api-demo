/*
 * Front Cache status panel (shown only when the client has front cache enabled).
 * Shows the current cache entries, but does NOT poll continuously — it refreshes only when
 * the user clicks 새로고침 or when an op is sent (the 'arcus:op' event from arcus-console.js).
 * The last-updated time is shown in the header; each box's '×' evicts that key.
 */
document.addEventListener('DOMContentLoaded', () => {
    const clientId = document.body.dataset.clientId;
    const boxes = document.getElementById('fc-boxes');
    const notice = document.getElementById('fc-notice');
    const updated = document.getElementById('fc-updated');
    const refreshBtn = document.getElementById('fc-refresh');
    if (!clientId || !boxes) return;

    let inFlight = false;

    async function call(op, key) {
        const body = key == null ? '' : new URLSearchParams({key}).toString();
        const res = await fetch(`/api/clients/${encodeURIComponent(clientId)}/fc/${op}`, {
            method: 'POST',
            headers: {'Content-Type': 'application/x-www-form-urlencoded'},
            body,
        });
        return res.json();
    }

    async function refresh() {
        if (inFlight) return;
        inFlight = true;
        try {
            const result = await call('frontCacheKeys', null);
            if (!result.success) {
                notice.textContent = result.error;
                boxes.innerHTML = '';
            } else {
                render(result.value || {});
            }
            if (updated) updated.textContent = '갱신 ' + new Date().toLocaleTimeString();
        } catch (e) {
            notice.textContent = String(e);
        } finally {
            inFlight = false;
        }
    }

    function render(entries) {
        const keys = Object.keys(entries);
        notice.textContent = `엔트리 ${keys.length}개`;
        boxes.innerHTML = '';
        keys.forEach(key => {
            const box = document.createElement('div');
            box.className = 'fc-box';

            const head = document.createElement('div');
            head.className = 'fc-box-head';

            const keySpan = document.createElement('span');
            keySpan.className = 'fc-key';
            keySpan.textContent = key;
            head.appendChild(keySpan);

            const remove = document.createElement('button');
            remove.type = 'button';
            remove.className = 'fc-remove';
            remove.title = '프런트 캐시에서 제거';
            remove.textContent = '×';
            remove.addEventListener('click', async () => {
                await call('frontCacheDelete', key);
                refresh();
            });
            head.appendChild(remove);
            box.appendChild(head);

            const pre = document.createElement('pre');
            pre.textContent = JSON.stringify(entries[key], null, 2);
            box.appendChild(pre);

            boxes.appendChild(box);
        });
    }

    if (refreshBtn) refreshBtn.addEventListener('click', refresh);
    // refresh after any op is sent from the console
    document.addEventListener('arcus:op', refresh);
    // one initial load so the panel isn't empty on open
    refresh();
});
