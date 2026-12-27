# Ricardo Scroll V0.7.1

Extension Chrome Manifest V3. Elle parcourt les pages de chaque recherche favorite, regroupe les annonces par identifiant Ricardo et propose des pistes à vérifier.

## Installation et test

1. Ferme l’ancien tableau de bord. Décompresse le ZIP et copie tout le contenu de ricardo-scroll-extension dans le dossier déjà chargé par Chrome, y compris le nouveau fichier details.js.
2. Dans chrome://extensions/ clique sur la flèche circulaire de Ricardo Scroll et vérifie la version 0.7.1. Pour une première installation, active le mode développeur et charge le dossier contenant manifest.json.
3. Clique sur R dans ton profil connecté à Ricardo. Le dernier rapport présent dans le même profil est automatiquement reclassé. Une ancienne collecte conserve son numéro de version et ne contient que ses pages d’origine.
4. Si le rapport V0.6 est encore enregistré, utilise directement « Lire les 10 fiches de la sélection ». L’extension garde la version d’origine du rapport. Le filtre « Fiches lues » donne accès aux résultats et la ligne « Fiche Ricardo » affiche la description disponible.
5. Pour un nouveau rapport, clique sur « Démarrer la collecte ». Laisse Ricardo au premier plan pour les photos et garde le tableau de bord ouvert. Pour interrompre, reviens au tableau de bord et clique sur « Arrêter ». Télécharge le JSON pour garder le rapport avant le prochain parcours.

## Filtrer par recherche favorite

Choisis une recherche dans le menu « Toutes les recherches » du rapport. Le nombre entre parenthèses tient compte de la présélection, des fiches lues, du mode de remise et du texte saisi. Une annonce commune figure dans chacun des favoris concernés et une seule fois dans la vue globale. Les noms correspondent aux recherches du rapport enregistré, même si tes favoris ont changé depuis.

Le choix reste actif après la lecture des fiches du même rapport. Une nouvelle collecte réinitialise les filtres. Le filtre agit sur la liste affichée. Le parcours, la file de lecture des fiches et l’export JSON gardent leur périmètre complet.

## Lecture des fiches

Après une collecte marquée « Terminée », l’extension ouvre un seul onglet en arrière-plan pour le lot. Choisis 5, 10 (réglage initial), 20, « Toute la présélection » ou « Désactivé ». Les filtres de consultation ne changent pas la file. Le tableau de bord doit rester ouvert. Un autre clic sur le bouton de lecture traite les prochaines fiches du rapport sans rouvrir les identifiants déjà lus. Une nouvelle collecte remplace le rapport précédent.

Le lecteur contrôle le domaine et l’identifiant avant chaque lecture. Il attend deux observations stables du texte affiché et laisse au moins trois secondes entre deux fiches. Il s’arrête sur une vérification humaine reconnue, un changement de page inattendu, une fenêtre modale, une erreur ou un format illisible après 20 secondes. Le dernier onglet reste ouvert pour contrôle. En cas de CAPTCHA, termine la vérification toi-même dans Ricardo puis relance la lecture des fiches. Une page durablement illisible peut bloquer la suite du lot. Le motif et l’identifiant en cours restent affichés. Les lectures sont sauvegardées une par une, sous réserve de la capacité de stockage de Chrome.

Le rapport conserve le titre et les montants de la liste. Le champ articles[].detail ajoute les informations relevées sur la fiche, leur date et les signaux de risque. La reconnaissance est prévue principalement pour l’interface française. Un texte allemand peut aussi déclencher certains avertissements. Le texte de la description est limité à 16 000 caractères, sans expansion automatique des sections masquées. Un champ manquant reste inconnu. Les montants avec port indiquent si le prix vient de la fiche ou de la recherche. Le retrait à 0 CHF ne chiffre pas le déplacement. Les frais annexes, la valeur de revente et la marge ne sont pas calculés. L’absence d’avertissement ne garantit ni l’état ni la disponibilité. Aucun traitement d’image ni lecture des galeries. Ricardo charge ses propres ressources lors de l’ouverture des pages.

