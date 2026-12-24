(function () {
    'use strict';

    const avatar = document.querySelector('[data-seeker-avatar]');

    function initials(name) {
        const parts = (name || '').trim().split(/\s+/).filter(Boolean);
        if (parts.length > 1) return (parts[0][0] + parts[1][0]).toLocaleUpperCase();
        if (parts.length === 1) return parts[0].slice(0, 2).toLocaleUpperCase();
        return '';
    }

    if (avatar) {
        fetch('/api/me', { credentials: 'same-origin', headers: { Accept: 'application/json' } })
            .then(function (response) {
                if (!response.ok) throw new Error('Profile unavailable');
                return response.json();
            })
            .then(function (result) {
                const name = result && result.data && result.data.name;
                if (!name) return;
                avatar.textContent = initials(name);
                avatar.setAttribute('aria-label', name);
                avatar.title = name;
            })
            .catch(function () {
                // Keep the neutral profile shortcut if the profile request is unavailable.
            });
    }

    const recentItems = Array.from(document.querySelectorAll('[data-recent-booking]'))
        .sort(function (a, b) {
            return Date.parse(b.dataset.submittedAt || '') - Date.parse(a.dataset.submittedAt || '');
        });
    const recentList = document.getElementById('seekerRecentPreview');
    if (recentList) {
        recentItems.forEach(function (item, index) {
            recentList.appendChild(item);
            item.hidden = index >= 5;
        });
    }
}());
