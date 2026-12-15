"""Run against AI_MODE=demo backend; no external AI request is made."""
import os
import uuid
from playwright.sync_api import sync_playwright, expect
from ui_helpers import navigate, choose_role
with sync_playwright() as p:
    browser=p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH','/usr/bin/chromium'),headless=True,args=['--no-sandbox','--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream'])
    page=browser.new_page(permissions=['microphone'])
    errors=[]
    page.on('pageerror',lambda e:errors.append(str(e)))
    page.goto(os.getenv('APP_URL','http://127.0.0.1:4200'))
    choose_role(page)
    page.get_by_role('button',name='Créer un compte étudiant',exact=True).click()
    page.get_by_label('Nom',exact=True).fill('Analyse Test')
    page.get_by_label('Adresse e-mail',exact=True).fill(f'analysis-{uuid.uuid4()}@example.com')
    page.get_by_label('Mot de passe',exact=True).fill('Analysis-test-password-2026')
    page.get_by_role('button',name='Créer mon compte',exact=True).click()
    expect(page.get_by_role('status')).to_contain_text('Compte créé')
    page.get_by_label('Mot de passe',exact=True).fill('Analysis-test-password-2026')
    page.get_by_role('button',name='Se connecter',exact=True).click()
    expect(page.get_by_role('heading',name='Bonjour Analyse Test')).to_be_visible()
    page.locator('.card').first.click()
    expect(page.get_by_role('note')).to_contain_text('MODE DÉMONSTRATION')
    page.get_by_role('checkbox').check()
    page.get_by_role('button',name='Enregistrer',exact=True).click()
    expect(page.get_by_role('button',name='Arrêter',exact=True)).to_be_enabled()
    page.wait_for_timeout(1300)
    page.get_by_role('button',name='Arrêter',exact=True).click()
    page.locator('audio').wait_for()
    page.get_by_role('button',name='Afficher un rapport de démonstration',exact=True).click()
    report=page.get_by_role('region',name='Rapport de session')
    expect(report).to_be_visible()
    expect(report).to_contain_text('DÉMONSTRATION — DONNÉES D’EXEMPLE')
    expect(report).to_contain_text('Bonjour je pratique')
    navigate(page, 'Mes sessions')
    expect(page.locator('.history article')).to_have_count(1)
    page.reload()
    page.get_by_role('button',name='Voir le rapport',exact=True).click()
    expect(page.get_by_role('region',name='Rapport de session')).to_contain_text('Bonjour je pratique')
    page.set_viewport_size({'width':390,'height':844})
    assert page.evaluate('document.documentElement.scrollWidth <= innerWidth'), 'Mobile overflow'
    assert not errors,errors
    browser.close()
    print('PASS: simulated recording, explicit demo, multipart upload, report, persisted transcript, history and mobile.')
