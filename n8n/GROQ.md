# Utiliser Groq avec Language Speaking Coach

Le fichier **`speaking-coach.groq.workflow.json`** est une variante du workflow partagé, prête à importer dans n8n. Il utilise Groq pour la transcription et les conseils, avec le même contrat JSON que Spring Boot. Les horodatages des mots, les contrôles de réponse et le contexte de progression avec consentement sont conservés.

## Modèles et API

| Étape | Modèle configuré | Endpoint |
|---|---|---|
| Transcription français/anglais | `whisper-large-v3` | `https://api.groq.com/openai/v1/audio/transcriptions` |
| Corrections et conseils | `llama-3.3-70b-versatile` | `https://api.groq.com/openai/v1/chat/completions` |

La transcription demande `verbose_json` et les horodatages `word` et `segment`. Le coaching utilise `response_format: {"type":"json_object"}` et une limite de 1 000 tokens de réponse (`max_completion_tokens`).

Ces paramètres figurent dans les types du [SDK officiel Groq pour la transcription](https://github.com/groq/groq-python/blob/main/src/groq/types/audio/transcription_create_params.py) et [pour le coaching](https://github.com/groq/groq-python/blob/main/src/groq/types/chat/completion_create_params.py). Ils doivent également être disponibles dans votre compte. Les modèles et les quotas peuvent évoluer ; l’offre gratuite applicable doit être vérifiée dans votre console Groq. Cette intégration ne crée pas de compte fournisseur et ne configure aucun abonnement.

## Installation sur votre PC Windows

### 1. Récupérer la version

Depuis le dépôt local :

```powershell
git fetch origin
git switch feat/accounts-persistence
git merge --ff-only origin/feat/accounts-persistence
```

### 2. Démarrer n8n

Avec Docker Desktop lancé, depuis la racine du dépôt :

```powershell
cd n8n
docker compose up -d
cd ..
```

Ouvrir **http://localhost:5678**. Créer le compte propriétaire n8n si nécessaire, puis importer **`n8n/speaking-coach.groq.workflow.json`** avec *Import from file*. Le workflow importé est inactif et ne contient aucune clé.

Son webhook porte le chemin **`speaking-coach-groq`**, distinct du workflow OpenAI. La variante Groq peut donc être configurée sans remplacer le workflow existant.

### 3. Enregistrer les deux credentials

Créer une clé depuis [la console Groq](https://console.groq.com/keys), puis configurer dans n8n :

| Credential n8n | Nom de l’en-tête | Valeur | Nœuds à configurer |
|---|---|---|---|
| Header Auth — Groq | `Authorization` | `Bearer VOTRE_CLE_GROQ` | **Transcribe audio** et **Generate coaching** |
| Header Auth — Application | `X-Coach-Token` | Un secret partagé choisi pour votre application | **Speaking Coach Webhook** |

La clé Groq autorise n8n à appeler Groq. Le secret `X-Coach-Token` autorise Spring Boot à appeler n8n : ce sont deux valeurs différentes. Une credential webhook existante peut être réutilisée si vous connaissez déjà son secret.

Les clés restent dans les credentials n8n. Les saisir directement dans cette interface, sans les mettre dans Angular, le JSON exporté, Git ou le chat.

### 4. Activer le workflow et lancer Spring Boot

Publier/activer le workflow Groq configuré et utiliser son URL **Production**. Localement :

```text
http://localhost:5678/webhook/speaking-coach-groq
```

Arrêter l’ancien backend avec Ctrl+C. Depuis la racine du dépôt, dans PowerShell :

```powershell
.\n8n\scripts\start-backend-n8n.ps1 -WebhookUrl "http://localhost:5678/webhook/speaking-coach-groq"
```

Le lanceur demande le secret **X-Coach-Token** avec saisie masquée si celui-ci n’est pas déjà configuré. La clé Groq reste dans n8n. L’application utilise toujours **`AI_MODE=n8n`**, car Groq est appelé par le workflow.

### 5. Faire le premier essai

Laisser Angular démarré sur **http://localhost:4200**, actualiser la page et se connecter comme étudiant.

1. Choisir un exercice français et créer **un nouvel enregistrement** de quelques secondes avec une phrase connue.
2. Autoriser l’envoi audio. Le partage du résumé de progression reste facultatif.
3. Cliquer sur **Transcrire et analyser**, puis comparer la transcription avec la phrase prononcée.
4. Refaire le test en anglais. Les essais sur trois minutes et la mesure du délai restent à effectuer.

Un rapport déjà terminé est réutilisé par le serveur : créer une nouvelle session pour essayer Groq après une session de démonstration. Le nouveau résultat passe par n8n et porte la source `N8N`.

Pour un fichier de voix existant, avec le backend configuré ci-dessus :

```powershell
python n8n/scripts/test_live_analysis.py --audio "C:\audios\francais.wav" --email "etudiant-test@example.com" --language fr --consent
```

Ajouter `--history-consent` pour autoriser aussi le résumé chiffré de progression. Le mot de passe est demandé avec saisie masquée. Ce script ne relance pas automatiquement une analyse après un échec.

## Erreurs fréquentes

| Symptôme | Vérification |
|---|---|
| Le mode découverte est encore affiché | Redémarrer Spring Boot avec le lanceur n8n, puis actualiser Angular. |
| Webhook introuvable | Vérifier la publication du workflow et le chemin `speaking-coach-groq` dans l’URL Production. |
| Accès refusé par le webhook | Vérifier la credential `X-Coach-Token` et le secret utilisé par Spring Boot. |
| Échec dans **Transcribe audio** ou **Generate coaching** | Vérifier la clé Groq, le modèle disponible et le quota de votre compte dans n8n. |
| La réponse ne contient pas de mots horodatés | Garder `verbose_json` et les paramètres `word` et `segment` dans **Transcribe audio**. |
| Score de prononciation absent sur un exercice libre | Une confiance de reconnaissance peut manquer ; l’application affiche alors une valeur indisponible. |

Les réponses fournisseur non conformes ou les quotas épuisés provoquent une erreur visible ; le workflow ne les remplace pas par des données démo.

## Vérifications techniques et limites

```sh
python n8n/scripts/build_groq_workflow.py --check
python -m unittest discover -s n8n/tests -p 'test_*.py' -v
node n8n/tests/test_history_context.mjs groq
python n8n/tests/integration_workflow.py --provider groq
```

Le workflow Groq est généré depuis le workflow partagé. Après modification de celui-ci, régénérer l’export avec `python n8n/scripts/build_groq_workflow.py` pour conserver les mêmes validations et règles de confidentialité.

Les tests utilisent des services Groq simulés dans un véritable moteur n8n sur un réseau Docker isolé. Ils contrôlent les chemins API, modèles, formats, horodatages, JSON de coaching, contexte historique, authentification et erreurs. Ils n’évaluent pas une reconnaissance vocale réelle ni la qualité du modèle.

Lors de la préparation, aucune clé Groq n’était disponible dans cet environnement et l’accès HTTPS à `api.groq.com` a été refusé par le proxy cloud (CONNECT 403). L’essai réel, les quotas du compte, la qualité français/anglais et le délai pour trois minutes d’audio restent à vérifier depuis votre installation configurée. Voir aussi [le protocole de validation](VALIDATION.md).
