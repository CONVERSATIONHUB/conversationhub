(() => {
    const eventCopy = {
        TEMPORARY_PASSWORD_CHANGED: ['Temporary Password Changed', 'A temporary password was changed. Credential values are never displayed.', 'security'],
        PASSWORD_RESET: ['Password Reset', 'A password reset was completed. Credential values are never displayed.', 'security'],
        USER_VERIFIED: ['Account Verified', 'An account verification event was recorded.', 'security'],
        CONTACT_UPDATED: ['Account Contact Updated', 'An account contact update was recorded. Contact details are not displayed.', 'security'],
        VERIFICATION_DOCUMENT_UPLOADED: ['Provider Verification Document Added', 'Provider verification document activity was recorded. Document contents are not displayed.', 'security'],
        VERIFICATION_DOCUMENT_VIEWED: ['Provider Verification Document Accessed', 'Provider verification document access was recorded. Document contents are not displayed.', 'security'],

        INSTITUTION_REGISTERED: ['Institution Registered', 'A platform institution registration was recorded.', 'institutions'],
        INSTITUTION_UPDATED: ['Institution Details Updated', 'An institution platform update was recorded. Private operational details are not displayed.', 'institutions'],
        INSTITUTION_STATUS_CHANGED: ['Institution Status Updated', 'An institution platform status change was recorded.', 'institutions'],
        INSTITUTION_APPROVED: ['Institution Approved', 'An institution approval was recorded.', 'institutions'],
        INSTITUTION_REJECTED: ['Institution Rejected', 'An institution decision was recorded.', 'institutions'],
        INSTITUTION_PARTIALLY_DELETED: ['Institution Suspended', 'An institution suspension was recorded.', 'institutions'],
        INSTITUTION_PERMANENTLY_DELETED: ['Institution Removed', 'An institution removal was recorded.', 'institutions'],
        PRIMARY_MANAGER_TRANSFERRED: ['Primary Manager Changed', 'An institution authority change was recorded.', 'institutions'],

        INDEPENDENT_PROVIDER_REGISTERED: ['Independent Provider Registered', 'An independent provider registration was recorded.', 'providers'],
        INSTITUTIONAL_PROVIDER_REGISTERED: ['Provider Associated with Institution', 'A provider association was recorded.', 'providers'],
        INSTITUTIONAL_PROVIDER_ADDED: ['Provider Associated with Institution', 'A provider association was recorded.', 'providers'],
        INSTITUTIONAL_PROVIDER_CREATED: ['Provider Associated with Institution', 'A provider association was recorded.', 'providers'],
        INDEPENDENT_PROVIDER_RESUBMITTED: ['Provider Verification Resubmitted', 'A provider verification submission was recorded. Private evidence is not displayed.', 'providers'],
        PROVIDER_UPDATED: ['Provider Profile Updated', 'A provider update was recorded. Private profile details are not displayed.', 'providers'],
        PROVIDER_PROFILE_CHANGED: ['Provider Profile Updated', 'A provider update was recorded. Private profile details are not displayed.', 'providers'],
        PROVIDER_DEACTIVATED: ['Provider Deactivated', 'A provider status change was recorded.', 'providers'],
        PROVIDER_VERIFIED: ['Provider Verified', 'A provider verification decision was recorded.', 'providers'],
        PROVIDER_REJECTED: ['Provider Verification Declined', 'A provider verification decision was recorded.', 'providers'],
        INDEPENDENT_PROVIDER_VERIFIED: ['Provider Verified', 'A provider verification decision was recorded.', 'providers'],
        INDEPENDENT_PROVIDER_REJECTED: ['Provider Verification Declined', 'A provider verification decision was recorded.', 'providers'],
        INSTITUTIONAL_PROVIDER_VERIFIED: ['Provider Verified', 'A provider verification decision was recorded.', 'providers'],
        INSTITUTIONAL_PROVIDER_REJECTED: ['Provider Verification Declined', 'A provider verification decision was recorded.', 'providers'],
        PROVIDER_PARTIALLY_DELETED: ['Provider Deactivated', 'A provider status change was recorded.', 'providers'],
        PROVIDER_PERMANENTLY_DELETED: ['Provider Removed', 'A provider removal was recorded.', 'providers'],

        ROLE_ASSIGNED: ['Account Access Updated', 'A platform account access change was recorded.', 'accounts'],
        ACCOUNT_ACTIVATED: ['Account Activated', 'A platform account was activated.', 'accounts'],
        ACCOUNT_DEACTIVATED: ['Account Deactivated', 'A platform account was deactivated.', 'accounts'],
        ACCOUNT_ANONYMISED: ['Account Anonymized', 'A platform account anonymization was recorded.', 'accounts'],
        ACCOUNT_ANONYMIZED: ['Account Anonymized', 'A platform account anonymization was recorded.', 'accounts'],
        APP_USER_PARTIALLY_DELETED: ['Account Deactivated', 'A platform account was deactivated.', 'accounts'],
        APP_USER_PERMANENTLY_DELETED: ['Account Removed', 'A platform account removal was recorded.', 'accounts'],
        DELETION_APPROVED: ['Account Deletion Approved', 'A platform account deletion request was resolved.', 'accounts'],
        DELETION_REJECTED: ['Account Deletion Declined', 'A platform account deletion request was resolved.', 'accounts'],
        DEFAULT_LANGUAGE_UPDATED: ['Default Language Updated', 'A platform setting was updated.', 'accounts']
    };

    const categoryNames = {
        institutions: 'Institutions',
        providers: 'Providers',
        security: 'Security',
        accounts: 'Account Changes'
    };

    const statusLabels = {
        INSTITUTION_APPROVED: 'Approved',
        INSTITUTION_REJECTED: 'Declined',
        INSTITUTION_STATUS_CHANGED: 'Updated',
        PROVIDER_VERIFIED: 'Verified',
        INDEPENDENT_PROVIDER_VERIFIED: 'Verified',
        INSTITUTIONAL_PROVIDER_VERIFIED: 'Verified',
        PROVIDER_REJECTED: 'Declined',
        INDEPENDENT_PROVIDER_REJECTED: 'Declined',
        INSTITUTIONAL_PROVIDER_REJECTED: 'Declined',
        PROVIDER_DEACTIVATED: 'Deactivated',
        ACCOUNT_ACTIVATED: 'Active',
        ACCOUNT_DEACTIVATED: 'Inactive',
        APP_USER_PARTIALLY_DELETED: 'Deactivated',
        APP_USER_PERMANENTLY_DELETED: 'Removed',
        DELETION_APPROVED: 'Approved',
        DELETION_REJECTED: 'Declined'
    };

    function readableFallback(action) {
        const words = String(action || 'Platform activity')
            .replace(/([a-z0-9])([A-Z])/g, '$1 $2')
            .replace(/[_-]+/g, ' ')
            .replace(/\s+/g, ' ')
            .trim();
        return words.toLowerCase().replace(/\b\w/g, letter => letter.toUpperCase());
    }

    function categoryFor(action, entityType) {
        const known = eventCopy[action];
        if (known) return known[2];
        if (/PASSWORD|VERIFICATION_DOCUMENT|USER_VERIFIED|CONTACT_UPDATED/.test(action)) return 'security';
        if (/ACCOUNT|DELETION|ROLE_ASSIGNED|DEFAULT_LANGUAGE/.test(action)) return 'accounts';
        if (/PROVIDER/.test(action) || entityType === 'PROVIDER') return 'providers';
        if (/INSTITUTION|PRIMARY_MANAGER/.test(action) || entityType === 'INSTITUTION') return 'institutions';
        if (entityType === 'APP_USER') return 'accounts';
        return '';
    }

    function formatDate(element) {
        const raw = element.dataset.auditTime;
        if (!raw) {
            element.textContent = 'Date unavailable';
            return;
        }
        const date = new Date(raw.replace(' ', 'T'));
        if (Number.isNaN(date.getTime())) {
            element.textContent = 'Date unavailable';
            return;
        }
        element.dateTime = raw;
        element.textContent = new Intl.DateTimeFormat(document.documentElement.lang || undefined, {
            dateStyle: 'medium',
            timeStyle: 'short'
        }).format(date);
    }

    document.querySelectorAll('[data-admin-audit-list]').forEach(list => {
        const rows = Array.from(list.querySelectorAll('[data-audit-action]'));
        const filters = list.querySelectorAll('[data-audit-filter]');
        const empty = list.querySelector('[data-audit-empty]');
        const count = list.querySelector('[data-audit-count]');

        rows.forEach(row => {
            const action = row.dataset.auditAction || '';
            const entityType = row.dataset.auditEntityType || '';
            const details = eventCopy[action];
            const category = categoryFor(action, entityType);
            row.dataset.auditCategory = category;

            const title = row.querySelector('[data-audit-title]');
            const description = row.querySelector('[data-audit-description]');
            const categoryLabel = row.querySelector('[data-audit-category-label]');
            const status = row.querySelector('[data-audit-status]');
            const time = row.querySelector('[data-audit-time]');

            if (title) title.textContent = details ? details[0] : readableFallback(action);
            if (description) description.textContent = details ? details[1] : 'A platform activity was recorded. No private record details are shown.';
            if (categoryLabel) {
                categoryLabel.textContent = categoryNames[category] || 'Platform';
                categoryLabel.dataset.category = category || 'platform';
            }
            if (statusLabels[action] && status) {
                status.textContent = statusLabels[action];
                status.hidden = false;
            }
            if (time) formatDate(time);
        });

        filters.forEach(button => {
            const filter = button.dataset.auditFilter;
            const hasMatches = filter === 'all' || rows.some(row => row.dataset.auditCategory === filter);
            button.hidden = !hasMatches;
            button.addEventListener('click', () => {
                filters.forEach(candidate => candidate.setAttribute('aria-pressed', String(candidate === button)));
                let visible = 0;
                rows.forEach(row => {
                    const show = filter === 'all' || row.dataset.auditCategory === filter;
                    row.hidden = !show;
                    if (show) visible += 1;
                });
                if (empty) empty.hidden = visible !== 0;
                if (count) count.textContent = filter === 'all'
                    ? `${visible} activities`
                    : `${visible} ${categoryNames[filter] || 'platform'} activities`;
            });
        });
        if (count) count.textContent = `${rows.length} activities`;
    });
})();
