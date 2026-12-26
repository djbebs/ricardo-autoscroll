# Ricardo Scroll V0.2

Extension Chrome Manifest V3, indépendante du prototype V0.1 et de l'application Android. Pas de Node.js, de serveur local, d'API Ricardo, de lecture des cookies ni de mot de passe. L'extension utilise la session du profil Chrome dans lequel elle est installée. Elle ne collecte aucune annonce et ne modifie aucun favori. Aucun achat ou enchère.

## Installation (une seule fois)

1. Télécharger le ZIP de la branche `ricardo-scroll-v0.2` (GitHub > Code > Download ZIP), puis l'extraire.
2. Dans le Chrome habituel, ouvrir `chrome://extensions/`, activer le Mode développeur et cliquer sur « Charger l'extension non empaquetée ».
3. Sélectionner le dossier `ricardo-scroll-extension` qui contient `manifest.json`.
4. Dans le menu Extensions de Chrome (pièce de puzzle), épingler Ricardo Scroll si souhaité.

## Test de bout en bout

1. Dans le profil Chrome habituel, cliquer sur l'icône Ricardo Scroll puis « Ouvrir mes recherches favorites ». Si nécessaire, Ricardo s'ouvre ; se connecter et résoudre manuellement la vérification humaine.
2. Sur Ricardo, rouvrir l'extension et cliquer sur « Continuer vers Favoris / Recherches ». Après le chargement, répéter ce bouton pour atteindre l'onglet Recherches. Si les libellés ne sont pas reconnus, cliquer sur Favoris puis Recherches dans Ricardo. L'extension ne clique que sur une cible de navigation visible, exacte et unique. Elle ne tente pas de résoudre une vérification de sécurité, ni de cliquer dessus.
3. Quand la liste des recherches est effectivement affichée, cliquer sur « Mémoriser la page Recherches ». Si l'adresse est admissible, elle est enregistrée localement (pas la liste des favoris). La prochaine fois, « Ouvrir mes recherches favorites » ouvre cette adresse dans le navigateur habituel. Si l'adresse ne conserve pas l'onglet sélectionné ou contient des paramètres non autorisés, utiliser le bouton Continuer ou les contrôles Ricardo.

Le raccourci peut être effacé sans affecter le compte Ricardo. Ricardo reste la source des favoris. Aucune donnée n'est envoyée à un serveur par l'extension. Permissions : activeTab (accès temporaire suite au clic), scripting (navigation déclenchée manuellement), storage (raccourci local uniquement). Pas de permissions globales de site, pas de script résident, pas de tâches de fond.

## Vérification et limites

- Commande de développement facultative : `node --test tests/navigation.test.cjs` (Node.js récent, aucune dépendance). 10 tests passés pour manifeste, URL, cibles visibles, onglet sélectionné, challenge, ambiguïté et liens externes. Vérification syntaxique des deux scripts JavaScript réussie.
- Le test de lancement Chromium dans l'environnement de développement n'a pas pu démarrer, car le binaire Chromium réel n'y est pas installé. Aucun test authentifié sur Ricardo n'a été effectué. Les sélecteurs et l'adresse de raccourci doivent donc être validés dans ton Chrome réel.
- Ricardo peut changer ses pages, exiger une reconnexion ou une vérification. Toute vérification reste manuelle ; respecter ses conditions d'utilisation. La navigation reste limitée aux actions utilisateur explicites.
- Cette version n'est pas une PWA GitHub Pages et n'est pas destinée au Chrome Android. Pas encore de collecte, scroll automatique ou analyse des annonces.
