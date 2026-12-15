# Connecter le workflow n8n Cloud oral-coach

Ce connecteur utilise le contrat fourni par le workflow déjà testé sur `https://yayoub.app.n8n.cloud/webhook/oral-coach`.
Le workflow doit être publié. L’application utilise `/webhook/`, sans écoute manuelle et sans n8n/Docker local.

## Windows : première utilisation

Depuis la racine du dépôt, dans PowerShell, après avoir arrêté l’ancien backend avec Ctrl+C :

```powershell
.\n8n\scripts\start-backend-n8n.ps1 -Workflow oral-coach -WebhookUrl "https://yayoub.app.n8n.cloud/webhook/oral-coach"
```

Le lanceur sélectionne un **JDK 21** : `JAVA_HOME` valide, Java présent dans `PATH`, puis installations courantes sous `Program Files` (Java, Adoptium, Microsoft, etc.). Il vérifie que Maven utilise réellement Java 21 avant de lancer le backend. Les changements de `JAVA_HOME` et `PATH` restent limités au processus du lancement et sont restaurés à l’arrêt.

Si votre JDK est dans un autre dossier, indiquez sa racine **sans `bin`**. Par exemple, adaptez ce chemin au dossier installé sur votre PC :

```powershell
.\n8n\scripts\start-backend-n8n.ps1 -Workflow oral-coach -WebhookUrl "https://yayoub.app.n8n.cloud/webhook/oral-coach" -JavaHome "C:\Program Files\Java\jdk-21.0.12.1"
```

L’erreur `release version 21 not supported` signifie que Maven utilise un compilateur plus ancien. Une installation Java 21 sur le disque ne suffit pas si le terminal utilise encore Java 17. Ne baissez pas la version Java du projet pour contourner ce problème.

Le script active `AI_MODE=n8n` et `N8N_WORKFLOW=oral-coach` pour ce processus seulement. Il ne demande aucun secret et n’envoie ni `X-Coach-Token` ni `Authorization`.
Il ignore un ancien `N8N_WEBHOOK_TOKEN` et restaure les variables du terminal à l’arrêt.
Dans un deuxième terminal, depuis `frontend`, lancer `npm ci` après la mise à jour des dépendances, puis `npm start`.
Ouvrir http://localhost:4200 et créer un **nouvel enregistrement** : les anciens rapports, y compris les démonstrations, sont conservés et réutilisés.

Sans le script, depuis `backend` dans PowerShell :

```powershell
# Exemple : adapter le dossier à votre installation.
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.12.1'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
mvn -version
# Vérifier que Maven affiche Java version: 21.
$env:AI_MODE = 'n8n'
$env:N8N_WORKFLOW = 'oral-coach'
$env:N8N_WEBHOOK_URL = 'https://yayoub.app.n8n.cloud/webhook/oral-coach'
mvn spring-boot:run
```

Les variables équivalentes fonctionnent sous Linux. Le choix par défaut reste `N8N_WORKFLOW=standard`, qui conserve le contrat `metadata` des workflows précédents et exige leur secret `X-Coach-Token`.

## Test dans l’application

1. Se connecter comme étudiant, sélectionner une lecture en français et accepter l’enregistrement local.
2. Lire le texte affiché pendant 5 à 10 secondes, puis arrêter et réécouter.
3. Accepter l’envoi de l’audio et des données indiquées. L’historique dispose d’un consentement séparé, facultatif.
4. Cliquer sur **Transcrire et analyser**. La préparation de l’audio et la requête peuvent prendre plusieurs secondes.
5. Vérifier la transcription contre vos paroles, les scores, le bilan, les corrections et le prochain exercice.
6. Recharger puis retrouver le rapport dans **Mes sessions** et le résultat dans **Ma progression** (source réelle).

L’audio du navigateur est converti **localement** en WAV PCM mono 16 kHz / 16 bits, le format du test utilisateur, avant l’envoi. L’enregistrement original reste disponible pour réécoute et nouvel essai. Aucun faux horodatage n’est généré.

