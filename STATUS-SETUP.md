# War Contry — supervision des services

## Fichiers
- `status/index.html` : page privée par URL (aucun lien ajouté au menu).
- `status-worker.js` : API de supervision.

## Déploiement Cloudflare
1. Créer un nouveau Worker nommé `warcontry-status` et y coller `status-worker.js`.
2. Créer un namespace KV, par exemple `WARCONTRY_STATUS`.
3. Dans Worker > Settings > Bindings, ajouter un binding KV nommé exactement `STATUS_KV` vers ce namespace.
4. Dans Worker > Settings > Variables and Secrets, ajouter un secret `STATUS_ADMIN_TOKEN` avec un long jeton aléatoire privé. Ne jamais le mettre dans le site.
5. Déployer. L'adresse attendue par la page est `https://warcontry-status.mr-mystermm.workers.dev`. Si Cloudflare donne une autre adresse, modifier `STATUS_API` dans `status/index.html`.
6. Déployer le site GitHub Pages normalement.

## Vérifications automatiques
- Minecraft : interrogation publique de `play-warcontry.fr` via l'API mcsrvstat.us.
- Site : requête HTTP sur `https://play-warcontry.com/`.
- Worker comptes : endpoint `/me` (HTTP 401 sans session est considéré comme une réponse saine).
- Worker votes : endpoint public `/leaderboard`.

Le résultat Minecraft dépend du service tiers mcsrvstat.us. Une panne de ce service peut donc donner un faux négatif. Les workers sont testés par leurs endpoints publics, pas par l'accès direct à leur base de données.

## Forcer un statut (appel privé)
Utiliser l'URL `https://warcontry-status.mr-mystermm.workers.dev/admin/override` en POST avec l'en-tête `Authorization: Bearer VOTRE_SECRET` et un JSON :
`{"service":"minecraft","status":"maintenance","message":"Maintenance prévue jusqu'à 22 h."}`
Services : `minecraft`, `website`, `accounts`, `votes`.
Statuts : `operational`, `maintenance`, `outage`, `degraded`.
Pour retirer un override, envoyer le même endpoint avec `status:"operational"` et sans message.

Ajouter un incident à l'historique : POST sur `/admin/incident` avec `{"title":"Maintenance réseau","message":"Intervention en cours.","status":"maintenance"}`.
Effacer l'historique : DELETE sur `/admin/incident`.

## Important
Le site est volontairement non lié depuis la navigation, mais une URL non publiée n'est pas une authentification. La page affiche uniquement des informations publiques ; garder le secret d'administration hors du dépôt et du navigateur.
