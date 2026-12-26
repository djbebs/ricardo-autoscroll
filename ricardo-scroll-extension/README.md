# Ricardo Scroll V0.4

Extension Chrome Manifest V3. V0.3 validée sur le compte réel : 4/4 recherches ouvertes automatiquement. V0.4 conserve cette navigation et ajoute un défilement vertical borné, sans API ni collecte des annonces.

## Mise à jour

Extraire le ZIP et remplacer les fichiers du dossier `ricardo-scroll-extension` déjà chargé dans Chrome. Ouvrir `chrome://extensions/` puis recharger Ricardo Scroll avec la flèche circulaire. Vérifier la version 0.4.0. Aucun nouveau droit par rapport à V0.3.

## Utilisation

1. Cliquer sur l'icône R. Le panneau s'ouvre et détecte les recherches favorites depuis le compte Ricardo, comme en V0.3.
2. Vérifier la liste, choisir durée maximale et vitesse, puis Démarrer le parcours. Le mode de test est 10 secondes, les autres durées 30, 60, 90, 120 et 180 s. Les vitesses sont 150, 300 et 600 px par pas d'environ une seconde. La vitesse réelle peut être inférieure si Chrome ralentit les onglets inactifs ou si la page est lente.
3. Chaque recherche reconnue est ouverte dans le même onglet Ricardo, ramenée en haut, puis défilée par pas bornés. Après trois observations consécutives du bas stable de la page, le parcours passe à la suivante, sans attendre la durée maximale. Il ne clique jamais sur une pagination ni sur une annonce. Une page sans défilement possible est indiquée « Déjà en bas / page courte », sans prétendre avoir défilé.
4. « Voir Ricardo » permet de voir le défilement réel. L'icône R ramène au panneau. « Arrêter » interrompt les pas et recherches suivants ; l'opération déjà déclenchée peut se terminer. Fermer le panneau arrête le parcours.
5. Le rapport affiche les recherches ouvertes et parcourues, les pixels parcourus (déplacement mesuré, hors remise en haut), les durées et les événements. Télécharger JSON exporte le dernier rapport, conservé localement. Ce JSON est un diagnostic de session, pas un fichier d'annonces compatible avec l'analyse de flipping.

## Sécurité et limites

- Lecture des liens visibles des favoris, accès uniquement aux deux hôtes HTTPS Ricardo. Utilisation du DOM de la page normale, pas d'API ni extraction de résultats, pas de cookies ou mots de passe. Aucun téléchargement automatique, achat, enchère ou modification de favoris.
- Arrêt sur page inattendue, marqueur de résultats absent, challenge ou connexion détectés, déplacement bloqué ou onglet fermé. Aucun contournement de CAPTCHA. Respecter les conditions d'utilisation de Ricardo.
- Les timers s'exécutent depuis le panneau Chrome. Une seconde est un intervalle cible ; le navigateur peut ralentir un onglet en arrière-plan. Le défilement ne couvre que la page courante et sa durée maximale ; il ne garantit pas de parcourir toutes les annonces ou toutes les pages. La détection des favoris ne garantit pas de compter les favoris non rendus dans le DOM.
- 19 tests automatisés réussis sur des fixtures DOM et un contrôleur Chrome simulé, dont séquence complète (dernière recherche incluse), arrêt manuel et challenge. Le défilement réel dans Chrome sur Ricardo reste à valider. Le binaire Chromium de l'environnement de développement n'est pas disponible.

Commande de développement facultative : `node --test tests/*.test.cjs` (Node.js récent, pas de dépendances).
