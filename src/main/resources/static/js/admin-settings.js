(function () {
    const form = document.getElementById('adminDefaultLanguageForm');
    const select = document.getElementById('adminDefaultLanguage');
    const feedback = document.getElementById('adminDefaultLanguageFeedback');
    if (!form || !select || !feedback) return;

    const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content;

    async function request(method, body) {
        const headers = { Accept: 'application/json' };
        if (body) headers['Content-Type'] = 'application/json';
        if (method !== 'GET' && csrfToken && csrfHeader) headers[csrfHeader] = csrfToken;
        const response = await fetch('/api/admin/settings/language', {
            method: method,
            headers: headers,
            body: body ? JSON.stringify(body) : undefined,
            credentials: 'same-origin'
        });
        const payload = await response.json();
        if (!response.ok || !payload.success) throw new Error(payload.message || form.dataset.error);
        return payload.data;
    }

    request('GET').then(function (data) {
        select.value = data.languageCode;
    }).catch(function () {
        feedback.textContent = form.dataset.error;
    });

    form.addEventListener('submit', async function (event) {
        event.preventDefault();
        const button = form.querySelector('[type="submit"]');
        button.disabled = true;
        feedback.textContent = form.dataset.loading;
        try {
            const data = await request('PUT', { languageCode: select.value });
            select.value = data.languageCode;
            feedback.textContent = form.dataset.saved;
        } catch (error) {
            feedback.textContent = error.message || form.dataset.error;
        } finally {
            button.disabled = false;
        }
    });
}());
