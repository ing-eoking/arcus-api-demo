document.addEventListener('DOMContentLoaded', () => {
    const root = document.querySelector('.loadgen');
    if (!root) return;

    const clientId = document.body.dataset.clientId;
    const base = `/api/clients/${encodeURIComponent(clientId)}/loadgen`;
    const TYPES = ['kv', 'list', 'set', 'map', 'btree'];

    const startBtn = document.getElementById('lg-start');
    const cancelBtn = document.getElementById('lg-cancel');
    const estimateEl = document.getElementById('lg-estimate');
    const statusEl = document.getElementById('lg-job-status');
    const progressEl = document.getElementById('lg-progress');
    let pollTimer = null;

    function rowInputs(type) {
        const row = root.querySelector(`tr[data-type="${type}"]`);
        return {
            enabled: row.querySelector('.lg-enabled'),
            count: row.querySelector('.lg-count'),
            elements: row.querySelector('.lg-elements'),
            size: row.querySelector('.lg-size'),
        };
    }

    function num(input) {
        const v = parseInt(input.value, 10);
        return Number.isFinite(v) && v > 0 ? v : 0;
    }

    function updateEstimate() {
        let total = 0;
        for (const type of TYPES) {
            const r = rowInputs(type);
            if (!r.enabled.checked) continue;
            const count = num(r.count);
            const size = num(r.size);
            const elements = type === 'kv' ? 1 : num(r.elements);
            total += count * elements * size;
        }
        estimateEl.textContent = formatBytes(total);
    }

    function formatBytes(bytes) {
        if (bytes <= 0) return '0 B';
        const units = ['B', 'KB', 'MB', 'GB', 'TB'];
        let i = 0;
        let v = bytes;
        while (v >= 1024 && i < units.length - 1) { v /= 1024; i++; }
        return `${v.toFixed(v < 10 && i > 0 ? 2 : 0)} ${units[i]}`;
    }

    root.querySelectorAll('input').forEach(el => el.addEventListener('input', updateEstimate));
    updateEstimate();

    function buildParams() {
        const params = new URLSearchParams();
        params.set('keyPrefix', document.getElementById('lg-key-prefix').value);
        params.set('exptime', document.getElementById('lg-exptime').value || '0');
        params.set('opTimeoutMs', document.getElementById('lg-op-timeout').value || '5000');
        params.set('concurrency', document.getElementById('lg-concurrency').value || '32');
        params.set('durationSeconds', document.getElementById('lg-duration').value || '0');
        for (const type of TYPES) {
            const r = rowInputs(type);
            params.set(`${type}.enabled`, r.enabled.checked ? 'true' : 'false');
            params.set(`${type}.keyCount`, r.count.value || '0');
            params.set(`${type}.elementsPerKey`, type === 'kv' ? '0' : (r.elements.value || '0'));
            params.set(`${type}.valueSizeBytes`, r.size.value || '0');
        }
        return params;
    }

    startBtn.addEventListener('click', async () => {
        startBtn.disabled = true;
        try {
            const res = await fetch(`${base}/start`, {
                method: 'POST',
                headers: {'Content-Type': 'application/x-www-form-urlencoded'},
                body: buildParams().toString(),
            });
            const view = await res.json();
            if (!res.ok) {
                statusEl.textContent = '시작 실패: ' + (view.message || res.status);
                startBtn.disabled = false;
                return;
            }
            render(view);
            startPolling();
        } catch (err) {
            statusEl.textContent = '시작 실패: ' + err;
            startBtn.disabled = false;
        }
    });

    cancelBtn.addEventListener('click', async () => {
        cancelBtn.disabled = true;
        try {
            render(await (await fetch(`${base}/cancel`, {method: 'POST'})).json());
        } catch (err) {
            statusEl.textContent = '취소 실패: ' + err;
        }
    });

    function startPolling() {
        stopPolling();
        pollTimer = setInterval(poll, 1000);
    }

    function stopPolling() {
        if (pollTimer) { clearInterval(pollTimer); pollTimer = null; }
    }

    async function poll() {
        try {
            render(await (await fetch(`${base}/status`)).json());
        } catch (err) {
            statusEl.textContent = '상태 조회 실패: ' + err;
        }
    }

    function render(view) {
        const running = view.status === 'RUNNING';
        startBtn.disabled = running;
        cancelBtn.disabled = !running;
        if (!running) stopPolling();

        if (view.status === 'NONE') {
            statusEl.textContent = '';
            progressEl.innerHTML = '';
            return;
        }
        let status = statusLabel(view.status);
        if (view.durationSeconds > 0) {
            status += ` · 사이클 ${view.cycle}`;
            if (running && view.deadline) {
                const remainMs = new Date(view.deadline).getTime() - Date.now();
                status += ` · 남은 시간 ${formatDuration(remainMs)}`;
            }
        }
        if (view.message) status += ' — ' + view.message;
        statusEl.textContent = status;
        progressEl.innerHTML = '';
        (view.types || []).forEach(t => progressEl.appendChild(typeBar(t)));
    }

    function formatDuration(ms) {
        const total = Math.max(0, Math.round(ms / 1000));
        const m = Math.floor(total / 60);
        const s = total % 60;
        return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
    }

    function statusLabel(status) {
        return {
            RUNNING: '진행 중', COMPLETED: '완료', CANCELLED: '취소됨',
            FAILED: '실패', ERROR: '오류',
        }[status] || status;
    }

    function typeBar(t) {
        const wrap = document.createElement('div');
        wrap.className = 'lg-bar-wrap';

        const label = document.createElement('div');
        label.className = 'lg-bar-label';
        const pct = t.targetKeys > 0 ? Math.min(100, Math.round(t.doneKeys / t.targetKeys * 100)) : 0;
        let text = `${t.type}: ${t.doneKeys}/${t.targetKeys} keys (${pct}%)`;
        if (t.targetElements > 0) text += `, ${t.doneElements}/${t.targetElements} elems`;
        if (t.errors > 0) text += `, ${t.errors} errors`;
        label.textContent = text;

        const bar = document.createElement('div');
        bar.className = 'lg-bar';
        const fill = document.createElement('div');
        fill.className = 'lg-bar-fill' + (t.errors > 0 ? ' has-errors' : '');
        fill.style.width = pct + '%';
        bar.appendChild(fill);

        wrap.appendChild(label);
        wrap.appendChild(bar);
        return wrap;
    }

    // resume view if a job is already running/finished when the page loads
    (async () => {
        try {
            const view = await (await fetch(`${base}/status`)).json();
            render(view);
            if (view.status === 'RUNNING') startPolling();
        } catch (ignored) { /* no job yet */ }
    })();
});
