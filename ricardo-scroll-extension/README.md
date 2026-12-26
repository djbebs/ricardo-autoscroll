# Ricardo Scroll V0.3

Extension Chrome Manifest V3. La V0.2 a été validée par l'utilisateur : la page des recherches favorites s'ouvre correctement en un clic. La V0.3 utilise son adresse confirmée, `https://ricardo.ch/fr/my-ricardo/saved/searches/`, sans mémorisation manuelle.

## Mise à jour

Extraire le ZIP et copier le contenu du dossier `ricardo-scroll-extension` dans le dossier déjà chargé avec la V0.2 (remplacer les fichiers). Dans `chrome://extensions/`, cliquer sur la flèche de rechargement de Ricardo Scroll. Vérifier la version 0.3.0. Si nécessaire, autoriser l'accès uniquement aux deux hôtes HTTPS Ricardo. Une alternative consiste à retirer la V0.2 puis charger le nouveau dossier non empaqueté.

## Utilisation

1. Cliquer sur l'icône R dans Chrome. Un panneau de contrôle dédié s'ouvre et lance la détection automatiquement via un nouvel onglet Ricardo, dans le même profil Chrome.
2. Vérifier les noms et le nombre de recherches détectées. Si une connexion ou un CAPTCHA est nécessaire, cliquer sur Voir Ricardo, agir manuellement, puis revenir au panneau et relancer Détecter mes recherches.
3. Cliquer sur Démarrer le parcours. L'extension ouvre chaque lien de recherche détecté dans le même onglet Ricardo, attend une page de résultats reconnue, puis attend 10 secondes par défaut avant de passer à la recherche suivante. Délai réglable (5, 10, 30 s). Voir Ricardo affiche cet onglet ; l'icône R ramène au panneau. Le bouton Arrêter empêche les prochaines ouvertures ; fermer le panneau interrompt le parcours. Aucun défilement ni extraction d'annonces à ce stade.

## Garde-fous et limites

- Lecture uniquement des liens de recherche visibles sur la page Recherches, sans appel API, sans accès aux cookies ou identifiants, sans modification des favoris, sans enchère, sans communication externe. Permissions de site limitées aux deux hôtes Ricardo, scripting pour lire le DOM, storage uniquement pour garder l'identifiant du panneau pendant la session Chrome.
- Les recherches sont lues à chaque nouvelle détection, non copiées dans une base de données. Les liens exacts gardent leurs filtres. Les doublons strictement identiques sont ignorés. Une recherche représentée par un bouton sans lien, masquée ou chargée plus tard peut ne pas être détectée. Le nombre affiché est celui des liens reconnus, pas une garantie d'exhaustivité. L'utilisateur vérifie la liste avant de démarrer.
- En cas de challenge, connexion, page inattendue ou absence de marqueur normal de résultats, le parcours s'arrête, sans contournement, recharge automatique ou tentative de résoudre une vérification. Le CAPTCHA est toujours manuel. Respecter les conditions Ricardo.
- Le parcours reste actif uniquement pendant que le panneau est ouvert. Le fermer arrête les futurs changements de page ; une navigation déjà déclenchée peut se terminer. Les tests de V0.3 sont simulés et ne valident pas encore la structure HTML du compte réel. Le binaire Chromium n'est pas disponible dans l'environnement de développement. Pas de support Android/PWA à ce stade.

Tests de développement : `node --test tests/navigation.test.cjs`. Vérifications : manifeste, hôtes, page Recherches, liens autorisés, conservation des filtres, déduplication, cibles invisibles, challenge et marqueurs de résultats.
