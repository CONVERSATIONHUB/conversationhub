(() => {
    const root = document.getElementById('institutionOperations');
    if (!root) return;

    const operationSections = [...root.querySelectorAll('[data-institution-operation]')];
    const operationLinks = [...document.querySelectorAll('[data-institution-operation-link]')];
    const institutionMenu = document.getElementById('institutionSidebarMenu');
    const institutionMenuToggle = document.getElementById('institutionSidebarToggle');
    const institutionSubmenu = document.getElementById('institutionSidebarSubmenu');
    institutionMenu?.classList.add('is-expanded');
    if (institutionMenuToggle) institutionMenuToggle.setAttribute('aria-expanded', 'true');
    if (institutionSubmenu) institutionSubmenu.hidden = false;

    const showOperation = (operationId, preferredLink = null) => {
        const selected = operationSections.find(section => section.id === operationId)
            || operationSections[0];
        const matchingLinks = operationLinks.filter(link =>
            link.dataset.institutionOperationLink === selected?.dataset.institutionOperation);
        const selectedLink = matchingLinks.includes(preferredLink) ? preferredLink : matchingLinks[0];
        operationSections.forEach(section => {
            section.hidden = section !== selected;
        });
        operationLinks.forEach(link => {
            if (link === selectedLink) {
                link.setAttribute('aria-current', 'page');
            } else {
                link.removeAttribute('aria-current');
            }
        });
        const overviewLink = document.querySelector('.app-sidebar-nav a[data-nav-route="/dashboard/institution"]');
        if (overviewLink) {
            if (selected?.dataset.institutionOperation === 'overview') {
                overviewLink.setAttribute('aria-current', 'page');
            } else {
                overviewLink.removeAttribute('aria-current');
            }
        }
    };

    showOperation(window.location.hash.slice(1));
    operationLinks.forEach(link => link.addEventListener('click', event => {
        const sectionId = link.dataset.institutionOperationLink;
        const section = operationSections.find(candidate => candidate.dataset.institutionOperation === sectionId);
        if (!section) return;
        event.preventDefault();
        window.history.pushState(null, '', link.href);
        showOperation(section.id, link);
        section.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }));
    window.addEventListener('popstate', () => showOperation(window.location.hash.slice(1)));

    const institutionId = root.dataset.institutionId;
    const canManageProfile = root.dataset.canManageProfile === 'true';
    const canManageStaff = root.dataset.canManageStaff === 'true';
    const isPrimaryManager = root.dataset.isPrimaryManager === 'true';
    const canManageRoles = root.dataset.canManageRoles === 'true';
    const canViewProviders = root.dataset.canViewProviders === 'true';
    const canManageProviders = root.dataset.canManageProviders === 'true';
    const canManageSchedules = root.dataset.canManageSchedules === 'true';
    const canViewBookings = root.dataset.canViewBookings === 'true';
    const canDecideBookings = root.dataset.canDecideBookings === 'true';
    const canCancelBookings = root.dataset.canCancelBookings === 'true';
    const feedback = document.getElementById('institutionOpsFeedback');
    const state = { roles: [], assignableRoles: [], permissions: [], providers: [] };
    let staffMembers = [];
    let staffLoaded = false;
    const staffText = key => root.dataset[`staff${key.charAt(0).toUpperCase()}${key.slice(1)}`] || '';
    let operationPending = false;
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

    const staffCredentialDialog = document.getElementById('staffCredentialDialog');
    const staffCredentialName = document.getElementById('staffCredentialName');
    const staffCredentialLogin = document.getElementById('staffCredentialLogin');
    const staffCredentialPassword = document.getElementById('staffCredentialPassword');
    const staffCredentialFeedback = document.getElementById('staffCredentialFeedback');
    let staffCredentialText = '';

    const clearStaffCredentials = () => {
        staffCredentialText = '';
        if (staffCredentialName) staffCredentialName.textContent = '';
        if (staffCredentialLogin) staffCredentialLogin.textContent = '';
        if (staffCredentialPassword) staffCredentialPassword.textContent = '';
        if (staffCredentialFeedback) staffCredentialFeedback.textContent = '';
    };

    const writeClipboard = async value => {
        if (navigator.clipboard && window.isSecureContext) {
            await navigator.clipboard.writeText(value);
            return;
        }
        const temporary = document.createElement('textarea');
        temporary.value = value;
        temporary.setAttribute('readonly', '');
        temporary.style.position = 'fixed';
        temporary.style.opacity = '0';
        document.body.appendChild(temporary);
        temporary.select();
        const copied = document.execCommand('copy');
        temporary.value = '';
        temporary.remove();
        if (!copied) throw new Error('clipboard');
    };

    const copyStaffCredentials = async value => {
        if (!value || !staffCredentialFeedback) return;
        try {
            await writeClipboard(value);
            staffCredentialFeedback.textContent = staffText('copySuccess');
            staffCredentialFeedback.className = 'min-h-5 text-sm text-emerald-700';
        } catch (_) {
            staffCredentialFeedback.textContent = staffText('copyFailed');
            staffCredentialFeedback.className = 'min-h-5 text-sm text-red-700';
        }
    };

    const showStaffCredentials = registration => {
        if (!registration?.temporaryPassword) {
            showMessage(staffText('noNewCredential'), false);
            return;
        }
        staffCredentialName.textContent = registration.name || '';
        staffCredentialLogin.textContent = registration.loginIdentifier || '';
        staffCredentialPassword.textContent = registration.temporaryPassword;
        staffCredentialText = [
            staffText('credentialName') + ': ' + (registration.name || ''),
            staffText('credentialLogin') + ': ' + (registration.loginIdentifier || ''),
            staffText('credentialPassword') + ': ' + registration.temporaryPassword
        ].join('\n');
        staffCredentialFeedback.textContent = '';
        staffCredentialDialog.showModal();
    };

    staffCredentialDialog?.querySelector('[data-copy-staff-credentials]')?.addEventListener('click', () => {
        copyStaffCredentials(staffCredentialText);
    });
    staffCredentialDialog?.querySelector('[data-copy-staff-password]')?.addEventListener('click', () => {
        copyStaffCredentials(staffCredentialPassword?.textContent || '');
    });
    staffCredentialDialog?.querySelector('[data-close-staff-credentials]')?.addEventListener('click', () => {
        staffCredentialDialog.close();
    });
    staffCredentialDialog?.addEventListener('close', clearStaffCredentials);
    window.addEventListener('pagehide', clearStaffCredentials);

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
        if (operationPending) return;
        operationPending = true;
        root.setAttribute('aria-busy', 'true');
        const controls = [...root.querySelectorAll('button, input, select, textarea')]
            .map(control => ({ control, wasDisabled: control.disabled }));
        controls.forEach(({ control }) => { control.disabled = true; });
        showMessage('Working…', false);
        try {
            await action();
            showMessage(successMessage, false);
        } catch (error) {
            showMessage(error.message || 'The operation could not be completed.', true);
        } finally {
            controls.forEach(({ control, wasDisabled }) => { control.disabled = wasDisabled; });
            root.removeAttribute('aria-busy');
            operationPending = false;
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
        if (!canViewProviders && !canManageProviders) return;
        if (!list) return;
        list.replaceChildren(element('p', 'py-3 text-sm text-ink/55', 'Loading institutional providers…'));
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
                summary.append(element('p', 'mt-1 text-xs text-ink/50', provider.active ? 'Active' : 'Inactive'));
                header.append(summary);

                const badges = element('div', 'flex flex-wrap items-center gap-2');
                badges.append(element('span', 'rounded-full bg-brand/10 px-3 py-1 text-xs font-semibold text-brand',
                    provider.active ? 'Active' : 'Inactive'));
                header.append(badges);
                card.append(header);

                if (canManageProviders) {
                    const details = element('details', 'mt-3 rounded-xl border border-ink/10 p-3');
                    details.append(element('summary', 'cursor-pointer text-sm font-semibold text-brand', 'Edit provider profile and policies'));
                    const editState = element('p', 'mt-3 text-sm text-ink/55', 'Open to load editable provider details.');
                    details.append(editState);
                    let editLoaded = false;
                    let editLoading = false;
                    details.addEventListener('toggle', async () => {
                        if (!details.open || editLoaded || editLoading) return;
                        editLoading = true;
                        editState.textContent = 'Loading provider details…';
                        try {
                            const current = await request(`${apiRoot}/providers/${provider.id}/edit-details`);
                            const form = buildProviderEditForm(current, provider, async payload => {
                                await request(`${apiRoot}/providers/${provider.id}`, 'PUT', payload);
                                await Promise.all([loadProviders(), renderStaff()]);
                            });
                            editState.replaceWith(form);
                            editLoaded = true;
                        } catch (error) {
                            editState.textContent = error.message || 'Provider details could not be loaded.';
                            editState.className = 'mt-3 text-sm text-red-700';
                        } finally {
                            editLoading = false;
                        }
                    });
                    card.append(details);
                    if (provider.active) {
                        card.append(actionButton('Deactivate provider',
                            'mt-3 rounded-lg border border-red-200 px-3 py-1.5 text-xs font-semibold text-red-700 hover:bg-red-50',
                            () => {
                                if (!window.confirm(`Deactivate ${provider.name}? The provider will stop appearing for new appointments. Existing appointment and verification history will be retained.`)) return;
                                withFeedback(async () => {
                                    await request(`/api/providers/${provider.id}/deactivate`, 'POST');
                                    await loadProviders();
                                }, 'Provider deactivated. Historical appointments were retained.');
                            }));
                    }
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

    const buildProviderEditForm = (provider, summary, saveProvider) => {
        const form = element('form', 'mt-3 grid gap-3 sm:grid-cols-2');
        const initial = {};
        const field = (labelText, name, type, attrs = {}, tag = 'input') => {
            const label = element('label', 'text-xs font-medium text-ink/75', labelText);
            const input = document.createElement(tag);
            input.className = 'field mt-1 w-full';
            input.name = name;
            if (type) input.type = type;
            Object.entries(attrs).forEach(([key, value]) => { input[key] = value; });
            const value = provider[name] ?? '';
            if (tag === 'select') {
                const templateId = name === 'serviceId' ? 'institutionalServiceOptions' : 'serviceModeOptions';
                const template = document.getElementById(templateId);
                if (template) template.content.querySelectorAll('option').forEach(option => input.append(option.cloneNode(true)));
                if (name === 'serviceId' && ![...input.options].some(option => option.value === String(value))) {
                    input.add(new Option(`${summary.serviceType || 'Current service'} (current)`, String(value)));
                }
                input.value = String(value);
            } else {
                input.value = value;
            }
            initial[name] = String(input.value);
            label.append(input);
            form.append(label);
            return input;
        };

        field('Name (re-verification required)', 'name', 'text', { maxLength: 150, required: true });
        field('Specialisation (re-verification required)', 'specialisation', 'text', { maxLength: 200 });
        field('Service (re-verification required)', 'serviceId', null, {}, 'select');
        field('Service mode (re-verification required)', 'serviceMode', null, {}, 'select');
        field('Location (re-verification required)', 'location', 'text', { maxLength: 200 });
        field('Response deadline (hours)', 'responseDeadlineHours', 'number', { min: 1, required: true });
        field('Min lead time (hours)', 'minLeadTimeHours', 'number', { min: 0 });
        field('Cancellation cutoff (hours)', 'cancellationCutoffHours', 'number', { min: 0 });
        field('No-show restriction (hours)', 'noShowRestrictionHours', 'number', { min: 0 });
        field('Cancellation rule', 'cancellationRule', 'text', { maxLength: 500 });
        field('No-show rule', 'noShowRule', 'text', { maxLength: 500 });
        field('Identity details (re-verification required)', 'identityDetails', null, { maxLength: 2000, rows: 2 }, 'textarea');
        field('Qualifications (re-verification required)', 'qualifications', null, { maxLength: 2000, rows: 2 }, 'textarea');
        field('Biography (re-verification required)', 'biography', null, { maxLength: 4000, rows: 3 }, 'textarea');
        field('Certifications (re-verification required)', 'certifications', null, { maxLength: 2000, rows: 2 }, 'textarea');
        field('Professional experience (years)', 'experienceYears', 'number', { min: 0, step: 1 });
        field('Languages (re-verification required)', 'languages', 'text', { maxLength: 200 });
        field('Public description (re-verification required)', 'publicDescription', null, { maxLength: 2000, rows: 3 }, 'textarea');
        field('Timezone (for example, Africa/Dar_es_Salaam)', 'timezone', 'text', { maxLength: 60 });
        form.append(element('p', 'text-xs text-ink/55 sm:col-span-2',
            'Verified profile changes remain pending until re-verification. Blank optional profile fields are left unchanged.'));
        const save = element('button', 'btn-primary rounded-xl px-4 py-2 text-xs font-semibold', 'Save provider changes');
        save.type = 'submit';
        form.append(save);
        form.addEventListener('submit', event => {
            event.preventDefault();
            if (!form.reportValidity()) return;
            const payload = {};
            [...form.elements].filter(input => input.name).forEach(input => {
                const value = String(input.value);
                if (value === initial[input.name]) return;
                if (input.type === 'number') {
                    if (value !== '') payload[input.name] = Number(value);
                } else if (input.name === 'serviceId') {
                    payload.serviceId = Number(value);
                } else if (input.name === 'serviceMode') {
                    payload.serviceMode = value;
                } else if (input.name === 'location' || input.name === 'cancellationRule') {
                    payload[input.name] = value;
                } else if (value.trim() !== '') {
                    payload[input.name] = value.trim();
                }
            });
            if (!Object.keys(payload).length) return showMessage('No provider changes to save.', false);
            withFeedback(() => saveProvider(payload), 'Provider updated. Verified profile changes wait for re-verification.');
        });
        return form;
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

    const renderStaffList = () => {
        const list = document.getElementById('staffList');
        if (!list || !staffLoaded) return;
        list.replaceChildren();
        if (!staffMembers.length) {
            list.append(element('p', 'py-4 text-sm text-ink/55', staffText('empty')));
            list.setAttribute('aria-busy', 'false');
            return;
        }

        const query = document.getElementById('staffSearch')?.value.trim().toLocaleLowerCase() || '';
        const status = document.getElementById('staffStatusFilter')?.value || 'all';
        const visibleStaff = staffMembers.filter(staff => {
            const matchesStatus = status === 'all' || (status === 'active' ? staff.active : !staff.active);
            const searchable = [staff.name, staff.email, staff.phone]
                .filter(Boolean).join(' ').toLocaleLowerCase();
            return matchesStatus && (!query || searchable.includes(query));
        });
        if (!visibleStaff.length) {
            list.append(element('p', 'py-4 text-sm text-ink/55', staffText('noResults')));
            list.setAttribute('aria-busy', 'false');
            return;
        }

        visibleStaff.forEach(staff => {
            const card = element('article', 'rounded-2xl border border-ink/10 bg-cream/60 p-4');
            const header = element('div', 'flex flex-wrap items-start justify-between gap-3');
            const identity = element('div', 'min-w-0');
            identity.append(element('h3', 'font-semibold text-ink', staff.name));
            identity.append(element('p', 'mt-1 text-xs text-ink/60',
                `${staffText('role')}: ${staff.roleName || staffText('noRole')}`));
            identity.append(element('p', 'mt-1 text-xs text-ink/60',
                `${staffText('membership')}: ${staff.active ? staffText('active') : staffText('inactive')} · ${staffText('verification')}: ${staff.verified ? staffText('verified') : staffText('pending')}`));
            header.append(identity);

            const actions = element('div', 'flex flex-wrap gap-2');
            if (!staff.verified && staff.active) {
                actions.append(actionButton(staffText('verifyAction'), 'btn-primary rounded-lg px-3 py-1.5 text-xs font-semibold',
                    () => staffAction(staff.id, 'verify', staffText('verifySuccess'))));
                actions.append(actionButton(staffText('rejectAction'), 'rounded-lg border border-amber-200 px-3 py-1.5 text-xs font-semibold text-amber-800',
                    () => staffAction(staff.id, 'reject', staffText('rejectSuccess'))));
            }
            if (staff.active && !isPrimaryManager) {
                actions.append(actionButton(staffText('removeAction'), 'rounded-lg border border-red-200 px-3 py-1.5 text-xs font-semibold text-red-700',
                    () => {
                        const confirmation = staffText('removeConfirm').replace('{name}', staff.name);
                        if (window.confirm(confirmation)) {
                            staffAction(staff.id, 'remove', staffText('removeSuccess'));
                        }
                    }));
            }
            header.append(actions);
            card.append(header);

            const details = document.createElement('details');
            details.className = 'mt-3 border-t border-ink/10 pt-3';
            const summary = element('summary', 'cursor-pointer text-sm font-semibold text-brand', staffText('details'));
            details.append(summary);
            const info = element('dl', 'mt-2 grid gap-x-4 gap-y-2 text-sm sm:grid-cols-2');
            [
                ['email', staff.email || '—'],
                ['phone', staff.phone || '—'],
                ['role', staff.roleName || staffText('noRole')],
                ['membership', staff.active ? staffText('active') : staffText('inactive')],
                ['verification', staff.verified ? staffText('verified') : staffText('pending')]
            ].forEach(([label, value]) => {
                info.append(element('dt', 'font-medium text-ink/60', staffText(label)));
                info.append(element('dd', 'min-w-0 break-words text-ink', value));
            });
            details.append(info);
            details.addEventListener('toggle', () => {
                summary.textContent = details.open ? staffText('hideDetails') : staffText('details');
            });
            card.append(details);

            if (canManageStaff && state.assignableRoles.length) {
                const roleForm = element('form', 'mt-3 flex flex-wrap items-end gap-2');
                const roleLabel = element('label', 'min-w-0 flex-1 text-xs font-medium text-ink/70', staffText('changeRole'));
                const select = element('select', 'field mt-1 w-full');
                select.setAttribute('aria-label', `${staffText('changeRole')}: ${staff.name}`);
                let hasCurrent = false;
                state.assignableRoles.forEach(role => {
                    const selected = role.id === staff.roleId;
                    if (selected) hasCurrent = true;
                    select.add(new Option(role.name, String(role.id), false, selected));
                });
                if (!hasCurrent && staff.roleId) {
                    const currentOpt = new Option(`${staff.roleName || staffText('noRole')} (${staffText('currentRole')})`, String(staff.roleId), true, true);
                    currentOpt.disabled = true;
                    select.prepend(currentOpt);
                }
                roleLabel.append(select);
                roleForm.append(roleLabel);
                const saveRole = element('button', 'btn-soft rounded-xl px-3 py-2 text-xs font-semibold', staffText('updateRole'));
                saveRole.type = 'submit';
                roleForm.append(saveRole);
                roleForm.addEventListener('submit', event => {
                    event.preventDefault();
                    withFeedback(async () => {
                        await request(`${apiRoot}/staff/${staff.id}/role`, 'PUT', { roleId: Number(select.value) });
                        await renderStaff();
                    }, staffText('roleSuccess')).then(() => document.getElementById('refreshStaff')?.focus());
                });
                card.append(roleForm);
            }

            const providerTemplate = document.getElementById('institutionProviderOptions');
            if (providerTemplate && providerTemplate.content.querySelector('option')) {
                const providerForm = element('form', 'mt-3 space-y-2 border-t border-ink/10 pt-3');
                const providerLabel = element('label', 'block text-xs font-medium text-ink/70', staffText('providerScope'));
                const select = element('select', 'field mt-1 min-h-24 w-full');
                select.multiple = true;
                select.setAttribute('aria-label', `${staffText('providerScope')}: ${staff.name}`);
                providerTemplate.content.querySelectorAll('option').forEach(option => {
                    const clone = option.cloneNode(true);
                    clone.selected = (staff.providerIds || []).includes(Number(clone.value));
                    select.append(clone);
                });
                providerLabel.append(select);
                providerForm.append(providerLabel);
                const saveProviders = element('button', 'btn-soft rounded-xl px-3 py-2 text-xs font-semibold', staffText('saveProviderScope'));
                saveProviders.type = 'submit';
                providerForm.append(saveProviders);
                providerForm.addEventListener('submit', event => {
                    event.preventDefault();
                    withFeedback(async () => {
                        const providerIds = [...select.selectedOptions].map(option => Number(option.value));
                        await request(`${apiRoot}/staff/${staff.id}/providers`, 'PUT', { providerIds });
                        await renderStaff();
                    }, staffText('providerSuccess')).then(() => document.getElementById('refreshStaff')?.focus());
                });
                card.append(providerForm);
            }
            list.append(card);
        });
        list.setAttribute('aria-busy', 'false');
    };

    const renderStaff = async () => {
        const list = document.getElementById('staffList');
        if (!canManageStaff || !list) return;
        staffLoaded = false;
        list.setAttribute('aria-busy', 'true');
        list.replaceChildren(element('p', 'py-3 text-sm text-ink/55', staffText('loading')));
        try {
            staffMembers = await request(`${apiRoot}/staff`) || [];
            staffLoaded = true;
            renderStaffList();
        } catch (error) {
            staffLoaded = false;
            list.replaceChildren(element('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', staffText('loadError')));
            list.setAttribute('aria-busy', 'false');
            showMessage(error.message || staffText('loadError'), true);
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
        document.getElementById('refreshStaff')?.focus();
    };

    const loadSchedules = async () => {
        const providerId = document.getElementById('scheduleProvider')?.value;
        const list = document.getElementById('scheduleList');
        const blockedDatesList = document.getElementById('blockedDatesList');
        if (!providerId || !list) {
            if (list) list.replaceChildren(element('p', 'py-3 text-sm text-ink/55', 'Choose a provider to view its schedule.'));
            if (blockedDatesList) blockedDatesList.replaceChildren(element('p', 'py-3 text-sm text-ink/55', 'Choose a provider to view unavailable dates.'));
            return;
        }
        list.replaceChildren(element('p', 'py-3 text-sm text-ink/55', 'Loading availability…'));
        if (blockedDatesList) blockedDatesList.replaceChildren(element('p', 'py-3 text-sm text-ink/55', 'Loading unavailable dates…'));
        try {
            const [slots, recurrences, blockedDates] = await Promise.all([
                request(`/api/providers/${providerId}/availability`),
                request(`/api/providers/${providerId}/availability/recurrences`),
                request(`/api/providers/${providerId}/blocked-dates`)
            ]);
            list.replaceChildren();
            (slots || []).forEach(slot => {
                const card = element('article', 'flex flex-wrap items-center justify-between gap-3 rounded-xl border border-ink/10 bg-cream/60 p-3');
                const when = `${new Date(slot.startTime).toLocaleString()} – ${new Date(slot.endTime).toLocaleTimeString()} · ${slot.bookedCount}/${slot.capacity} booked${slot.blocked ? ' · Blocked' : ''}`;
                card.append(element('p', 'text-sm text-ink/75', when));
                const actions = element('div', 'flex flex-wrap gap-2');
                actions.append(actionButton('Edit', 'btn-soft rounded-lg px-3 py-1.5 text-xs font-semibold', () => {
                    const existing = card.querySelector('details');
                    if (existing) {
                        existing.open = !existing.open;
                        return;
                    }
                    const details = element('details', 'w-full basis-full rounded-xl border border-ink/10 p-3');
                    details.open = true;
                    details.append(element('summary', 'sr-only', `Edit availability ${slot.id}`));
                    const form = element('form', 'grid gap-3 sm:grid-cols-2');
                    const start = document.createElement('input');
                    start.className = 'field mt-1 w-full'; start.name = 'startTime';
                    start.type = 'datetime-local'; start.required = true;
                    start.value = String(slot.startTime || '').slice(0, 16);
                    start.min = new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 16);
                    start.disabled = slot.bookedCount > 0;
                    const startLabel = element('label', 'text-sm font-medium text-ink', 'Start time'); startLabel.append(start); form.append(startLabel);
                    const end = document.createElement('input');
                    end.className = 'field mt-1 w-full'; end.name = 'endTime';
                    end.type = 'datetime-local'; end.required = true;
                    end.value = String(slot.endTime || '').slice(0, 16);
                    end.min = start.min;
                    end.disabled = slot.bookedCount > 0;
                    const endLabel = element('label', 'text-sm font-medium text-ink', 'End time'); endLabel.append(end); form.append(endLabel);
                    const capacity = document.createElement('input');
                    capacity.className = 'field mt-1 w-full'; capacity.name = 'capacity';
                    capacity.type = 'number'; capacity.min = Math.max(1, Number(slot.bookedCount || 0));
                    capacity.step = '1'; capacity.required = true; capacity.value = String(slot.capacity);
                    const capacityLabel = element('label', 'text-sm font-medium text-ink', 'Capacity'); capacityLabel.append(capacity); form.append(capacityLabel);
                    const blockedLabel = element('label', 'flex items-center gap-2 text-sm font-medium text-ink');
                    const blocked = document.createElement('input'); blocked.type = 'checkbox'; blocked.name = 'blocked';
                    blocked.checked = Boolean(slot.blocked); blocked.className = 'accent-brand';
                    blocked.disabled = Number(slot.bookedCount) > 0 && !slot.blocked;
                    blockedLabel.append(blocked, element('span', '', 'Blocked')); form.append(blockedLabel);
                    if (Number(slot.bookedCount) > 0) {
                        form.append(element('p', 'text-xs text-ink/55 sm:col-span-2',
                            'Times cannot be moved while appointments hold this slot; capacity cannot be reduced below booked count.'));
                    }
                    const save = element('button', 'btn-primary rounded-xl px-4 py-2 text-xs font-semibold', 'Save changes');
                    save.type = 'submit';
                    const cancel = actionButton('Cancel', 'btn-soft rounded-xl px-4 py-2 text-xs font-semibold', () => details.remove());
                    const footer = element('div', 'flex flex-wrap gap-2 sm:col-span-2'); footer.append(save, cancel); form.append(footer);
                    form.addEventListener('submit', event => {
                        event.preventDefault();
                        if (!form.reportValidity()) return;
                        if (new Date(end.value) <= new Date(start.value)) {
                            end.setCustomValidity('End time must be after start time.');
                            end.reportValidity(); end.setCustomValidity(''); return;
                        }
                        withFeedback(async () => {
                            await request(`/api/providers/${providerId}/availability/${slot.id}`, 'PUT', {
                                startTime: start.value, endTime: end.value,
                                capacity: Number(capacity.value), blocked: blocked.checked
                            });
                            await loadSchedules();
                        }, 'Availability updated.');
                    });
                    details.append(form);
                    card.append(details);
                }));
                const toggle = actionButton(slot.blocked ? 'Unblock' : 'Block',
                    'btn-soft rounded-lg px-3 py-1.5 text-xs font-semibold',
                    () => withFeedback(async () => {
                        await request(`/api/providers/${providerId}/availability/${slot.id}/block`, 'PATCH', { blocked: !slot.blocked });
                        await loadSchedules();
                    }, 'Availability updated.'));
                actions.append(toggle);
                card.append(actions);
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
            if (blockedDatesList) {
                blockedDatesList.replaceChildren();
                (blockedDates || []).forEach(entry => {
                    const row = element('article', 'flex flex-wrap items-center justify-between gap-3 rounded-xl border border-ink/10 bg-cream/60 p-3');
                    row.append(element('p', 'text-sm text-ink/75', `${entry.blockedDate}${entry.reason ? ` · ${entry.reason}` : ''}`));
                    row.append(actionButton('Remove', 'rounded-lg border border-red-200 px-3 py-1.5 text-xs font-semibold text-red-700',
                        () => withFeedback(async () => {
                            await request(`/api/providers/${providerId}/blocked-dates/${entry.id}`, 'DELETE');
                            await loadSchedules();
                        }, 'Unavailable date removed.')));
                    blockedDatesList.append(row);
                });
                if (!(blockedDates || []).length) blockedDatesList.append(element('p', 'py-3 text-sm text-ink/55', 'No unavailable dates are set for this provider.'));
            }
        } catch (error) {
            list.replaceChildren(element('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
            if (blockedDatesList) blockedDatesList.replaceChildren(element('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', error.message));
        }
    };

    const loadBookings = async () => {
        const list = document.getElementById('institutionBookings');
        if ((!canViewBookings && !canDecideBookings && !canCancelBookings) || !list) return;
        list.replaceChildren(element('p', 'py-3 text-sm text-ink/55', 'Loading appointments…'));
        try {
            const actionOnly = !canViewBookings;
            const bookings = await request(actionOnly
                ? '/api/bookings/institution/actions'
                : '/api/bookings/institution') || [];
            list.replaceChildren();
            bookings.forEach(booking => {
                const card = element('article', 'rounded-2xl border border-ink/10 bg-cream/60 p-4');
                const header = element('div', 'flex flex-wrap items-start justify-between gap-3');
                const details = element('div');
                details.append(element('h3', 'font-semibold text-ink', `${booking.providerName} · ${booking.serviceType || 'Appointment'}`));
                const timing = `${new Date(booking.startTime).toLocaleString()}${booking.endTime ? ` – ${new Date(booking.endTime).toLocaleTimeString()}` : ''}`;
                details.append(element('p', 'mt-1 text-sm text-ink/60', actionOnly
                    ? timing
                    : `${timing} · ${booking.attendeeName || booking.seekerName || 'Attendee'}`));
                if (!actionOnly && booking.message) details.append(element('p', 'mt-2 text-sm text-ink/60', booking.message));
                header.append(details);
                header.append(element('span', 'rounded-full bg-brand/10 px-3 py-1 text-xs font-semibold text-brand', booking.status));
                card.append(header);
                const actions = element('div', 'mt-3 flex flex-wrap gap-2');
                const mayDecide = actionOnly ? booking.canDecide : canDecideBookings;
                const mayCancel = actionOnly ? booking.canCancel : canCancelBookings;
                if (booking.status === 'PENDING' && mayDecide) {
                    actions.append(actionButton('Approve', 'btn-primary rounded-lg px-3 py-1.5 text-xs font-semibold',
                        () => bookingAction(booking.id, 'approve', 'Appointment approved.')));
                    actions.append(actionButton('Reject', 'rounded-lg border border-amber-200 px-3 py-1.5 text-xs font-semibold text-amber-800',
                        () => bookingAction(booking.id, 'reject', 'Appointment rejected.')));
                }
                if (booking.status === 'CONFIRMED' && mayDecide) {
                    actions.append(actionButton('Complete', 'btn-soft rounded-lg px-3 py-1.5 text-xs font-semibold',
                        () => bookingAction(booking.id, 'complete', 'Appointment marked complete.')));
                    actions.append(actionButton('Mark no-show', 'rounded-lg border border-amber-200 px-3 py-1.5 text-xs font-semibold text-amber-800',
                        () => bookingAction(booking.id, 'no-show', 'Appointment marked as no-show.')));
                }
                if (booking.status === 'CONFIRMED' && mayCancel) {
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
        list.replaceChildren(element('p', 'py-3 text-sm text-ink/55', 'Loading reschedule requests…'));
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
                serviceId: Number(form.get('serviceId')),
                specialisation: emptyToNull(form.get('specialisation')),
                serviceMode: form.get('serviceMode'),
                responseDeadlineHours: Number(form.get('responseDeadlineHours')),
                cancellationRule: emptyToNull(form.get('cancellationRule')),
                location: emptyToNull(form.get('location')),
                minLeadTimeHours: numberOrNull(form.get('minLeadTimeHours')),
                cancellationCutoffHours: numberOrNull(form.get('cancellationCutoffHours')),
                noShowRule: emptyToNull(form.get('noShowRule')),
                noShowRestrictionHours: numberOrNull(form.get('noShowRestrictionHours'))
            });
            formElement.reset();
            const details = formElement.closest('details');
            if (details) details.open = false;
            await Promise.all([loadProviders(), renderStaff(), loadSchedules()]);
        }, 'Institutional provider record created and active.');
    });

    document.getElementById('createStaffForm')?.addEventListener('submit', event => {
        event.preventDefault();
        if (operationPending) return;
        const formElement = event.currentTarget;
        const form = new FormData(formElement);
        const roleId = form.get('roleId');
        operationPending = true;
        root.setAttribute('aria-busy', 'true');
        const controls = [...root.querySelectorAll('button, input, select, textarea')]
            .map(control => ({ control, wasDisabled: control.disabled }));
        controls.forEach(({ control }) => { control.disabled = true; });
        showMessage(staffText('working'), false);
        request(`${apiRoot}/staff`, 'POST', {
                name: form.get('name'),
                phone: form.get('phone'),
                email: form.get('email') || null,
                languageCode: form.get('languageCode'),
                roleId: roleId ? Number(roleId) : null
            }).then(async registration => {
            formElement.reset();
            await renderStaff();
            showStaffCredentials(registration);
        }).catch(error => {
            showMessage(error.message || staffText('loadError'), true);
        }).finally(() => {
            controls.forEach(({ control, wasDisabled }) => { control.disabled = wasDisabled; });
            operationPending = false;
            root.removeAttribute('aria-busy');
        });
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

    document.getElementById('blockedDateForm')?.addEventListener('submit', event => {
        event.preventDefault();
        const formElement = event.currentTarget;
        const providerId = document.getElementById('scheduleProvider')?.value;
        if (!providerId) return showMessage('Choose a provider first.', true);
        if (!formElement.reportValidity()) return;
        const form = new FormData(formElement);
        const blockedDate = String(form.get('blockedDate') || '');
        const today = new Date();
        today.setHours(0, 0, 0, 0);
        const chosen = new Date(`${blockedDate}T00:00:00`);
        if (!blockedDate || Number.isNaN(chosen.getTime()) || chosen < today) {
            return showMessage('Choose today or a future date.', true);
        }
        withFeedback(async () => {
            await request(`/api/providers/${providerId}/blocked-dates`, 'POST', {
                blockedDate,
                reason: emptyToNull(form.get('reason'))
            });
            formElement.reset();
            await loadSchedules();
        }, 'Unavailable date added.');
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

    const blockedDateInput = document.querySelector('#blockedDateForm [name="blockedDate"]');
    if (blockedDateInput) {
        blockedDateInput.min = new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10);
    }
    document.getElementById('scheduleProvider')?.addEventListener('change', loadSchedules);
    document.getElementById('refreshSchedules')?.addEventListener('click', loadSchedules);
    document.getElementById('refreshProviders')?.addEventListener('click', loadProviders);
    document.getElementById('refreshStaff')?.addEventListener('click', renderStaff);
    document.getElementById('staffSearch')?.addEventListener('input', renderStaffList);
    document.getElementById('staffStatusFilter')?.addEventListener('change', renderStaffList);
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
            const staffList = document.getElementById('staffList');
            if (staffList?.getAttribute('aria-busy') === 'true') {
                staffList.replaceChildren(element('p', 'rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700', staffText('loadError')));
                staffList.setAttribute('aria-busy', 'false');
            }
        }
    })();
})();
