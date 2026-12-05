# Kelo Social Android

Application Android officielle de Kelo Social.

- Site : https://kelosocial.eu
- PDS : https://pds.kelosocial.eu
- Kelo ID : https://kelo-id.eu
- Protocole : AT Protocol
- Langage : Kotlin
- Architecture : application Android native avec conteneur WebView sécurisé pour partager l'interface et les fonctionnalités du site

## Objectif

L'application charge l'expérience Kelo Social du site officiel dans une application Android dédiée. Les écrans, les flux, les comptes et les fonctionnalités métier restent ainsi cohérents avec la version web, sans maintenir une seconde implémentation du réseau social.

L'enveloppe Android fournit les intégrations propres au téléphone :
- écran de lancement Android avec le logo Kelo Social ;
- icône et nom de l'application ;
- navigation retour Android dans l'historique de l'application ;
- sélection de photos et de vidéos depuis le téléphone ;
- capture photo/vidéo via l'application caméra du téléphone, avec demande de permission au moment nécessaire ;
- conservation de l'état de navigation lors d'une rotation ;
- ouverture des liens externes dans le navigateur, tout en gardant les domaines Kelo Social et Kelo ID dans l'application ;
- cookies et stockage local nécessaires à la session ;
- blocage du contenu HTTP non sécurisé.

## Développement dans Android Studio

1. Cloner ou télécharger ce dépôt.
2. Ouvrir le dossier racine dans Android Studio.
3. Synchroniser Gradle.
4. Lancer la configuration `app` sur un émulateur ou un téléphone Android.

Le projet utilise Kotlin et AndroidX. L'application cible Android 15/API 36 et prend en charge Android 8.0/API 26 et versions ultérieures.

## Permissions

- Internet : indispensable pour accéder à Kelo Social.
- Caméra : demandée uniquement lorsque l'utilisateur choisit une capture photo ou vidéo.
- Notifications : permission Android 13+ et canal de notification préparés. Le transport des notifications push natives devra être raccordé au service de notifications de production avant d'annoncer cette fonction comme opérationnelle.

Les médias sélectionnés utilisent le sélecteur système Android. L'application ne demande pas un accès permanent à toute la galerie.

## Sécurité

- Aucun secret, token privé ou identifiant d'administration ne doit être commité dans ce dépôt.
- La navigation intégrée est limitée aux domaines Kelo Social et Kelo ID.
- Les autres liens web sont ouverts dans le navigateur externe.
- L'accès au contenu non chiffré est désactivé.
