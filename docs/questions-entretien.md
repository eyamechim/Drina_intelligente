# Préparation à l'entretien : questions probables et réponses courtes

À toi de reformuler avec tes mots. Le but est de **comprendre** chaque réponse : le jury pose
des questions sur TON code. Ouvre chaque classe citée et relis-la avant l'entretien.

## 1. Vue d'ensemble

**Présentez votre projet.**
Drina intelligente : une drina (nasse de pêche de Kerkennah) simulée envoie une sonde à chaque
poisson capturé. Le serveur notifie en direct le propriétaire (espèce, poids, drina) et lui permet
de consulter ses drinas, leur historique et leur position. Un propriétaire peut avoir plusieurs
drinas, chacune avec son GPS, et ne voit que les siennes.

**Quelles technologies et pourquoi ?**
UDP (sondes), JMS (diffusion des captures), JNDI (annuaire des ressources JMS), TCP (connexion
du propriétaire), RMI (statistiques de supervision). Chacune a un rôle précis, voir le tableau du README.

**Expliquez le trajet d'un poisson, de la drina à l'écran.**
`DrinaSimulator` envoie un paquet UDP → `UdpReceiver` le décode en `Capture` → vérification que la
drina est enregistrée (`OwnerRepository`) → `CaptureStore` (historique) → `CapturePublisher` publie sur
le Topic JMS → `JmsBridge` (abonné) → `TcpGateway` pousse le JSON aux appareils connectés du bon
propriétaire → `DashboardView` affiche la notification.

**Les capteurs sont-ils réels ?**
Non, simulés (type et poids aléatoires). C'est assumé : le sujet évalue l'architecture répartie.
Un vrai capteur enverrait le même paquet UDP, le serveur ne changerait pas.

## 2. Sockets

**Pourquoi UDP pour les sondes ?**
Messages courts et fréquents, pas besoin de connexion ni de garantie : léger, adapté à des capteurs.
Limites : un paquet peut se perdre, et rien n'authentifie l'émetteur (n'importe qui peut envoyer une
fausse capture pour une drina enregistrée). Amélioration : clé secrète ou signature par drina.

**Différence TCP / UDP ?**
TCP : connexion, fiable, ordonné, flux. UDP : sans connexion, pas de garantie, plus léger.
On utilise TCP pour le propriétaire car il faut une session (login) et des messages fiables.

**Comment la passerelle TCP gère plusieurs clients ?**
`ServerSocket.accept()` en boucle ; chaque client est confié à un thread du pool
(`ExecutorService`) via `ClientSession`. Les sessions connectées sont rangées par propriétaire
dans une `ConcurrentHashMap`.

**Quel est votre protocole ?**
Une ligne JSON par message (`login`, `drinas`, `historique`, `logout` ; le serveur pousse `capture`).
Simple à lire, à tester et réutilisable par un client mobile.

## 3. JMS et JNDI

**Pourquoi un Topic et pas une Queue ?**
Topic = publish/subscribe : chaque abonné reçoit chaque message (passerelle, supervision...).
Dans une Queue, un message n'est consommé que par un seul consommateur.

**À quoi sert JNDI ici ?**
C'est l'annuaire : le code fait `lookup("ConnectionFactory")` et `lookup("captures")`. L'adresse du
broker n'est que dans `jndi.properties` ; changer de broker ne change pas le code.

**Pourquoi un broker embarqué ?**
Pas d'installation d'ActiveMQ : `EmbeddedBroker` le démarre dans le serveur. En production il
serait un service séparé.

**À quoi servent les propriétés du message et les sélecteurs ?**
Le publisher ajoute `ownerId`, `drinaId`, `rare`, `poidsGrammes`... Un abonné peut filtrer côté broker
avec un sélecteur (ex. `rare = true`).

