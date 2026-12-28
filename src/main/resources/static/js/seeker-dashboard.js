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

    const rescheduleDialog = root.querySelector('#seekerRescheduleDialog');
    const rescheduleForm = root.querySelector('#seekerRescheduleForm');
    const rescheduleSlot = root.querySelector('#seekerRescheduleSlot');
    const rescheduleReason = root.querySelector('#seekerRescheduleReason');
    const rescheduleFeedback = root.querySelector('#seekerRescheduleFeedback');
    const rescheduleSubmit = root.querySelector('#seekerRescheduleSubmit');
    const rescheduleCurrent = root.querySelector('#seekerRescheduleCurrent');
    let activeRescheduleCard = null;
    let rescheduleSubmitting = false;

    function translated(name) {
        return root.dataset[name] || '';
    }
    function showRescheduleError(message) {
        if (rescheduleFeedback) rescheduleFeedback.textContent = message;
    }
    function parseLocalDateTime(value) {
        const match = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2}))?/.exec(value || '');
        return match ? new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]), Number(match[4]), Number(match[5]), Number(match[6] || 0)) : new Date(NaN);
    }
    function formatSlot(start, end) {
        const startDate = parseLocalDateTime(start);
        const endDate = parseLocalDateTime(end);
        if (!Number.isFinite(startDate.getTime())) return '';
        const date = new Intl.DateTimeFormat(undefined, { weekday: 'short', day: '2-digit', month: 'short', year: 'numeric' }).format(startDate);
        const time = new Intl.DateTimeFormat(undefined, { hour: '2-digit', minute: '2-digit' });
        return date + ' · ' + time.format(startDate) + (Number.isFinite(endDate.getTime()) ? '–' + time.format(endDate) : '');
    }
    async function apiJson(url, options) {
        let response;
        try {
            response = await fetch(url, Object.assign({ credentials: 'same-origin', headers: { Accept: 'application/json' } }, options || {}));
        } catch (_) {
            throw { kind: 'network' };
        }
        const type = response.headers.get('content-type') || '';
        const result = type.includes('application/json') ? await response.json().catch(function () { return null; }) : null;
        if (!response.ok || (result && result.success === false)) {
            throw { kind: 'http', status: response.status, message: result && result.message };
        }
        if (!result) throw { kind: response.redirected ? 'session' : 'server' };
        return result.data;
    }
    function apiErrorMessage(error, isSlotLoad) {
        if (error.kind === 'network') return translated('rescheduleNetwork');
        if (error.kind === 'session') return translated('rescheduleSession');
        if (error.kind === 'csrf') return translated('rescheduleCsrf');
        if (error.kind === 'server' || error.status >= 500) return translated('rescheduleServer');
        if (error.status === 401 || error.status === 403) return error.status === 401 ? translated('rescheduleSession') : translated('rescheduleForbidden');
        if (error.status === 409) return translated('rescheduleUnavailable');
        if (error.status === 400) return isSlotLoad ? translated('rescheduleLoadError') : translated('rescheduleValidation');
        return isSlotLoad ? translated('rescheduleLoadError') : translated('rescheduleServer');
    }
    function updateRescheduleStatus(card, request) {
        const button = card.querySelector('[data-open-reschedule]');
        const status = card.querySelector('[data-reschedule-status]');
        if (!status) return;
        if (!request) {
            status.hidden = true;
            status.textContent = '';
            if (button) { button.hidden = false; button.disabled = false; }
            return;
        }
        const key = request.status === 'PENDING' ? 'reschedulePending' : request.status === 'APPROVED' ? 'rescheduleApproved' : request.status === 'REJECTED' ? 'rescheduleRejected' : null;
        if (!key) return;
        status.hidden = false;
        status.textContent = translated(key) + (request.newSlotStart ? ' · ' + formatSlot(request.newSlotStart, request.newSlotEnd) : '');
        if (button) { button.hidden = request.status === 'PENDING'; button.disabled = request.status === 'PENDING'; }
    }
    async function loadRescheduleStates() {
        try {
            const requests = await apiJson('/api/bookings/reschedules/mine');
            const byBooking = new Map();
            (Array.isArray(requests) ? requests : []).forEach(function (request) {
                if (!byBooking.has(String(request.bookingId))) byBooking.set(String(request.bookingId), request);
            });
            cards.forEach(function (card) { updateRescheduleStatus(card, byBooking.get(String(card.dataset.bookingId))); });
        } catch (error) {
            cards.forEach(function (card) {
                const button = card.querySelector('[data-open-reschedule]');
                const status = card.querySelector('[data-reschedule-status]');
                if (button) button.disabled = true;
                if (status) { status.hidden = false; status.textContent = apiErrorMessage(error, true); }
            });
        }
    }
    async function openReschedule(card) {
        activeRescheduleCard = card;
        if (rescheduleCurrent) rescheduleCurrent.textContent = formatSlot(card.dataset.startTime, card.dataset.endTime) || card.querySelector('.seeker-appointment-meta span')?.textContent || '';
        if (rescheduleFeedback) rescheduleFeedback.textContent = '';
        rescheduleSlot.replaceChildren(new Option(translated('rescheduleLoading'), ''));
        rescheduleSlot.disabled = true;
        rescheduleDialog.showModal();
        try {
            const slots = await apiJson('/api/public/providers/' + encodeURIComponent(card.dataset.providerId) + '/slots');
            rescheduleSlot.replaceChildren(new Option(translated('rescheduleChooseSlot'), ''));
            const currentTime = parseLocalDateTime(card.dataset.startTime || '').getTime();
            const earliestTime = Date.now() + Math.max(0, Number(card.dataset.minLeadHours || 0)) * 3600000;
            (Array.isArray(slots) ? slots : []).forEach(function (slot) {
                const startTime = parseLocalDateTime(slot && slot.startTime).getTime();
                if (!slot || !slot.id || startTime === currentTime || startTime <= earliestTime) return;
                rescheduleSlot.add(new Option(formatSlot(slot.startTime, slot.endTime), String(slot.id)));
            });
            if (rescheduleSlot.options.length === 1) {
                rescheduleSlot.options[0].textContent = translated('rescheduleNoSlots');
                showRescheduleError(translated('rescheduleNoSlots'));
            }
            rescheduleSlot.disabled = rescheduleSlot.options.length === 1;
        } catch (error) {
            rescheduleSlot.replaceChildren(new Option(translated('rescheduleChooseSlot'), ''));
            showRescheduleError(apiErrorMessage(error, true));
        }
    }
    if (rescheduleDialog && rescheduleForm && rescheduleSlot) {
        root.querySelectorAll('[data-open-reschedule]').forEach(function (button) {
            button.disabled = true;
            button.addEventListener('click', function () { openReschedule(button.closest('[data-booking-card]')); });
        });
        root.querySelectorAll('[data-close-reschedule]').forEach(function (button) {
            button.addEventListener('click', function () { rescheduleDialog.close(); });
        });
        rescheduleForm.addEventListener('submit', async function (event) {
            event.preventDefault();
            if (rescheduleSubmitting || !activeRescheduleCard || !rescheduleSlot.value) return;
            rescheduleSubmitting = true;
            rescheduleSubmit.disabled = true;
            rescheduleSubmit.textContent = translated('rescheduleSubmitLoading');
            showRescheduleError('');
            try {
                if (!csrfToken()) throw { kind: 'csrf' };
                const payload = { newSlotId: Number(rescheduleSlot.value), reason: rescheduleReason.value.trim() || null };
                const data = await apiJson('/api/bookings/' + encodeURIComponent(activeRescheduleCard.dataset.bookingId) + '/reschedule', {
                    method: 'POST', headers: Object.assign({ 'Content-Type': 'application/json' }, (function () {
                        const headers = {};
                        const token = csrfToken();
                        const csrfHeader = document.querySelector('meta[name="_csrf_header"]');
                        if (token) headers[csrfHeader ? csrfHeader.content : 'X-CSRF-TOKEN'] = token;
                        return headers;
                    }())), body: JSON.stringify(payload)
                });
                updateRescheduleStatus(activeRescheduleCard, { id: data, bookingId: activeRescheduleCard.dataset.bookingId, status: 'PENDING', newSlotStart: rescheduleSlot.selectedOptions[0]?.textContent });
                showRescheduleError(translated('rescheduleSuccess'));
                rescheduleFeedback.classList.add('is-success');
                const card = activeRescheduleCard;
                card.querySelector('[data-reschedule-status]').textContent = translated('reschedulePending') + ' · ' + translated('rescheduleRequestedTime') + ': ' + rescheduleSlot.selectedOptions[0].textContent;
                window.setTimeout(function () { window.location.reload(); }, 900);
            } catch (error) {
                showRescheduleError(apiErrorMessage(error, false));
            } finally {
                rescheduleSubmitting = false;
                rescheduleSubmit.disabled = false;
                rescheduleSubmit.textContent = translated('rescheduleSubmit');
            }
        });
        rescheduleDialog.addEventListener('close', function () {
            if (rescheduleFeedback) rescheduleFeedback.classList.remove('is-success');
            rescheduleForm.reset();
        });
        loadRescheduleStates();
    }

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
