# Interface et parcours

L’interface Angular sépare désormais l’entraînement, les sessions, la progression et les classes. Le tableau de bord enseignant dispose de son propre espace. La palette bleu nuit/indigo, les espacements, les icônes SVG locales et les composants de rapport et de confirmation sont partagés entre les écrans, sans nouvelle dépendance ni service de police externe.

## Connexion

Avant la connexion, l’accueil propose **Se connecter comme étudiant** et **Se connecter comme enseignant**. Chaque choix ouvre un formulaire dédié. Le bouton **Choisir un autre profil** permet de revenir aux deux accès ; le mot de passe saisi est effacé lors de ce changement.

L’inscription reste disponible dans l’espace étudiant. L’espace enseignant utilise un compte déjà activé avec ce rôle ; choisir une carte ne transforme pas un étudiant en enseignant. Le serveur vérifie le rôle demandé avant de créer la session authentifiée et refuse une incohérence avec le statut HTTP 403. Le champ `role` est facultatif pour les anciens clients API ; Angular le renseigne toujours.

Une session déjà connectée est restaurée vers son espace habituel. La déconnexion ramène au choix des profils. Pour voir le nouvel accueil après une mise à jour, redémarrer le backend, actualiser Angular et se déconnecter si une session est encore active.

## Navigation

- Étudiant : `#practice`, `#history`, `#progress`, `#school` et `#guide`.
- Enseignant : `#school` et `#guide` ; les autres espaces reviennent au tableau de bord.
- Un rapport ouvert utilise `#report`. Après rechargement, on le retrouve depuis **Mes sessions** ; son identifiant n’est pas encodé dans l’URL.
- Précédent/suivant du navigateur et rechargement conservent l’espace demandé. Après un changement d’espace, le focus revient au contenu principal.
- Le bouton **Se déconnecter** apparaît en haut à droite dans l’en-tête, qui reste visible pendant le défilement. Le menu latéral peut défiler dans les fenêtres basses et conserve également son accès à la déconnexion.
- Sur mobile, le menu latéral se ferme avec Échap et retient le focus au clavier pendant son ouverture.

## Entraînement et retours

Le catalogue se filtre par langue et type d’exercice. Le studio sépare la consigne, le microphone, le consentement et les actions de sauvegarde/analyse. Un enregistrement en cours bloque le changement d’espace. Une confirmation permet de conserver ou d’abandonner l’audio local avant de changer d’exercice ou de se déconnecter. Les sessions et rapports déjà sauvegardés sont conservés.

Les sessions se filtrent par langue et état d’analyse. Les indicateurs affichés proviennent des 100 sessions récentes renvoyées par l’API. Les rapports partagent la même présentation dans les espaces étudiant et enseignant. Les courbes gardent leur tableau de données et leurs points accessibles au clavier.

Les états de chargement, d’absence de données et d’échec sont distincts. Les lectures en échec peuvent être relancées. Quitter une classe, retirer un étudiant et retirer une affectation demandent une confirmation.

Les tableaux et listes de classes défilent à l’intérieur de leur conteneur sur petit écran. Les animations respectent `prefers-reduced-motion`.

## Vérifications navigateur

Avec Spring Boot en `AI_MODE=demo`, Angular démarré, Python Playwright et Chromium installés :

```sh
python3 frontend/e2e/accounts_smoke.py
python3 frontend/e2e/analysis_smoke.py
python3 frontend/e2e/ui_ux_smoke.py
```

Les tests des classes et des accès par profil utilisent un compte enseignant déjà créé dans une base de test dédiée :

```sh
TEACHER_EMAIL=enseignant@example.com TEACHER_PASSWORD='mot-de-passe-de-test' python3 frontend/e2e/school_smoke.py
TEACHER_EMAIL=enseignant@example.com TEACHER_PASSWORD='mot-de-passe-de-test' python3 frontend/e2e/auth_roles_smoke.py
```

Voir [le guide des classes](classes-and-progress.md) pour attribuer ce rôle. Ces tests créent des comptes et des classes de test ; le microphone est simulé. Les variables `APP_URL` et `CHROMIUM_PATH` permettent d’adapter les chemins. `ARTIFACT_DIR` active les captures dans le test UI/UX. `AXE_PATH` peut désigner une copie locale d’axe-core pour vérifier les règles WCAG 2 A/AA et 2.1 AA sur les écrans capturés ; ce contrôle automatisé ne constitue pas un audit complet d’accessibilité.

Le test UI/UX vérifie notamment les filtres, le retour navigateur, le menu mobile au clavier, la reprise après erreur réseau, la protection de l’audio et la libération du microphone. Les largeurs de catalogue vérifiées sont 320, 390, 768 et 1440 pixels. Les autres tests couvrent l’historique persistant, l’isolation des comptes, les rapports, les classes et les courbes.

Le test des profils vérifie les deux connexions, les refus de rôle incorrect, l’absence de session après un refus, le retour au choix, le clavier, le mobile et la restauration de session.

La configuration IA reste inchangée. Le mode démonstration reste explicitement signalé et ses données ne décrivent pas la voix enregistrée.
