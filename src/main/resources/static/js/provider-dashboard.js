(() => {
    const root = document.getElementById('providerWorkspace');
    if (!root) return;
    const byId = id => root.querySelector(`#${id}`);

    const providerId = root.dataset.providerId;
    const page = root.dataset.page || 'overview';
    const feedback = byId('providerFeedback');
    const copy = {
        slotValidation: root.dataset.slotValidation,
        slotEmpty: root.dataset.slotEmpty,
        slotLoading: root.dataset.slotLoading,
        weeklyLoading: root.dataset.weeklyLoading,
        blockedLoading: root.dataset.blockedLoading,
        slotAvailable: root.dataset.slotAvailable,
        slotBlocked: root.dataset.slotBlocked,
        slotFull: root.dataset.slotFull,
        slotSaved: root.dataset.slotSaved,
        weeklySaved: root.dataset.weeklySaved,
        dateBlocked: root.dataset.dateBlocked,
        slotUpdated: root.dataset.slotUpdated,
        dateUnblocked: root.dataset.dateUnblocked,
        weeklyRemoved: root.dataset.weeklyRemoved,
        slotsGenerated: root.dataset.slotsGenerated,
        requestError: root.dataset.requestError,
        capacity: root.dataset.capacityLabel,
        booked: root.dataset.bookedLabel,
        block: root.dataset.blockLabel,
        unblock: root.dataset.unblockLabel,
        remove: root.dataset.removeLabel,
        active: root.dataset.activeLabel,
        inactive: root.dataset.inactiveLabel,
        activate: root.dataset.activateLabel,
        deactivate: root.dataset.deactivateLabel,
        scheduleActivated: root.dataset.scheduleActivated,
        scheduleDeactivated: root.dataset.scheduleDeactivated,
        timeBlockHelp: root.dataset.timeBlockHelp,
        fullDate: root.dataset.fullDate
    };
    const pendingOperations = new WeakSet();
    const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content;

    const el = (tag, className, text) => {
        const node = document.createElement(tag);
        if (className) node.className = className;
        if (text !== undefined) node.textContent = text;
        return node;
    };

    const showMessage = (message, isError, target = feedback) => {
        if (!target) return;
        target.textContent = message;
        target.className = `mt-5 rounded-2xl border px-4 py-3 text-sm font-medium ${
            isError
                ? 'border-red-200 bg-red-50 text-red-700'
                : 'border-emerald-200 bg-emerald-50 text-emerald-700'
        }`;
    };

    const request = async (path, method = 'GET', body) => {
        const headers = { Accept: 'application/json' };
        if (body !== undefined) headers['Content-Type'] = 'application/json';
        if (method !== 'GET' && csrfToken && csrfHeader) headers[csrfHeader] = csrfToken;

        const response = await fetch(path, {
            method,
            credentials: 'same-origin',
            headers,
            body: body === undefined ? undefined : JSON.stringify(body)
        });
        const result = await response.json().catch(() => null);
        if (!response.ok || result?.success === false) {
            throw new Error(result?.message || `Request failed (${response.status}).`);
        }
        return result?.data;
    };

    const withFeedback = async (action, successMessage, owner = null) => {
        if (owner && pendingOperations.has(owner)) return;
        if (owner) pendingOperations.add(owner);
        if (owner) owner.setAttribute('aria-busy', 'true');
        const controls = owner
            ? [...(owner.matches('button, input, select, textarea') ? [owner] : []),
                ...owner.querySelectorAll('button, input, select, textarea')]
                .map(control => ({ control, wasDisabled: control.disabled }))
            : [];
        const operationFeedback = owner?.querySelector('[data-operation-feedback]') || feedback;
        controls.forEach(({ control }) => { control.disabled = true; });
        try {
            await action();
            showMessage(successMessage, false, operationFeedback);
        } catch (error) {
            showMessage(error.message || 'The operation could not be completed.', true, operationFeedback);
        } finally {
            controls.forEach(({ control, wasDisabled }) => { control.disabled = wasDisabled; });
            if (owner) {
                owner.removeAttribute('aria-busy');
                pendingOperations.delete(owner);
            }
        }
    };

    const actionButton = (text, className, handler) => {
        const button = el('button', className, text);
        button.type = 'button';
        button.addEventListener('click', () => handler(button));
        return button;
    };

    const emptyToNull = (val) => {
        if (val === null || val === undefined) return null;
        const trimmed = String(val).trim();
        return trimmed === '' ? null : trimmed;
    };

    const numOrNull = (val) => {
        const trimmed = emptyToNull(val);
        return trimmed === null ? null : Number(trimmed);
    };

    const loadStats = async () => {
        const stats = await request('/api/providers/me/stats');
        if (!stats) return;
        const set = (id, value) => {
            const node = byId(id);
            if (node) node.textContent = String(value ?? 0);
        };
        set('statPending', stats.pendingBookings);
        set('statConfirmed', stats.confirmedBookings);
        set('statCompleted', stats.completedBookings);
        set('statOfferings', stats.activeOfferings);
        set('statSlots', stats.upcomingSlots);
    };

    const loadBookings = async () => {
        const list = byId('providerBookingsList');
        if (!list) return;
        try {
            const bookings = await request('/api/bookings/provider') || [];
            list.replaceChildren();
            bookings.forEach(booking => {
                const card = el('article', 'rounded-2xl border border-ink/10 bg-cream/60 p-4');
                const header = el('div', 'flex flex-wrap items-start justify-between gap-3');
                const details = el('div');
                details.append(el('h3', 'font-semibold text-ink', `${booking.serviceType || 'Appointment'} · ${booking.attendeeName || booking.seekerName || 'Client'}`));
                details.append(el('p', 'mt-1 text-sm text-ink/60', `${new Date(booking.startTime).toLocaleString()} – ${new Date(booking.endTime).toLocaleTimeString()}`));
                if (booking.seekerPhone) details.append(el('p', 'mt-1 text-xs text-ink/50', `Contact: ${booking.seekerPhone}${booking.seekerEmail ? ` · ${booking.seekerEmail}` : ''}`));
                if (booking.message) details.append(el('p', 'mt-2 text-sm text-ink/65', booking.message));
                header.append(details);
                header.append(el('span', 'rounded-full bg-brand/10 px-3 py-1 text-xs font-semibold text-brand', booking.status));
                card.append(header);

                const actions = el('div', 'mt-3 flex flex-wrap gap-2');
                if (booking.status === 'PENDING') {
                    actions.append(actionButton('Approve', 'btn-primary rounded-lg px-3 py-1.5 text-xs font-semibold',
                        button => bookingAction(booking.id, 'approve', 'Appointment approved.', {}, button)));
                    actions.append(actionButton('Reject', 'rounded-lg border border-amber-200 px-3 py-1.5 text-xs font-semibold text-amber-800',
                        button => {
                            const reason = window.prompt('Rejection reason (optional):');
                            if (reason !== null) bookingAction(booking.id, 'reject', 'Appointment rejected.', { reason: reason.trim() || null }, button);
                        }));
                }
                if (booking.status === 'CONFIRMED') {
                    actions.append(actionButton('Complete', 'btn-soft rounded-lg px-3 py-1.5 text-xs font-semibold',
                        button => bookingAction(booking.id, 'complete', 'Appointment completed.', {}, button)));
                    actions.append(actionButton('Mark no-show', 'rounded-lg border border-amber-200 px-3 py-1.5 text-xs font-semibold text-amber-800',
                        button => bookingAction(booking.id, 'no-show', 'Appointment marked as no-show.', {}, button)));
                    actions.append(actionButton('Cancel', 'rounded-lg border border-red-200 px-3 py-1.5 text-xs font-semibold text-red-700',
                        button => {
                            const reason = window.prompt('Reason for cancellation (required):');
                            if (reason === null) return;
                            if (!reason.trim()) return showMessage('A cancellation reason is required.', true);
                            bookingAction(booking.id, 'cancel-by-staff', 'Appointment cancelled.', { reason: reason.trim() }, button);
                        }));
                }
                card.append(actions);
                list.append(card);
            });
            if (!bookings.length) list.append(el('p', 'py-3 text-sm text-ink/55', 'No appointment requests yet.'));
        } catch (error) {
            list.replaceChildren(el('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
        }
    };

    const loadReschedules = async () => {
        const list = byId('providerReschedulesList');
        if (!list) return;
        try {
            const items = await request('/api/bookings/reschedules/pending') || [];
            list.replaceChildren();
            items.forEach(item => {
                const card = el('article', 'flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-ink/10 bg-cream/60 p-3');
                const details = el('div');
                details.append(el('p', 'text-sm font-semibold text-ink', `Appointment #${item.bookingId}`));
                details.append(el('p', 'text-xs text-ink/60', `Requested: ${new Date(item.newSlotStart).toLocaleString()} – ${new Date(item.newSlotEnd).toLocaleTimeString()}`));
                if (item.reason) details.append(el('p', 'text-xs text-ink/55', item.reason));
                card.append(details);
                const actions = el('div', 'flex gap-2');
                actions.append(actionButton('Approve', 'btn-primary rounded-lg px-3 py-1.5 text-xs font-semibold',
                    button => withFeedback(async () => {
                        await request(`/api/bookings/reschedules/${item.id}/approve`, 'POST', {});
                        await Promise.all([loadReschedules(), loadBookings(), loadStats()]);
                    }, 'Reschedule approved.', button)));
                actions.append(actionButton('Reject', 'rounded-lg border border-amber-200 px-3 py-1.5 text-xs font-semibold text-amber-800',
                    button => withFeedback(async () => {
                        await request(`/api/bookings/reschedules/${item.id}/reject`, 'POST', {});
                        await Promise.all([loadReschedules(), loadBookings(), loadStats()]);
                    }, 'Reschedule rejected.', button)));
                card.append(actions);
                list.append(card);
            });
            if (!items.length) list.append(el('p', 'py-2 text-sm text-ink/55', 'No pending reschedule requests.'));
        } catch (error) {
            list.replaceChildren(el('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
        }
    };

    const bookingAction = (id, action, successMessage, body = {}, owner = null) => withFeedback(async () => {
        await request(`/api/bookings/${id}/${action}`, 'POST', body);
        await Promise.all([loadBookings(), loadStats()]);
    }, successMessage, owner);

    const loadOfferings = async () => {
        const list = byId('offeringsList');
        if (!list) return;
        try {
            const offerings = await request('/api/providers/me/services') || [];
            list.replaceChildren();
            offerings.forEach(item => {
                const card = el('article', 'rounded-2xl border border-ink/10 bg-cream/60 p-4');
                const header = el('div', 'flex flex-wrap items-start justify-between gap-3');
                const info = el('div');
                info.append(el('h3', 'font-semibold text-ink', item.name));
                const priceLabel = item.freeService ? 'Free' : `${item.currency} ${item.price}`;
                info.append(el('p', 'mt-1 text-xs text-ink/60', `${item.category} · ${item.durationMinutes} min · ${priceLabel} · ${item.active ? 'Active' : 'Inactive'}`));
                if (item.description) info.append(el('p', 'mt-1 text-sm text-ink/65', item.description));
                header.append(info);
                header.append(actionButton(item.active ? 'Deactivate' : 'Activate',
                    'btn-soft rounded-lg px-3 py-1.5 text-xs font-semibold',
                    button => withFeedback(async () => {
                        await request(`/api/providers/me/services/${item.id}/active`, 'PATCH', { active: !item.active });
                        await Promise.all([loadOfferings(), loadStats()]);
                    }, item.active ? 'Service deactivated.' : 'Service activated.', button)));
                card.append(header);
                list.append(card);
            });
            if (!offerings.length) list.append(el('p', 'py-2 text-sm text-ink/55', 'No custom service offerings configured yet.'));
        } catch (error) {
            list.replaceChildren(el('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
        }
    };

    const loadSlots = async () => {
        const slotsList = byId('providerSlotsList');
        if (!slotsList) return;
        slotsList.replaceChildren(el('p', 'text-sm text-ink/55', copy.slotLoading));
        try {
            const slots = await request(`/api/providers/${providerId}/availability`) || [];
            slotsList.replaceChildren();
            slots.forEach(slot => {
                const row = el('article', 'flex flex-wrap items-center justify-between gap-2 rounded-xl border border-ink/10 bg-cream/60 p-3');
                const start = String(slot.startTime || '').replace('T', ' ');
                const end = String(slot.endTime || '').replace('T', ' ');
                const bookingCount = Number(slot.bookedCount || 0);
                const capacity = Number(slot.capacity || 0);
                const state = slot.blocked ? copy.slotBlocked : (bookingCount >= capacity ? copy.slotFull : copy.slotAvailable);
                row.append(el('p', 'text-sm text-ink/75', `${start} – ${end.slice(11, 16)} · ${copy.capacity} ${capacity} · ${bookingCount} ${copy.booked} · ${state}`));
                if (slot.slotBlocked || (!slot.blocked && bookingCount === 0)) {
                    row.append(actionButton(slot.slotBlocked ? copy.unblock : copy.block,
                        'btn-soft rounded-lg px-3 py-1 text-xs font-semibold',
                        button => withFeedback(async () => {
                            await request(`/api/providers/${providerId}/availability/${slot.id}/block`, 'PATCH', { blocked: !slot.slotBlocked });
                            await Promise.all([loadSlots(), loadStats()]);
                        }, copy.slotUpdated, button)));
                }
                slotsList.append(row);
            });
            if (!slots.length) slotsList.append(el('p', 'text-sm text-ink/55', copy.slotEmpty));
        } catch (error) {
            slotsList.replaceChildren(el('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message || copy.requestError));
        }
    };

    const loadRecurrences = async () => {
        const list = byId('providerRecurrencesList');
        if (!list) return;
        list.replaceChildren(el('p', 'text-sm text-ink/55', copy.weeklyLoading));
        try {
            const recurrences = await request(`/api/providers/${providerId}/availability/recurrences`) || [];
            list.replaceChildren();
            recurrences.forEach(rule => {
                const row = el('article', 'flex flex-wrap items-center justify-between gap-2 rounded-xl border border-brand/15 bg-brand/[.04] p-2.5');
                const day = byId('providerRecurrenceForm')?.querySelector(`[name="dayOfWeek"] option[value="${rule.dayOfWeek}"]`)?.textContent || `Day ${rule.dayOfWeek}`;
                const status = rule.active ? copy.active : copy.inactive;
                row.append(el('p', 'text-sm text-ink/75', `${day} · ${rule.startTime}–${rule.endTime} · ${copy.capacity} ${rule.capacity} · ${rule.validFrom} · ${status}`));
                row.append(actionButton(rule.active ? copy.deactivate : copy.activate, 'btn-soft rounded-lg px-2.5 py-1 text-xs font-semibold',
                    button => withFeedback(async () => {
                        await request(`/api/providers/${providerId}/availability/recurrences/${rule.id}/active`, 'PATCH', { active: !rule.active });
                        await loadRecurrences();
                    }, rule.active ? copy.scheduleDeactivated : copy.scheduleActivated, button)));
                list.append(row);
            });
            if (!recurrences.length) list.append(el('p', 'text-sm text-ink/55', 'No weekly schedule rules yet.'));
        } catch (error) {
            list.replaceChildren(el('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message || copy.requestError));
        }
    };

    const loadBlockedDates = async () => {
        const list = byId('providerBlockedDatesList');
        if (!list) return;
        list.replaceChildren(el('p', 'text-sm text-ink/55', copy.blockedLoading));
        try {
            const blockedDates = await request(`/api/providers/${providerId}/blocked-dates`) || [];
            list.replaceChildren();
            blockedDates.forEach(entry => {
                const row = el('article', 'flex flex-wrap items-center justify-between gap-2 rounded-xl border border-amber-200/70 bg-amber-50/50 p-2.5');
                const fullDate = entry.startTime === '00:00:00' && entry.endTime === '23:59:59';
                const timeRange = fullDate ? copy.fullDate : `${String(entry.startTime).slice(0, 5)}–${String(entry.endTime).slice(0, 5)}`;
                row.append(el('p', 'text-sm text-ink/75', `${entry.blockedDate} · ${timeRange}${entry.reason ? ` · ${entry.reason}` : ''}`));
                    row.append(actionButton(copy.unblock, 'btn-soft rounded-lg px-2.5 py-1 text-xs font-semibold',
                    button => withFeedback(async () => {
                        await request(`/api/providers/${providerId}/blocked-dates/${entry.id}`, 'DELETE');
                        await Promise.all([loadBlockedDates(), loadStats()]);
                    }, copy.dateUnblocked, button)));
                list.append(row);
            });
            if (!blockedDates.length) list.append(el('p', 'text-sm text-ink/55', 'No unavailable dates marked.'));
        } catch (error) {
            list.replaceChildren(el('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message || copy.requestError));
        }
    };

    const syncOfferingPricingControls = () => {
        const category = byId('offeringCategory')?.value;
        const freeBox = byId('offeringFreeCheckbox');
        const priceInput = byId('offeringPriceInput');
        if (!freeBox || !priceInput) return;
        if (category === 'PASTORAL') {
            freeBox.checked = true;
            freeBox.disabled = true;
            priceInput.value = '0.00';
            priceInput.disabled = true;
        } else {
            freeBox.disabled = false;
            priceInput.disabled = freeBox.checked;
            if (freeBox.checked) priceInput.value = '0.00';
        }
    };

    byId('offeringCategory')?.addEventListener('change', syncOfferingPricingControls);
    byId('offeringFreeCheckbox')?.addEventListener('change', syncOfferingPricingControls);

    byId('createOfferingForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formEl = event.currentTarget;
        const form = new FormData(formEl);
        const category = form.get('category');
        const freeService = category === 'PASTORAL' || Boolean(byId('offeringFreeCheckbox')?.checked);
        withFeedback(async () => {
            await request('/api/providers/me/services', 'POST', {
                name: emptyToNull(form.get('name')),
                description: emptyToNull(form.get('description')),
                category,
                durationMinutes: Number(form.get('durationMinutes')),
                price: freeService ? 0 : Number(form.get('price')),
                currency: emptyToNull(form.get('currency')) || 'TZS',
                freeService,
                active: true
            });
            formEl.reset();
            syncOfferingPricingControls();
            await Promise.all([loadOfferings(), loadStats()]);
        }, 'Service offering saved.', formEl);
    });

    byId('providerSlotForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formEl = event.currentTarget;
        const form = new FormData(formEl);
        const startTime = form.get('startTime');
        const endTime = form.get('endTime');
        if (endTime <= startTime) {
            showMessage(copy.slotValidation, true, formEl.querySelector('[data-operation-feedback]'));
            return;
        }
        withFeedback(async () => {
            await request(`/api/providers/${providerId}/availability`, 'POST', {
                startTime,
                endTime,
                capacity: Number(form.get('capacity')),
                blocked: false
            });
            formEl.reset();
            await Promise.all([loadSlots(), loadStats()]);
        }, copy.slotSaved, formEl);
    });

    byId('providerRecurrenceForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formEl = event.currentTarget;
        const form = new FormData(formEl);
        withFeedback(async () => {
            await request(`/api/providers/${providerId}/availability/recurrences`, 'POST', {
                dayOfWeek: Number(form.get('dayOfWeek')),
                startTime: form.get('startTime'),
                endTime: form.get('endTime'),
                capacity: Number(form.get('capacity')),
                validFrom: form.get('validFrom')
            });
            formEl.reset();
            await loadRecurrences();
        }, copy.weeklySaved, formEl);
    });

    byId('providerBlockedDateForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formEl = event.currentTarget;
        const form = new FormData(formEl);
        withFeedback(async () => {
            await request(`/api/providers/${providerId}/blocked-dates`, 'POST', {
                blockedDate: form.get('blockedDate'),
                startTime: form.get('startTime') || null,
                endTime: form.get('endTime') || null,
                reason: emptyToNull(form.get('reason'))
            });
            formEl.reset();
            await Promise.all([loadBlockedDates(), loadStats()]);
        }, copy.dateBlocked, formEl);
    });

    byId('providerProfileForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formEl = event.currentTarget;
        const form = new FormData(formEl);
        withFeedback(async () => {
            await request('/api/providers/me', 'PUT', {
                name: emptyToNull(form.get('name')),
                specialisation: emptyToNull(form.get('specialisation')),
                serviceMode: emptyToNull(form.get('serviceMode')),
                location: emptyToNull(form.get('location')),
                qualifications: emptyToNull(form.get('qualifications')),
                identityDetails: emptyToNull(form.get('identityDetails')),
                languages: emptyToNull(form.get('languages')),
                experienceYears: numOrNull(form.get('experienceYears')),
                timezone: emptyToNull(form.get('timezone')),
                responseDeadlineHours: numOrNull(form.get('responseDeadlineHours')),
                minLeadTimeHours: numOrNull(form.get('minLeadTimeHours')),
                cancellationCutoffHours: numOrNull(form.get('cancellationCutoffHours')),
                biography: emptyToNull(form.get('biography')),
                publicDescription: emptyToNull(form.get('publicDescription')),
                certifications: emptyToNull(form.get('certifications')),
                cancellationRule: emptyToNull(form.get('cancellationRule')),
                noShowRule: emptyToNull(form.get('noShowRule')),
                noShowRestrictionHours: numOrNull(form.get('noShowRestrictionHours'))
            });
        }, 'Profile saved. Changes are active immediately.', formEl);
    });

    byId('refreshProviderBookings')?.addEventListener('click', () =>
        Promise.all([loadBookings(), loadReschedules(), loadStats()]));
    byId('refreshOfferings')?.addEventListener('click', () =>
        Promise.all([loadOfferings(), loadStats()]));
    byId('refreshProviderSlots')?.addEventListener('click', () => Promise.all([loadSlots(), loadStats()]));

    syncOfferingPricingControls();
    if (page === 'overview' || page === 'reports') {
        loadStats();
    } else if (page === 'appointments') {
        Promise.all([loadBookings(), loadReschedules()]);
    } else if (page === 'services') {
        loadOfferings();
    } else if (page === 'availability') {
        loadSlots();
    } else if (page === 'working-schedule') {
        loadRecurrences();
    } else if (page === 'unavailable') {
        loadBlockedDates();
    }
})();
