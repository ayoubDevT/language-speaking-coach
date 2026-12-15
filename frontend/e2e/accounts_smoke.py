"""Requires running API :8080 and Angular :4200, Python Playwright and Chromium.
Uses unique disposable accounts and a simulated microphone. No real audio is sent.
"""
import os
import uuid
from playwright.sync_api import sync_playwright, expect
from ui_helpers import navigate, logout, choose_role

with sync_playwright() as p:
    browser = p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH', '/usr/bin/chromium'), headless=True,
        args=['--no-sandbox', '--use-fake-device-for-media-stream', '--use-fake-ui-for-media-stream'])
    context = browser.new_context(permissions=['microphone'])
    page = context.new_page()
    errors = []
    page.on('pageerror', lambda error: errors.append(str(error)))
    page.goto(os.getenv('APP_URL', 'http://127.0.0.1:4200'))
    choose_role(page)
    page.get_by_role('button', name='Créer un compte étudiant', exact=True).click()
    email = f'smoke-{uuid.uuid4()}@example.com'
    page.get_by_label('Nom', exact=True).fill('Étudiant Test')
    page.get_by_label('Adresse e-mail', exact=True).fill(email)
    page.get_by_label('Mot de passe', exact=True).fill('Smoke-test-password-2026')
    page.get_by_role('button', name='Créer mon compte', exact=True).click()
    expect(page.get_by_role('status')).to_contain_text('Compte créé')
    page.get_by_label('Mot de passe', exact=True).fill('Smoke-test-password-2026')
    page.get_by_role('button', name='Se connecter', exact=True).click()
    expect(page.get_by_role('heading', name='Bonjour Étudiant Test')).to_be_visible()
    page.reload()
    expect(page.get_by_role('heading', name='Bonjour Étudiant Test')).to_be_visible()
    page.get_by_role('button', name='English', exact=True).click()
    page.locator('.card').first.click()
    expect(page.get_by_role('button', name='Enregistrer', exact=True)).to_be_disabled()
    page.get_by_role('checkbox').check()
    page.get_by_role('button', name='Enregistrer', exact=True).click()
    expect(page.get_by_role('button', name='Arrêter', exact=True)).to_be_enabled()
    page.wait_for_timeout(1300)
    page.get_by_role('button', name='Arrêter', exact=True).click()
    page.locator('audio').wait_for()
    page.wait_for_function("document.querySelector('audio').duration > 0")
    page.get_by_role('button', name='Sauvegarder la session', exact=True).click()
    expect(page.get_by_role('button', name='Session sauvegardée', exact=True)).to_be_disabled()
    navigate(page, 'Mes sessions')
    expect(page.locator('.history article')).to_have_count(1)
    page.reload()
    expect(page.locator('.history article')).to_have_count(1)
    page.set_viewport_size({'width':390, 'height':844})
    assert page.evaluate('document.documentElement.scrollWidth <= innerWidth'), 'Mobile overflow'
    logout(page)
    expect(page.get_by_role('heading', name='Choisissez votre espace.', exact=True)).to_be_visible()
    # A different student sees an empty history.
    choose_role(page)
    page.get_by_role('button', name='Créer un compte étudiant', exact=True).click()
    page.get_by_label('Nom', exact=True).fill('Autre étudiant')
    page.get_by_label('Adresse e-mail', exact=True).fill(f'smoke-{uuid.uuid4()}@example.com')
    page.get_by_label('Mot de passe', exact=True).fill('Smoke-test-password-2026')
    page.get_by_role('button', name='Créer mon compte', exact=True).click()
    expect(page.get_by_role('status')).to_contain_text('Compte créé')
    page.get_by_label('Mot de passe', exact=True).fill('Smoke-test-password-2026')
    page.get_by_role('button', name='Se connecter', exact=True).click()
    expect(page.get_by_role('heading', name='Bonjour Autre étudiant')).to_be_visible()
    navigate(page, 'Mes sessions')
    expect(page.get_by_role('heading', name='Mes dernières sessions')).to_be_visible()
    expect(page.locator('.history article')).to_have_count(0)
    assert not errors, errors
    browser.close()
    print('PASS: registration, login, cookie persistence, CSRF, consent, audio, save, history, logout, isolation, mobile.')
