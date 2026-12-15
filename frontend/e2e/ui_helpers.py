"""Navigation shared by the desktop and mobile browser checks."""
import os
from playwright.sync_api import expect


def choose_role(page, role='STUDENT'):
    label = 'Se connecter comme enseignant' if role == 'TEACHER' else 'Se connecter comme étudiant'
    page.get_by_role('button', name=label, exact=True).click()
    expect(page.get_by_label('Adresse e-mail', exact=True)).to_be_visible()


def navigate(page, label):
    menu = page.locator('.mobile-menu-button')
    if menu.is_visible():
        menu.click()
    page.locator('nav.main-nav').get_by_role('button', name=label, exact=True).click()
    expect(menu).to_have_attribute('aria-expanded', 'false')


def logout(page):
    if page.locator('.app-shell.menu-open').count():
        page.locator('.sidebar-close').click()
    page.locator('.topbar').get_by_role('button', name='Se déconnecter', exact=True).click()
    proceed = page.locator('dialog').get_by_role('button', name='Continuer', exact=True)
    login = page.get_by_role('heading', name='Choisissez votre espace.', exact=True)
    expect(proceed.or_(login)).to_be_visible()
    if proceed.is_visible():
        proceed.click()
    expect(login).to_be_visible()


def check_accessibility(page):
    """Optional axe-core checks; AXE_PATH is a local JS file, not a dependency."""
    if not os.getenv("AXE_PATH"):
        return
    page.add_script_tag(path=os.environ["AXE_PATH"])
    issues = page.evaluate("async () => (await axe.run(document, {runOnly: {type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21aa']}})).violations")
    assert not issues, [(issue["id"], [node["target"] for node in issue["nodes"]]) for issue in issues]
