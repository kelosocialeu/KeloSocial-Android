# Kelo Social Android

Application Android native officielle de Kelo Social.

- Interface : Kotlin et Jetpack Compose
- Connexion : AT Protocol via le PDS Kelo Social
- Session : stockage chiffré AES-GCM avec clé Android Keystore
- Site de référence : https://kelosocial.eu
- PDS : https://pds.kelosocial.eu

## Architecture actuelle

L'application utilise une interface Android native. Elle ne charge pas le site dans une WebView.

La base native comprend :
- écran d'accueil avec choix connexion / création de compte ;
- connexion par identifiant et mot de passe via le PDS ;
- conservation chiffrée de la session sur l'appareil ;
- fil Kelo Social et affichage des publications ;
- création de publications texte ;
- navigation Accueil, Découvrir, Réel, Messages et Profil.

Les écrans Réel et Messages, ainsi que plusieurs fonctions avancées (Kelo ID QR/code, médias, interactions, notifications, recherche, paramètres et modération) restent à porter et à tester. Cette version ne doit donc pas être considérée comme ayant toutes les fonctions du site web.

## Compilation automatique

Chaque push sur `main` lance GitHub Actions. Le workflow :
1. installe Java et le SDK Android ;
2. compile l'APK debug ;
3. publie `app-debug.apk` comme artefact téléchargeable pendant 14 jours.

Pour récupérer l'APK : dépôt GitHub → Actions → dernière exécution réussie → Artifacts → `Kelo-Social-Android-debug-APK`.

## Compilation locale

Ouvrir le dépôt dans Android Studio, synchroniser Gradle et lancer la configuration `app`, ou exécuter :

```bash
gradle assembleDebug
```

- Android minimum : API 26 (Android 8.0).
- SDK de compilation : API 36.
