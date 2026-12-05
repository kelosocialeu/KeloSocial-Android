# Kelo Social Android

Application Android officielle de Kelo Social, utilisant le site web officiel dans une WebView Android.

- Site chargé : https://kelosocial.eu
- PDS : https://pds.kelosocial.eu
- Identité et authentification : gérées par le site Kelo Social et ses services existants
- Application : Android / Kotlin
- Affichage : Android WebView
- Cookies : gérés par Android WebView et conservés entre les lancements de l'application

## Fonctionnement

Au premier lancement, l'application ouvre directement le site Kelo Social. L'utilisateur retrouve donc le véritable parcours du site : page d'accueil, connexion, inscription, Kelo ID et les autres mécanismes disponibles sur le site.

L'application ne réimplémente pas l'authentification. Les formulaires, sessions, contrôles d'accès, protections et règles de sécurité restent ceux du site et de ses services. Les cookies du site sont conservés par Android WebView pour permettre à l'utilisateur de rester connecté lors des ouvertures suivantes, selon la durée de session et les règles de sécurité définies par Kelo Social.

Les domaines HTTPS Kelo Social et Kelo ID restent dans la WebView pour préserver les parcours de connexion et les redirections. Les autres liens HTTP(S) s'ouvrent dans le navigateur externe.

## Fonctions Android

- écran de démarrage Android avec identité Kelo Social ;
- chargement du site officiel en HTTPS ;
- JavaScript et stockage DOM activés pour le fonctionnement normal du site ;
- cookies de première et troisième partie activés pour les flux de connexion ;
- navigation retour Android dans l'historique du site ;
- sélection de plusieurs images et vidéos pour les formulaires d'envoi de médias ;
- blocage du contenu mixte HTTP dans les pages HTTPS ;
- accès fichiers locaux désactivé dans les paramètres WebView ;
- navigation sécurisée activée ;
- synchronisation des cookies lors de la mise en arrière-plan.

## Compilation

1. Cloner le dépôt.
2. Ouvrir le dossier racine dans Android Studio.
3. Synchroniser Gradle.
4. Lancer la configuration `app` sur un appareil ou un émulateur.

- Android minimum : API 26 (Android 8.0).
- SDK de compilation : API 36.
- Compilation debug : `gradle assembleDebug`.

## Limites à tester

Les fonctionnalités applicatives disponibles dépendent du site web et des capacités WebView Android. Les parcours d'authentification, Kelo ID, les médias, les liens externes, les notifications push et les éventuelles fonctions nécessitant des permissions Android doivent être testés sur un appareil réel.

Cette application utilise le site officiel : toute correction ou évolution du site est ainsi disponible dans l'application sans devoir réécrire les écrans Android.
