# Classes, espace enseignant et progression

## Tester localement

Récupérer la branche `feat/accounts-persistence`, puis arrêter les anciens serveurs avant de reconstruire. La migration Flyway V4 ajoute les classes et leurs affectations en conservant les utilisateurs, sessions et rapports existants. Ces anciennes sessions restent privées (`class_id` vide).

```sh
git pull origin feat/accounts-persistence
cd backend
mvn verify
mvn spring-boot:run
```

Dans un autre terminal : `cd frontend`, `npm ci`, puis `npm start`.

Pour créer des rapports d’exemple sans fournisseur, arrêter le backend puis, dans CMD depuis `backend` :

```cmd
set "AI_MODE=demo"
mvn spring-boot:run
```

### Attribuer le rôle enseignant

Créer d’abord un compte normal dans l’application. Le rôle enseignant doit être attribué par l’administrateur de la base ; aucun paramètre d’inscription ne permet d’obtenir ce rôle.

Pour la base H2 de développement par défaut, arrêter Spring Boot pour libérer le fichier de base. Dans CMD, depuis `backend`, remplacer l’adresse d’exemple par celle du compte existant :

```cmd
java -cp "%USERPROFILE%\.m2\repository\com\h2database\h2\2.3.232\h2-2.3.232.jar" org.h2.tools.Shell -url "jdbc:h2:file:./data/coach" -user sa -password "" -sql "UPDATE app_user SET role='TEACHER' WHERE email='enseignant@example.com'"
```

Le résultat attendu est `Update count: 1`. Zéro signifie que le compte n’existe pas dans cette base ou que l’adresse ne correspond pas. Cette commande est prévue pour les paramètres H2 par défaut ; adapter le chemin Maven, l’URL et les identifiants si vous les avez changés. La base PostgreSQL se gère avec son outil d’administration habituel, en utilisant la même instruction SQL.

Redémarrer Spring Boot et se reconnecter. Le tableau de bord enseignant apparaît. Pour tester enseignant et étudiant simultanément, utiliser deux navigateurs ou une fenêtre privée : deux onglets ordinaires partagent le même cookie de connexion. Aucun mot de passe par défaut ni endpoint de promotion n’est ajouté.

### Parcours enseignant

1. Créer une classe et communiquer son code d’invitation aux étudiants autorisés.
2. Affecter un exercice du catalogue ou créer un exercice propre à cette classe. Une lecture doit contenir un texte de référence.
3. Consulter les étudiants inscrits, les sessions partagées et les moyennes de la classe.
4. Filtrer les rapports par langue et source. Les analyses réelles sont sélectionnées par défaut ; sélectionner **Démonstration** pour voir les rapports démo.
5. Ouvrir le détail d’un étudiant pour sa courbe et ses rapports : transcription, corrections, conseils et scores.
6. Retirer un étudiant ou un exercice lorsque nécessaire. Retirer un exercice ne supprime pas les sessions déjà réalisées. Retirer un étudiant révoque l’accès enseignant à ses rapports dans cette classe, sans effacer son historique personnel.

Un retrait n’est pas un bannissement : une personne possédant toujours le code peut rejoindre à nouveau la classe. Après réinscription, seuls les nouveaux résultats de classe sont accessibles à l’enseignant.

### Parcours étudiant

1. Rejoindre une classe avec le code reçu de son enseignant.
2. Choisir un exercice dans la section de cette classe. Le bandeau indique explicitement le partage des résultats avec son enseignant.
3. Enregistrer, sauvegarder et analyser la session. La simple sauvegarde, sans analyse terminée, n’ajoute pas de point à la courbe.
4. Consulter **Ma progression**, sélectionner la langue et la source. Les points sont classés chronologiquement ; la fluidité et la prononciation estimée sont affichées sur une échelle fixe de 0 à 100. Les points sont consultables au clavier et à la souris, avec un tableau accessible.
5. Quitter une classe pour révoquer l’accès de l’enseignant, en conservant les sessions et rapports dans son historique personnel.

Un exercice choisi dans le catalogue général est un entraînement personnel : il n’est pas partagé automatiquement avec une classe. Un exercice créé pour une classe ne peut pas être enregistré comme exercice public ou par un étudiant non inscrit.

## Calculs et périmètre

