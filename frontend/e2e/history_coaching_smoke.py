"""UI contract checks: analysis config/replies are mocked; no AI service is called.
Registration and session creation use the running backend. Audio is simulated.
Backend privacy and persistence have separate Java integration tests.
"""
import os
import re
import uuid
from pathlib import Path
from playwright.sync_api import sync_playwright, expect
from ui_helpers import choose_role, navigate, check_accessibility

url = os.getenv('APP_URL', 'http://127.0.0.1:4200')
artifacts = Path(os.environ['ARTIFACT_DIR']) if os.getenv('ARTIFACT_DIR') else None
if artifacts:
    artifacts.mkdir(parents=True, exist_ok=True)

with sync_playwright() as p:
    browser = p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH', '/usr/bin/chromium'), headless=True,
        args=['--no-sandbox', '--use-fake-device-for-media-stream', '--use-fake-ui-for-media-stream'])
    page = browser.new_page(permissions=['microphone'], viewport={'width': 1440, 'height': 1000})
    errors = []
    page.on('pageerror', lambda error: errors.append(str(error)))
    page.route('**/api/analysis/config', lambda route: route.fulfill(json={'mode': 'n8n'}))
    contexts = []

    def analysis(route):
        assert route.request.method == 'POST'
        payload = route.request.post_data_buffer.decode('utf-8', errors='replace')
        consented = bool(re.search(r'name="historyConsent"\r\n\r\ntrue\r\n', payload))
        contexts.append(consented)
        count = 2 if len(contexts) == 1 else 0
        context = {'source': 'N8N', 'scope': 'PERSONAL', 'language': 'fr', 'exerciseType': 'READING', 'level': 'A2', 'sessionCount': count,
            'averageFluencyScore': 65 if count else None, 'averagePronunciationScore': None,
            'averageWordsPerMinute': 115 if count else None, 'averagePausesPerMinute': 3 if count else None,
            'averageHesitationsPerMinute': 2 if count else None, 'fluencyChange': 10 if count else None}
        report = {'sessionId': int(route.request.url.split('/')[-2]), 'source': 'N8N', 'duration': 3,
            'transcript': 'Bonjour je pratique', 'words': [{'text': 'Bonjour', 'start': 0, 'end': .5}], 'confidence': .85,
            'metrics': {'wordsPerMinute': 60, 'pauses': 0, 'pauseSeconds': 0, 'hesitations': 0, 'fluencyScore': 72},
            'pronunciationScore': 70, 'wordsToPractice': [], 'corrections': [], 'advice': ['Conseil simulé pour vérifier l’interface.']}
        if consented:
            report['history'] = context
        route.fulfill(json=report)

    page.route(re.compile(r'/api/sessions/\d+/analysis$'), analysis)
    page.goto(url)
    choose_role(page)
    page.get_by_role('button', name='Créer un compte étudiant', exact=True).click()
    page.get_by_label('Nom', exact=True).fill('Suivi Test')
    page.get_by_label('Adresse e-mail', exact=True).fill(f'history-ui-{uuid.uuid4()}@example.com')
    page.get_by_label('Mot de passe', exact=True).fill('History-ui-password-2026')
    page.get_by_role('button', name='Créer mon compte', exact=True).click()
    expect(page.get_by_role('status')).to_contain_text('Compte créé')
    page.get_by_label('Mot de passe', exact=True).fill('History-ui-password-2026')
    page.get_by_role('button', name='Se connecter', exact=True).click()
    page.locator('.exercise-card').first.click()
    page.get_by_role('checkbox', name=re.compile('J’accepte d’enregistrer')).check()
    personal = page.get_by_role('checkbox', name='Personnaliser avec ma progression', exact=True)
    audio = page.get_by_role('checkbox', name=re.compile('J’accepte l’envoi'))
    analyze = page.get_by_role('button', name='Transcrire et analyser', exact=True)

    for iteration in range(3):
        page.get_by_role('button', name='Enregistrer' if iteration == 0 else 'Réenregistrer', exact=True).click()
        expect(page.get_by_role('button', name='Arrêter', exact=True)).to_be_enabled()
        page.wait_for_timeout(1100)
        page.get_by_role('button', name='Arrêter', exact=True).click()
        expect(page.locator('audio')).to_be_visible()
        expect(personal).not_to_be_checked()
        expect(audio).not_to_be_checked()
        if iteration != 1:
            personal.check()
        expect(analyze).to_be_disabled()
        audio.check()
        if iteration == 0:
            check_accessibility(page)
        if artifacts and iteration == 0:
            page.screenshot(path=str(artifacts / 'history-consent-desktop.png'), full_page=True)
        analyze.click()
        report = page.get_by_role('region', name='Rapport de session')
        expect(report).to_be_visible()
        context = page.get_by_role('note', name='Contexte des conseils', exact=True)
        if iteration == 0:
            expect(context).to_contain_text('2 rapports réels comparables')
            check_accessibility(page)
            if artifacts:
                page.screenshot(path=str(artifacts / 'history-report-desktop.png'), full_page=True)
        elif iteration == 1:
            expect(context).to_have_count(0)  # old reports / no optional consent
        else:
            expect(context).to_contain_text('Aucun rapport réel récent comparable')
        page.set_viewport_size({'width': 390, 'height': 844})
        assert page.evaluate('document.documentElement.scrollWidth <= innerWidth'), 'Context report mobile overflow'
        check_accessibility(page)
        if artifacts and iteration == 0:
            page.screenshot(path=str(artifacts / 'history-report-mobile.png'), full_page=True)
        navigate(page, 'S’entraîner')
    assert contexts == [True, False, True], contexts
    assert not errors, errors
    browser.close()
    print('PASS: optional separate consent, reset per recording, context/first-session/legacy views and mobile. Analysis responses MOCKED; no real transcription tested.')
