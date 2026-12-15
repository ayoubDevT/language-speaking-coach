# Transcription et coaching n8n

**Nouveau workflow n8n Cloud oral-coach :** [configuration du connecteur sans authentification et rapport structuré](ORAL_COACH.md). Ce contrat utilise `N8N_WORKFLOW=oral-coach` ; les instructions ci-dessous concernent le contrat standard.

## Variante Groq

Pour utiliser Groq avec Whisper et un modèle de coaching, importer **speaking-coach.groq.workflow.json** et suivre [le guide Groq Windows](GROQ.md). Son webhook `speaking-coach-groq` est distinct du workflow OpenAI décrit ci-dessous. Les credentials sont configurés dans n8n ; le backend reste en mode `n8n`.

## Tester tout de suite sans fournisseur

Le mode démo utilise une réponse fixe. Il ne transcrit **pas** votre voix et ne fait aucun appel externe.

Dans **CMD Windows**, depuis `backend`, arrêter le backend actuel (Ctrl+C) puis :

```cmd
set "AI_MODE=demo"
mvn spring-boot:run
```

Laisser Angular démarré, recharger la page, se connecter, choisir un exercice, s’enregistrer et cliquer sur **Afficher un rapport de démonstration**. Le rapport, ses mots horodatés et ses indicateurs sont sauvegardés et consultables dans l’historique. Le bandeau signale toujours que les données sont fictives.

PowerShell : `$env:AI_MODE="demo"`. Bash : `AI_MODE=demo mvn spring-boot:run`.

## Démarrer n8n en local

Installer Docker Desktop, puis depuis `n8n` :

```sh
docker compose up -d
```

Ouvrir `http://localhost:5678` et créer le compte propriétaire local. Le volume `n8n_data` conserve les workflows et les identifiants chiffrés. L’image n8n **2.47.7** est fixée par digest. Docker et l’import du workflow ont été exécutés ; le service local a répondu HTTP 200 sur `/healthz/readiness`. `docker compose ps` affiche son état de santé. Le nommage et les sauvegardes du volume doivent être conservés lors des mises à jour.

Importer **speaking-coach.workflow.json** depuis l’interface n8n (Import from file). Alternative CLI avec le fichier monté par Compose : `docker compose exec -T n8n n8n import:workflow --input=/opt/coach/speaking-coach.workflow.json`. Ne pas réimporter sans vérifier les workflows existants : les credentials doivent être sélectionnés sur la version effectivement activée. Le workflow est volontairement inactif et ne contient aucun identifiant fournisseur.

Configurer les credentials dans n8n :

1. Une credential **Header Auth** avec le nom d’en-tête `X-Coach-Token` et une valeur secrète aléatoire. La sélectionner dans **Speaking Coach Webhook**. Utiliser la même valeur comme `N8N_WEBHOOK_TOKEN` côté Spring Boot.
2. Une credential **Header Auth** avec l’en-tête `Authorization` et la valeur `Bearer <votre clé OpenAI>`. La sélectionner dans **Transcribe audio** et **Generate coaching**. Ne jamais mettre la clé dans le JSON du workflow, Git ou Angular.
3. Vérifier que le compte fournisseur permet `whisper-1` et `gpt-4o-mini` et dispose du quota nécessaire. Ces appels peuvent être payants.
4. Activer/publier le workflow dans n8n. Copier son URL **Production**, pas l’URL de test. Localement, elle est généralement `http://localhost:5678/webhook/speaking-coach`.

Le workflow reçoit le binaire `audio`, appelle Whisper pour le texte et les mots horodatés, puis le modèle de langage pour les corrections et conseils. Il renvoie un seul objet JSON via **Return report**. Les nœuds Code valident leur entrée et la sortie du modèle ; un échec provoque une erreur, sans réponse de démonstration de secours.

## Activer la vraie analyse

Configurer les variables dans le terminal de lancement Spring Boot ou dans votre outil d’exécution sécurisé :

| Variable | Valeur |
|---|---|
| `AI_MODE` | `n8n` |
| `N8N_WEBHOOK_URL` | URL Production du webhook |
| `N8N_WEBHOOK_TOKEN` | Secret partagé avec la credential X-Coach-Token |

Ne pas saisir de clés dans le chat ni les commiter. Les fichiers `.env` ne sont pas chargés automatiquement par Spring Boot. Les credentials OpenAI restent dans n8n, pas dans Spring Boot.

En local, Spring Boot tournant sur votre machine peut joindre n8n exposé sur localhost. Si Spring Boot est aussi conteneurisé, utiliser le nom de service approprié via un endpoint HTTPS ou une terminaison TLS interne ; `localhost` désigne alors le conteneur lui-même. Le client refuse HTTP hors loopback et ne suit pas les redirections, afin de ne pas transférer le secret à un autre hôte.

Redémarrer Spring Boot, recharger Angular et créer **une nouvelle session** : un rapport déjà terminé est réutilisé, y compris un rapport démo. Cocher le consentement distinct d’envoi à n8n avant **Transcrire et analyser**.