- Seuls les rapports `COMPLETED` sont pris en compte. Les sessions non analysées, en cours ou échouées n’ont pas de score de remplacement.
- Sources `N8N` et `DEMO` strictement séparées. Aucun mélange entre résultats réels et données fixes de démonstration.
- Les filtres de langue portent sur la langue de l’exercice : `all`, `fr` ou `en`.
- La fluidité moyenne est la moyenne arithmétique des scores des rapports filtrés ; la prononciation moyenne ignore les scores indisponibles. Si aucun score n’existe, la valeur reste vide et l’interface affiche `—`.
- L’évolution individuelle est la différence entre dernier et premier score de fluidité, en points. Elle reste indisponible avec moins de deux rapports. Aucune variation de classe n’est calculée en comparant des étudiants différents dans l’interface.
- Les courbes reposent sur les dates réelles, sans points inventés entre deux sessions. La ligne de prononciation est interrompue lorsque cette estimation manque.
- Les requêtes portent sur les **1 000 dernières sessions** du périmètre, puis appliquent les filtres. Le tableau enseignant affiche le nombre de sessions partagées toutes sources/langues dans cette fenêtre ; le nombre de rapports et les moyennes respectent les filtres. Ce plafond est affiché dans l’interface.
- Les résultats personnels peuvent inclure les exercices personnels et ceux de toutes les classes. Les résultats enseignants portent uniquement sur les sessions explicitement affectées à leur classe, depuis l’inscription actuelle de chaque étudiant.
- Les statistiques ne sont pas des évaluations officielles. Leur évolution peut dépendre du niveau et du type d’exercice.

## API et droits

Toutes les mutations exigent une session authentifiée et un jeton CSRF. Les listes et détails sont limités au rôle et au propriétaire appropriés. Les ressources hors périmètre renvoient 404.

| Méthode / chemin | Accès et comportement |
|---|---|
| `GET /api/teacher/classes` | Enseignant : ses classes et leurs codes |
| `POST /api/teacher/classes` | Enseignant : `{name}` |
| `GET /api/teacher/classes/{id}?source=N8N&language=all` | Propriétaire : membres, exercices, moyennes |
| `POST /api/teacher/classes/{id}/assignments` | Propriétaire : `{exerciseId}`, catalogue public ou exercice créé par cet enseignant |
| `DELETE /api/teacher/classes/{id}/assignments/{exerciseId}` | Propriétaire : retire l’affectation |
| `POST /api/teacher/classes/{id}/exercises` | Propriétaire : `{language,type,level,title,instruction,referenceText}` ; crée et affecte dans une transaction |
| `DELETE /api/teacher/classes/{id}/students/{studentId}` | Propriétaire : retire une inscription |
| `GET /api/teacher/classes/{id}/students/{studentId}?source=N8N&language=all` | Propriétaire : progression des sessions de classe de cet étudiant inscrit |
| `GET /api/teacher/classes/{id}/students/{studentId}/reports/{sessionId}` | Propriétaire : rapport partagé dans cette classe, membre toujours inscrit |
| `GET /api/classes` | Étudiant : ses classes et exercices, sans code d’invitation ni liste d’autres étudiants |
| `POST /api/classes/join` | Étudiant : `{code}` ; rejoindre deux fois est sans effet supplémentaire |
| `DELETE /api/classes/{id}/membership` | Étudiant : quitte cette classe |
| `GET /api/progress?source=N8N&language=all` | Étudiant : sa progression uniquement |
| `POST /api/sessions` | Étudiant : `{exerciseId,duration,consent:true,classId?}` ; `classId` exige inscription et affectation |

## Vérifications

- 36 tests Java : les 27 tests précédents, 8 tests de classe/progression et un test de mise à niveau d’une base V3 existante vers V4. Ils couvrent les droits interenseignants, l’authentification/CSRF, les invitations, l’affectation, la confidentialité des exercices personnalisés, le partage limité aux sessions de classe, la sortie/réinscription et la séparation des sources/langues.
- Compilation Angular réussie. Les parcours Chromium comptes, analyse démo et classes ont été exécutés avec succès ; les vues enseignant et étudiant ont été vérifiées sur une largeur mobile de 390 pixels.
- Test navigateur de classe : `frontend/e2e/school_smoke.py`, à exécuter avec un backend `AI_MODE=demo`, Angular et une base de test dédiée. Définir `TEACHER_EMAIL` et `TEACHER_PASSWORD` pour un compte enseignant existant ; `APP_URL` et `CHROMIUM_PATH` sont facultatifs. Le test crée une classe et un étudiant temporaire, enregistre deux sessions avec microphone simulé, puis quitte la classe.
- Les identifiants de test ne doivent pas être ceux d’un environnement de production. Le test utilise les vrais endpoints de l’application ; il ne simule que le microphone et le contenu de l’analyse en mode démo.
