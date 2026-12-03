(() => {
    const SESSION_KEY = 'genai_session_id';

    function getOrCreateSessionId() {
        let id = sessionStorage.getItem(SESSION_KEY);
        if (!id) {
            id = crypto.randomUUID();
            sessionStorage.setItem(SESSION_KEY, id);
        }
        return id;
    }

    let sessionId = getOrCreateSessionId();
    let sending = false;

    const chatWindow = document.getElementById('chat-window');
    const input = document.getElementById('message-input');
    const sendBtn = document.getElementById('send-btn');
    const newSessionBtn = document.getElementById('new-session-btn');
    const statusDot = document.getElementById('status-dot');
    const statusText = document.getElementById('status-text');

    function appendMessage(role, content) {
        const div = document.createElement('div');
        div.className = `message ${role}`;
        div.textContent = content;
        chatWindow.appendChild(div);
        chatWindow.scrollTop = chatWindow.scrollHeight;
        return div;
    }

    // Knowledge-base citations. Built with textContent only, never innerHTML (Constitution IV: XSS).
    function sourceLabel(src) {
        if (src.page != null) return `${src.document} (p. ${src.page})`;
        if (src.section) return `${src.document} — ${src.section}`;
        return src.document;
    }

    function renderSources(aiDiv, sources) {
        if (!Array.isArray(sources) || sources.length === 0) return;
        const box = document.createElement('div');
        box.className = 'sources';
        const label = document.createElement('span');
        label.className = 'sources-label';
        label.textContent = 'Sources';
        const list = document.createElement('ul');
        for (const src of sources) {
            if (!src || typeof src.document !== 'string') continue;
            const li = document.createElement('li');
            li.textContent = sourceLabel(src);
            list.appendChild(li);
        }
        box.append(label, list);
        aiDiv.appendChild(box);
        chatWindow.scrollTop = chatWindow.scrollHeight;
    }

    function setSending(state) {
        sending = state;
        sendBtn.disabled = state;
        input.disabled = state;
    }

    async function sendMessage() {
        const text = input.value.trim();
        if (!text || sending) return;

        appendMessage('user', text);
        input.value = '';
        setSending(true);

        const aiDiv = appendMessage('ai', '');

        const url = `/api/chat/stream?sessionId=${encodeURIComponent(sessionId)}&message=${encodeURIComponent(text)}`;
        const es = new EventSource(url);
        let buffer = '';

        es.addEventListener('token', e => {
            buffer += e.data;
            aiDiv.textContent = buffer;
            chatWindow.scrollTop = chatWindow.scrollHeight;
        });

        es.addEventListener('sources', e => {
            try {
                renderSources(aiDiv, JSON.parse(e.data));
            } catch (_) { /* malformed sources payload: show the answer without citations */ }
        });

        es.addEventListener('done', () => {
            es.close();
            setSending(false);
        });

        es.addEventListener('error', e => {
            es.close();
            if (!buffer) {
                aiDiv.textContent = 'Error: Could not reach the AI provider. Please try again.';
            }
            setSending(false);
        });
    }

    async function loadHistory() {
        try {
            const res = await fetch(`/api/chat/history/${sessionId}`);
            if (!res.ok) return;
            const data = await res.json();
            chatWindow.innerHTML = '';
            for (const msg of data.messages) {
                appendMessage(msg.role === 'USER' ? 'user' : 'ai', msg.content);
            }
        } catch (_) {
            // History unavailable on new session — expected
        }
    }

    async function resetSession() {
        try {
            await fetch(`/api/chat/session/${sessionId}`, { method: 'DELETE' });
        } catch (_) { /* no-op if session didn't exist */ }
        sessionId = crypto.randomUUID();
        sessionStorage.setItem(SESSION_KEY, sessionId);
        chatWindow.innerHTML = '';
    }

    function updateHealthStatus() {
        fetch('/api/health')
            .then(r => r.json())
            .then(data => {
                const up = data.aiProvider === 'UP';
                statusDot.className = `dot ${up ? 'up' : 'down'}`;
                statusText.textContent = up ? 'AI Online' : 'AI Degraded';
            })
            .catch(() => {
                statusDot.className = 'dot down';
                statusText.textContent = 'Unreachable';
            });
    }

    sendBtn.addEventListener('click', sendMessage);
    input.addEventListener('keydown', e => {
        if (e.key === 'Enter' && !e.shiftKey) {
            e.preventDefault();
            sendMessage();
        }
    });
    newSessionBtn.addEventListener('click', resetSession);

    // Boot
    loadHistory();
    updateHealthStatus();
    setInterval(updateHealthStatus, 30_000);
})();
