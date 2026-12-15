"""Real Angular + Spring Boot against a local contract fixture, never the public webhook.

Start the backend with AI_MODE=n8n, N8N_WORKFLOW=oral-coach and
N8N_WEBHOOK_URL=http://127.0.0.1:9101/oral-coach, using a dedicated test database.
Start Angular with its API proxy targeting that backend; set APP_URL accordingly.
This test owns the fake webhook on ORAL_COACH_FIXTURE_PORT (default 9101).
"""
import json
import os
from pathlib import Path
import struct
import threading
import uuid
from email.parser import BytesParser
from email.policy import default
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from playwright.sync_api import sync_playwright, expect
from ui_helpers import choose_role, navigate

fixture = (Path(__file__).resolve().parents[2] / 'backend/src/test/resources/fixtures/oral-coach-response.json').read_bytes()
requests = []


class Webhook(BaseHTTPRequestHandler):
    def do_POST(self):
        body = self.rfile.read(int(self.headers['Content-Length']))
        message = BytesParser(policy=default).parsebytes(
            ('Content-Type: ' + self.headers['Content-Type'] + '\r\nMIME-Version: 1.0\r\n\r\n').encode() + body)
        parts = {part.get_param('name', header='content-disposition'): part for part in message.iter_parts()}
        requests.append((parts, self.headers))
        self.send_response(200)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(fixture)))
        self.end_headers()
        self.wfile.write(fixture)

    def log_message(self, *args):
        pass


server = ThreadingHTTPServer(('127.0.0.1', int(os.getenv('ORAL_COACH_FIXTURE_PORT', '9101'))), Webhook)
threading.Thread(target=server.serve_forever, daemon=True).start()
try:
    with sync_playwright() as p:
        browser = p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH', '/usr/bin/chromium'), headless=True,
                                   args=['--no-sandbox', '--use-fake-device-for-media-stream', '--use-fake-ui-for-media-stream'])
        page = browser.new_page(permissions=['microphone'])
        errors = []
        page.on('pageerror', lambda error: errors.append(str(error)))
        page.goto(os.getenv('APP_URL', 'http://127.0.0.1:4300'))
        choose_role(page)
        page.get_by_role('button', name='Créer un compte étudiant', exact=True).click()
        page.get_by_label('Nom', exact=True).fill('Oral Test')
        page.get_by_label('Adresse e-mail', exact=True).fill(f'oral-{uuid.uuid4()}@example.com')
        page.get_by_label('Mot de passe', exact=True).fill('Oral-test-password-2026')
        page.get_by_role('button', name='Créer mon compte', exact=True).click()
        expect(page.get_by_role('status')).to_contain_text('Compte créé')
        page.get_by_label('Mot de passe', exact=True).fill('Oral-test-password-2026')
        page.get_by_role('button', name='Se connecter', exact=True).click()
        expect(page.get_by_role('heading', name='Bonjour Oral Test')).to_be_visible()
        config = page.request.get(os.getenv('APP_URL', 'http://127.0.0.1:4300') + '/api/analysis/config').json()
        assert config == {'mode': 'n8n', 'workflow': 'oral-coach'}, config
        page.locator('.card').first.click()
        page.get_by_role('checkbox').check()
        page.get_by_role('button', name='Enregistrer', exact=True).click()
        page.wait_for_timeout(1800)
        page.get_by_role('button', name='Arrêter', exact=True).click()
        page.locator('audio').wait_for()
        expect(page.locator('.analysis-action')).to_contain_text('votre nom')
        page.locator('.analysis-action input[type=checkbox]').first.check()
        page.get_by_role('button', name='Transcrire et analyser', exact=True).click()
        report = page.get_by_role('region', name='Rapport de session')
        expect(report).to_be_visible(timeout=20000)
        expect(report).to_contain_text('Voici une paire de baskets')
        expect(report.locator('.score-card').filter(has_text='Prononciation')).to_contain_text('72.2')
        expect(report.locator('.score-card').filter(has_text='Prosodie')).to_contain_text('Non disponible')
        expect(report).to_contain_text('Ralentis légèrement sur les nombres.')
        expect(report).to_contain_text('Votre prochain exercice')
        expect(report).to_contain_text('durée des silences non fournie')
        expect(report).not_to_contain_text('DÉMONSTRATION')
        expect(report).not_to_contain_text('Phonèmes à travailler')
        assert len(requests) == 1, 'Local fixture must receive the actual backend request'
        parts, headers = requests[0]
        assert headers.get('X-Coach-Token') is None and headers.get('Authorization') is None
        assert parts['student_name'].get_payload(decode=True).decode() == 'Oral Test'
        assert parts['exercise_type'].get_payload(decode=True) == b'lecture'
        assert 'history' not in parts
        wav = parts['audio'].get_payload(decode=True)
        assert wav[:4] == b'RIFF' and wav[8:12] == b'WAVE'
        assert struct.unpack_from('<H', wav, 22)[0] == 1
        assert struct.unpack_from('<I', wav, 24)[0] == 16000
        assert struct.unpack_from('<H', wav, 34)[0] == 16
        assert len(wav) > 44 and struct.unpack_from('<I', wav, 40)[0] == len(wav) - 44
        navigate(page, 'Mes sessions')
        page.reload()
        page.get_by_role('button', name='Voir le rapport', exact=True).click()
        expect(page.get_by_role('region', name='Rapport de session')).to_contain_text('72.2')
        assert len(requests) == 1, 'Reloading a saved report must not call n8n again'
        for width in (390, 768):
            page.set_viewport_size({'width': width, 'height': 844})
            assert page.evaluate('document.documentElement.scrollWidth <= innerWidth'), f'Overflow at {width}'
        assert not errors, errors
        browser.close()
    print('PASS: real browser recording → WAV → authenticated backend → local n8n fixture, report, persistence and mobile.')
finally:
    server.shutdown()
    server.server_close()
