(() => {
    const root = document.getElementById('providerWorkspace');
    if (!root) return;

    const providerId = root.dataset.providerId;
    const feedback = document.getElementById('providerFeedback');
    const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content;

    const el = (tag, className, text) => {
        const node = document.createElement(tag);
        if (className) node.className = className;
        if (text !== undefined) node.textContent = text;
        return node;
    };

    const showMessage = (message, isError) => {
        feedback.textContent = message;
        feedback.className = `mt-5 rounded-2xl border px-4 py-3 text-sm font-medium ${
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

    const withFeedback = async (action, successMessage) => {
        try {
            await action();
            showMessage(successMessage, false);
        } catch (error) {
            showMessage(error.message || 'The operation could not be completed.', true);
        }
    };

    const actionButton = (text, className, handler) => {
        const button = el('button', className, text);
        button.type = 'button';
        button.addEventListener('click', handler);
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
            const node = document.getElementById(id);
            if (node) node.textContent = String(value ?? 0);
        };
        set('statPending', stats.pendingBookings);
        set('statConfirmed', stats.confirmedBookings);
        set('statCompleted', stats.completedBookings);
        set('statOfferings', stats.activeOfferings);
        set('statSlots', stats.upcomingSlots);
    };

    const loadBookings = async () => {
        const list = document.getElementById('providerBookingsList');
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
                        () => bookingAction(booking.id, 'approve', 'Appointment approved.')));
                    actions.append(actionButton('Reject', 'rounded-lg border border-amber-200 px-3 py-1.5 text-xs font-semibold text-amber-800',
                        () => {
                            const reason = window.prompt('Rejection reason (optional):');
                            if (reason !== null) bookingAction(booking.id, 'reject', 'Appointment rejected.', { reason: reason.trim() || null });
                        }));
                }
                if (booking.status === 'CONFIRMED') {
                    actions.append(actionButton('Complete', 'btn-soft rounded-lg px-3 py-1.5 text-xs font-semibold',
                        () => bookingAction(booking.id, 'complete', 'Appointment completed.')));
                    actions.append(actionButton('Mark no-show', 'rounded-lg border border-amber-200 px-3 py-1.5 text-xs font-semibold text-amber-800',
                        () => bookingAction(booking.id, 'no-show', 'Appointment marked as no-show.')));
                    actions.append(actionButton('Cancel', 'rounded-lg border border-red-200 px-3 py-1.5 text-xs font-semibold text-red-700',
                        () => {
                            const reason = window.prompt('Reason for cancellation (required):');
                            if (reason === null) return;
                            if (!reason.trim()) return showMessage('A cancellation reason is required.', true);
                            bookingAction(booking.id, 'cancel-by-staff', 'Appointment cancelled.', { reason: reason.trim() });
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
        const list = document.getElementById('providerReschedulesList');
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
                    () => withFeedback(async () => {
                        await request(`/api/bookings/reschedules/${item.id}/approve`, 'POST', {});
                        await Promise.all([loadReschedules(), loadBookings(), loadStats()]);
                    }, 'Reschedule approved.')));
                actions.append(actionButton('Reject', 'rounded-lg border border-amber-200 px-3 py-1.5 text-xs font-semibold text-amber-800',
                    () => withFeedback(async () => {
                        await request(`/api/bookings/reschedules/${item.id}/reject`, 'POST', {});
                        await Promise.all([loadReschedules(), loadBookings(), loadStats()]);
                    }, 'Reschedule rejected.')));
                card.append(actions);
                list.append(card);
            });
            if (!items.length) list.append(el('p', 'py-2 text-sm text-ink/55', 'No pending reschedule requests.'));
        } catch (error) {
            list.replaceChildren(el('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
        }
    };

    const bookingAction = (id, action, successMessage, body = {}) => withFeedback(async () => {
        await request(`/api/bookings/${id}/${action}`, 'POST', body);
        await Promise.all([loadBookings(), loadStats()]);
    }, successMessage);

    const loadOfferings = async () => {
        const list = document.getElementById('offeringsList');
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
                    () => withFeedback(async () => {
                        await request(`/api/providers/me/services/${item.id}/active`, 'PATCH', { active: !item.active });
                        await Promise.all([loadOfferings(), loadStats()]);
                    }, item.active ? 'Service deactivated.' : 'Service activated.')));
                card.append(header);
                list.append(card);
            });
            if (!offerings.length) list.append(el('p', 'py-2 text-sm text-ink/55', 'No custom service offerings configured yet.'));
        } catch (error) {
            list.replaceChildren(el('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
        }
    };

    const loadSchedule = async () => {
        const slotsList = document.getElementById('providerSlotsList');
        const recurrencesList = document.getElementById('providerRecurrencesList');
        const blockedList = document.getElementById('providerBlockedDatesList');
        try {
            const [slots, recurrences, blockedDates] = await Promise.all([
                request(`/api/providers/${providerId}/availability`),
                request(`/api/providers/${providerId}/availability/recurrences`),
                request(`/api/providers/${providerId}/blocked-dates`)
            ]);
            if (slotsList) {
                slotsList.replaceChildren();
                (slots || []).forEach(slot => {
                    const row = el('article', 'flex flex-wrap items-center justify-between gap-2 rounded-xl border border-ink/10 bg-cream/60 p-3');
                    row.append(el('p', 'text-xs text-ink/75',
                        `${new Date(slot.startTime).toLocaleString()} – ${new Date(slot.endTime).toLocaleTimeString()} · ${slot.bookedCount}/${slot.capacity} booked${slot.blocked ? ' · Blocked' : ''}`));
                    row.append(actionButton(slot.blocked ? 'Unblock' : 'Block',
                        'btn-soft rounded-lg px-3 py-1 text-xs font-semibold',
                        () => withFeedback(async () => {
                            await request(`/api/providers/${providerId}/availability/${slot.id}/block`, 'PATCH', { blocked: !slot.blocked });
                            await Promise.all([loadSchedule(), loadStats()]);
                        }, 'Slot updated.')));
                    slotsList.append(row);
                });
                if (!(slots || []).length) slotsList.append(el('p', 'text-xs text-ink/55', 'No availability slots yet.'));
            }
            if (recurrencesList) {
                recurrencesList.replaceChildren();
                (recurrences || []).forEach(rule => {
                    const row = el('article', 'flex flex-wrap items-center justify-between gap-2 rounded-xl border border-brand/15 bg-brand/[.04] p-2.5');
                    row.append(el('p', 'text-xs text-ink/75', `Day ${rule.dayOfWeek} · ${rule.startTime}–${rule.endTime} · ${rule.validFrom} to ${rule.validUntil}`));
                    row.append(actionButton('Remove', 'rounded-lg border border-red-200 px-2.5 py-1 text-xs font-semibold text-red-700',
                        () => withFeedback(async () => {
                            await request(`/api/providers/${providerId}/availability/recurrences/${rule.id}`, 'DELETE');
                            await loadSchedule();
                        }, 'Weekly rule removed.')));
                    recurrencesList.append(row);
                });
            }
            if (blockedList) {
                blockedList.replaceChildren();
                (blockedDates || []).forEach(entry => {
                    const row = el('article', 'flex flex-wrap items-center justify-between gap-2 rounded-xl border border-amber-200/70 bg-amber-50/50 p-2.5');
                    row.append(el('p', 'text-xs text-ink/75', `${entry.blockedDate}${entry.reason ? ` · ${entry.reason}` : ''}`));
                    row.append(actionButton('Unblock', 'btn-soft rounded-lg px-2.5 py-1 text-xs font-semibold',
                        () => withFeedback(async () => {
                            await request(`/api/providers/${providerId}/blocked-dates/${entry.id}`, 'DELETE');
                            await Promise.all([loadSchedule(), loadStats()]);
                        }, 'Date unblocked.')));
                    blockedList.append(row);
                });
                if (!(blockedDates || []).length) blockedList.append(el('p', 'text-xs text-ink/55', 'No unavailable dates marked.'));
            }
        } catch (error) {
            if (slotsList) slotsList.replaceChildren(el('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
        }
    };

    const loadDocuments = async () => {
        const list = document.getElementById('providerDocumentsList');
        if (!list) return;
        try {
            const docs = await request('/api/providers/me/documents') || [];
            list.replaceChildren();
            docs.forEach(doc => {
                const row = el('article', 'flex flex-wrap items-center justify-between gap-2 rounded-xl border border-ink/10 bg-cream/60 p-3');
                row.append(el('span', 'text-sm text-ink', `${doc.originalFilename} (${Math.ceil(doc.sizeBytes / 1024)} KB)`));
                const link = el('a', 'text-xs font-semibold text-brand hover:underline', 'Download');
                link.href = `/api/providers/me/documents/${doc.id}`;
                row.append(link);
                list.append(row);
            });
            if (!docs.length) list.append(el('p', 'text-xs text-ink/55', 'No verification documents uploaded yet.'));
        } catch (error) {
            list.replaceChildren(el('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
        }
    };

    const syncOfferingPricingControls = () => {
        const category = document.getElementById('offeringCategory')?.value;
        const freeBox = document.getElementById('offeringFreeCheckbox');
        const priceInput = document.getElementById('offeringPriceInput');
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

    document.getElementById('offeringCategory')?.addEventListener('change', syncOfferingPricingControls);
    document.getElementById('offeringFreeCheckbox')?.addEventListener('change', syncOfferingPricingControls);

    document.getElementById('createOfferingForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formEl = event.currentTarget;
        const form = new FormData(formEl);
        const category = form.get('category');
        const freeService = category === 'PASTORAL' || Boolean(document.getElementById('offeringFreeCheckbox')?.checked);
        withFeedback(async () => {
            await request('/api/providers/me/services', 'POST', {
                name: emptyToNull(form.get('name')),
                description: emptyToNull(form.get('description')),
                category,
                durationMinutes: Number(form.get('durationMinutes')),
                price: freeService ? 0 : Number(form.get('price')),
                currency: emptyToNull(form.get('currency')) || 'TZS',
                freeService,
                active: false
            });
            formEl.reset();
            syncOfferingPricingControls();
            await Promise.all([loadOfferings(), loadStats()]);
        }, 'Service offering saved.');
    });

    document.getElementById('providerSlotForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formEl = event.currentTarget;
        const form = new FormData(formEl);
        withFeedback(async () => {
            await request(`/api/providers/${providerId}/availability`, 'POST', {
                startTime: form.get('startTime'),
                endTime: form.get('endTime'),
                capacity: Number(form.get('capacity')),
                blocked: false
            });
            formEl.reset();
            await Promise.all([loadSchedule(), loadStats()]);
        }, 'Availability slot added.');
    });

    document.getElementById('providerRecurrenceForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formEl = event.currentTarget;
        const form = new FormData(formEl);
        withFeedback(async () => {
            await request(`/api/providers/${providerId}/availability/recurrences`, 'POST', {
                dayOfWeek: Number(form.get('dayOfWeek')),
                startTime: form.get('startTime'),
                endTime: form.get('endTime'),
                capacity: Number(form.get('capacity')),
                validFrom: form.get('validFrom'),
                validUntil: form.get('validUntil')
            });
            formEl.reset();
            await loadSchedule();
        }, 'Weekly availability rule saved.');
    });

    document.getElementById('providerGenerateForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const form = new FormData(event.currentTarget);
        const query = new URLSearchParams({ from: form.get('from'), to: form.get('to') });
        withFeedback(async () => {
            await request(`/api/providers/${providerId}/availability/recurrences/generate?${query}`, 'POST');
            await Promise.all([loadSchedule(), loadStats()]);
        }, 'Slots generated from weekly rules.');
    });

    document.getElementById('providerBlockedDateForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formEl = event.currentTarget;
        const form = new FormData(formEl);
        withFeedback(async () => {
            await request(`/api/providers/${providerId}/blocked-dates`, 'POST', {
                blockedDate: form.get('blockedDate'),
                reason: emptyToNull(form.get('reason'))
            });
            formEl.reset();
            await Promise.all([loadSchedule(), loadStats()]);
        }, 'Unavailable date added.');
    });

    document.getElementById('providerProfileForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const form = new FormData(event.currentTarget);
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
        }, 'Profile saved. Verified-field changes wait for re-verification.');
    });

    document.getElementById('providerDocumentForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const input = document.getElementById('verificationFileInput');
        if (!input?.files?.length) return showMessage('Choose a PDF, PNG, or JPEG file first.', true);
        const data = new FormData();
        data.append('file', input.files[0]);
        withFeedback(async () => {
            const headers = {};
            if (csrfToken && csrfHeader) headers[csrfHeader] = csrfToken;
            const response = await fetch('/api/providers/me/documents', {
                method: 'POST',
                credentials: 'same-origin',
                headers,
                body: data
            });
            const result = await response.json().catch(() => null);
            if (!response.ok || result?.success === false) {
                throw new Error(result?.message || `Upload failed (${response.status}).`);
            }
            input.value = '';
            await loadDocuments();
        }, 'Verification document uploaded securely.');
    });

    document.getElementById('refreshProviderBookings')?.addEventListener('click', () =>
        Promise.all([loadBookings(), loadReschedules(), loadStats()]));
    document.getElementById('refreshOfferings')?.addEventListener('click', () =>
        Promise.all([loadOfferings(), loadStats()]));
    document.getElementById('refreshProviderSchedule')?.addEventListener('click', () =>
        Promise.all([loadSchedule(), loadStats()]));

    syncOfferingPricingControls();
    Promise.all([loadStats(), loadBookings(), loadReschedules(), loadOfferings(), loadSchedule(), loadDocuments()]);
})();
