# 🐟 Drina intelligente

Application répartie en **Java** qui simule une **drina connectée** : la *drina* est la nasse
traditionnelle en bois ou en palmes utilisée pour la pêche sur l'archipel de **Kerkennah**
(gouvernorat de Sfax). Chaque fois qu'un poisson entre dans une drina, une sonde envoie
l'information au serveur, qui **notifie en direct le propriétaire** (espèce, poids, heure, numéro
de la drina) et lui permet de consulter des **statistiques** de pêche.

> Projet réalisé dans le cadre du mini-projet *Développement d'applications réparties*
> (LSI 3, Faculté des Sciences de Sfax, 2026-2027).

> ⚠️ **Les capteurs sont simulés** : le type et le poids des poissons sont générés aléatoirement
> par un simulateur. L'objectif du projet est l'architecture distribuée, pas la détection réelle.

## Fonctionnalités

- Plusieurs drinas simulées en parallèle (un thread par drina) qui envoient leurs sondes.
- **Notification en direct** au propriétaire à chaque poisson capturé.
- **Alerte spéciale** (affichage en rouge + bip) pour les **espèces rares** (ex. mérou).
- **Filtrage des notifications** : toutes, espèces rares seulement, poids supérieur à 1 kg
  (sélecteurs JMS, modifiables sans redémarrer l'application).
- **Statistiques** : total de poissons, poids total, répartition par espèce et par drina
  (histogrammes), rafraîchies automatiquement.
- Serveur **déployable avec Docker** (`docker compose up`).
- **Comptes propriétaires** (email + mot de passe, haché avec PBKDF2 et un sel) ; **plusieurs drinas par propriétaire**, chacune avec sa **position GPS** ; un propriétaire ne voit et ne reçoit que **ses** drinas (le serveur signale aussi deux drinas trop proches).
- **Espace propriétaire JavaFX** (`OwnerFxLauncher`) : connexion, liste de ses drinas (poissons, poids, GPS), historique de la drina sélectionnée, notifications en direct, ouverture de la position sur une carte.
- **Supervision globale JavaFX** (`SupervisionFxLauncher`) : notifications JMS de toutes les drinas et statistiques RMI.
- Clients console disponibles pour le test.
- **Site web** (ajout, voir la section « Site web ») : inscription / connexion, création et gestion de ses drinas, page individuelle par drina, temps réel. Il s'appuie sur le serveur existant sans le remplacer.

## Architecture

```mermaid
flowchart LR
    subgraph SIM["Simulateur de drinas"]
        D1[Drina 1]
        D2[Drina 2]
        D3[Drina N]
    end

    subgraph SRV["Serveur central"]
        RX[UdpReceiver]
        REG[Registre proprietaires et drinas]
        ST[CaptureStore - historique]
        PUB[CapturePublisher]
        BRK[(Broker ActiveMQ :61616)]
        BR[JmsBridge]
        GW[Passerelle TCP :9090]
        RMI[RMI Registry :1099]
    end

    ESP[Espace proprietaire - JavaFX]
    ADM[Supervision globale - JavaFX]
    JNDI[/jndi.properties/]

    D1 & D2 & D3 -->|"UDP :9876 (sondes)"| RX
    RX -->|"drina enregistree ?"| REG
    RX --> ST
    RX --> PUB
    PUB -->|"publie"| BRK
    BRK -->|"Topic captures"| BR
    BRK -->|"Topic captures"| ADM
    BR --> GW
    GW <-->|"TCP + JSON : login, drinas, notifications"| ESP
    GW --> ST
    ADM -->|"RMI : statistiques"| RMI
    RMI --> ST
    PUB -.->|lookup| JNDI
    BR -.->|lookup| JNDI
    ADM -.->|lookup| JNDI
```

### Rôle et justification de chaque technologie

| Technologie | Rôle dans le projet | Pourquoi ce choix |
|---|---|---|
| **UDP** (Socket) | Drina → serveur : envoi des sondes | Messages courts et fréquents, une sonde perdue n'est pas grave : UDP est léger et sans connexion, adapté à des capteurs. |
| **TCP** (Socket) | Serveur ↔ espace propriétaire : connexion, liste des drinas, historique, notifications poussées (une ligne JSON par message, un thread par client) | Connexion fiable et durable, plusieurs clients simultanés, identification du propriétaire avant tout échange. |
| **JMS** (Topic, ActiveMQ) | Serveur → abonnés (passerelle TCP, supervision) : diffusion des captures | Le serveur *publie* sans connaître les destinataires ; **Topic** car plusieurs abonnés (passerelle TCP, supervision...) doivent recevoir chaque message. La passerelle TCP est un abonné JMS qui redistribue chaque capture au bon propriétaire. Les **sélecteurs JMS** permettent le filtrage côté broker. |
| **JNDI** | Annuaire des ressources JMS (`ConnectionFactory`, topic `captures`) | Le code utilise des noms logiques ; l'adresse du broker n'est écrite que dans `jndi.properties`. |
| **RMI** | Propriétaire → serveur : statistiques et historique | Le propriétaire *demande* une donnée et attend la réponse (appel synchrone, comme une méthode locale) : modèle *pull*, complémentaire du *push* de JMS. |

### Organisation des packages

```
com.drina
├── model        Capture, Espece, Owner, DrinaInfo
├── simulator    DrinaSimulator, SimulatorMain (sondes UDP)
├── security     PasswordHasher (PBKDF2)
├── server       UdpReceiver, CaptureStore, OwnerRepository, EmbeddedBroker, ServerMain
├── gateway      TcpGateway, JmsBridge, GatewayTestClient
├── jms          JndiResources, CapturePublisher, CaptureSubscriber
├── rmi          DrinaService (interface distante), DrinaServiceImpl, RmiServer, DrinaClient
├── owner        OwnerConsoleMain, StatsConsoleMain (clients console)
├── client       GatewayClient (client TCP de la passerelle : login, drinas, historique, notifications)
└── fx           OwnerFxLauncher, LoginView, DashboardView (espace propriétaire JavaFX)
                 SupervisionFxLauncher, SupervisionFxApp (supervision globale JavaFX)
```

**Extensibilité** : le récepteur UDP notifie des `CaptureListener`. Ajouter un comportement
(journalisation, base de données, alerte SMS...) revient à écrire un listener, sans modifier le reste.

## Prise en main

### Prérequis

- JDK 17 ou supérieur (JavaFX 21 est téléchargé automatiquement par Maven)
- Maven (ou un IDE avec Maven intégré : IntelliJ IDEA, Eclipse, VS Code)
- Aucune installation d'ActiveMQ : le broker est **embarqué** dans le serveur.

### Lancement (dans cet ordre)

Avec un IDE : ouvrir le dossier comme projet Maven, puis exécuter les classes `main` :

1. `com.drina.server.ServerMain` : broker JMS + récepteur UDP + service RMI
2. `com.drina.fx.OwnerFxLauncher` : espace propriétaire (connexion par email + mot de passe) et/ou
   `com.drina.fx.SupervisionFxLauncher` : supervision globale (JMS + RMI)
3. `com.drina.simulator.SimulatorMain` : simule les drinas (3 par défaut)

Comptes de démonstration (`src/main/resources/owners.csv`) :

| Email | Mot de passe | Drinas |
|---|---|---|
| `ali@drina.tn` | `ali123` | 1 (Drina Nord) et 2 (Drina Est) |
| `mounir@drina.tn` | `mounir123` | 3 (Drina Sud) |

Les drinas et leurs positions sont déclarées dans `src/main/resources/drinas.csv`. Un capteur
dont l'identifiant n'est pas enregistré est ignoré par le serveur.

Avec Maven en ligne de commande (un terminal par commande) :

```bash
mvn compile
mvn exec:java -Dexec.mainClass=com.drina.server.ServerMain
mvn exec:java -Dexec.mainClass=com.drina.fx.OwnerFxLauncher
mvn exec:java -Dexec.mainClass=com.drina.simulator.SimulatorMain
```

Arguments optionnels : `SimulatorMain [hôte] [port] [nbDrinas]`, `SupervisionFxLauncher [hôteServeur]` (l'hôte se saisit dans la fenêtre de connexion pour `OwnerFxLauncher`).

### Clients console (test)

- `com.drina.owner.OwnerConsoleMain ["drinaId = 2"]` : notifications JMS, avec filtre optionnel.
- `com.drina.owner.StatsConsoleMain` : menu de requêtes RMI.

### Utilisation

**Espace propriétaire (`OwnerFxLauncher`)** : se connecter, sélectionner une drina pour voir son historique, ouvrir sa position sur la carte ; les notifications arrivent à droite à chaque poisson (espèces rares en rouge).

**Supervision globale (`SupervisionFxLauncher`)** : notifications de toutes les drinas, filtrables (menu déroulant) ; statistiques mises à jour toutes les 3 secondes.

## Site web

Partie ajoutée **en plus** du projet : tout ce qui existait (`ServerMain`, JavaFX, clients console, RMI, TCP, JMS...) reste inchangé et fonctionne comme avant. Le site vit dans le package `com.drina.web` et le dossier `src/main/resources/web`.

Lancer `com.drina.web.WebMain` (à la place de `ServerMain` : mêmes composants + le site), puis ouvrir **http://localhost:8080**.
`WebMain [portUdp] [portWeb]`. Les drinas de démonstration ont une sonde simulée activée automatiquement ; `SimulatorMain` reste utilisable.

- Compte de démo : `ali@drina.tn` / `ali123`, ou « Créer un compte ». Chaque utilisateur ne voit que **ses** drinas.
- « + Nouvelle drina » : nom, description, matériau, couleur, position GPS (clic sur la carte). L'option « sonde simulée » fait envoyer des captures UDP par le serveur ; sinon une sonde externe envoie `idDrina;ESPECE;poidsG;timestampMs` au port 9876.
- Comptes et drinas du site : `data/registry.json` ; historique : `data/captures.csv` (dossier modifiable avec `-Ddrina.data=...`). Supprimer `data/` pour revenir aux données de démonstration (`owners.csv`, `drinas.csv`).
- La carte (OpenStreetMap/Leaflet) et les polices Google demandent Internet ; sans Internet le site reste utilisable (aperçu schématique + saisie des coordonnées).

**Comment le site s'insère dans l'existant**

| Nouvelle classe (`com.drina.web`) | Étend / réutilise |
|---|---|
| `WebRegistry` | sous-classe de `OwnerRepository` (inscription, drinas modifiables, sauvegarde JSON) |
| `WebCaptureStore` | sous-classe de `CaptureStore` (historique long persistant, statistiques détaillées) |
| `WebJmsBridge` | un abonné JMS de plus au topic `captures` (comme `JmsBridge`) |
| `WebMain` | mêmes composants que `ServerMain` + `WebServer` |
| `SondeSimulee`, `SimulatorManager` | sondes simulées intégrées, même principe que `DrinaSimulator` |
| `ApiHandler`, `WebServer`, `WebEventHub`, `SessionManager`... | API REST, fichiers du site, temps réel (Server-Sent Events) |

Chaîne de données : sonde (UDP) → `UdpReceiver` → `CaptureStore` + `CapturePublisher` (JMS) → `WebJmsBridge` → `WebEventHub` → navigateur (SSE `/api/events`). Le navigateur appelle l'API REST (`/api/auth/*`, `/api/drinas`, `/api/drinas/{id}`, `/api/dashboard`, `/api/public/stats`...).

Sécurité : mots de passe PBKDF2, sessions HttpOnly + SameSite=Strict, en-tête anti-CSRF, limitation des essais de connexion, validation côté serveur, échappement côté navigateur. Limites : HTTP non chiffré, données dans des fichiers (pas de base de données).

## Déploiement Docker (serveur)

Le serveur (broker JMS + récepteur UDP + services RMI et CORBA) peut s'exécuter dans un conteneur.
Prérequis : Docker Desktop.

```bash
docker compose up --build
```

Ports exposés : `9876/udp` (sondes), `1050` (CORBA/IIOP), `1099` (RMI), `61616` (JMS), `9090` (passerelle TCP). Ensuite, sur la machine hôte,
lancer normalement `OwnerApp` et `SimulatorMain` : ils se connectent à `localhost`.
Arrêt : `docker compose down`. Ne pas lancer `ServerMain` en local en même temps (ports déjà utilisés).
Les MBeans de diagnostic internes de l'ORB sont désactivés pour éviter l'échec GMBAL à l'initialisation ; les appels CORBA/IIOP restent actifs.

## Captures d'écran

<!-- Ajouter ici des captures de l'application en fonctionnement, par exemple :
![Tableau de bord](docs/capture-dashboard.png) -->

## Limites et perspectives

- Capteurs simulés (le type de poisson est tiré aléatoirement).
- La communication TCP n'est pas chiffrée (mot de passe en clair sur le réseau) : SSL serait la suite logique. Les sondes UDP ne sont pas authentifiées.
- Les comptes sont chargés depuis un fichier CSV (pas d'inscription).
- L'abonnement JMS n'est pas durable : un propriétaire déconnecté ne reçoit pas les notifications émises pendant son absence.
- Historique conservé en mémoire (perdu à l'arrêt du serveur) : une base de données serait la suite logique.
- Pistes : application mobile Android (le protocole TCP/JSON est déjà prêt), API météo/marées, SSL, abonnement durable JMS.

## Équipe

| Membre | Contributions principales |
|---|---|
| **[Nom Prénom 1]** | _À compléter (ex. simulateur UDP, serveur, JMS/JNDI)_ |
| **[Nom Prénom 2]** | _À compléter (ex. service RMI, interface JavaFX, documentation)_ |

Encadrantes : Amal ABID, Zeineb DAOUD.

### Alertes : drina pleine, De3ech et Msiba (ajout)

Trois situations **différentes**, avec chacune sa détection, sa logique et sa notification (voir `docs/scenario-drina-prete.md`) :

| Alerte | Situation | Détection | Message |
|---|---|---|---|
| 🎣 **Drina pleine** | il est temps de récupérer les poissons | nombre de poissons du cycle ≥ seuil de la drina (flux de captures JMS) | « Ya wkhaya, ija hez drintek ! 🎣😂 » + variante |
| 🦈 **De3ech** | un poisson **prédateur** est dans la drina et mange les autres | la sonde le détecte : UDP `idDrina;DE3ECH;poidsG;timestampMs` (port 9877) ; rappel urgent chaque minute jusqu'au retrait | « Ya wkhaya, rod belek ala hwayetek ! 😂 » |
| 🚨 **Msiba** | la drina a été **déplacée ou volée** | GPS de la sonde : UDP `idDrina;POS;lat;lon;timestampMs` (port 9877), > 50 m de la position enregistrée | « Ya wkhaya, rod belek! Fama chkoun hazlek drintek, rahi be3det 222 m ! 😱 » |

Chaîne : sonde → UDP → serveur → `AlerteService` → Server-Sent Events → fenêtre d'alerte (couleur, animation et son propres à chaque type), page « Alertes », bandeaux du tableau de bord. Journal : `data/alertes.jsonl`.
Sur la page d'une drina : « J'ai récupéré la drina », « J'ai retiré le De3ech » et trois boutons de scénario de démonstration.
#   P r o j e t t _ D r i n a _ I n t e l l i g e n t e  
 #   D r i n a _ i n t e l l i g e n t e  
 