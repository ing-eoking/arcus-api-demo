document.addEventListener('DOMContentLoaded', () => {
    const clientId = document.body.dataset.clientId;
    const resultList = document.getElementById('result-list');
    const globalTimeout = document.getElementById('global-timeout');

    // tab switching
    const buttons = document.querySelectorAll('.tab-button');
    const panels = document.querySelectorAll('.tab-panel');
    buttons.forEach(btn => btn.addEventListener('click', () => {
        buttons.forEach(b => b.classList.toggle('active', b === btn));
        panels.forEach(p => p.classList.toggle('active', p.id === 'tab-' + btn.dataset.tab));
    }));

    // op form submit -> fetch -> render result
    document.querySelectorAll('form.op-form').forEach(form => {
        form.addEventListener('submit', async e => {
            e.preventDefault();
            if (!form.reportValidity()) return;
            const params = new URLSearchParams();
            // Test tool: send every field verbatim (including blank / space-only) so the
            // raw value reaches the Arcus client API argument and the server decides.
            for (const [name, value] of new FormData(form).entries()) {
                params.append(name, value);
            }
            if (globalTimeout && globalTimeout.value) params.set('timeoutMs', globalTimeout.value);

            const url = `/api/clients/${encodeURIComponent(clientId)}/${form.dataset.category}/${form.dataset.op}`;
            const button = form.querySelector('button[type="submit"]');
            button.disabled = true;
            try {
                const res = await fetch(url, {
                    method: 'POST',
                    headers: {'Content-Type': 'application/x-www-form-urlencoded'},
                    body: params.toString(),
                });
                renderResult(await res.json());
            } catch (err) {
                renderResult({operation: form.dataset.op, success: false, error: String(err), elapsedMs: 0});
            } finally {
                button.disabled = false;
                // let the front cache panel refresh (only when an op is actually sent)
                document.dispatchEvent(new Event('arcus:op'));
            }
        });
    });

    const clearButton = document.getElementById('clear-results');
    if (clearButton) clearButton.addEventListener('click', () => { resultList.innerHTML = ''; });

    function renderResult(result) {
        const item = document.createElement('div');
        item.className = 'result-item';

        const head = document.createElement('div');
        head.className = 'result-head';
        head.appendChild(badge(result.success));
        head.appendChild(span('op-name', result.operation));
        head.appendChild(span('elapsed', result.elapsedMs + 'ms'));
        head.appendChild(span('stamp', new Date().toLocaleTimeString()));
        item.appendChild(head);

        if (result.status) item.appendChild(span('result-status', 'status: ' + result.status));
        if (result.resultType && result.resultType !== 'null') {
            item.appendChild(span('result-status', 'type: ' + result.resultType));
        }

        const pre = document.createElement('pre');
        pre.textContent = result.success
            ? JSON.stringify(result.value, null, 2)
            : result.error;
        item.appendChild(pre);

        resultList.prepend(item);
    }

    function badge(success) {
        const el = document.createElement('span');
        el.className = 'result-badge ' + (success ? 'ok' : 'fail');
        el.textContent = success ? 'OK' : 'FAIL';
        return el;
    }

    function span(className, text) {
        const el = document.createElement('div');
        el.className = className;
        el.textContent = text;
        return el;
    }
});
