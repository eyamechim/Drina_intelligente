# Les trois alertes de la drina

Ali a installé « Drina Nord » en mer (seuil d'alerte : 10 poissons). Le système distingue **trois situations**, chacune avec sa propre détection :

## 1. 🎣 Drina pleine — « Ya wkhaya, ija hez drintek ! »
Sonde → UDP 9876 (`id;ESPECE;poids;ts`) → serveur → historique + topic JMS `captures` → `WebJmsBridge` → `AlerteService.traiter`. Le service compte les poissons du cycle (depuis la dernière récupération) : à 80 % du seuil, « bientôt pleine » ; au seuil, alerte **PRETE** (une fois par cycle). Fin : bouton « J'ai récupéré la drina ».

## 2. 🦈 De3ech — « Ya wkhaya, rod belek ala hwayetek ! »
Le De3ech est un **poisson prédateur** : s'il reste dans la drina, il mange les autres poissons. La sonde le signale en UDP sur le port 9877 : `idDrina;DE3ECH;poidsGrammes;timestampMs` (il n'est pas compté comme une prise).
`AlerteService.traiterDe3ech` : alerte immédiate (nombre de poissons en danger et leur poids), puis **rappel urgent chaque minute** (10 au maximum) tant que le pêcheur ne l'a pas retiré. Fin : bouton « J'ai retiré le De3ech » (alerte de confirmation : nombre de poissons sauvés).

## 3. 🚨 Msiba — « Ya wkhaya, rod belek! Fama chkoun hazlek drintek, rahi be3det ... m ! »
Vol ou déplacement anormal. La sonde GPS envoie sa position : `idDrina;POS;latitude;longitude;timestampMs` (port 9877). Si la drina est à plus de **50 m** de la position enregistrée (`RAYON_MSIBA_METRES`), alerte **MSIBA** immédiate (les « ... » du message sont remplacés par la distance en mètres), puis rappel toutes les 2 min tant qu'elle est loin. Quand elle revient à moins de 50 m : message de fin.

## Tester
- `com.drina.web.WebMain` puis http://localhost:8080 (`ali@drina.tn` / `ali123`), page d'une drina : boutons « Scénario : la drina se remplit », « un De3ech entre dans la drina », « on déplace / vole la drina ». Les données passent par le vrai circuit UDP → serveur → alerte → navigateur.
- Sonde externe : `echo -n "1;DE3ECH;1500;$(date +%s000)" > /dev/udp/localhost/9877` ou `echo -n "1;POS;34.743;11.198;$(date +%s000)" > /dev/udp/localhost/9877`.
- API : `GET /api/alertes`, `POST /api/drinas/{id}/scenario` (`{"type":"prete"|"de3ech"|"msiba"}`), `POST /api/drinas/{id}/recuperation`, `POST /api/drinas/{id}/de3ech` (retrait).

## Limites
Capteurs simulés. Détections De3ech et GPS en UDP direct vers le site (pas via JMS, pour ne pas modifier `jndi.properties`). L'état « De3ech présent » est en mémoire (perdu au redémarrage du serveur). « m » dans le message Msiba est interprété comme des mètres.