L’application ne conserve pas le fichier audio ; le multipart temporaire du serveur est supprimé par le conteneur servlet à la fin de la requête. Le texte, les scores et les conseils sont conservés dans la base SQL. Les exécutions n8n ne sont pas conservées par défaut dans ce workflow et le compose fourni. Vérifier aussi les journaux, le stockage binaire et la politique de rétention du fournisseur avant utilisation avec des données réelles.

## Lancer Spring Boot avec le vrai webhook (Windows)

Après configuration des deux credentials et activation du workflow, arrêter le backend déjà démarré puis, dans PowerShell depuis la racine du dépôt :

```powershell
.\n8n\scripts\start-backend-n8n.ps1
```

Le script vérifie que n8n est disponible et demande **le même secret X-Coach-Token** que celui configuré dans n8n, avec saisie masquée. Il définit le mode `n8n` uniquement pendant l’exécution du backend. La clé OpenAI n’est ni demandée ni stockée par ce script. Il nécessite Java 21 et Maven dans le PATH. Le lanceur PowerShell doit être validé sur votre Windows ; cette machine de développement ne dispose pas de PowerShell.

Pour une URL HTTPS distante : `./n8n/scripts/start-backend-n8n.ps1 -WebhookUrl "https://votre-instance/webhook/speaking-coach"`.

Le protocole de test de **vrais fichiers de voix**, les commandes Windows et les limitations de performance sont décrits dans **[VALIDATION.md](VALIDATION.md)**.

## Contrat du webhook

Requête serveur multipart :

- `audio` : fichier WebM, Ogg, WAV ou MP4 audio, au plus 20 000 000 octets ; le fournisseur doit pouvoir le décoder.
- `metadata` : JSON `{language, exerciseType, level, instruction, referenceText, history?}`. Le contexte `history` est un résumé chiffré facultatif de cinq rapports réels comparables au maximum ; il exige `historyConsent=true` dans la demande à Spring Boot. Voir [la sélection et les consentements](../docs/coaching-history.md). Aucun champ d’identité utilisateur n’est transmis ; le résumé exclut aussi les anciens textes et les identifiants de classes.
- En-tête `X-Coach-Token` : authentification partagée.

Réponse HTTP 200, JSON :

```json
{
  "duration": 3,
  "transcript": "Bonjour je pratique",
  "words": [
    {"text":"Bonjour","start":0,"end":0.5},
    {"text":"je","start":0.7,"end":1.2},
    {"text":"pratique","start":1.5,"end":2.5}
  ],
  "confidence": 0.85,
  "corrections": ["Exemple de correction."],
  "advice": ["Exemple de conseil."]
}
```

`duration` est la durée décodée par le fournisseur, comprise entre 0 et 180 secondes, et non une durée déclarée par le navigateur. Les mots doivent être non vides, ordonnés, sans chevauchement et compris dans la durée. `confidence` est nullable ; si présente, elle est comprise entre 0 et 1. Au maximum 3 000 mots, 30 000 caractères de transcription, 20 corrections et 20 conseils de 2 000 caractères. La réponse HTTP est limitée à 1 Mo.

La confiance dérivée de `avg_logprob` par le workflow est une **heuristique de reconnaissance non calibrée**. Pour une lecture, Spring Boot combine l’alignement de mots avec cette confiance (70 % / 30 % si disponible ; alignement seul sinon). Pour un exercice libre, il n’utilise que la confiance, et laisse le score indisponible si elle manque. Il ne s’agit pas d’une évaluation phonétique. Les mots à retravailler indiquent des mots attendus non retrouvés ; ils peuvent aussi résulter d’une erreur de transcription.

## Délais, erreurs et validation

- Délai total du connecteur : 110 secondes ; transcription n8n 80 s, génération de conseils 20 s. Le respect réel de moins de deux minutes pour trois minutes d’audio reste à mesurer avec votre fournisseur et votre réseau.
- Quatre analyses simultanées par instance ; une seule analyse active par session. Une analyse bloquée après redémarrage peut être reprise après trois minutes.
- Pas de nouvelle facturation automatique après erreur. L’utilisateur décide de réessayer ; un résultat terminé est réutilisé. Une coupure réseau pendant un appel peut toutefois avoir été facturée par le fournisseur.
- Statuts SQL : `NOT_STARTED`, `PROCESSING`, `COMPLETED`, `FAILED`.
- API : `POST /api/sessions/{id}/analysis`, multipart `audio` et `consent=true` ; `GET /api/sessions/{id}/analysis` ; `GET /api/analysis/config`.
- Accès étudiant, propriétaire de la session, et CSRF obligatoires sur POST. Erreurs : 400 consentement/audio invalide, 413 taille, 415 format, 409 analyse active, 429 capacité, 502 réponse invalide/fournisseur indisponible, 503 configuration désactivée, 504 délai dépassé. Aucun détail secret du fournisseur n’est renvoyé.

Validation réalisée : tests Java de l’API, du connecteur avec serveur HTTP simulé et des calculs ; parcours Chromium avec microphone simulé en mode démo. L’import dans n8n et l’exécution complète avec un fournisseur simulé sont validés. Les appels OpenAI et la qualité d’une vraie transcription restent à valider avec vos credentials ; aucun succès de test simulé ne constitue une preuve de reconnaissance vocale réelle. Voir [VALIDATION.md](VALIDATION.md).