**Abonnement durable ou non ?**
Le nôtre n'est pas durable : un abonné déconnecté perd les messages émis pendant son absence.
Amélioration : abonnement durable (clientID + nom d'abonnement) ou persistance du broker.

**Pourquoi `synchronized` dans `CapturePublisher` ?**
Une `Session` JMS n'est pas thread-safe ; on s'assure qu'un seul thread l'utilise à la fois.

**Pourquoi la passerelle passe-t-elle par JMS plutôt que d'être appelée directement ?**
Découplage : le serveur publie sans connaître les destinataires. Ajouter un nouvel abonné (SMS,
base de données...) n'exige aucun changement côté publication.

## 4. RMI

**Comment fonctionne RMI ?**
Interface qui étend `Remote` (`DrinaService`), chaque méthode déclare `RemoteException`. Le serveur
exporte l'objet (`UnicastRemoteObject`) et l'enregistre dans un Registry (`rebind`). Le client fait
`lookup` et obtient un stub : appeler une méthode du stub exécute la méthode sur le serveur.

**Pourquoi `Serializable` ?**
Les objets passés ou retournés (`Capture`, `Espece`, les `Map`) traversent le réseau ; ils sont
sérialisés en octets.

**JMS ou RMI, quand utiliser lequel ?**
JMS : le serveur pousse l'information quand un événement arrive (asynchrone, plusieurs abonnés).
RMI : le client demande une donnée et attend la réponse (synchrone, comme un appel local).

**Pourquoi un port fixe pour l'objet RMI ?**
Par défaut RMI exporte l'objet sur un port aléatoire, ce qui bloque derrière Docker ou un pare-feu.
On l'exporte sur le même port que le Registry (1099).

## 5. Concurrence

**Où utilisez-vous des threads ?**
Un thread par drina simulée, un pour le récepteur UDP, un par client TCP (pool), le thread de
l'abonné JMS, et des threads en arrière-plan côté interface (`Task`).

**Où y a-t-il de la synchronisation et pourquoi ?**
`CaptureStore` : écrit par le thread UDP, lu par les threads TCP/RMI → méthodes `synchronized`.
`CapturePublisher` (Session JMS) et `ClientSession.envoyer` (deux threads peuvent écrire sur la même
socket). Listes de sessions : `CopyOnWriteArrayList`.

**Que se passe-t-il quand un client se déconnecte brutalement ?**
La lecture lève une `IOException`, le `finally` appelle `fermer()` qui retire la session de la liste.
Si l'envoi échoue, `diffuserCapture` ferme la session.

## 6. Sécurité

**Comment sont stockés les mots de passe ?**
Jamais en clair : PBKDF2-HMAC-SHA256, 65 536 itérations, sel aléatoire par utilisateur
(`PasswordHasher`). La vérification compare les hash à temps constant (`MessageDigest.isEqual`).
Une tentative échouée est ralentie d'une seconde.

**Un propriétaire peut-il voir les drinas d'un autre ?**
Non. Le serveur associe la session à un `ownerId` ; il ne pousse que ses captures et refuse
l'historique d'une drina qui n'est pas la sienne (même message "Drina inconnue" dans les deux cas).

**Quelles sont les limites de sécurité ?**
La liaison TCP n'est pas chiffrée (le mot de passe circule en clair sur le réseau) : SSL/TLS serait la suite.
Les sondes UDP ne sont pas authentifiées. Les comptes viennent d'un fichier CSV de démonstration.

## 7. Interface JavaFX

**Pourquoi ne pas faire le réseau dans le thread de l'interface ?**
Une opération lente figerait la fenêtre. Le login et les appels RMI s'exécutent dans une `Task`
(thread séparé) ; le résultat revient via `setOnSucceeded`.

**Comment les messages réseau mettent-ils à jour l'interface ?**
JavaFX n'autorise la modification de l'interface que depuis le thread JavaFX. `GatewayClient`
reçoit un `Executor` (`Platform::runLater`) pour rappeler les listeners sur ce thread.

**Pourquoi `OwnerFxLauncher` en plus de `OwnerFxApp` ?**
Lancer directement une classe qui étend `Application` depuis l'IDE sans module-path donne
"JavaFX runtime components are missing". Le launcher (qui n'étend pas Application) l'évite.

## 8. Architecture et déploiement

**Comment avez-vous rendu l'architecture extensible ?**
Interface `CaptureListener` : le récepteur UDP notifie des listeners ; ajouter un comportement = écrire
un listener. Packages organisés par rôle (model, server, jms, rmi, gateway, client, fx, security).

**Que fait Docker dans votre projet ?**
`docker compose up` construit et lance le serveur (broker, UDP, RMI, passerelle) dans un conteneur.
Les ports 9876/udp, 1099, 61616 et 9090 sont exposés ; le broker écoute sur 0.0.0.0 dans le conteneur
(`-Ddrina.broker.bind`).

**Que se passerait-il avec 1000 drinas ?**
L'historique est en mémoire (10 000 captures max) : il faudrait une base de données. Un thread par
client TCP ne passe pas à très grande échelle : pool borné ou NIO. Le broker JMS serait un service
séparé, éventuellement en cluster.

**Pourquoi pas CORBA ?**
Il demande JDK 8 (CORBA a été retiré de Java 11) alors que le projet est en Java 17+, et RMI + TCP
couvrent déjà le besoin d'appels distants. Le sujet demande au moins deux technologies ; on en utilise cinq.

## 9. Travail d'équipe (à adapter)

**Qui a fait quoi ?**
Répondre avec les contributions réelles de chacun, cohérentes avec le tableau "Équipe" du README
et l'historique des commits GitHub.

---

## Checklist avant l'entretien et avant le dépôt

- [ ] Tu sais lancer : `ServerMain`, `OwnerFxLauncher`, `SimulatorMain` (dans cet ordre) sans aide.
- [ ] Tu as relu `UdpReceiver`, `CapturePublisher`, `JmsBridge`, `TcpGateway`, `DrinaServiceImpl`, `LoginView`.
- [ ] Tu peux dessiner l'architecture de tête (diagramme du README).
- [ ] README : noms du binôme, contributions, captures d'écran ajoutées.
- [ ] GitHub : commits réguliers des DEUX membres, `.gitignore` en place (pas de `target/`, `.idea/`).
- [ ] Vidéo : 2 à 3 minutes, démo incluse.
- [ ] Dépôt : dossier compressé avec la vidéo + lien GitHub, **avant dimanche 06/12 à 23h59**.