Le champ detail_run conserve la version du lecteur, les compteurs du dernier lot et son diagnostic séparément du parcours des recherches. Le JSON peut contenir des informations personnelles présentes dans les descriptions publiques. Garde-le privé.

## Pagination

Les réglages initiaux sont la liste horizontale, trois pages maximum par recherche, 60 s maximum de défilement par page à 300 px/s. La limite peut être de 1, 2, 3, 5 ou 10 pages. Chaque recherche commence en page 1 en conservant les filtres. Les chargements de pages s’ajoutent au temps de défilement. Le parcours avance quand il atteint le bas de page stable ou la durée limite. Une courte durée peut laisser des photos ou annonces non chargées.

Le parcours utilise le numéro suivant ou la flèche active dans la pagination de Ricardo. Aucun clic si le contrôle est absent ou ambigu. Après un clic, l’extension vérifie le numéro, les filtres et deux lectures stables des identifiants avec au moins un nouveau résultat dans la recherche. Si la transition ne peut pas être confirmée en 20 s, elle s’arrête avec un diagnostic. Si aucune pagination n’est reconnue, elle passe au favori suivant et signale ce constat. La fin de la collecte ne garantit donc pas une couverture exhaustive du catalogue.

## Présélection

Chaque annonce reçoit une priorité de lecture locale. Les signaux sont la marque ou gamme reconnue (+3), une référence possible (+3), un lot (+1), la proximité indiquée par Ricardo avec retrait (+2), et le prix avec envoi jusqu’à 40 CHF (+2) ou 100 CHF (+1). Un retrait sans tarif d’envoi ni signal de proximité retire un point. Les accessoires perdent trois points. Les titres signalant certains défauts ou incertitudes perdent cinq points et sont exclus de la sélection. Avec un titre et un prix, au moins un indice de marque, de référence ou de lot et cinq points minimum, une annonce rejoint la présélection. Les seuils servent au tri et ne définissent aucun budget.

Les règles de texte sont imparfaites. Le classement ne vérifie ni la description complète, ni le fonctionnement, ni les comparables suisses. Il ne constitue pas une estimation de marge ou une recommandation d’achat. Les montants avec port additionnent chaque prix et le tarif reconnu. Les autres frais et trajets restent à chiffrer. « Toutes les annonces » permet de retrouver les autres résultats. Les liens ouvrent la fiche Ricardo à ta demande.

## Rapport et confidentialité

Le JSON garde articles, task_ids et category_groups. Chaque annonce comporte screening et pages_by_search (indices de recherche à partir de 1). shortlist.ids donne l’ordre des pistes. Les montants d’enchère et d’achat direct restent séparés. Un envoi inconnu reste à null. Le titre original disponible est conservé, sans garantie d’intégralité. Les miniatures sont des liens en ligne qui peuvent expirer.

Chaque recherche contient pages, pagination_end et les diagnostics éventuels. pages_completed compte les pages traitées, y compris celles limitées par la durée. Les doublons entre pages d’une même recherche sont comptés séparément des doublons entre recherches. Le dernier rapport reste local au profil Chrome. En cas d’échec du stockage, télécharger le JSON avant de fermer le tableau de bord.

Aucune API Ricardo, aucun accès aux cookies, aucune enchère ni modification des favoris. Une vérification humaine détectée arrête le parcours. La session Chrome et les permissions restent celles de la V0.6.

## Tests

Avec Node.js 24, lancer node --test tests/*.test.cjs. Les tests simulent Chrome et les pages. Le contrôle porte notamment sur la pagination, les prix, les modes de remise, les identifiants, les arrêts et la reprise. Une vérification humaine a empêché de tester le lecteur de fiches en direct. La validation dans un profil Chrome connecté reste à faire.
