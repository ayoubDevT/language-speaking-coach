# Conseils IA et historique de progression

Les analyses n8n peuvent recevoir un résumé chiffré des résultats récents de l’étudiant pour adapter les conseils à sa pratique. L’envoi de ce contexte demande un accord facultatif, distinct du consentement audio. Le mode démonstration conserve ses réponses fixes.

## Parcours étudiant

1. Choisir un exercice et enregistrer sa voix.
2. Autoriser l’envoi audio au service d’analyse.
3. Cocher **Personnaliser les conseils avec ma progression (facultatif)** pour autoriser également le résumé. Cette case est décochée par défaut et se réinitialise pour chaque nouvel enregistrement.
4. Lancer **Transcrire et analyser**. Le rapport indique le nombre de résultats comparables qui ont accompagné l’analyse, ou l’absence de résultats comparables.

Sans cet accord supplémentaire, la transcription et les conseils de l’exercice restent disponibles et aucun résumé historique n’est transmis. Un historique vide produit zéro rapport et des moyennes absentes ; le modèle reçoit l’instruction de ne pas inventer des sessions antérieures.

## Sélection et calculs

Spring Boot sélectionne au plus cinq rapports terminés de source `N8N`, parmi les 100 derniers rapports terminés du périmètre comparable. Le périmètre exige le même étudiant, la même langue, le même type d’exercice et le même niveau. La session en cours, les rapports illisibles ou invalides et les données `DEMO` sont exclus. Le classement utilise la date de session puis son identifiant pour départager les égalités.

- Un entraînement personnel utilise uniquement les entraînements personnels.
- Un exercice de classe utilise uniquement les résultats de cette classe, réalisés depuis l’inscription actuelle de l’étudiant. Les résultats personnels, les autres classes et les inscriptions antérieures sont exclus.
- Le résumé contient le nombre de rapports, les moyennes de fluidité, de prononciation estimée et de débit, les pauses et hésitations par minute, ainsi que l’écart de fluidité entre le dernier et le premier rapport retenu.
- Les moyennes sont arithmétiques, arrondies à une décimale. La prononciation ignore les valeurs indisponibles. Les pauses et hésitations sont ramenées à une minute pour chaque session avant le calcul de la moyenne. L’écart reste absent avec moins de deux rapports.

Le contexte transmis ne contient ni nom, ni e-mail, ni identifiant d’étudiant, de session ou de classe, ni ancien texte, correction ou conseil. n8n applique aussi une liste explicite de champs autorisés avant de construire la demande au modèle. Ces statistiques restent des indicateurs pédagogiques ; les exercices et conditions d’enregistrement peuvent varier.

## Contrat et conservation

`POST /api/sessions/{id}/analysis` accepte le champ multipart facultatif `historyConsent=true`. Sa valeur par défaut est `false`. Le champ `consent=true` reste nécessaire pour l’audio ; l’accord sur l’historique ne le remplace pas. En mode démo, `historyConsent` est ignoré et aucun contexte historique n’est ajouté au rapport.

Le webhook reçoit `metadata.history` uniquement lorsque cet accord a été donné en mode n8n :

```json
{
  "source": "N8N",
  "scope": "PERSONAL",
  "language": "fr",
  "exerciseType": "QUESTION",
  "level": "B1",
  "sessionCount": 2,
  "averageFluencyScore": 65.0,
  "averagePronunciationScore": null,
  "averageWordsPerMinute": 115.0,
  "averagePausesPerMinute": 3.0,
  "averageHesitationsPerMinute": 2.0,
  "fluencyChange": 10
}
```

Le résumé est enregistré dans `report.history` avec le rapport. Cette trace correspond au contexte de la première analyse réussie, et reste inchangée lors de la consultation d’un résultat déjà terminé. Le cache n’effectue pas de nouvel appel au fournisseur. Pour réaliser une nouvelle analyse avec un autre choix de consentement, enregistrer une nouvelle session.

Les anciens rapports sans champ `history` restent lisibles. Aucune migration ni modification des anciens résultats n’est nécessaire. Le contexte d’un rapport de classe peut être consulté avec ce rapport par l’enseignant autorisé ; sa sélection limitée à la classe évite d’y inclure les résultats personnels de l’étudiant.

## Mise à jour locale

Depuis la branche du projet :

```sh
git fetch origin
git switch feat/accounts-persistence
git merge --ff-only origin/feat/accounts-persistence
```

Redémarrer Spring Boot et Angular. Dans n8n, mettre à jour le workflow utilisé depuis `n8n/speaking-coach.workflow.json` et sélectionner ses credentials de webhook et de fournisseur. L’import du fichier ne configure pas ces credentials. Le lancement en mode n8n est décrit dans [le guide n8n](../n8n/README.md).

Le script de test réel permet le même accord facultatif :

```sh
python n8n/scripts/test_live_analysis.py --audio "francais.wav" --email "etudiant-test@example.com" --language fr --consent --history-consent
```

Sans `--history-consent`, ce script n’autorise pas l’envoi d’un résumé. Il contrôle également que le rapport ne contient pas de contexte inattendu. Le mot de passe est demandé avec saisie masquée.

## Vérifications

```sh
cd backend
mvn verify
cd ../frontend
npm run build
cd ..
python -m unittest discover -s n8n/tests -p 'test_*.py' -v
node n8n/tests/test_history_context.mjs
python n8n/tests/integration_workflow.py
python frontend/e2e/history_coaching_smoke.py
```

Les tests Java utilisent H2 et un fournisseur simulé pour contrôler les calculs du résumé, les consentements, les comptes, les classes, les inscriptions, la conservation du contexte et la compatibilité des anciens rapports. Le test d’expressions n8n contrôle les cas sans contexte, le contexte vide, la liste de champs autorisés et les données invalides.

Le test Docker exécute le véritable moteur n8n sur un réseau isolé avec des services de transcription et de coaching simulés. Il vérifie le transport audio et le passage du résumé au modèle, sans appel IA réel. Le test navigateur contrôle les consentements et l’affichage avec des réponses d’analyse simulées ; les comptes et sessions utilisent l’API locale. Les variables `APP_URL`, `CHROMIUM_PATH`, `AXE_PATH` et `ARTIFACT_DIR` fonctionnent comme dans les autres tests de l’interface.

La qualité des conseils avec de vraies voix et le délai pour trois minutes d’audio restent à mesurer avec le fournisseur configuré, selon [le protocole de validation](../n8n/VALIDATION.md).
