# Sécurité et limites

AssistLink est un prototype d’assistance manuelle, pas un outil d’administration invisible.

- L’agent est une application console visible ; pas de service système, auto-démarrage ou mécanisme de persistance.
- Un code aléatoire est créé à chaque lancement. La connaissance du code ne suffit pas : l’utilisateur du PC doit approuver chaque appairage dans la console.
- Le jeton de session est aléatoire, limité à 30 minutes et remplaçable par un seul nouvel appairage.
- Les routes disponibles sont une lecture d’état et deux actions prédéfinies. Aucun shell, exécution de commandes reçues, téléchargement de fichier ou capture d’écran n’est implémenté.
- Le transport HTTP n’est pas chiffré. Réserver à un LAN privé ou à un VPN privé ; ne pas exposer le port sur Internet.
- L’application Android n’embarque ni compte, ni service de relais, ni télémétrie.

Cette version ne doit pas être présentée comme un bureau à distance complet ni comme un outil sécurisé pour réseau public. Avant une distribution publique, effectuer une revue de sécurité et signer l’APK avec une clé de production sous le contrôle du propriétaire.
