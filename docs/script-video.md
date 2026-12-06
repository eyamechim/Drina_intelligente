# Script de la capsule vidéo (2 à 3 minutes, cible : 2 min 45)

Environ 380 mots. À adapter avec tes mots : lis-le deux fois puis parle naturellement.
Remplace [Prénom 1]/[Prénom 2] et répartis la parole entre les deux membres du binôme.

## 0:00 – 0:20 | Introduction (face caméra ou diapo titre)
**[Prénom 1]** : « Bonjour, nous sommes [Prénom 1] et [Prénom 2], étudiants en LSI 3.
Notre projet s'appelle *Drina intelligente*. La drina est la nasse traditionnelle utilisée pour
la pêche à Kerkennah. Le problème : le pêcheur ne sait pas ce qui est entré dans ses drinas
tant qu'il ne les a pas relevées. Notre application l'avertit en direct, à chaque poisson. »

## 0:20 – 1:05 | Architecture (afficher le diagramme du README)
**[Prénom 2]** : « Les drinas, simulées chez nous, envoient une sonde en **UDP** : des messages
courts et fréquents, pour lesquels UDP est léger et suffisant. Le serveur vérifie que la drina est
enregistrée et à quel propriétaire elle appartient, puis publie la capture sur un **Topic JMS**.
On a choisi un Topic car plusieurs abonnés doivent recevoir le même message. La passerelle
**TCP** est l'un de ces abonnés : elle redistribue chaque capture au bon propriétaire, connecté
avec son email et son mot de passe, haché côté serveur. Les ressources JMS sont récupérées par
**JNDI** : le code ne connaît que des noms logiques. Enfin, **RMI** permet à l'écran de
supervision de demander des statistiques : JMS pousse l'information, RMI la demande. »

## 1:05 – 2:15 | Démonstration (enregistrement d'écran)
**[Prénom 1]** : « Je lance le serveur. Je me connecte en tant qu'Ali : il voit ses deux
drinas, avec le nombre de poissons, le poids et la position GPS. Je lance le simulateur :
les notifications arrivent en direct, les compteurs se mettent à jour, et en sélectionnant
une drina on voit son historique. Je peux ouvrir sa position sur la carte. Maintenant je me
connecte en tant que Mounir : il ne voit que sa drina, jamais celles d'Ali. Enfin,
l'écran de supervision affiche toutes les drinas et les statistiques par RMI. »
*(Pendant la démo : montrer brièvement les consoles du serveur et du simulateur.)*

## 2:15 – 2:40 | Répartition et organisation
**[Prénom 2]** : « Nous avons travaillé en binôme sur GitHub, avec des commits réguliers.
[Prénom 1] s'est occupé de [...], et moi de [...]. Le code est organisé en packages par rôle,
des listeners permettent d'ajouter facilement des fonctionnalités, et le serveur se déploie
en une commande avec Docker. »

## 2:40 – 2:55 | Limites et perspectives
**[Prénom 1]** : « Les capteurs sont simulés. Pour aller plus loin : chiffrer la communication
avec SSL, ajouter une base de données et une application mobile. Merci de votre attention ! »

---

## Conseils d'enregistrement
- Enregistrement d'écran sous Windows : **Win + G** (Xbox Game Bar) ou OBS Studio.
- Mets la police de l'IDE en grand, ferme les onglets inutiles.
- Prépare tout avant : serveur, applications et simulateur doivent démarrer sans surprise. Fais un essai complet.
- Montre la démo pendant que tu parles ; la vidéo ne doit pas être une simple lecture de diapos.
- Durée entre 2:00 et 3:00 : chronomètre-toi.
- Vérifie le son avant d'exporter, puis le fichier final.
