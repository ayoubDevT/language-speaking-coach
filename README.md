# Language Speaking Coach

Application web d’entraînement oral en français et anglais : **Spring Boot / Java 21 et Angular 21**.

## Fonctionnalités disponibles

- Interface responsive avec espaces distincts, filtres, studio d’enregistrement et navigation au clavier. Voir [Interface et parcours](docs/ui-ux.md).

- Six exercices bilingues publics, stockés en SQL et initialisés par migrations Flyway.
- Classes avec codes d’invitation, exercices affectés et création d’exercices privés par enseignant.
- Tableau de bord de classe, détail par étudiant et consultation des rapports partagés.
- Courbes de progression individuelles avec filtres langue/source et tableau accessible.
- Accueil avec choix étudiant/enseignant, formulaires de connexion dédiés, inscription étudiant, profil courant et déconnexion.
- Mots de passe BCrypt ; session serveur avec cookie HttpOnly, SameSite=Lax, expiration après 30 minutes d’inactivité ; CSRF sur les mutations.
- Enregistrement local avec consentement, chronomètre, limite de 180 secondes, réécoute et suppression locale.
- Sauvegarde de la durée, de l’exercice, de la date et du consentement d’une session ; liste des 100 dernières sessions de l’étudiant connecté. L’identifiant étudiant est déterminé par le serveur.
- API de fluidité calculant débit, pauses et hésitations depuis une transcription horodatée fournie.
- Rapports persistants avec transcription, mots horodatés, conseils et estimation de prononciation, avec provenance DEMO/N8N explicite.
- Conseils n8n contextualisés par cinq résultats réels comparables au maximum, avec consentement facultatif distinct. Voir [Conseils et historique](docs/coaching-history.md).

**Transcription et rapports :** intégration n8n, mots horodatés, indicateurs de fluidité, estimation de prononciation et conseils. Les rapports sont sauvegardés et consultables dans l’historique. L’audio est envoyé uniquement après consentement explicite en mode `n8n` et n’est pas conservé par l’application. En mode `demo`, la réponse est fixe et ne décrit pas l’audio enregistré.

L’analyse est désactivée par défaut (`AI_MODE=disabled`). Pour tester sans fournisseur, lancer Spring Boot avec `AI_MODE=demo`. Pour une vraie transcription, configurer `AI_MODE=n8n`, le webhook et son secret. Voir **[n8n/README.md](n8n/README.md)** : commandes Windows, Docker Compose, workflow importable, credentials et contrat JSON.

Les classes, le tableau de bord enseignant et les courbes de progression sont désormais disponibles. Voir **[Classes et progression](docs/classes-and-progress.md)** pour tester les deux rôles, attribuer le rôle enseignant localement et comprendre le partage des résultats. Le connecteur, le parcours démo et l’exécution du workflow dans n8n 2.47.7 avec fournisseurs simulés sont validés. Les scripts de lancement et de test de vrais fichiers sont dans [n8n/VALIDATION.md](n8n/VALIDATION.md). La reconnaissance réelle OpenAI et son délai restent à vérifier après configuration de vos credentials.

Le **nouveau workflow n8n Cloud oral-coach** dispose d’un connecteur dédié sans authentification, avec scores et conseils structurés : [configuration et test Windows](n8n/ORAL_COACH.md). Choisir explicitement `N8N_WORKFLOW=oral-coach` avec `AI_MODE=n8n` ; les workflows précédents gardent leur contrat et leur secret.

Le fournisseur **Groq** dispose aussi d’un workflow n8n prêt à importer : [installation et premier essai Windows](n8n/GROQ.md). La variante conserve les horodatages et le contexte de progression. Les validations utilisent des réponses IA simulées ; un essai réel nécessite votre clé et le quota de votre compte.

## Démarrage

Prérequis : JDK 21 (avec `javac`), Maven 3.9+, Node.js 22.12+ ou 24, npm.

```sh
cd backend
mvn verify
mvn spring-boot:run
```

Dans un autre terminal :

```sh
cd frontend
npm ci
npm start
```

Angular utilise le port 4200 et transmet `/api` à Spring Boot sur le port 8080. Le microphone nécessite HTTPS ou localhost. Les services doivent être redémarrés après restauration d’un environnement.

## Base SQL et configuration

Par défaut : H2 persistante dans `backend/data/coach.mv.db`, chemin relatif au répertoire de lancement du backend. Ce dossier est ignoré par Git. Les tests utilisent une base H2 en mémoire indépendante. Flyway crée le schéma et les six exercices une seule fois ; ne pas modifier une migration déjà appliquée, en ajouter une nouvelle.

| Variable | Valeur par défaut / usage |
|---|---|
| `DB_URL` | `jdbc:h2:file:./data/coach` ; PostgreSQL possible via `jdbc:postgresql://hote:5432/coach` |
| `DB_USERNAME` | `sa` en développement H2 |
| `DB_PASSWORD` | Vide pour H2 local ; à définir hors dépôt pour PostgreSQL |
| `SESSION_COOKIE_SECURE` | `false` en local HTTP ; `true` derrière HTTPS |

Le pilote PostgreSQL et le module Flyway correspondant sont inclus. La validation de cette étape porte sur H2 ; PostgreSQL doit être vérifié avec la base cible avant déploiement. En production, utiliser la même origine via un reverse proxy HTTPS et une base avec identifiants dédiés. Les sessions d’authentification sont en mémoire : redémarrer le serveur déconnecte les utilisateurs, mais conserve les comptes et les sessions d’exercice.

