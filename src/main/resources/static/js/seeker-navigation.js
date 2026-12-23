(function () {
    'use strict';

    const header = document.getElementById('siteHeader');
    const trigger = document.getElementById('seekerMenuToggle');
    const menu = document.getElementById('seekerMenu');
    const closeButton = document.getElementById('seekerMenuClose');
    const avatar = document.querySelector('[data-seeker-avatar]');
    if (!header || !trigger || !menu) return;

    const isDesktopHover = window.matchMedia('(hover: hover) and (pointer: fine)');
    let closeTimer;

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
                // Keep the neutral Conversation Hub initials if the profile request is unavailable.
            });
    }

    function setOpen(open, returnFocus) {
        window.clearTimeout(closeTimer);
        menu.hidden = !open;
        trigger.setAttribute('aria-expanded', String(open));
        trigger.setAttribute('aria-label', open ? trigger.dataset.menuClose : trigger.dataset.menuOpen);
        trigger.title = open ? trigger.dataset.menuClose : trigger.dataset.menuOpen;
        if (open && returnFocus) {
            const firstLink = menu.querySelector('.seeker-menu-link');
            if (firstLink) firstLink.focus();
        } else if (!open && returnFocus) {
            trigger.focus();
        }
    }

    function scheduleClose() {
        window.clearTimeout(closeTimer);
        closeTimer = window.setTimeout(function () {
            const pointerInHeader = header.matches(':hover');
            const pointerInMenu = menu.matches(':hover');
            const focusInMenu = menu.contains(document.activeElement);
            const focusOnTrigger = document.activeElement === trigger;
            if (!pointerInHeader && !pointerInMenu && !focusInMenu && !focusOnTrigger) setOpen(false, false);
            else if (!pointerInHeader && !pointerInMenu && !focusInMenu && focusOnTrigger) setOpen(false, false);
        }, 260);
    }

    trigger.addEventListener('click', function () {
        setOpen(menu.hidden, !menu.hidden);
    });
    trigger.addEventListener('pointerenter', function (event) {
        if (isDesktopHover.matches && event.pointerType !== 'touch') setOpen(true, false);
    });
    trigger.addEventListener('pointerleave', function () {
        if (isDesktopHover.matches) scheduleClose();
    });
    menu.addEventListener('pointerenter', function () { window.clearTimeout(closeTimer); });
    menu.addEventListener('pointerleave', function () {
        if (isDesktopHover.matches) scheduleClose();
    });
    menu.addEventListener('focusin', function () { window.clearTimeout(closeTimer); });
    menu.addEventListener('focusout', function () { window.setTimeout(scheduleClose, 0); });
    header.addEventListener('pointerleave', function () {
        if (isDesktopHover.matches) scheduleClose();
    });

    if (closeButton) closeButton.addEventListener('click', function () { setOpen(false, true); });
    menu.addEventListener('click', function (event) {
        if (event.target.closest('a')) setOpen(false, false);
    });
    document.addEventListener('pointerdown', function (event) {
        if (!menu.hidden && !menu.contains(event.target) && !trigger.contains(event.target)) setOpen(false, false);
    });
    document.addEventListener('keydown', function (event) {
        if (event.key === 'Escape' && !menu.hidden) setOpen(false, true);
        if (event.key === 'ArrowDown' && document.activeElement === trigger) {
            event.preventDefault();
            setOpen(true, true);
        }
    });

    const path = window.location.pathname.replace(/\/+$/, '') || '/';
    const hash = window.location.hash;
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
    menu.querySelectorAll('a[href]').forEach(function (link) {
        const url = new URL(link.href, window.location.origin);
        if (url.pathname === path && url.hash === hash) {
            link.setAttribute('aria-current', 'page');
        }
    });
}());
