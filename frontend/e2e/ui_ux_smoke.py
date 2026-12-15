"""UI regression checks against AI_MODE=demo with a disposable database.
Covers navigation, keyboard focus, error recovery and unsaved audio protection.
Optional ARTIFACT_DIR records screenshots; no external AI is called.
"""
import os
import uuid
from pathlib import Path
from playwright.sync_api import sync_playwright, expect
from ui_helpers import navigate, logout, check_accessibility, choose_role

artifacts = Path(os.environ['ARTIFACT_DIR']) if os.getenv('ARTIFACT_DIR') else None
if artifacts:
    artifacts.mkdir(parents=True, exist_ok=True)


def capture(page, name):
    check_accessibility(page)
    if artifacts:
        page.screenshot(path=str(artifacts / (name + '.png')), full_page=True)


with sync_playwright() as p:
    browser = p.chromium.launch(
        executable_path=os.getenv('CHROMIUM_PATH', '/usr/bin/chromium'), headless=True,
        args=['--no-sandbox', '--use-fake-device-for-media-stream', '--use-fake-ui-for-media-stream'])
    context = browser.new_context(permissions=['microphone'], viewport={'width': 1440, 'height': 1000})
    context.add_init_script("""window.testStreams = [];
        const original = navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);
        navigator.mediaDevices.getUserMedia = async (...args) => {
            const stream = await original(...args); window.testStreams.push(stream); return stream;
        };""")
    page = context.new_page()
    errors = []
    page.on('pageerror', lambda error: errors.append(str(error)))
    page.goto(os.getenv('APP_URL', 'http://127.0.0.1:4200'))
    expect(page.get_by_role('heading', name='Choisissez votre espace.', exact=True)).to_be_visible()
    capture(page, 'auth-desktop')
    page.set_viewport_size({'width': 390, 'height': 844})
    capture(page, 'auth-mobile')
    choose_role(page)
    capture(page, 'login-student-mobile')
    page.get_by_role('button', name='Afficher le mot de passe').click()
    expect(page.get_by_label('Mot de passe', exact=True)).to_have_attribute('type', 'text')
    page.get_by_role('button', name='Masquer le mot de passe').click()
    expect(page.get_by_label('Mot de passe', exact=True)).to_have_attribute('type', 'password')
    page.get_by_role('button', name='Créer un compte étudiant', exact=True).click()
    page.get_by_label('Nom', exact=True).fill('Sara Benali')
    page.get_by_label('Adresse e-mail', exact=True).fill(f'ui-{uuid.uuid4()}@example.com')
    page.get_by_label('Mot de passe', exact=True).fill('Ui-test-password-2026')
    page.get_by_role('button', name='Créer mon compte', exact=True).click()
    expect(page.get_by_role('status')).to_contain_text('Compte créé')
    page.get_by_label('Mot de passe', exact=True).fill('Ui-test-password-2026')
    page.get_by_role('button', name='Se connecter', exact=True).click()
    expect(page.get_by_role('heading', name='Bonjour Sara Benali')).to_be_visible()
    expect(page.locator('.exercise-card')).to_have_count(3)
    page.set_viewport_size({'width': 1440, 'height': 1000})
    capture(page, 'student-desktop')
    page.get_by_role('button', name='Lecture', exact=True).click()
    expect(page.locator('.exercise-card')).to_have_count(1)
    page.get_by_role('button', name='Présentation libre', exact=True).click()
    expect(page.locator('.exercise-card')).to_have_count(1)
    page.get_by_role('button', name='Tous les exercices', exact=True).click()
    page.get_by_role('button', name='English', exact=True).click()
    expect(page.locator('.exercise-card')).to_have_count(3)
    page.get_by_role('button', name='Français', exact=True).click()
    header_logout = page.locator('.topbar').get_by_role('button', name='Se déconnecter', exact=True)
    # Include short laptop windows, mobile landscape and the reported viewport.
    for width, height in [(1347, 578), (1280, 480), (1024, 500), (1000, 500), (768, 500), (390, 600), (320, 480), (1440, 900)]:
        page.set_viewport_size({'width': width, 'height': height})
        expect(header_logout).to_be_in_viewport(ratio=1)
        expect(header_logout).to_be_enabled()
        assert page.evaluate('document.documentElement.scrollWidth <= innerWidth'), f'Catalog overflow at {width}px'
    page.set_viewport_size({'width': 1347, 'height': 578})
    capture(page, 'student-short-window')
    page.evaluate('window.scrollTo(0, document.body.scrollHeight)')
    expect(header_logout).to_be_in_viewport(ratio=1)
    footer_logout = page.locator('.sidebar').get_by_role('button', name='Se déconnecter', exact=True)
    footer_logout.scroll_into_view_if_needed()
    expect(footer_logout).to_be_in_viewport(ratio=1)
    page.set_viewport_size({'width': 390, 'height': 844})
    capture(page, 'student-mobile')
    menu = page.get_by_role('button', name='Ouvrir la navigation', exact=True)
    menu.click()
    close = page.locator('.sidebar-close')
    expect(close).to_be_focused()
    page.keyboard.press('Shift+Tab')
    expect(footer_logout).to_be_focused()
    page.keyboard.press('Escape')
    expect(menu).to_have_attribute('aria-expanded', 'false')
    expect(menu).to_be_focused()
    navigate(page, 'Mes sessions')
    expect(page.get_by_role('heading', name='Votre première session vous attend.')).to_be_visible()
    page.reload()
    expect(page.get_by_role('heading', name='Mes sessions', exact=True)).to_be_visible()
    navigate(page, 'Ma progression')
    expect(page.locator('app-progress-chart')).to_contain_text('Aucun rapport pour ces filtres')
    navigate(page, 'Mes classes')
    page.go_back()
    expect(page.get_by_role('heading', name='Ma progression', exact=True)).to_be_visible()
    # Read failures are distinct from an empty class list and can be retried.
    page.route('**/api/classes', lambda route: route.fulfill(status=503, json={}))
    navigate(page, 'Mes classes')
    expect(page.get_by_role('alert')).to_contain_text('Chargement impossible')
    expect(page.get_by_role('heading', name='Pas encore de classe ?')).to_have_count(0)
    page.unroute('**/api/classes')
    page.get_by_role('button', name='Réessayer', exact=True).click()
    expect(page.get_by_role('heading', name='Pas encore de classe ?')).to_be_visible()
    navigate(page, 'S’entraîner')
    page.locator('.exercise-card').first.click()
    page.set_viewport_size({'width': 1440, 'height': 1000})
    expect(page.get_by_role('button', name='Enregistrer', exact=True)).to_be_disabled()
    capture(page, 'studio-desktop')
    page.get_by_role('checkbox').check()
    page.get_by_role('button', name='Enregistrer', exact=True).click()
    expect(page.get_by_role('button', name='Arrêter', exact=True)).to_be_enabled()
    expect(header_logout).to_be_disabled()
    expect(page.locator('nav.main-nav').get_by_role('button', name='Mes sessions', exact=True)).to_be_disabled()
    page.wait_for_timeout(1300)
    page.get_by_role('button', name='Arrêter', exact=True).click()
    expect(page.locator('audio')).to_be_visible()
    expect(header_logout).to_be_enabled()
    assert page.evaluate("testStreams.every(s => s.getTracks().every(t => t.readyState === 'ended'))"), 'Microphone still active'
    # Cancelling logout must retain both the account and the local recording.
    header_logout.click()
    page.get_by_role('dialog').get_by_role('button', name='Annuler', exact=True).click()
    expect(page.get_by_test_id('account-name')).to_have_text('Sara Benali')
    expect(page.locator('audio')).to_be_visible()
    page.get_by_role('button', name='Changer d’exercice', exact=True).click()
    expect(page.get_by_role('dialog')).to_be_visible()
    expect(page.get_by_role('dialog').get_by_role('button', name='Annuler', exact=True)).to_be_focused()
    page.keyboard.press('Escape')
    expect(page.get_by_role('dialog')).to_have_count(0)
    expect(page.locator('audio')).to_be_visible()
    page.get_by_role('button', name='Afficher un rapport de démonstration', exact=True).click()
    expect(page.get_by_role('region', name='Rapport de session')).to_contain_text('DÉMONSTRATION — DONNÉES D’EXEMPLE')
    capture(page, 'report-desktop')
    page.set_viewport_size({'width': 390, 'height': 844})
    assert page.evaluate('document.documentElement.scrollWidth <= innerWidth'), 'Report mobile overflow'
    capture(page, 'report-mobile')
    navigate(page, 'Mes sessions')
    expect(page.locator('.history article')).to_have_count(1)
    page.get_by_role('combobox', name='Langue des sessions', exact=True).select_option('en')
    expect(page.get_by_role('heading', name='Aucune session pour ces filtres')).to_be_visible()
    page.get_by_role('button', name='Effacer les filtres', exact=True).click()
    expect(page.locator('.history article')).to_have_count(1)
    navigate(page, 'Ma progression')
    page.get_by_role('combobox', name='Type de résultats', exact=True).select_option('DEMO')
    expect(page.locator('app-progress-chart svg circle')).to_have_count(1)
    page.set_viewport_size({'width': 1440, 'height': 1000})
    capture(page, 'progress-desktop')
    # Confirm discarding local audio only after cancel has preserved it.
    navigate(page, 'S’entraîner')
    page.get_by_role('button', name='Changer d’exercice', exact=True).click()
    page.get_by_role('dialog').get_by_role('button', name='Continuer', exact=True).click()
    expect(page.locator('.exercise-card')).to_have_count(3)
    expect(page.locator('audio')).to_have_count(0)
    logout(page)
    assert page.request.get(os.getenv('APP_URL', 'http://127.0.0.1:4200') + '/api/auth/me').status == 401
    assert not errors, errors
    browser.close()
    print('PASS: filters, history routes, mobile navigation, keyboard focus, read retry, audio protection, microphone release and responsive reports.')
