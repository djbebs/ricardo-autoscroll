# Ricardo Scroll V0.4.1

Extension Chrome Manifest V3. V0.3 validée sur le compte réel : 4/4 recherches ouvertes automatiquement. La V0.4.1 conserve le défilement et sélectionne la liste horizontale au début de chaque recherche.

## Mise à jour

Extraire le ZIP et remplacer les fichiers du dossier `ricardo-scroll-extension` déjà chargé dans Chrome. Ouvrir `chrome://extensions/` puis recharger Ricardo Scroll avec la flèche circulaire. Fermer le panneau précédent, vérifier la version 0.4.1 et cliquer sur R. Les permissions restent celles de la V0.4.

## Affichage des annonces

« Liste horizontale » est sélectionné par défaut. « Tuiles » permet de revenir à la grille. Le choix utilise les contrôles de Ricardo qui peuvent aussi conserver cette préférence. Pour le test, sélectionner 10 s et cliquer sur « Voir Ricardo » pendant le parcours.

Sur chaque page de résultats reconnue, l’extension vérifie le mode actif et clique au plus une fois sur le bouton d’affichage choisi. La minuterie démarre après cette étape. Si le sélecteur manque ou reste ambigu, le parcours conserve la vue courante et le signale. Dans la vue liste demandée, le retour à la ligne est activé sur les titres reconnus au début du défilement et à chaque pas. Aucun texte n’est inventé, aucune fiche n’est ouverte. Il faut que le texte complet existe déjà dans la page.

Le journal indique la vue confirmée ou non. Le JSON inclut le mode demandé dans `layout`, puis `layout_status`, `layout_detail`, `layout_clicked` et `title_elements_max` par recherche. Ce dernier indicateur compte les éléments de titre reconnus lors du contrôle le plus fourni. Il ne certifie pas la présence de tous les titres ni leur intégralité. Les titres des annonces ne sont pas enregistrés.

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
- 27 tests sur pages et contrôleur Chrome simulés. Les sélecteurs des deux boutons et la limite de deux lignes en grille ont été contrôlés sur la recherche publique « konvolut ». Le basculement dans le profil Chrome connecté reste à valider. Une liste peut afficher moins d’annonces à durée égale.

Commande de développement facultative avec Node.js récent sans dépendances

`node --test tests/*.test.cjs`
