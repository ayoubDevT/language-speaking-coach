# Cadrage adapté au web

## Décisions

- API REST : Spring Boot, Java 21, validation serveur.
- Interface : Angular, composants autonomes et client HTTP.
- Persistance cible : Spring JDBC et migrations Flyway ; H2 persistante par défaut pour le développement et H2 en mémoire pour les tests. Pilote PostgreSQL inclus, cible PostgreSQL à valider avant déploiement.
- Audio cible : MediaRecorder dans le navigateur, consentement explicite, lecture locale, arrêt automatique à 180 secondes. HTTPS ou localhost est nécessaire pour le microphone. Conversion WAV 16 kHz mono côté serveur ou n8n suivant le format navigateur.
- Authentification cible : Spring Security, mots de passe BCrypt, sessions serveur avec cookie HttpOnly et protection CSRF ; autorisations appliquées sur chaque ressource.
- IA : n8n côté serveur uniquement ; aucun jeton exposé dans Angular. Webhook et secrets configurés hors dépôt.

## État après l’étape comptes et persistance

Comptes étudiants, connexion enseignant avec attribution du rôle par administrateur SQL, BCrypt, cookie de session HttpOnly et CSRF sont implémentés. Utilisateurs, exercices et métadonnées des sessions sont persistés. Un connecteur n8n et un mode démo explicite produisent désormais des rapports sauvegardés. L’audio ne quitte le navigateur qu’après consentement en mode n8n et n’est pas conservé par l’application. Le workflow exporté est validé dans le moteur n8n avec des services simulés ; les credentials et la validation d’une vraie transcription restent nécessaires. Voir le README pour les endpoints et la validation.

## Lots fonctionnels restants

1. Les classes, inscriptions et affectations sont désormais implémentées (migration V4). Les évaluations et feedbacks restent dans le JSON de rapport, avec une projection calculée pour les statistiques.
2. Enregistrement avec consentement, chronomètre, arrêt, réécoute et limites de taille/durée vérifiées côté serveur.
3. Le contrat n8n (audio, langue, exercice, référence, niveau), les validations et la gestion des erreurs sont implémentés. Un résumé de progression comparable et limité à cinq rapports réels peut désormais accompagner les conseils avec un consentement distinct. La validation sur le fournisseur réel reste à effectuer. Voir [Conseils et historique](coaching-history.md).
4. Le rapport avec débit, pauses, hésitations, fluidité, prononciation estimée et mots à travailler est implémenté. La confiance ne mesure pas directement la qualité phonétique ; la mention est affichée. Les heuristiques doivent encore être calibrées sur des enregistrements représentatifs.
5. Historique, courbes individuelles, classes, création/affectation d’exercices et tableau de bord sont implémentés. Les résultats partagés et le détail étudiant sont accessibles uniquement à l’enseignant responsable et pour l’inscription en cours. Voir docs/classes-and-progress.md.
6. Le mode démonstration identifiable est implémenté et testé. CSV et badges restent optionnels.

## Validation cible

- Tests JUnit des calculs (déjà amorcés), de la comparaison du texte de lecture et des erreurs n8n.
- Tests de sécurité : accès interétudiants et interclasses interdits, inscription sans élévation de rôle, mots de passe hachés et CSRF.
- Tests navigateur des trois exercices dans les deux langues : consentement, microphone refusé, enregistrement/réécoute, rapport et progression.
- Mesurer réellement la contrainte de moins de deux minutes pour trois minutes d’audio avec le fournisseur retenu.
- Définir avec les responsables du projet la durée de conservation et la suppression de l’audio.

Le document fourni est une source d’exigences produit. Les choix explicites de l’utilisateur (Spring Boot et Angular) priment sur ses anciennes propositions technologiques. Aucun envoi d’audio à un service externe ni publication d’environnement n’est effectué par cette étape.