### Comptes enseignants

L’inscription publique crée uniquement des étudiants ; envoyer `role: "TEACHER"` ne permet pas d’obtenir ce rôle. Pour attribuer le rôle à une personne autorisée, un administrateur de la base peut modifier son compte existant :

```sql
UPDATE app_user SET role = 'TEACHER' WHERE email = 'enseignant@example.com';
```

À l’accueil, choisir **Se connecter comme enseignant**, puis se connecter avec le compte activé. Le choix du profil ne modifie pas le rôle enregistré. Un enseignant dispose de son tableau de bord, de ses classes et des résultats explicitement partagés par leurs étudiants. Pour la commande H2 Windows complète, voir [le guide](docs/classes-and-progress.md#attribuer-le-rôle-enseignant). Aucun compte ou mot de passe par défaut n’est créé.

## API

| Méthode et chemin | Accès / résultat |
|---|---|
| `GET /api/health` | Public : état du serveur |
| `GET /api/exercises` | Public : catalogue SQL |
| `GET /api/auth/csrf` | Public : jeton CSRF, nom de l’en-tête et cookie de session |
| `POST /api/auth/register` | Public + CSRF : `{name,email,password}` ; 201, 400 ou 409 |
| `POST /api/auth/login` | Public + CSRF : `{email,password,role?}` ; `role` vaut `STUDENT` ou `TEACHER` ; 403 si le compte ne correspond pas, sinon profil et rotation du cookie/CSRF |
| `GET /api/auth/me` | Connecté : `{id,name,email,role}` |
| `POST /api/auth/logout` | CSRF : invalide la session, 204 |
| `POST /api/sessions` | Étudiant + CSRF : `{exerciseId,duration,consent:true}` ; 201 |
| `GET /api/sessions` | Étudiant : ses 100 dernières sessions |
| `GET /api/sessions/{id}` | Propriétaire uniquement ; sinon 404 |
| `GET /api/analysis/config` | Étudiant : mode actif (`disabled`, `demo`, `n8n`) |
| `POST /api/sessions/{id}/analysis` | Propriétaire + CSRF, multipart `audio`, `consent=true`, `historyConsent?` (défaut `false`) : rapport sauvegardé |
| `GET /api/sessions/{id}/analysis` | Propriétaire : état et rapport éventuel |
| `POST /api/fluency` | Connecté + CSRF : calcul depuis `{duration,words:[{text,start,end}]}` |

Conserver le cookie de session et envoyer le jeton CSRF dans l’en-tête indiqué par `/api/auth/csrf`. Après connexion ou déconnexion, récupérer un nouveau jeton. Le client Angular le fait automatiquement avant chaque mutation. Les mots de passe doivent avoir au moins 12 caractères et au plus 72 octets UTF-8.

## Vérifications

```sh
cd backend && mvn verify
cd ../frontend && npm run build
```

Vérifié également : après arrêt et redémarrage réel du backend, le même compte peut se reconnecter, sa session d’exercice est conservée et les six exercices ne sont pas dupliqués.

49 tests Java : calculs, migrations et unicité des comptes, API, hachage BCrypt, rôle imposé, vérification du profil choisi avant authentification, rotation de session, déconnexion, CSRF, isolation entre étudiants et validation des durées/consentements ; analyses, erreurs fournisseur, reprise après échec, isolation des rapports, multipart n8n et calcul des estimations ; classes, affectations, droits interenseignants, confidentialité des exercices, sortie de classe et progression filtrée ; contexte de coaching comparable, exclusion DEMO, accord distinct et compatibilité des rapports ; contrat oral-coach sans authentification, scores structurés, identité serveur et erreurs réessayables.

Test navigateur avec les deux serveurs démarrés, Python Playwright et Chromium installés :

```sh
python3 frontend/e2e/accounts_smoke.py
```

Ce test crée deux comptes de test uniques et une session dans la base active, avec microphone simulé. Il vérifie inscription, connexion, rechargement, enregistrement, sauvegarde, historique, déconnexion, isolation des comptes et affichage mobile. Utiliser une base de développement dédiée. `APP_URL` et `CHROMIUM_PATH` peuvent adapter l’URL et le navigateur.

Le parcours de rapport démo est vérifié avec :

```sh
# Backend démarré avec AI_MODE=demo et Angular démarré
python3 frontend/e2e/analysis_smoke.py
```

Ces tests utilisent un microphone simulé. Une vraie transcription et le délai de deux minutes doivent encore être mesurés avec n8n et le fournisseur configurés.

### Dans cette instance cloud

Les outils sont installés hors dépôt. Commande de validation Java avec proxy et certificats système :

```sh
cd /workspace/language-speaking-coach/backend
JAVA_HOME=/workspace/tools/jdk-21.0.9+10 /workspace/tools/apache-maven-3.9.11/bin/mvn -s /workspace/tools/maven-settings.xml -Djavax.net.ssl.trustStore=/etc/ssl/certs/java/cacerts -Dmaven.repo.local=/workspace/.m2/repository verify
```

Le brouillon d’environnement et sa publication ne sont pas modifiés par cette étape de développement.