## Champs transmis

Le serveur détermine l’identité et la classe depuis la session authentifiée ; les valeurs envoyées par un client ne peuvent pas les remplacer.

| Champ multipart | Valeur |
|---|---|
| `audio` | Fichier audio ; le navigateur envoie `recording.wav` |
| `student_id` | Identifiant du compte connecté |
| `student_name` | Nom du compte connecté |
| `class_id` | Identifiant de classe, ou chaîne vide pour un entraînement personnel |
| `language` | `fr` ou `en` |
| `exercise_type` | `lecture`, `question` ou `presentation` |
| `reference_text` | Texte de lecture enregistré dans l’exercice, sinon chaîne vide |
| `level`, `instruction` | Niveau et consigne de l’exercice |
| `history` | Résumé numérique JSON facultatif, envoyé uniquement avec le consentement distinct |

Le workflow doit traiter `question`/`presentation` et l’absence de classe pour ces parcours ; l’essai réel initial de l’utilisateur portait sur une lecture. L’envoi de `history` ne prouve pas que le workflow l’exploite : il doit explicitement intégrer ce champ dans son prompt pour personnaliser selon les séances précédentes.
L’adresse e-mail, le mot de passe et les anciennes transcriptions ne sont pas transmis. L’audio, le nom et les identifiants de cette session sont envoyés au n8n Cloud de l’utilisateur et aux services qu’il a configurés, après consentement. L’application ne conserve pas le fichier audio côté serveur.

## Réponse et affichage

Le JSON doit être un objet avec `ok: true`, `transcript`, `scores`, `fluency_metrics`, `weak_words` et `feedback`, selon l’exemple fourni par l’utilisateur. Le contrat typé se trouve dans `OralCoachResult.java` ; une réponse de test est conservée dans `backend/src/test/resources/fixtures/oral-coach-response.json`.
Les erreurs HTTP, `ok: false`, une réponse malformée ou des scores hors de 0–100 entraînent une analyse en échec, réessayable, sans repli vers une démonstration.

Les valeurs d’origine, dont les décimales et `prosody: null`, sont sauvegardées dans `report.oralCoach` et affichées dans le rapport. Les champs communs des anciens rapports restent disponibles pour les courbes de progression : fluidité et prononciation y sont arrondies à l’entier, sans recalcul à partir de la transcription. Le débit, les pauses et les hésitations viennent du workflow.
Ce contrat ne fournit ni horodatages mot par mot, ni confiance de transcription, ni durée totale des silences. Ils restent absents (`words: []`, `confidence: null`, `metrics.pauseSeconds: null`), avec un libellé explicite. Une prosodie absente n’est jamais affichée à zéro.
La durée `speech_seconds` décrit le temps de parole mesuré par le fournisseur ; la durée de l’enregistrement de la session est conservée séparément.

## Vérification et limites

- Vérification du lanceur : `powershell -NoProfile -File .\n8n\tests\test_backend_launcher.ps1` depuis la racine du dépôt (ou `pwsh`). Elle utilise des installations Java et un Maven simulés, sans appeler le webhook, pour vérifier la sélection de Java 21, les erreurs de version et la restauration du terminal.
- Tests Java : vrai serveur HTTP local simulant le contrat n8n, multipart, absence d’identifiants secrets, identité serveur, réponses invalides, sauvegarde, cache, progression et consentement d’historique.
- Test navigateur `frontend/e2e/oral_coach_smoke.py` : enregistrement simulé, conversion WAV, rapport sauvegardé, rechargement et mobile ; nécessite un backend configuré oral-coach et un webhook local de test retournant la fixture.
- Le workflow n8n Cloud de production doit encore être vérifié depuis l’application avec une vraie voix. Les tests sur réponse simulée ne valident pas la qualité de reconnaissance du fournisseur.
- Le webhook n’a pas d’authentification : toute personne connaissant son URL peut le déclencher. Ne pas lui transmettre de clés destinées aux anciens workflows. Pour un déploiement public, protéger le webhook et adapter explicitement ce contrat.
