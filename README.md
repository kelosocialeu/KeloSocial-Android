# Kelo Social Android

Application Android de Kelo Social basée sur une **WebView**.

- Site affiché : https://kelosocial.eu
- Technologie : Android WebView intégrée dans une application Kotlin
- JavaScript et stockage web activés pour le fonctionnement du site
- Cookies activés pour conserver les sessions de connexion
- Navigation Android « Retour » intégrée à l'historique du site
- Liens e-mail, téléphone et SMS transmis aux applications Android correspondantes

## Mises à jour

Le contenu de l'application est chargé directement depuis le site Kelo Social. Les modifications et déploiements effectués sur https://kelosocial.eu sont donc visibles dans l'application sans devoir republier un APK pour chaque mise à jour du site.

Un nouvel APK reste nécessaire uniquement lorsqu'une modification de l'application Android elle-même est effectuée (par exemple permissions, comportement WebView ou paramètres natifs).

Le logo affiché dans l'interface est celui servi par le site web. Aucun logo provisoire en forme de « K » n'est ajouté à l'application. L'icône Android personnalisée pourra être intégrée à partir du fichier officiel du logo.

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
