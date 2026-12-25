(function () {
    'use strict';

    const root = document.querySelector('.seeker-account-page');
    if (!root) return;

    const cards = Array.from(root.querySelectorAll('[data-booking-card]'));
    const countNodes = new Map(Array.from(root.querySelectorAll('[data-seeker-count]'))
        .map(function (node) { return [node.dataset.seekerCount, node]; }));
    const now = Date.now();
    let pending = 0;
    let confirmed = 0;
    let upcoming = 0;
    const upcomingItems = [];

    cards.forEach(function (card) {
        const status = card.dataset.status;
        const start = Date.parse(card.dataset.startTime || '');
        if (status === 'PENDING') pending += 1;
        if (status === 'CONFIRMED') {
            confirmed += 1;
            if (Number.isFinite(start) && start > now) {
                upcoming += 1;
                upcomingItems.push(card);
            }
        }
    });
    [['pending', pending], ['confirmed', confirmed], ['upcoming', upcoming]].forEach(function (item) {
        const node = countNodes.get(item[0]);
        if (node) node.textContent = String(item[1]);
    });

    const preview = root.querySelector('#seekerUpcomingPreview');
    const emptyUpcoming = root.querySelector('#seekerUpcomingEmpty');
    if (preview && upcomingItems.length) {
        emptyUpcoming.hidden = true;
        upcomingItems.sort(function (a, b) {
            return Date.parse(a.dataset.startTime) - Date.parse(b.dataset.startTime);
        }).slice(0, 3).forEach(function (card) {
            const item = document.createElement('article');
            item.className = 'seeker-upcoming-item';
            const details = card.querySelector('.seeker-appointment-main');
            const heading = details && details.querySelector('h3');
            const provider = details && details.querySelector('.seeker-appointment-title p');
            const date = details && details.querySelector('.seeker-appointment-meta span');
            const title = document.createElement('strong');
            title.textContent = heading ? heading.textContent : '';
            const providerLine = document.createElement('span');
            providerLine.textContent = provider ? provider.textContent : '';
            const dateLine = document.createElement('time');
            dateLine.textContent = date ? date.textContent : '';
            item.append(title, providerLine, dateLine);
            preview.appendChild(item);
        });
    }

    const search = root.querySelector('#seekerAppointmentSearch');
    const statusFilter = root.querySelector('#seekerAppointmentStatus');
    const noMatch = root.querySelector('#seekerAppointmentNoMatch');
    function filterAppointments() {
        const term = (search ? search.value : '').trim().toLocaleLowerCase();
        const selectedStatus = statusFilter ? statusFilter.value : 'all';
        let visible = 0;
        cards.forEach(function (card) {
            const matchesText = !term || card.textContent.toLocaleLowerCase().includes(term);
            const matchesStatus = selectedStatus === 'all' || card.dataset.status === selectedStatus;
            const show = matchesText && matchesStatus;
            card.hidden = !show;
            if (show) visible += 1;
        });
        if (noMatch) noMatch.hidden = !cards.length || visible > 0;
    }
    if (search) search.addEventListener('input', filterAppointments);
    if (statusFilter) statusFilter.addEventListener('change', filterAppointments);

    function csrfToken() {
        const input = root.querySelector('input[name="_csrf"]');
        const meta = document.querySelector('meta[name="_csrf"]');
        return input ? input.value : (meta ? meta.content : '');
    }
    async function postJson(url, method, body) {
        const headers = { 'Content-Type': 'application/json' };
        const token = csrfToken();
        if (!token) throw new Error('Security token unavailable. Refresh the page and try again.');
        const header = document.querySelector('meta[name="_csrf_header"]');
        headers[header ? header.content : 'X-CSRF-TOKEN'] = token;
        return fetch(url, {
            method: method,
            credentials: 'same-origin',
            headers: headers,
            body: body ? JSON.stringify(body) : undefined
        });
    }

    root.querySelectorAll('[data-mark-read]').forEach(function (button) {
        button.addEventListener('click', async function () {
            button.disabled = true;
            try {
                const response = await postJson('/api/notifications/' + encodeURIComponent(button.dataset.markRead) + '/read', 'POST');
                if (!response.ok) throw new Error('Unable to update notification.');
                const card = button.closest('.seeker-notification');
                if (card) {
                    card.classList.remove('is-unread');
                    const dot = card.querySelector('.seeker-unread-dot');
                    if (dot) dot.remove();
                }
                button.remove();
                const unread = root.querySelector('[data-seeker-count="unread"]');
                if (unread) unread.textContent = String(Math.max(0, Number(unread.textContent) - 1));
            } catch (error) {
                button.disabled = false;
                const feedback = root.querySelector('.seeker-notification-feedback');
                if (feedback) feedback.textContent = error.message;
            }
        });
    });

    root.querySelectorAll('[data-seeker-cancel]').forEach(function (form) {
        form.addEventListener('submit', function (event) {
            const message = form.dataset.seekerCancel === 'pending'
                ? root.dataset.withdrawConfirm
                : root.dataset.cancelConfirm;
            if (message && !window.confirm(message)) event.preventDefault();
        });
    });

    const languageForm = root.querySelector('#seekerLanguageForm');
    if (languageForm) {
        languageForm.addEventListener('submit', async function (event) {
            event.preventDefault();
            const feedback = root.querySelector('.seeker-settings-feedback');
            const select = languageForm.querySelector('select');
            const submit = languageForm.querySelector('button[type="submit"]');
            if (submit) submit.disabled = true;
            if (feedback) feedback.textContent = '';
            try {
                const response = await postJson('/api/me/language', 'PUT', { languageCode: select.value });
                if (!response.ok) throw new Error('Unable to save language preference.');
                if (feedback) feedback.textContent = languageForm.dataset.savedMessage || 'Saved.';
                const url = new URL(window.location.href);
                url.searchParams.set('lang', select.value === 'SW' ? 'sw' : 'en');
                window.location.assign(url.toString());
            } catch (error) {
                if (feedback) feedback.textContent = error.message;
                if (submit) submit.disabled = false;
            }
        });
    }
}());
