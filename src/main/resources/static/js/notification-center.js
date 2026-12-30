(function () {
    'use strict';

    const csrfMeta = document.querySelector('meta[name="_csrf"]');
    const csrfHeaderMeta = document.querySelector('meta[name="_csrf_header"]');
    const unreadNodes = Array.from(document.querySelectorAll('[data-notification-unread]'));

    function updateUnreadCount(delta) {
        unreadNodes.forEach(function (node) {
            const current = Number.parseInt(node.textContent, 10) || 0;
            const next = Math.max(0, current + delta);
            node.textContent = String(next);
            document.querySelectorAll('[data-mark-all-read]').forEach(function (button) {
                button.disabled = next === 0;
            });
        });
    }

    function markCardRead(card) {
        if (!card || card.dataset.notificationRead === 'true') return false;
        card.dataset.notificationRead = 'true';
        card.classList.remove('is-unread', 'border-brand/15', 'bg-brand/[0.04]');
        card.classList.add('border-ink/5', 'bg-cream/50');
        const dot = card.querySelector('.seeker-unread-dot');
        if (dot) dot.remove();
        const button = card.querySelector('[data-mark-read]');
        if (button) button.remove();
        const status = card.querySelector('[data-notification-status]');
        if (status) status.textContent = status.dataset.readLabel || 'Read';
        return true;
    }

    async function post(url, csrfToken) {
        let response;
        try {
            response = await fetch(url, {
                method: 'POST',
                credentials: 'same-origin',
                headers: {
                    Accept: 'application/json',
                    'Content-Type': 'application/json',
                    [csrfHeaderMeta ? csrfHeaderMeta.content : 'X-CSRF-TOKEN']: csrfToken
                }
            });
        } catch (_) {
            throw new Error('network');
        }
        if (response.redirected) throw new Error('session');
        const result = await response.json().catch(function () { return null; });
        if (!response.ok || !result || result.success === false) throw new Error('request');
        return result.data;
    }

    document.querySelectorAll('[data-notification-center]').forEach(function (center) {
        const feedback = center.querySelector('[data-notification-feedback]');
        function message(name) { return center.dataset[name] || ''; }
        function showFeedback(value, failed) {
            if (!feedback) return;
            feedback.textContent = value;
            feedback.classList.toggle('text-red-700', Boolean(failed));
            feedback.classList.toggle('text-emerald-700', !failed);
        }
        async function run(button, url, complete) {
            if (!csrfMeta || !csrfMeta.content) {
                showFeedback(message('notificationCsrfError'), true);
                return;
            }
            const originalText = button.textContent;
            button.disabled = true;
            button.setAttribute('aria-busy', 'true');
            button.textContent = message('notificationMarking');
            if (feedback) feedback.textContent = '';
            try {
                const data = await post(url, csrfMeta.content);
                complete(data);
            } catch (_) {
                button.disabled = false;
                button.textContent = originalText;
                showFeedback(message('notificationError'), true);
            } finally {
                button.removeAttribute('aria-busy');
            }
        }

        center.querySelectorAll('[data-mark-read]').forEach(function (button) {
            button.addEventListener('click', function () {
                run(button, '/api/notifications/' + encodeURIComponent(button.dataset.markRead) + '/read', function () {
                    const changed = markCardRead(button.closest('[data-notification-card]'));
                    if (changed) updateUnreadCount(-1);
                    showFeedback(message('notificationMarkedRead'), false);
                });
            });
        });

        const markAll = center.querySelector('[data-mark-all-read]');
        if (markAll) {
            markAll.addEventListener('click', function () {
                run(markAll, '/api/notifications/read-all', function (updated) {
                    center.querySelectorAll('[data-notification-card]').forEach(markCardRead);
                    const changed = typeof updated === 'number' ? updated : 0;
                    updateUnreadCount(-changed);
                    markAll.disabled = true;
                    showFeedback(message('notificationMarkedAll'), false);
                });
            });
        }
    });
}());
