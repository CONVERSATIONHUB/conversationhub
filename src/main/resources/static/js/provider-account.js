(function () {
    'use strict';
    const form = document.getElementById('providerAccountForm');
    if (!form) return;

    const feedback = form.querySelector('[data-account-feedback]');
    const csrf = document.querySelector('meta[name="_csrf"]');
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]');
    const optionalNumber = value => value === '' ? null : Number(value);

    form.addEventListener('submit', async function (event) {
        event.preventDefault();
        const button = form.querySelector('button[type="submit"]');
        const data = new FormData(form);
        const payload = {
            name: data.get('name').trim(),
            specialisation: data.get('specialisation').trim() || null,
            location: data.get('location').trim() || null,
            experienceYears: optionalNumber(data.get('experienceYears')),
            biography: data.get('biography').trim() || null,
            qualifications: data.get('qualifications').trim() || null,
            certifications: data.get('certifications').trim() || null
        };
        if (!csrf || !csrf.content) {
            feedback.textContent = form.dataset.error;
            feedback.classList.add('text-red-700');
            return;
        }
        button.disabled = true;
        button.setAttribute('aria-busy', 'true');
        feedback.textContent = '';
        try {
            const response = await fetch('/api/providers/me', {
                method: 'PUT',
                credentials: 'same-origin',
                headers: { 'Content-Type': 'application/json', Accept: 'application/json',
                    [csrfHeader ? csrfHeader.content : 'X-CSRF-TOKEN']: csrf.content },
                body: JSON.stringify(payload)
            });
            const result = await response.json().catch(function () { return null; });
            if (!response.ok || !result || result.success === false) throw new Error('update');
            feedback.textContent = form.dataset.saved;
            feedback.classList.remove('text-red-700');
            feedback.classList.add('text-emerald-700');
        } catch (_) {
            feedback.textContent = form.dataset.error;
            feedback.classList.remove('text-emerald-700');
            feedback.classList.add('text-red-700');
        } finally {
            button.disabled = false;
            button.removeAttribute('aria-busy');
        }
    });
}());
