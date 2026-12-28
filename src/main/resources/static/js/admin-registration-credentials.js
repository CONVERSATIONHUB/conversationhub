(function () {
    'use strict';

    const page = document.querySelector('.admin-credential-page');
    if (!page) return;

    const password = page.querySelector('#registrationTemporaryPassword');
    const feedback = page.querySelector('[data-copy-feedback]');
    const credentialsButton = page.querySelector('[data-copy-credentials]');
    const passwordButton = page.querySelector('[data-copy-password]');
    let credentialText = [
        page.dataset.credentialLabel,
        page.dataset.nameLabel + ': ' + page.querySelector('.admin-credential-details > div:nth-child(1) dd').textContent.trim(),
        page.dataset.loginLabel + ': ' + page.querySelector('.admin-credential-details > div:nth-child(2) dd').textContent.trim(),
        page.dataset.passwordLabel + ': ' + password.value
    ].join('\n');

    async function writeClipboard(value) {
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
        temporary.remove();
        if (!copied) throw new Error('clipboard');
    }

    async function copy(value) {
        try {
            await writeClipboard(value);
            feedback.textContent = page.dataset.copied;
            feedback.classList.add('is-success');
        } catch (_) {
            feedback.textContent = page.dataset.copyFailed;
            feedback.classList.remove('is-success');
        }
    }

    credentialsButton.addEventListener('click', function () { copy(credentialText); });
    passwordButton.addEventListener('click', function () { copy(password.value); });
    window.addEventListener('pagehide', function () {
        credentialText = '';
        password.value = '';
        feedback.textContent = '';
        credentialsButton.disabled = true;
        passwordButton.disabled = true;
    });
}());
