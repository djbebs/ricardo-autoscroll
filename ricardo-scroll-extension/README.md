# Ricardo Scroll V0.6

Extension Chrome Manifest V3. Elle parcourt les pages de chaque recherche favorite, regroupe les annonces par identifiant Ricardo et propose des pistes à vérifier.

## Installation et test

1. Ferme l’ancien tableau de bord. Décompresse le ZIP et copie tout le contenu de ricardo-scroll-extension dans le dossier déjà chargé par Chrome, y compris le nouveau fichier selection.js.
2. Dans chrome://extensions/ clique sur la flèche circulaire de Ricardo Scroll et vérifie la version 0.6.0. Pour une première installation, active le mode développeur et charge le dossier contenant manifest.json.
3. Clique sur R dans ton profil connecté à Ricardo. Le dernier rapport présent dans le même profil est automatiquement reclassé. Une ancienne collecte conserve son numéro de version et ne contient que ses pages d’origine.
4. Clique sur « Démarrer la collecte ». Laisse Ricardo au premier plan pour les photos et garde le tableau de bord ouvert. Pour interrompre, reviens au tableau de bord et clique sur « Arrêter ». Télécharge le JSON pour garder le rapport avant le prochain parcours.

## Pagination

Les réglages initiaux sont la liste horizontale, trois pages maximum par recherche, 60 s maximum de défilement par page à 300 px/s. La limite peut être de 1, 2, 3, 5 ou 10 pages. Chaque recherche commence en page 1 en conservant les filtres. Les chargements de pages s’ajoutent au temps de défilement. Le parcours avance quand il atteint le bas de page stable ou la durée limite. Une courte durée peut laisser des photos ou annonces non chargées.

Le parcours utilise le numéro suivant ou la flèche active dans la pagination de Ricardo. Aucun clic si le contrôle est absent ou ambigu. Après un clic, l’extension vérifie le numéro, les filtres et deux lectures stables des identifiants avec au moins un nouveau résultat dans la recherche. Si la transition ne peut pas être confirmée en 20 s, elle s’arrête avec un diagnostic. Si aucune pagination n’est reconnue, elle passe au favori suivant et signale ce constat. La fin de la collecte ne garantit donc pas une couverture exhaustive du catalogue.

## Présélection

Chaque annonce reçoit une priorité de lecture locale. Les signaux sont la marque ou gamme reconnue (+3), une référence possible (+3), un lot (+1), la proximité indiquée par Ricardo avec retrait (+2), et le prix avec envoi jusqu’à 40 CHF (+2) ou 100 CHF (+1). Un retrait sans tarif d’envoi ni signal de proximité retire un point. Les accessoires perdent trois points. Les titres signalant certains défauts ou incertitudes perdent cinq points et sont exclus de la sélection. Avec un titre et un prix, au moins un indice de marque, de référence ou de lot et cinq points minimum, une annonce rejoint la présélection. Les seuils servent au tri et ne définissent aucun budget.

Les règles de texte sont imparfaites. Le classement ne vérifie ni la description complète, ni le fonctionnement, ni les comparables suisses. Il ne constitue pas une estimation de marge ou une recommandation d’achat. Les montants avec port additionnent chaque prix et le tarif reconnu. Les autres frais et trajets restent à chiffrer. « Toutes les annonces » permet de retrouver les autres résultats. Les liens ouvrent la fiche Ricardo à ta demande.

## Rapport et confidentialité

Le JSON garde articles, task_ids et category_groups. Chaque annonce comporte screening et pages_by_search (indices de recherche à partir de 1). shortlist.ids donne l’ordre des pistes. Les montants d’enchère et d’achat direct restent séparés. Un envoi inconnu reste à null. Le titre original disponible est conservé, sans garantie d’intégralité. Les miniatures sont des liens en ligne qui peuvent expirer.

Chaque recherche contient pages, pagination_end et les diagnostics éventuels. pages_completed compte les pages traitées, y compris celles limitées par la durée. Les doublons entre pages d’une même recherche sont comptés séparément des doublons entre recherches. Le dernier rapport reste local au profil Chrome. En cas d’échec du stockage, télécharger le JSON avant de fermer le tableau de bord.

Aucune API Ricardo, aucun accès aux cookies, aucune enchère ni modification des favoris. Une vérification humaine détectée arrête le parcours. La session Chrome et les permissions restent celles de la V0.5.3.

## Tests

Avec Node.js 24, lancer node --test tests/*.test.cjs. Les tests simulent Chrome et les pages. Un passage de la page 1 à la page 2 a été observé sur la recherche publique konvolut. Le parcours complet connecté reste à valider sur le profil utilisateur.
