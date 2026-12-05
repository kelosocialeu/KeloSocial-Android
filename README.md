# Kelo Social Android

Application Android native officielle de Kelo Social.

- Site de référence : https://kelosocial.eu
- PDS : https://pds.kelosocial.eu
- Identité : AT Protocol
- Langage : Kotlin
- Interface : Jetpack Compose
- Réseau : client XRPC natif avec OkHttp
- Sessions : chiffrement AES-GCM avec clé conservée dans Android Keystore

## Architecture

Cette application est une application Android native. Elle ne charge pas le site web et n'utilise pas de WebView.

L'interface Android est construite avec Jetpack Compose. Les échanges avec le PDS et l'AppView passent par un client Kotlin natif.

## État du portage

Cette première base native comprend :
- écran de connexion natif avec identifiant et mot de passe ;
- authentification AT Protocol via `com.atproto.server.createSession` sur le PDS Kelo ;
- stockage chiffré des jetons de session avec Android Keystore ;
- navigation native inférieure : Accueil, Découvrir, Réel, Messages et Profil ;
- chargement du générateur de fil Kelo Social « Moyen » via l'AppView publique ;
- affichage natif des publications ;
- création de publications texte via `com.atproto.repo.createRecord` ;
- écran de lancement Android avec le logo Kelo Social.

Les écrans Réel, Messages et plusieurs fonctions des publications sont encore des étapes de portage : ils ne sont pas déclarés opérationnels à ce stade. La connexion Kelo ID par QR/code, les médias, les interactions (j'aime, réponses, reposts), les notifications, les profils complets, la recherche, les paramètres, la modération et les autres fonctions du site doivent être portés et testés avant de considérer l'application comme équivalente à la version web.

## Développement

1. Cloner le dépôt.
2. Ouvrir le dossier racine dans Android Studio.
3. Synchroniser Gradle.
4. Lancer la configuration `app` sur un appareil ou un émulateur.

- Android minimum : API 26 (Android 8.0).
- SDK de compilation : API 36.
- Compilation debug : `gradle assembleDebug`.

## Sécurité

- Les jetons de session sont chiffrés avec AES-GCM ; la clé AES est stockée dans Android Keystore.
- Aucun secret d'administration ou jeton privé ne doit être ajouté au dépôt.
- Le trafic réseau est HTTPS uniquement.
- Les mots de passe ne sont pas conservés après la connexion.
