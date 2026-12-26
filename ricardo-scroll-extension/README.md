# Ricardo Scroll V0.5.3

Extension Chrome pour parcourir les recherches favorites et obtenir une liste d’annonces avec photos et liens. La V0.5.3 ne calcule pas encore la valeur de revente et ne classe pas les annonces par rentabilité.

## Mise à jour depuis V0.5.2, V0.5.1, V0.5 ou V0.4.1

1. Ferme l’ancien tableau de bord. Décompresse le ZIP et copie tout le contenu de `ricardo-scroll-extension` dans le dossier déjà chargé par Chrome. Remplace les fichiers existants.
2. Dans `chrome://extensions/`, clique sur la flèche circulaire de Ricardo Scroll. Vérifie que Chrome indique 0.5.3. Pour une première installation, active le mode développeur puis sélectionne le dossier contenant `manifest.json` avec « Charger l’extension non empaquetée ».
3. Clique sur R dans ton profil Chrome connecté à Ricardo. La détection des recherches est automatique. Clique sur **Démarrer la collecte** et garde le tableau de bord ouvert.

## Correction des titres

La V0.5.3 exclut les badges comme « Proche » de la détection du titre. À la réouverture, elle récupère aussi les titres masqués par un badge dans le texte du dernier rapport local si ce texte est exploitable. Cette correction s’applique à l’affichage et au téléchargement du rapport. Elle ne modifie ni le fichier déjà exporté ni les annonces. Le champ `corrected_titles` compte les corrections sur un ancien rapport. Les annonces avec un titre identique mais un identifiant différent restent distinctes.

## Comprendre une interruption

Le motif apparaît sous la recherche concernée et dans le rapport, avec le nombre d’annonces conservées et la prochaine action. Le rapport conserve ce message après réouverture tant qu’il reste dans ce profil Chrome. Le rapport précédent est identifié par sa version. Une nouvelle collecte remplace le précédent rapport.

Chrome peut encore signaler un chargement quand une liste est déjà lisible. La V0.5.2 permet de lire une recherche en chargement si l’adresse attendue correspond, si aucune navigation n’est en attente et si le document présente les repères de résultats. Elle conserve les contrôles de sécurité et reste arrêtée devant une vérification humaine. Le journal distingue désormais l’absence d’adresse d’une navigation en attente. La V0.5.1 les regroupait avec le chargement.

Dans l’export, chaque recherche interrompue indique le motif dans `error`, la phase dans `error_phase` et le code dans `error_code`. Pour une lecture expirée, `wait_s` mesure l’attente effective. Le compteur `reads_while_loading` indique les lectures réussies durant un chargement, quand il y en a.

## Utilisation

Un seul onglet Ricardo sert au parcours. Ricardo passe au premier plan au démarrage pour favoriser le chargement des miniatures. Laisse cet onglet visible. Le tableau de bord reprend la main à la fin si tu n’as pas changé d’onglet. Pour interrompre manuellement la collecte, reviens au tableau de bord et clique sur **Arrêter**.

Si la page est temporairement indisponible au début, pendant le défilement ou lors de la lecture finale, l’extension attend et réessaie pendant environ 12 secondes. Elle ne recharge pas la page. Le journal et le champ `read_delays` précisent la phase et le type de blocage observé. Une vérification humaine détectée ou une page inattendue interrompt le parcours sans nouvel essai automatique.

La vue par défaut est la liste horizontale avec retour à la ligne. Si le sélecteur manque, la vue courante reste active et le journal le signale. Ricardo peut conserver le choix d’affichage. La vitesse cible est de 300 px/s pendant 60 s au maximum par recherche. Trois mesures consécutives en bas d’une page de hauteur stable permettent de passer à la suivante plus tôt. Le temps de lecture de la page est pris en compte. La vitesse réelle peut varier selon Chrome. Le mode 10 s permet un test court mais peut manquer des photos.

Le compteur déduplique les identifiants entre les recherches. Après le parcours, filtre par titre ou identifiant, copie un titre ou clique sur **Voir sur Ricardo** pour vérifier toi-même le prix et l’état de la vente. **Télécharger JSON** exporte en une fois le rapport et le diagnostic. Une interruption ou un arrêt manuel conserve les données déjà lues si le tableau de bord reste ouvert. Fermer le tableau de bord en cours de parcours peut faire perdre la collecte.

## Ce que contient le rapport

- `batch_id`, `searches`, `events` et `collection` identifient la session, sa couverture et les informations manquantes.
- `articles` contient une fiche par identifiant, `task_ids` les identifiants uniques et `category_groups` les identifiants de chaque recherche. Un article peut figurer dans plusieurs recherches. Les indices commencent à 1.
- `title_raw` garde le texte original disponible. `title_displayed` conserve le texte du titre dans la page. Un texte alternatif d’image peut compléter un titre finissant par des points si son début correspond, ou fournir un titre manquant. `title_source` précise la source. `title_truncated` signale des points de suspension et `title_clipped` un débordement visuel. Aucune mesure ne garantit que le vendeur a fourni le nom complet.
- `url` mène à la fiche. `photo_url` désigne une miniature de cette annonce quand Ricardo l’a chargée. L’export contient le lien et non le fichier image. Les miniatures sont chargées depuis img.ricardostatic.ch lors de la consultation et peuvent expirer.
- `auction_price_chf`, `bid_count`, `buy_now_chf` distinguent enchère et achat direct. `price_chf` reprend le montant d’enchère affiché en priorité, sinon l’achat direct. Ce montant n’est ni le prochain palier ni un prix de vente confirmé.
- `condition_raw`, `shipping_raw`, `shipping_chf`, `pickup_raw` (lieu de retrait), `end_raw` et `end_datetime` dépendent de ce qui est affiché et reconnu. Une donnée inconnue reste à null. `card_text_raw` permet une vérification. Les dates relatives se lisent à l’heure de la collecte.

## Limites et confidentialité

Seule la page courante de chaque recherche est lue, y compris les annonces déjà présentes sous le bord de l’écran. Pas de pagination ni d’ouverture automatique des fiches. Un changement de page, des cartes non chargées ou un libellé inhabituel peuvent limiter la collecte. Le nombre de titres repérés ne donne pas le nombre d’annonces uniques.

Aucune API Ricardo, lecture de cookies, enchère, prise de contact ou modification des favoris. En cas de connexion ou de vérification humaine détectée, le parcours s’arrête. Utilise **Voir Ricardo** pour effectuer la vérification toi-même puis relance la détection. Les autorisations restent limitées à scripting, storage et aux deux domaines HTTPS de Ricardo.

Le dernier rapport reste dans le profil Chrome et le suivant le remplace. Si le stockage échoue, télécharge le JSON immédiatement. Il contient les noms des recherches, le texte des annonces et leurs liens. Il n’est pas envoyé automatiquement en dehors du profil.

## Vérification

Avec Node.js 24, lancer `node --test tests/*.test.cjs` dans le dossier de l’extension. Les tests simulent les cartes, les onglets, les interruptions et le temps de traitement. Sur un profil connecté, comparer une annonce mixte, sa photo et son titre à la fiche originale. Vérifier que le nombre d’articles correspond au nombre d’identifiants distincts du JSON.
