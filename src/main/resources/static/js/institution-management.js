(() => {
    const root = document.getElementById('institutionOperations');
    if (!root) return;

    const institutionId = root.dataset.institutionId;
    const canManageProfile = root.dataset.canManageProfile === 'true';
    const canManageStaff = root.dataset.canManageStaff === 'true';
    const canManageRoles = root.dataset.canManageRoles === 'true';
    const canViewProviders = root.dataset.canViewProviders === 'true';
    const canManageProviders = root.dataset.canManageProviders === 'true';
    const canVerifyProviders = root.dataset.canVerifyProviders === 'true';
    const canManageSchedules = root.dataset.canManageSchedules === 'true';
    const canViewBookings = root.dataset.canViewBookings === 'true';
    const canDecideBookings = root.dataset.canDecideBookings === 'true';
    const canCancelBookings = root.dataset.canCancelBookings === 'true';
    const feedback = document.getElementById('institutionOpsFeedback');
    const state = { roles: [], assignableRoles: [], permissions: [], providers: [] };
    const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content;

    const element = (tag, className, text) => {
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

    const apiRoot = `/api/institutions/${encodeURIComponent(institutionId)}`;

    const loadPermissions = async () => {
        if (!canManageRoles) return;
        state.permissions = await request(`${apiRoot}/permissions`) || [];
        const choices = document.getElementById('permissionChoices');
        choices.replaceChildren();
        state.permissions.forEach(permission => {
            const label = element('label', 'flex gap-2 rounded-xl border border-ink/10 bg-cream/60 p-3 text-sm text-ink');
            const input = document.createElement('input');
            input.type = 'checkbox';
            input.value = permission.code;
            input.className = 'mt-1 accent-brand';
            label.append(input, element('span', '', permission.label));
            const description = element('span', 'block text-xs text-ink/50', permission.description);
            label.lastElementChild.append(description);
            choices.append(label);
        });
    };

    const loadRoles = async () => {
        if (!canManageRoles) return;
        state.roles = await request(`${apiRoot}/roles`) || [];
        renderRoles();
    };

    const loadAssignableRoles = async () => {
        if (!canManageStaff) return;
        state.assignableRoles = await request(`${apiRoot}/roles/assignable`) || [];
        const roleSelect = document.getElementById('newStaffRole');
        if (roleSelect) {
            const current = roleSelect.value;
            roleSelect.replaceChildren(new Option('Default Officer', ''));
            state.assignableRoles.forEach(role => {
                roleSelect.add(new Option(role.name, String(role.id)));
            });
            if ([...roleSelect.options].some(opt => opt.value === current)) {
                roleSelect.value = current;
            }
        }
    };

    const syncProviderSelects = (providers) => {
        const optionTemplate = document.getElementById('institutionProviderOptions');
        if (optionTemplate) {
            const fragment = document.createDocumentFragment();
            providers.forEach(provider => {
                const label = `${provider.name} · ${provider.category || provider.serviceType || 'Provider'}`;
                fragment.append(new Option(label, String(provider.id)));
            });
            optionTemplate.content.replaceChildren(fragment);
        }
        const scheduleSelect = document.getElementById('scheduleProvider');
        if (scheduleSelect) {
            const current = scheduleSelect.value;
            scheduleSelect.replaceChildren(new Option('Choose provider', ''));
            providers.forEach(provider => {
                scheduleSelect.add(new Option(provider.name, String(provider.id)));
            });
            if ([...scheduleSelect.options].some(opt => opt.value === current)) {
                scheduleSelect.value = current;
            }
        }
    };

    const emptyToNull = (value) => {
        if (value === null || value === undefined) return null;
        const trimmed = String(value).trim();
        return trimmed === '' ? null : trimmed;
    };

    const numberOrNull = (value) => {
        const trimmed = emptyToNull(value);
        return trimmed === null ? null : Number(trimmed);
    };

    const loadProviders = async () => {
        const list = document.getElementById('providerList');
        if (!canViewProviders && !canManageProviders && !canVerifyProviders) return;
        if (!list) return;
        try {
            state.providers = await request(`${apiRoot}/providers`) || [];
            syncProviderSelects(state.providers);
            list.replaceChildren();
            state.providers.forEach(provider => {
                const card = element('article', 'rounded-2xl border border-ink/10 bg-cream/60 p-4');
                const header = element('div', 'flex flex-wrap items-start justify-between gap-3');
                const summary = element('div');
                summary.append(element('h3', 'font-semibold text-ink', provider.name));
                const metaParts = [
                    provider.serviceType || provider.category || 'Provider',
                    provider.serviceMode,
                    provider.location
                ].filter(Boolean);
                summary.append(element('p', 'mt-1 text-sm text-ink/55', metaParts.join(' · ')));
                const statusParts = [
                    provider.verificationStatus || 'UNVERIFIED',
                    provider.published ? 'Published' : 'Not published'
                ];
                if (provider.pendingReverification) statusParts.push('Re-verification pending');
                summary.append(element('p', 'mt-1 text-xs text-ink/50', statusParts.join(' · ')));
                header.append(summary);

                const badges = element('div', 'flex flex-wrap items-center gap-2');
                if (canVerifyProviders && (provider.verificationStatus === 'PENDING' || provider.pendingReverification)) {
                    badges.append(actionButton('Verify', 'btn-primary rounded-lg px-3 py-1.5 text-xs font-semibold',
                        () => withFeedback(async () => {
                            await request(`${apiRoot}/providers/${provider.id}/verify`, 'POST');
                            await Promise.all([loadProviders(), renderStaff()]);
                        }, 'Provider verified.')));
                    badges.append(actionButton('Reject', 'rounded-lg border border-amber-200 px-3 py-1.5 text-xs font-semibold text-amber-800',
                        () => {
                            const reason = window.prompt('Reason for rejecting this provider (required):');
                            if (reason === null) return;
                            if (!reason.trim()) {
                                showMessage('A rejection reason is required.', true);
                                return;
                            }
                            withFeedback(async () => {
                                await request(`${apiRoot}/providers/${provider.id}/reject`, 'POST', { reason: reason.trim() });
                                await Promise.all([loadProviders(), renderStaff()]);
                            }, 'Provider rejected.');
                        }));
                } else {
                    badges.append(element('span', 'rounded-full bg-brand/10 px-3 py-1 text-xs font-semibold text-brand',
                        provider.published ? 'Published' : (provider.verificationStatus || 'Unpublished')));
                }
                header.append(badges);
                card.append(header);

                if (canManageProviders) {
                    const details = element('details', 'mt-3 rounded-xl border border-ink/10 p-3');
                    details.append(element('summary', 'cursor-pointer text-sm font-semibold text-brand', 'Edit provider profile and policies'));
                    const form = element('form', 'mt-3 grid gap-3 sm:grid-cols-2');

                    const addField = (labelText, name, value, attrs = {}, tag = 'input') => {
                        const label = element('label', 'text-xs font-medium text-ink/75', labelText);
                        const input = element(tag, 'field mt-1 w-full');
                        input.name = name;
                        if (tag === 'select') {
                            const template = document.getElementById('serviceModeOptions');
                            if (template) {
                                template.content.querySelectorAll('option').forEach(opt => {
                                    const clone = opt.cloneNode(true);
                                    clone.selected = clone.value === value;
                                    input.append(clone);
                                });
                            }
                        } else {
                            input.value = value ?? '';
                            Object.entries(attrs).forEach(([k, v]) => { input[k] = v; });
                        }
                        label.append(input);
                        form.append(label);
                        return input;
                    };

                    const nameInput = addField('Name (re-verified)', 'name', provider.name, { maxLength: 150 });
                    const locationInput = addField('Location (re-verified)', 'location', provider.location || '', { maxLength: 200 });
                    const modeInput = addField('Service mode (re-verified)', 'serviceMode', provider.serviceMode, {}, 'select');
                    const deadlineInput = addField('Response deadline (hours)', 'responseDeadlineHours', provider.responseDeadlineHours, { type: 'number', min: 1 });
                    const leadTimeInput = addField('Min lead time (hours)', 'minLeadTimeHours', provider.minLeadTimeHours, { type: 'number', min: 0 });
                    const cutoffInput = addField('Cancellation cutoff (hours)', 'cancellationCutoffHours', provider.cancellationCutoffHours, { type: 'number', min: 0 });
                    const cancelRuleInput = addField('Cancellation rule', 'cancellationRule', provider.cancellationRule || '', { maxLength: 500 });
                    cancelRuleInput.parentElement.classList.add('sm:col-span-2');
                    const qualsInput = addField('Qualifications (re-verified, leave blank to keep)', 'qualifications', '', { maxLength: 2000 });
                    qualsInput.parentElement.classList.add('sm:col-span-2');
                    const idDetailsInput = addField('Identity details (re-verified, leave blank to keep)', 'identityDetails', '', { maxLength: 2000 });
                    idDetailsInput.parentElement.classList.add('sm:col-span-2');

                    const save = element('button', 'btn-soft rounded-xl px-4 py-2 text-xs font-semibold sm:col-span-2', 'Save provider changes');
                    save.type = 'submit';
                    form.append(save);
                    form.addEventListener('submit', event => {
                        event.preventDefault();
                        const payload = {
                            name: emptyToNull(nameInput.value) !== (provider.name || null) ? emptyToNull(nameInput.value) : null,
                            location: emptyToNull(locationInput.value) !== (emptyToNull(provider.location)) ? emptyToNull(locationInput.value) : null,
                            serviceMode: modeInput.value !== provider.serviceMode ? modeInput.value : null,
                            qualifications: emptyToNull(qualsInput.value),
                            identityDetails: emptyToNull(idDetailsInput.value),
                            responseDeadlineHours: numberOrNull(deadlineInput.value),
                            minLeadTimeHours: numberOrNull(leadTimeInput.value),
                            cancellationCutoffHours: numberOrNull(cutoffInput.value),
                            cancellationRule: emptyToNull(cancelRuleInput.value)
                        };
                        withFeedback(async () => {
                            await request(`${apiRoot}/providers/${provider.id}`, 'PUT', payload);
                            await Promise.all([loadProviders(), renderStaff()]);
                        }, 'Provider updated. Changes to verified fields wait for re-verification.');
                    });
                    details.append(form);
                    card.append(details);
                }
                list.append(card);
            });
            if (!state.providers.length) {
                list.append(element('p', 'rounded-xl bg-cream/70 p-4 text-sm text-ink/55', 'No providers are available in your permitted provider scope.'));
            }
        } catch (error) {
            list.replaceChildren(element('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
        }
    };

    const renderRolePermissions = (role) => {
        const details = element('details', 'mt-3 rounded-xl border border-ink/10 p-3');
        details.append(element('summary', 'cursor-pointer text-sm font-semibold text-brand', 'Edit role and permissions'));
        const form = element('form', 'mt-3 space-y-3');
        const name = element('input', 'field w-full');
        name.name = 'name';
        name.maxLength = 80;
        name.value = role.name;
        name.required = true;
        const description = element('input', 'field w-full');
        description.name = 'description';
        description.maxLength = 255;
        description.value = role.description || '';
        form.append(name, description);
        const permissionGrid = element('div', 'grid gap-2 sm:grid-cols-2');
        state.permissions.forEach(permission => {
            const label = element('label', 'flex items-center gap-2 text-xs text-ink/75');
            const checkbox = document.createElement('input');
            checkbox.type = 'checkbox';
            checkbox.value = permission.code;
            checkbox.checked = (role.permissions || []).includes(permission.code);
            checkbox.disabled = role.protectedRole && role.systemKey === 'MANAGER';
            checkbox.className = 'accent-brand';
            label.append(checkbox, element('span', '', permission.label));
            permissionGrid.append(label);
        });
        form.append(permissionGrid);
        const save = element('button', 'btn-soft rounded-xl px-3 py-2 text-xs font-semibold', 'Save changes');
        save.type = 'submit';
        form.append(save);
        form.addEventListener('submit', event => {
            event.preventDefault();
            withFeedback(async () => {
                const permissions = [...permissionGrid.querySelectorAll('input:checked')].map(input => input.value);
                await request(`${apiRoot}/roles/${role.id}`, 'PUT', {
                    name: name.value.trim(),
                    description: description.value.trim()
                });
                if (!(role.protectedRole && role.systemKey === 'MANAGER')) {
                    await request(`${apiRoot}/roles/${role.id}/permissions`, 'PUT', { permissions });
                }
                await Promise.all([loadRoles(), loadAssignableRoles()]);
                await renderStaff();
            }, 'Role changes saved.');
        });
        details.append(form);
        return details;
    };

    const renderRoles = () => {
        const list = document.getElementById('roleList');
        if (!list) return;
        list.replaceChildren();
        state.roles.forEach(role => {
            const card = element('article', 'rounded-2xl border border-ink/10 bg-cream/60 p-4');
            const header = element('div', 'flex flex-wrap items-start justify-between gap-3');
            const summary = element('div');
            summary.append(element('h3', 'font-semibold text-ink', role.name));
            summary.append(element('p', 'mt-1 text-xs text-ink/55',
                `${role.description || 'No description'} · ${role.active ? 'Active' : 'Inactive'}${role.protectedRole ? ' · Protected' : ''}`));
            header.append(summary);
            const actions = element('div', 'flex gap-2');
            const toggle = element('button', 'btn-soft rounded-lg px-3 py-1.5 text-xs font-semibold',
                role.active ? 'Deactivate' : 'Activate');
            toggle.type = 'button';
            toggle.disabled = role.protectedRole;
            toggle.addEventListener('click', () => withFeedback(async () => {
                await request(`${apiRoot}/roles/${role.id}/active`, 'PATCH', { active: !role.active });
                await Promise.all([loadRoles(), loadAssignableRoles()]);
                await renderStaff();
            }, 'Role status updated.'));
            actions.append(toggle);
            if (!role.protectedRole) {
                const remove = element('button', 'rounded-lg border border-red-200 px-3 py-1.5 text-xs font-semibold text-red-700 hover:bg-red-50', 'Delete');
                remove.type = 'button';
                remove.addEventListener('click', () => {
                    if (!window.confirm(`Delete the ${role.name} role? Roles assigned to staff cannot be deleted.`)) return;
                    withFeedback(async () => {
                        await request(`${apiRoot}/roles/${role.id}`, 'DELETE');
                        await Promise.all([loadRoles(), loadAssignableRoles()]);
                        await renderStaff();
                    }, 'Role deleted.');
                });
                actions.append(remove);
            }
            header.append(actions);
            card.append(header);
            if (canManageRoles) card.append(renderRolePermissions(role));
            list.append(card);
        });
        if (!state.roles.length) list.append(element('p', 'py-4 text-sm text-ink/55', 'No institution roles found.'));
    };

    const renderStaff = async () => {
        const list = document.getElementById('staffList');
        if (!canManageStaff || !list) return;
        try {
            const staffMembers = await request(`${apiRoot}/staff`) || [];
            list.replaceChildren();
            staffMembers.forEach(staff => {
                const card = element('article', 'rounded-2xl border border-ink/10 bg-cream/60 p-4');
                const header = element('div', 'flex flex-wrap items-start justify-between gap-3');
                const identity = element('div');
                identity.append(element('h3', 'font-semibold text-ink', staff.name));
                identity.append(element('p', 'mt-1 text-sm text-ink/55',
                    `${staff.phone}${staff.email ? ` · ${staff.email}` : ''}`));
                identity.append(element('p', 'mt-1 text-xs text-ink/50',
                    `${staff.roleName || 'No role'} · ${staff.verified ? 'Verified' : 'Verification pending'} · ${staff.active ? 'Active' : 'Inactive'}`));
                header.append(identity);
                const actions = element('div', 'flex flex-wrap gap-2');
                if (!staff.verified && staff.active) {
                    actions.append(actionButton('Verify', 'btn-primary rounded-lg px-3 py-1.5 text-xs font-semibold',
                        () => staffAction(staff.id, 'verify', 'Staff member verified.')));
                    actions.append(actionButton('Reject', 'rounded-lg border border-amber-200 px-3 py-1.5 text-xs font-semibold text-amber-800',
                        () => staffAction(staff.id, 'reject', 'Pending staff membership rejected.')));
                }
                if (staff.active) {
                    actions.append(actionButton('Remove', 'rounded-lg border border-red-200 px-3 py-1.5 text-xs font-semibold text-red-700',
                        () => {
                            if (window.confirm(`Remove ${staff.name} from this institution?`)) {
                                staffAction(staff.id, 'remove', 'Staff member removed.');
                            }
                        }));
                }
                header.append(actions);
                card.append(header);

                if (canManageStaff && state.assignableRoles.length) {
                    const roleForm = element('form', 'mt-3 flex flex-wrap gap-2');
                    const select = element('select', 'field min-w-0 flex-1');
                    let hasCurrent = false;
                    state.assignableRoles.forEach(role => {
                        const selected = role.id === staff.roleId;
                        if (selected) hasCurrent = true;
                        select.add(new Option(role.name, String(role.id), false, selected));
                    });
                    if (!hasCurrent && staff.roleId) {
                        const currentOpt = new Option(`${staff.roleName || 'Current role'} (current)`, String(staff.roleId), true, true);
                        currentOpt.disabled = true;
                        select.prepend(currentOpt);
                    }
                    roleForm.append(select);
                    const saveRole = element('button', 'btn-soft rounded-xl px-3 py-2 text-xs font-semibold', 'Update role');
                    saveRole.type = 'submit';
                    roleForm.append(saveRole);
                    roleForm.addEventListener('submit', event => {
                        event.preventDefault();
                        withFeedback(async () => {
                            await request(`${apiRoot}/staff/${staff.id}/role`, 'PUT', { roleId: Number(select.value) });
                            await renderStaff();
                        }, 'Staff role updated.');
                    });
                    card.append(roleForm);
                }

                const providerTemplate = document.getElementById('institutionProviderOptions');
                if (providerTemplate && providerTemplate.content.querySelector('option')) {
                    const providerForm = element('form', 'mt-3 space-y-2 border-t border-ink/10 pt-3');
                    providerForm.append(element('p', 'text-xs font-semibold text-ink/65', 'Provider access scope'));
                    const select = element('select', 'field min-h-24 w-full');
                    select.multiple = true;
                    providerTemplate.content.querySelectorAll('option').forEach(option => {
                        const clone = option.cloneNode(true);
                        clone.selected = (staff.providerIds || []).includes(Number(clone.value));
                        select.append(clone);
                    });
                    providerForm.append(select);
                    const saveProviders = element('button', 'btn-soft rounded-xl px-3 py-2 text-xs font-semibold', 'Save provider scope');
                    saveProviders.type = 'submit';
                    providerForm.append(saveProviders);
                    providerForm.addEventListener('submit', event => {
                        event.preventDefault();
                        withFeedback(async () => {
                            const providerIds = [...select.selectedOptions].map(option => Number(option.value));
                            await request(`${apiRoot}/staff/${staff.id}/providers`, 'PUT', { providerIds });
                            await renderStaff();
                        }, 'Provider scope updated.');
                    });
                    card.append(providerForm);
                }
                list.append(card);
            });
            if (!staffMembers.length) list.append(element('p', 'py-4 text-sm text-ink/55', 'No staff members are registered.'));
        } catch (error) {
            list.replaceChildren(element('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
        }
    };

    const actionButton = (text, className, action) => {
        const button = element('button', className, text);
        button.type = 'button';
        button.addEventListener('click', action);
        return button;
    };

    const staffAction = async (userId, operation, successMessage) => {
        await withFeedback(async () => {
            await request(`${apiRoot}/staff/${userId}/${operation}`, 'POST');
            await renderStaff();
        }, successMessage);
    };

    const loadSchedules = async () => {
        const providerId = document.getElementById('scheduleProvider')?.value;
        const list = document.getElementById('scheduleList');
        if (!providerId || !list) {
            if (list) list.replaceChildren(element('p', 'py-3 text-sm text-ink/55', 'Choose a provider to view its schedule.'));
            return;
        }
        try {
            const [slots, recurrences] = await Promise.all([
                request(`/api/providers/${providerId}/availability`),
                request(`/api/providers/${providerId}/availability/recurrences`)
            ]);
            list.replaceChildren();
            (slots || []).forEach(slot => {
                const card = element('article', 'flex flex-wrap items-center justify-between gap-3 rounded-xl border border-ink/10 bg-cream/60 p-3');
                const when = `${new Date(slot.startTime).toLocaleString()} – ${new Date(slot.endTime).toLocaleTimeString()} · ${slot.bookedCount}/${slot.capacity} booked${slot.blocked ? ' · Blocked' : ''}`;
                card.append(element('p', 'text-sm text-ink/75', when));
                const toggle = actionButton(slot.blocked ? 'Unblock' : 'Block',
                    'btn-soft rounded-lg px-3 py-1.5 text-xs font-semibold',
                    () => withFeedback(async () => {
                        await request(`/api/providers/${providerId}/availability/${slot.id}/block`, 'PATCH', { blocked: !slot.blocked });
                        await loadSchedules();
                    }, 'Availability updated.'));
                card.append(toggle);
                list.append(card);
            });
            (recurrences || []).forEach(rule => {
                const card = element('article', 'flex flex-wrap items-center justify-between gap-3 rounded-xl border border-brand/15 bg-brand/[.04] p-3');
                card.append(element('p', 'text-sm text-ink/75',
                    `Weekly · day ${rule.dayOfWeek} · ${rule.startTime}–${rule.endTime} · ${rule.validFrom} to ${rule.validUntil}`));
                card.append(actionButton('Remove', 'rounded-lg border border-red-200 px-3 py-1.5 text-xs font-semibold text-red-700',
                    () => withFeedback(async () => {
                        await request(`/api/providers/${providerId}/availability/recurrences/${rule.id}`, 'DELETE');
                        await loadSchedules();
                    }, 'Recurring schedule removed.')));
                list.append(card);
            });
            if (!(slots || []).length && !(recurrences || []).length) {
                list.append(element('p', 'py-3 text-sm text-ink/55', 'No availability or recurring schedules yet.'));
            }
        } catch (error) {
            list.replaceChildren(element('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
        }
    };

    const loadBookings = async () => {
        const list = document.getElementById('institutionBookings');
        if (!canViewBookings || !list) return;
        try {
            const bookings = await request('/api/bookings/institution') || [];
            list.replaceChildren();
            bookings.forEach(booking => {
                const card = element('article', 'rounded-2xl border border-ink/10 bg-cream/60 p-4');
                const header = element('div', 'flex flex-wrap items-start justify-between gap-3');
                const details = element('div');
                details.append(element('h3', 'font-semibold text-ink', `${booking.providerName} · ${booking.serviceType || 'Appointment'}`));
                details.append(element('p', 'mt-1 text-sm text-ink/60',
                    `${new Date(booking.startTime).toLocaleString()} · ${booking.attendeeName || booking.seekerName || 'Attendee'}`));
                if (booking.message) details.append(element('p', 'mt-2 text-sm text-ink/60', booking.message));
                header.append(details);
                header.append(element('span', 'rounded-full bg-brand/10 px-3 py-1 text-xs font-semibold text-brand', booking.status));
                card.append(header);
                const actions = element('div', 'mt-3 flex flex-wrap gap-2');
                if (booking.status === 'PENDING' && canDecideBookings) {
                    actions.append(actionButton('Approve', 'btn-primary rounded-lg px-3 py-1.5 text-xs font-semibold',
                        () => bookingAction(booking.id, 'approve', 'Appointment approved.')));
                    actions.append(actionButton('Reject', 'rounded-lg border border-amber-200 px-3 py-1.5 text-xs font-semibold text-amber-800',
                        () => bookingAction(booking.id, 'reject', 'Appointment rejected.')));
                }
                if (booking.status === 'CONFIRMED' && canDecideBookings) {
                    actions.append(actionButton('Complete', 'btn-soft rounded-lg px-3 py-1.5 text-xs font-semibold',
                        () => bookingAction(booking.id, 'complete', 'Appointment marked complete.')));
                    actions.append(actionButton('Mark no-show', 'rounded-lg border border-amber-200 px-3 py-1.5 text-xs font-semibold text-amber-800',
                        () => bookingAction(booking.id, 'no-show', 'Appointment marked as no-show.')));
                }
                if (booking.status === 'CONFIRMED' && canCancelBookings) {
                    actions.append(actionButton('Cancel', 'rounded-lg border border-red-200 px-3 py-1.5 text-xs font-semibold text-red-700',
                        () => {
                            const reason = window.prompt('Reason for cancellation (required):');
                            if (reason === null) return;
                            if (!reason.trim()) {
                                showMessage('A cancellation reason is required.', true);
                                return;
                            }
                            bookingAction(booking.id, 'cancel-by-staff', 'Appointment cancelled.', { reason: reason.trim() });
                        }));
                }
                card.append(actions);
                list.append(card);
            });
            if (!bookings.length) list.append(element('p', 'py-4 text-sm text-ink/55', 'No appointments in your provider scope.'));
        } catch (error) {
            list.replaceChildren(element('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
        }
    };

    const loadReschedules = async () => {
        const list = document.getElementById('rescheduleRequests');
        if (!canCancelBookings || !list) return;
        try {
            const requests = await request('/api/bookings/reschedules/pending') || [];
            list.replaceChildren();
            requests.forEach(reschedule => {
                const card = element('article', 'flex flex-wrap items-start justify-between gap-3 rounded-2xl border border-ink/10 bg-cream/60 p-4');
                const details = element('div');
                details.append(element('h4', 'font-semibold text-ink', `Appointment #${reschedule.bookingId}`));
                details.append(element('p', 'mt-1 text-sm text-ink/60',
                    `Requested slot: ${new Date(reschedule.newSlotStart).toLocaleString()} – ${new Date(reschedule.newSlotEnd).toLocaleTimeString()}`));
                if (reschedule.reason) details.append(element('p', 'mt-1 text-sm text-ink/55', reschedule.reason));
                card.append(details);
                const actions = element('div', 'flex gap-2');
                actions.append(actionButton('Approve', 'btn-primary rounded-lg px-3 py-1.5 text-xs font-semibold',
                    () => rescheduleAction(reschedule.id, 'approve')));
                actions.append(actionButton('Reject', 'rounded-lg border border-amber-200 px-3 py-1.5 text-xs font-semibold text-amber-800',
                    () => rescheduleAction(reschedule.id, 'reject')));
                card.append(actions);
                list.append(card);
            });
            if (!requests.length) list.append(element('p', 'py-3 text-sm text-ink/55', 'No pending reschedule requests in your provider scope.'));
        } catch (error) {
            list.replaceChildren(element('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
        }
    };

    const loadInstitutionAudit = async () => {
        const list = document.getElementById('institutionAuditList');
        if (!list) return;
        try {
            const records = await request(`${apiRoot}/audit-logs`) || [];
            list.replaceChildren();
            records.forEach(record => {
                const row = element('article', 'flex flex-wrap items-center justify-between gap-3 rounded-xl border border-ink/10 bg-cream/60 p-3');
                const summary = element('div');
                summary.append(element('p', 'text-sm font-semibold text-ink', record.action));
                summary.append(element('p', 'mt-1 text-xs text-ink/55',
                    `${record.entityType}${record.entityId ? ` #${record.entityId}` : ''} · ${record.actorName || 'System'}`));
                row.append(summary);
                row.append(element('time', 'text-xs text-ink/50',
                    record.performedAt ? new Date(record.performedAt).toLocaleString() : ''));
                list.append(row);
            });
            if (!records.length) list.append(element('p', 'py-3 text-sm text-ink/55', 'No institution audit activity recorded yet.'));
        } catch (error) {
            list.replaceChildren(element('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
        }
    };

    const rescheduleAction = (requestId, action) => withFeedback(async () => {
        await request(`/api/bookings/reschedules/${requestId}/${action}`, 'POST', {});
        await Promise.all([loadReschedules(), loadBookings()]);
    }, action === 'approve' ? 'Reschedule approved.' : 'Reschedule rejected.');

    const bookingAction = (bookingId, action, successMessage, body = {}) => withFeedback(async () => {
        await request(`/api/bookings/${bookingId}/${action}`, 'POST', body);
        await loadBookings();
    }, successMessage);

    document.getElementById('institutionProfileForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const form = new FormData(event.currentTarget);
        const name = emptyToNull(form.get('name'));
        withFeedback(async () => {
            await request(`${apiRoot}`, 'PUT', {
                name,
                type: form.get('type'),
                location: emptyToNull(form.get('location')),
                contactPhone: emptyToNull(form.get('contactPhone')),
                contactEmail: emptyToNull(form.get('contactEmail')),
                contactAddress: emptyToNull(form.get('contactAddress'))
            });
            const heading = document.getElementById('institutionNameHeading');
            if (heading && name) heading.textContent = name;
        }, 'Institution profile updated.');
    });

    document.getElementById('createProviderForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formElement = event.currentTarget;
        const form = new FormData(formElement);
        withFeedback(async () => {
            await request(`${apiRoot}/providers`, 'POST', {
                name: emptyToNull(form.get('name')),
                phone: emptyToNull(form.get('phone')),
                email: emptyToNull(form.get('email')),
                password: String(form.get('password') || ''),
                languageCode: form.get('languageCode'),
                serviceId: Number(form.get('serviceId')),
                specialisation: emptyToNull(form.get('specialisation')),
                serviceMode: form.get('serviceMode'),
                responseDeadlineHours: Number(form.get('responseDeadlineHours')),
                cancellationRule: emptyToNull(form.get('cancellationRule')),
                location: emptyToNull(form.get('location')),
                identityDetails: emptyToNull(form.get('identityDetails')),
                qualifications: emptyToNull(form.get('qualifications')),
                documentReference: emptyToNull(form.get('documentReference')),
                minLeadTimeHours: numberOrNull(form.get('minLeadTimeHours')),
                cancellationCutoffHours: numberOrNull(form.get('cancellationCutoffHours')),
                noShowRule: emptyToNull(form.get('noShowRule')),
                noShowRestrictionHours: numberOrNull(form.get('noShowRestrictionHours'))
            });
            formElement.reset();
            const details = formElement.closest('details');
            if (details) details.open = false;
            await Promise.all([loadProviders(), renderStaff(), loadSchedules()]);
        }, 'Institutional provider created and submitted for verification.');
    });

    document.getElementById('createStaffForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formElement = event.currentTarget;
        const form = new FormData(formElement);
        const roleId = form.get('roleId');
        withFeedback(async () => {
            await request(`${apiRoot}/staff`, 'POST', {
                name: form.get('name'),
                phone: form.get('phone'),
                email: form.get('email') || null,
                languageCode: form.get('languageCode'),
                roleId: roleId ? Number(roleId) : null
            });
            formElement.reset();
            await renderStaff();
        }, 'Staff account created. Instructions were sent through the configured notification channel.');
    });

    document.getElementById('createRoleForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formElement = event.currentTarget;
        const form = new FormData(formElement);
        const permissions = [...formElement.querySelectorAll('#permissionChoices input:checked')]
            .map(input => input.value);
        withFeedback(async () => {
            await request(`${apiRoot}/roles`, 'POST', {
                name: form.get('name'),
                description: form.get('description') || null,
                permissions
            });
            formElement.reset();
            await Promise.all([loadRoles(), loadAssignableRoles()]);
            await renderStaff();
        }, 'Institution role created.');
    });

    document.getElementById('createSlotForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formElement = event.currentTarget;
        const providerId = document.getElementById('scheduleProvider').value;
        const form = new FormData(formElement);
        withFeedback(async () => {
            await request(`/api/providers/${providerId}/availability`, 'POST', {
                startTime: form.get('startTime'),
                endTime: form.get('endTime'),
                capacity: Number(form.get('capacity')),
                blocked: false
            });
            formElement.reset();
            await loadSchedules();
        }, 'Availability added.');
    });

    document.getElementById('createRecurrenceForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formElement = event.currentTarget;
        const providerId = document.getElementById('scheduleProvider').value;
        if (!providerId) return showMessage('Choose a provider first.', true);
        const form = new FormData(formElement);
        withFeedback(async () => {
            await request(`/api/providers/${providerId}/availability/recurrences`, 'POST', {
                dayOfWeek: Number(form.get('dayOfWeek')),
                startTime: form.get('startTime'),
                endTime: form.get('endTime'),
                capacity: Number(form.get('capacity')),
                validFrom: form.get('validFrom'),
                validUntil: form.get('validUntil')
            });
            formElement.reset();
            await loadSchedules();
        }, 'Recurring schedule saved.');
    });

    document.getElementById('generateRecurrenceForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const providerId = document.getElementById('scheduleProvider').value;
        if (!providerId) return showMessage('Choose a provider first.', true);
        const form = new FormData(event.currentTarget);
        const query = new URLSearchParams({ from: form.get('from'), to: form.get('to') });
        withFeedback(async () => {
            await request(`/api/providers/${providerId}/availability/recurrences/generate?${query}`, 'POST');
            await loadSchedules();
        }, 'Slots generated from recurring schedules.');
    });

    document.getElementById('scheduleProvider')?.addEventListener('change', loadSchedules);
    document.getElementById('refreshSchedules')?.addEventListener('click', loadSchedules);
    document.getElementById('refreshProviders')?.addEventListener('click', loadProviders);
    document.getElementById('refreshStaff')?.addEventListener('click', renderStaff);
    document.getElementById('refreshRoles')?.addEventListener('click', () =>
        withFeedback(async () => {
            await Promise.all([loadRoles(), loadAssignableRoles()]);
            await renderStaff();
        }, 'Roles refreshed.'));
    document.getElementById('refreshBookings')?.addEventListener('click', () =>
        withFeedback(() => Promise.all([loadBookings(), loadReschedules()]), 'Appointments refreshed.'));
    document.getElementById('refreshInstitutionAudit')?.addEventListener('click', loadInstitutionAudit);

    (async () => {
        try {
            await loadPermissions();
            await Promise.all([loadRoles(), loadAssignableRoles(), loadProviders()]);
            await Promise.all([renderStaff(), loadSchedules(), loadBookings(),
                loadReschedules(), loadInstitutionAudit()]);
        } catch (error) {
            showMessage(error.message || 'Institution operations could not be loaded.', true);
        }
    })();
})();
