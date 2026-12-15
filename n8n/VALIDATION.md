# Validation du branchement IA

## Ce qui est disponible

- Image Docker officielle n8n **2.47.7**, fixée par digest dans `compose.yaml`.
- Import du workflow exécuté dans n8n, au-delà d’un contrôle de syntaxe JSON.
- Workflow exécuté avec succès dans le vrai moteur n8n sur un réseau Docker isolé, avec fournisseurs simulés : authentification, intégrité du WAV, paramètres Whisper répétés, coaching JSON et erreurs testés. Aucune transcription réelle n’a été effectuée par ce test.
- Instance locale démarrée et endpoint `/healthz/readiness` répondant HTTP 200.
- Script de vérification d’une analyse payante réelle : `scripts/test_live_analysis.py`.
- Lanceur PowerShell avec saisie masquée du secret webhook : `scripts/start-backend-n8n.ps1`.
- Tests Python refusant les faux positifs : mode DEMO, horodatages invalides, incohérence du débit et rapport non sauvegardé.

## Test réel à exécuter après configuration des credentials

Les identifiants OpenAI n’étaient pas présents dans la configuration ni dans les variables de cette machine lors de la préparation. Aucune clé existante n’a été remplacée, et aucun appel payant n’a été tenté. Dans ce cloud, une requête HTTPS de connectivité vers `api.openai.com` est en outre refusée par le proxy (CONNECT 403). Il faut autoriser cette destination si l’on choisit d’exécuter le fournisseur depuis cet environnement ; ce problème n’implique pas que l’accès soit interdit sur votre machine locale.

Pour tester sur votre PC, suivre `README.md` : compte n8n propriétaire, credential webhook, credential OpenAI dans les deux nœuds HTTP, puis activation du workflow. Ne pas fournir de secret dans le chat.

Créer un **compte étudiant de test** dans l’application. Préparer un fichier de voix française puis un fichier de voix anglaise, chacun avec une phrase connue, dans un environnement calme. WAV PCM est pris en charge sans dépendance ; WebM/Ogg/M4A nécessitent `ffprobe` pour mesurer la durée dans l’outil de vérification. Ce script envoie le fichier aux services configurés et crée une session et un rapport persistants.

Depuis la racine du dépôt :

```cmd
python n8n\scripts\test_live_analysis.py --audio "C:\audios\francais.wav" --email "etudiant-test@example.com" --language fr --consent
python n8n\scripts\test_live_analysis.py --audio "C:\audios\english.wav" --email "etudiant-test@example.com" --language en --consent
```

Pour autoriser aussi le résumé de progression, ajouter `--history-consent` après avoir mis à jour le workflow. Le script vérifie la présence du contexte et sa cohérence avec ce choix ; sans cette option, aucun résumé n’est autorisé.

Le mot de passe du compte est demandé sans affichage. Les clés API restent dans n8n. Le script ne réessaie jamais l’analyse automatiquement et n’affiche pas la transcription ni le contenu audio dans les journaux.

Le script exige `AI_MODE=n8n`, une réponse source `N8N`, des mots horodatés cohérents, des conseils, un débit cohérent avec la durée et les mots, puis relit le rapport sauvegardé. Un test réussi sur un fichier court **ne valide pas** la contrainte pour trois minutes.

Pour mesurer cette dernière, fournir un fichier de parole d’une durée mesurée entre 179 et 180 secondes. Répéter séparément pour les deux langues et noter la machine, la version du workflow et les conditions réseau. `under_120_seconds` concerne la requête d’analyse, de l’envoi du multipart au rapport reçu. Le rendu navigateur et une charge simultanée doivent aussi être vérifiés pour qualifier la performance globale de l’application. Une confiance Whisper ne mesure pas directement la précision phonétique.

## Validation qualitative manuelle

Après le test automatisé, ouvrir le rapport dans l’historique et comparer le texte à la phrase réellement prononcée. Vérifier quelques mots horodatés en réécoutant le fichier, puis relire les corrections/conseils pour leur pertinence. L’outil ne peut pas prouver automatiquement que le contenu textuel est correct ni que les conseils sont pédagogiquement adaptés.

Essayer aussi : silence, bruit, microphone refusé, consentement d’envoi refusé, clé incorrecte, quota fournisseur épuisé et erreur n8n. Les erreurs doivent rester visibles et ne jamais produire une analyse de démonstration déguisée.

## Variante Groq

La variante `speaking-coach.groq.workflow.json` utilise `whisper-large-v3` pour la transcription et `llama-3.3-70b-versatile` pour les conseils, avec le même contrat et le même résumé de progression. Voir [le guide Groq](GROQ.md) pour les credentials et le webhook distinct. Les modèles et quotas réels doivent être vérifiés dans le compte fournisseur. Le cloud utilisé pour cette préparation ne dispose pas de clé Groq et refuse l’accès à son API ; aucun appel réel Groq n’a été effectué.

## Tests sans facture

```sh
python -m unittest discover -s n8n/tests -p 'test_*.py' -v
node n8n/tests/test_history_context.mjs
python n8n/tests/integration_workflow.py
python n8n/tests/integration_workflow.py --provider groq
```

Le test `integration_workflow.py` exécute le workflow dans un véritable moteur n8n avec des endpoints IA **simulés**, sur un réseau Docker interne isolé. Il ne mesure pas une transcription réelle. Ses credentials synthétiques ne sont utilisés que dans le volume éphémère de test, supprimé en fin de scénario ; ils ne sont jamais installés dans votre instance n8n de travail.

Le contexte historique facultatif, sa liste de champs autorisés, l’exclusion DEMO, le moteur, l’authentification webhook, le multipart WAV et sa conservation binaire, les paramètres Whisper, le mode JSON du coaching et les erreurs fournisseur sont les éléments contrôlés. Les deux nœuds HTTP visent exclusivement le serveur factice de test. L’enregistrement de voix réelle et la contrainte de performance restent distincts de cette preuve technique.
