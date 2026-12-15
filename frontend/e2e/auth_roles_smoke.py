"""Role selection, isolated login and session restoration in a disposable database.
Requires an activated teacher: TEACHER_EMAIL and TEACHER_PASSWORD.
"""
import os
import uuid
from pathlib import Path
from playwright.sync_api import sync_playwright, expect
from ui_helpers import choose_role, logout, check_accessibility

url = os.getenv('APP_URL', 'http://127.0.0.1:4200')
artifacts = Path(os.environ['ARTIFACT_DIR']) if os.getenv('ARTIFACT_DIR') else None
if artifacts:
    artifacts.mkdir(parents=True, exist_ok=True)


def capture(page, name):
    check_accessibility(page)
    if artifacts:
        page.screenshot(path=str(artifacts / (name + '.png')), full_page=True)


def login(page, email, password, expected_status):
    page.get_by_label('Adresse e-mail', exact=True).fill(email)
    page.get_by_label('Mot de passe', exact=True).fill(password)
    with page.expect_response('**/api/auth/login') as response:
        page.get_by_role('button', name='Se connecter', exact=True).click()
    assert response.value.status == expected_status, f"Expected HTTP {expected_status}, got {response.value.status}"


with sync_playwright() as p:
    browser = p.chromium.launch(executable_path=os.getenv('CHROMIUM_PATH', '/usr/bin/chromium'), headless=True, args=['--no-sandbox'])
    page = browser.new_page(viewport={'width': 1440, 'height': 1000})
    errors = []
    page.on('pageerror', lambda error: errors.append(str(error)))
    page.goto(url)
    chooser = page.get_by_role('heading', name='Choisissez votre espace.', exact=True)
    expect(chooser).to_be_visible()
    expect(page.get_by_role('group', name='Choix du profil').get_by_role('button')).to_have_count(2)
    expect(page.get_by_label('Adresse e-mail', exact=True)).to_have_count(0)
    capture(page, 'role-choice-desktop')
    for width in [320, 390, 768, 1440]:
        page.set_viewport_size({'width': width, 'height': 844})
        assert page.evaluate('document.documentElement.scrollWidth <= innerWidth'), f'Role choice overflow at {width}px'
    page.set_viewport_size({'width': 390, 'height': 844})
    capture(page, 'role-choice-mobile')
    # Both choices work with the keyboard; switching clears the local password.
    page.get_by_role('button', name='Se connecter comme étudiant', exact=True).focus()
    page.keyboard.press('Enter')
    expect(page.get_by_role('heading', name='Connexion étudiant.', exact=True)).to_be_focused()
    page.get_by_label('Mot de passe', exact=True).fill('Temporary-test-password-2026')
    page.get_by_role('button', name='Choisir un autre profil', exact=True).click()
    page.get_by_role('button', name='Se connecter comme enseignant', exact=True).focus()
    page.keyboard.press('Enter')
    expect(page.get_by_role('heading', name='Connexion enseignant.', exact=True)).to_be_focused()
    expect(page.get_by_label('Mot de passe', exact=True)).to_have_value('')
    expect(page.get_by_role('button', name='Créer un compte étudiant', exact=True)).to_have_count(0)
    capture(page, 'login-teacher-mobile')
    page.get_by_role('button', name='Choisir un autre profil', exact=True).click()
    choose_role(page)
    capture(page, 'login-student-mobile')
    page.get_by_role('button', name='Créer un compte étudiant', exact=True).click()
    student_email = f'role-{uuid.uuid4()}@example.com'
    password = 'Role-test-password-2026'
    page.get_by_label('Nom', exact=True).fill('Profil Test')
    page.get_by_label('Adresse e-mail', exact=True).fill(student_email)
    page.get_by_label('Mot de passe', exact=True).fill(password)
    page.get_by_role('button', name='Créer mon compte', exact=True).click()
    expect(page.get_by_role('status')).to_contain_text('Compte créé')
    page.get_by_role('button', name='Choisir un autre profil', exact=True).click()
    choose_role(page, 'TEACHER')
    login(page, student_email, password, 403)
    expect(page.get_by_role('status')).to_contain_text('Vérifiez le profil choisi')
    assert page.request.get(url + '/api/auth/me').status == 401
    assert page.request.get(url + '/api/teacher/classes').status == 401
    page.get_by_role('button', name='Choisir un autre profil', exact=True).click()
    choose_role(page)
    login(page, student_email, password, 200)
    expect(page.get_by_role('heading', name='Bonjour Profil Test')).to_be_visible()
    assert page.request.get(url + '/api/auth/me').json()['role'] == 'STUDENT'
    assert page.request.get(url + '/api/teacher/classes').status == 403
    page.reload()
    expect(page.get_by_role('heading', name='Bonjour Profil Test')).to_be_visible()
    logout(page)
    expect(chooser).to_be_visible()
    choose_role(page)
    login(page, os.environ['TEACHER_EMAIL'], os.environ['TEACHER_PASSWORD'], 403)
    expect(page.get_by_role('status')).to_contain_text('Vérifiez le profil choisi')
    assert page.request.get(url + '/api/auth/me').status == 401
    page.get_by_role('button', name='Choisir un autre profil', exact=True).click()
    choose_role(page, 'TEACHER')
    page.set_viewport_size({'width': 1440, 'height': 1000})
    capture(page, 'login-teacher-desktop')
    login(page, os.environ['TEACHER_EMAIL'], os.environ['TEACHER_PASSWORD'], 200)
    expect(page.get_by_role('heading', name='Tableau de bord enseignant')).to_be_visible()
    assert page.request.get(url + '/api/auth/me').json()['role'] == 'TEACHER'
    assert page.request.get(url + '/api/sessions').status == 403
    page.reload()
    expect(page.get_by_role('heading', name='Tableau de bord enseignant')).to_be_visible()
    logout(page)
    expect(chooser).to_be_visible()
    assert page.request.get(url + '/api/auth/me').status == 401
    assert not errors, errors
    browser.close()
    print('PASS: role choices, keyboard, mobile, student registration, rejected role mismatches, correct student/teacher login, session restoration and logout.')
