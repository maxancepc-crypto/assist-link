# AssistLink

Prototype de téléassistance explicite entre un PC Windows et un téléphone Android. Le dépôt est préparé en privé ; aucune licence n’a encore été choisie et il n’existe pas de publication publique ni de release.

## Ce que fait le prototype

- L’agent Windows affiche un code d’appairage temporaire dans sa fenêtre console.
- Chaque demande Android exige une confirmation locale explicite (`OUI`) sur le PC.
- La session est limitée à 30 minutes et peut être terminée depuis le téléphone.
- L’application Android peut lire le nom/système du PC, verrouiller la session Windows ou ouvrir le Bloc-notes.
- Un seul contrôleur est actif à la fois ; le nouvel appairage remplace la session précédente.

Ce prototype **ne** fait pas de bureau à distance, partage d’écran, contrôle souris/clavier, terminal distant, transfert de fichiers, installation automatique, démarrage caché ou persistance.

## Précautions réseau

Le protocole HTTP de ce prototype n’est pas chiffré. Utilisez-le uniquement sur un réseau local de confiance ou via un VPN privé entre vos propres appareils. Ne transférez pas le port `8765` depuis votre routeur et ne l’exposez pas directement à Internet. N’acceptez que les demandes que vous avez initiées et identifiez.

L’agent reste visible dans une fenêtre console et ne démarre pas automatiquement avec Windows. Il écoute par défaut sur `0.0.0.0:8765` pour permettre un accès depuis le réseau privé ; un pare-feu Windows peut demander une autorisation. N’autorisez que le réseau privé de confiance.

## Utilisation

1. Sur Windows, téléchargez et lancez `AssistLinkHost.exe`. Gardez sa fenêtre ouverte.
2. Relevez l’adresse IP privée du PC et le code affiché par l’agent.
3. Sur le téléphone, ouvrez AssistLink, saisissez l’adresse (`http://ADRESSE:8765`) et le code, puis demandez la connexion.
4. Sur le PC, vérifiez la demande et tapez `OUI` pour l’accepter. Toute autre réponse la refuse.
5. Utilisez les commandes limitées de l’application. La session expire après 30 minutes.

Pour une connexion hors du réseau local, connectez d’abord les deux appareils à un VPN privé et utilisez l’adresse VPN du PC. Aucun service relais public n’est fourni.

## Builds

Le workflow GitHub Actions `build.yml` produit des artefacts privés de build (un exécutable Windows x64 et un APK Android de débogage). Il ne crée aucune release et ne publie aucun binaire public.

Build Windows local, avec Go 1.22 ou plus récent :

```sh
cd host
go test ./...
GOOS=windows GOARCH=amd64 go build -trimpath -o ../dist/AssistLinkHost.exe .
```

Build Android local, avec JDK 17, Android SDK 35 et Gradle 8.9 :

```sh
gradle -p android :app:assembleDebug
```

L’APK debug est signé avec une clé de débogage et convient aux essais, pas à une distribution professionnelle. Une release installable par le grand public devrait utiliser une clé de signature de production détenue par le propriétaire.

## Avant toute publication publique

Relire le contenu exact du dépôt et le binaire Windows/APK généré, décider du nom/visibilité définitifs et de la licence, puis confirmer explicitement la publication. Le dépôt ne contient pas de secret ni de clé de signature.
