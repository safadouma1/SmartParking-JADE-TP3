# 🚗 Smart Parking — Système multi-agent JADE

Parking intelligent géré **automatiquement** par un **système multi-agent JADE** : des voitures, des places, un
gestionnaire, une caisse et un **assistant IA** qui communiquent uniquement par **messages FIPA-ACL**.

- 🤖 **LLMManagerAgent** : comprend les demandes en français (« une place électrique près de la sortie pour 2 h ») et raisonne sur les préférences ;
- ⚙️ **ParkingManagerAgent** : gère réellement les places et les réservations par **négociation Contract Net** ;
- 🧭 **PathFinder (A\*)** : calcule les trajets entrée → place → sortie en évitant piliers et travaux ;
- 📚 **RAG** : fournit les informations sur les règles, les tarifs et les services.

Le tout avec un **tableau de bord Java Swing** (page *AI Assistant*), une **vue 3D** dans le navigateur et une **architecture dynamique** qui montre les messages en direct.

📐 **Le projet, les technologies, l'architecture technique et l'architecture métier sont expliqués dans [`docs/Architecture_SmartParking.html`](docs/Architecture_SmartParking.html)** (à télécharger puis ouvrir dans un navigateur).

![Java](https://img.shields.io/badge/Java-11%2B-orange?logo=openjdk&logoColor=white)
![JADE](https://img.shields.io/badge/JADE-4.6-blue)
![FIPA-ACL](https://img.shields.io/badge/FIPA--ACL-messages-6f42c1)
![Contract Net](https://img.shields.io/badge/négociation-Contract%20Net-orange)
![Swing](https://img.shields.io/badge/interface-Java%20Swing-green)
![3D](https://img.shields.io/badge/3D-Three.js-black?logo=three.js)
![Agents](https://img.shields.io/badge/agents-5%20types-brightgreen)
![LLM](https://img.shields.io/badge/assistant-LLM%20%2B%20RAG-7c3aed)
![A*](https://img.shields.io/badge/trajets-A*-c2185b)

## 🎬 Démonstration

![Démonstration de Smart Parking](docs/demo.gif)

▶️ **[Voir la vidéo en qualité HD (MP4, 1 min 26)](docs/demo-SmartParking.mp4)**

---

## 📑 Sommaire

1. [L'idée en 30 secondes](#-1-lidée-en-30-secondes)
2. [Les fonctionnalités](#-2-les-fonctionnalités)
3. [Les 5 agents, le RAG et le PathFinder A*](#-3-les-5-agents-le-rag-et-le-pathfinder-a)
4. [L'architecture](#-4-larchitecture)
5. [Comment ça marche : le voyage d'une voiture](#-5-comment-ça-marche--le-voyage-dune-voiture)
6. [La négociation : le Contract Net](#-6-la-négociation--le-contract-net)
7. [Les messages FIPA-ACL](#-7-les-messages-fipa-acl)
8. [Les pages jaunes (DF)](#-8-les-pages-jaunes-df)
9. [Le calcul du prix](#-9-le-calcul-du-prix)
10. [Les interfaces](#-10-les-interfaces)
11. [Installer et lancer](#-11-installer-et-lancer)
12. [Les fichiers du projet](#-12-les-fichiers-du-projet)
13. [Le code expliqué](#-13-le-code-expliqué)
14. [Tester le projet](#-14-tester-le-projet)
15. [Dépannage](#-15-dépannage)
16. [Documentation](#-16-documentation)
17. [Questions de soutenance](#-17-questions-de-soutenance)
18. [Pour aller plus loin](#-18-pour-aller-plus-loin)
19. [Auteurs et licences](#-19-auteurs-et-licences)

---

## 💡 1. L'idée en 30 secondes

> Un parking de **10 places** est géré **automatiquement**. Personne ne surveille : chaque élément est un
> **agent JADE**, un petit programme autonome qui décide seul et communique **uniquement par messages**.
>
> Le conducteur écrit sa demande à l'**assistant IA**, qui comprend ses **préférences** (type de place, proche de l'entrée
> ou de la sortie, moins chère, durée) en s'aidant du **RAG**. Le **gestionnaire** lance alors un **appel d'offres (Contract Net)** :
> chaque place libre répond avec un **coût** (trajet A\* + respect des préférences), et **le plus petit coût gagne**.
> La voiture suit le **trajet A\*** jusqu'à sa place. Quand elle part, la **caisse** calcule le prix selon le type de place.

| 🟩 Vert | 🟥 Rouge | 🚪 Entrée | 💰 Tarif |
|:---:|:---:|:---:|:---:|
| place libre | place occupée | à gauche ; sortie à droite | de 0,250 à 0,750 DT par quart d'heure selon le type |

---

## ✨ 2. Les fonctionnalités

| | Fonctionnalité | Détail |
|---|---|---|
| 🤖 | **5 types d'agents JADE** | voiture, place (×10), gestionnaire, caisse, **assistant IA** |
| 🧠 | **Assistant IA (LLMManagerAgent)** | comprend une demande en français, raisonne sur les préférences, explique son raisonnement ; LLM optionnel (Groq / Ollama), sinon règles |
| 📚 | **RAG** | répond sur le règlement, les tarifs et les services à partir de 4 documents (TF-IDF + cosinus) |
| 🧭 | **PathFinder A\*** | trajets entrée → place → sortie sur une grille 7×15, en évitant piliers et travaux |
| 🅿️ | **4 types de places** | standard, PMR (réservée PMR), électrique (borne 22 kW), couverte ; un tarif par type |
| 📨 | **Communication FIPA-ACL** | REQUEST, INFORM, CFP, PROPOSE, ACCEPT, REJECT, REFUSE, AGREE, QUERY_REF |
| 🔨 | **Négociation Contract Net** | chaque place calcule un coût selon les préférences ; le plus petit coût gagne |
| 📒 | **Pages jaunes (DF)** | les agents se trouvent par service, sans connaître les noms à l'avance |
| 🔒 | **Jamais deux voitures sur une place** | une seule enchère à la fois + réservation + `FAILURE` si conflit |
| 🚫 | **Parking complet** | la voiture reçoit `REFUSE « complet »` et repart |
| 💰 | **Paiement** | prix calculé par l'agent caisse au départ de la voiture |
| 🖥️ | **Tableau de bord Swing** | parking vert/rouge, Add a Car, Leave Parking, réservations, activité, statistiques |
| 🧊 | **Vue 3D** | voitures animées, barrières, paiements, dans le navigateur (Three.js) |
| 🏗️ | **Architecture dynamique** | les vrais messages entre agents, animés en direct, avec mode « étape par étape » |
| ▶️ | **Mode démo** | les voitures arrivent et repartent toutes seules |
| 🔍 | **Sniffer JADE** | voir les messages ACL dans l'outil officiel de JADE |

---

## 🤖 3. Les 5 agents, le RAG et le PathFinder A*

| Agent | Combien ? | Rôle, en une phrase | Ce qu'il dit |
|---|:---:|---|---|
| 🧠 **`LLMManagerAgent`** | 1 | L'assistant : il **comprend les demandes** et **raisonne sur les préférences**, puis demande la réservation au manager | *« Place électrique près de la sortie pour 2 h ? Je propose P5 : 6,000 DT. »* |
| 🚗 **`CarAgent`** | 1 par voiture | Une voiture : elle demande une place, se gare, paie et repart | *« Bonjour, je cherche une place ! »* |
| 🅿️ **`ParkingSpotAgent`** | 10 | Une place : elle sait seulement si elle est **libre** ou **occupée** | *« Je suis libre, à 3 pas de l'entrée. »* |
| ⚙️ **`ParkingManagerAgent`** | 1 | Le gestionnaire : il **gère réellement les places et les réservations** (Contract Net), guide les voitures (A\*) et pilote les interfaces | *« Qui a le plus petit coût ? … Place 5, c'est toi ! »* |
| 💰 **`PaymentAgent`** | 1 | La caisse : elle calcule le **prix selon le type de place** | *« 45 minutes en place standard ? 1,500 DT. »* |

Deux **modules Java** (ce ne sont pas des agents) leur rendent service :

| Module | Rôle | Utilisé par |
|---|---|---|
| 🧭 **`PathFinder`** (A\*) | calcule le plus court trajet sur la grille du parking (heuristique de Manhattan) | les places (distances), le manager (trajet envoyé à la voiture), l'assistant |
| 📚 **`KnowledgeBase`** (RAG) | retrouve les passages utiles dans `reglement.md`, `tarifs.md`, `services.md`, `fonctionnement.md` | l'assistant |

### 🧠 Comment l'assistant raisonne

1. Le manager lui envoie la question **et l'état des 10 places** (`REQUEST`, JSON) : l'assistant n'a pas d'autre accès au parking.
2. Il détecte l'**intention** (réserver, prix, disponibilité, information) et les **préférences** : type (`PMR`, `ELECTRIQUE`, `COUVERTE`…), critère (`PROCHE_ENTREE`, `PROCHE_SORTIE`, `MOINS_CHER`) et durée.
3. Il interroge le **RAG**, classe les places libres compatibles (coût A\*) et estime le prix.
4. Il répond (`INFORM`) avec son texte, son **raisonnement** et, s'il faut réserver, les préférences : **c'est le manager qui réserve**.

Avec un LLM (variable `LLM_API_KEY`, ou Ollama), le modèle fait ce travail en appelant 5 outils (`rechercher_documentation`, `etat_parking`,
`estimer_prix`, `calculer_trajet`, `reserver_place`). Sans LLM, ou si le LLM échoue, des **règles** prennent le relais : le projet marche toujours.

> **Personne ne connaît tout.** La voiture ne sait pas quelle place est libre ; la place ne connaît pas le prix.
> C'est en **s'envoyant des messages** qu'ils réussissent ensemble : c'est ça, un **système multi-agent**.

---

## 🏗️ 4. L'architecture

```mermaid
flowchart LR
    UI["🖥️ Interfaces<br/>Swing + 3D"] -- "GuiEvent<br/>(Add a Car / Leave / question)" --> M
    subgraph JADE["Plateforme JADE — Main-Container"]
        direction LR
        DF["📒 DF<br/>pages jaunes"]
        AMS["AMS<br/>gère les agents"]
        C["🚗 CarAgent<br/>(1 par voiture)"]
        M["⚙️ ParkingManagerAgent<br/>gestionnaire"]
        S["🅿️ ParkingSpotAgent ×10<br/>places"]
        P["💰 PaymentAgent<br/>caisse"]
        A["🧠 LLMManagerAgent<br/>assistant IA"]
        M -- "REQUEST question + places" --> A
        A -- "INFORM réponse + réserver" --> M
        C -- "REQUEST place + préférences" --> M
        M -- "CFP / ACCEPT / REJECT" --> S
        S -- "PROPOSE / REFUSE / INFORM" --> M
        C -- "REQUEST stationner / départ" --> S
        C -- "REQUEST prix" --> P
        M -. "QUERY_REF tarif" .-> P
        C -. "recherche" .-> DF
        M -. "recherche" .-> DF
    end
    A -. "appel Java" .-> RAG["📚 RAG<br/>règles · tarifs · services"]
    M -. "appel Java" .-> PF["🧭 PathFinder A*"]
    S -. "appel Java" .-> PF
```

### L'architecture dynamique (messages en direct)

![Architecture dynamique](docs/architecture-dynamique.gif)

![Architecture dynamique avec l'assistant, le RAG et le PathFinder](docs/capture-architecture-assistant.jpg)

La page **`architecture.html`** montre les agents **dans la plateforme JADE** et anime **chaque message réel** :
chaque enveloppe va de l'expéditeur au destinataire, avec la couleur de son intention.

- **En direct** : `.\run3d.bat demo`, puis ouvrir **http://localhost:8080/architecture.html**
- **Sans Java** : double-cliquer sur `src/web/architecture.html` (un scénario se rejoue tout seul)
- **Étape par étape** : un message à la fois, expliqué en français : idéal pour présenter le Contract Net

---

## 🔄 5. Comment ça marche : le voyage d'une voiture

```mermaid
flowchart LR
    A["1. 🚗 Arrive<br/>(Add a Car)"] --> B["2. 🙋 Demande<br/>une place"]
    B --> C["3. 🔨 Enchère<br/>Contract Net"]
    C --> D{"Place libre ?"}
    D -- oui --> E["4. 🅿️ Se gare<br/>place ROUGE"]
    D -- non --> X["🚫 « Complet »<br/>la voiture repart"]
    E --> F["5. 💰 Part et paie<br/>(Leave Parking)"]
    F --> G["6. 👋 Place libérée<br/>place VERTE"]
```

1. **Elle arrive** : un clic sur *Add a Car* crée un nouvel agent `car-N` dans JADE.
2. **Elle demande une place** au gestionnaire, qu'elle a trouvé dans les **pages jaunes**.
3. **Le gestionnaire organise une enchère** entre les 10 places : la place libre la plus proche gagne.
4. **Elle se gare** : la place passe au **rouge** ; la voiture note son heure d'arrivée.
5. **Elle part** (*Leave Parking*) : elle demande son **prix** à la caisse.
6. **La place se libère** et redevient **verte** ; l'agent voiture disparaît (`doDelete()`).

### Le film complet des messages

```mermaid
sequenceDiagram
    autonumber
    participant U as 🖥️ Interface
    participant C as 🚗 car-3
    participant M as ⚙️ Manager
    participant S as 🅿️ Places (×10)
    participant P as 💰 Caisse
    U->>M: GuiEvent « Add a Car »
    M->>C: création de l'agent car-3
    C->>M: REQUEST « je cherche une place »
    M->>S: CFP « qui est libre pour car-3 ? »
    S-->>M: PROPOSE (distance) ou REFUSE (occupée)
    M->>S: ACCEPT_PROPOSAL (place-3) / REJECT_PROPOSAL (les autres)
    S-->>M: INFORM « réservée »
    M-->>C: INFORM « va à place-3 »
    C->>S: REQUEST « je me gare »
    S-->>C: INFORM « garée » (place ROUGE)
    Note over C: ... la voiture reste garée ...
    U->>M: GuiEvent « Leave Parking »
    M->>C: REQUEST « départ »
    C->>P: REQUEST « prix pour 45 min ? »
    P-->>C: INFORM « 1,500 DT »
    C->>S: REQUEST « je pars »
    S-->>C: INFORM « libérée » (place VERTE)
    C->>M: INFORM « payé 1,500 DT »
```

---

## 🔨 6. La négociation : le Contract Net

Le gestionnaire choisit la place comme dans une **vente aux enchères à l'envers** : **la plus petite offre gagne**.

| Étape | Ce qui se passe | Message |
|---|---|---|
| 1. Appel d'offres | Le gestionnaire envoie à **toutes les places** : « qui est libre pour car-3 ? » | `CFP` |
| 2. Les offres | Chaque place **libre** répond avec un **coût** qui dépend des préférences ; une place prise (ou PMR pour une demande non PMR) dit non | `PROPOSE` / `REFUSE` |
| 3. Le choix | Le gestionnaire garde le **plus petit coût** : « c'est toi ! » ; non aux autres | `ACCEPT_PROPOSAL` / `REJECT_PROPOSAL` |
| 4. La confirmation | La place gagnante se **réserve** et confirme | `INFORM` |

**Le coût d'une offre** (`PlanParking.coutOffre`) :

| Critère demandé | Coût |
|---|---|
| proche de l'entrée (par défaut) | longueur du trajet A\* entrée → place |
| proche de la sortie | longueur du trajet A\* place → sortie |
| la moins chère | tarif × 40 + distance d'entrée × 0,1 |
| + type différent de celui demandé | + 100 |
| + place électrique pour une demande non électrique | + 20 |

**Exemple** : « place électrique près de la sortie », P5 et P10 sont libres.

```
P1, P6 → REFUSE  « place-reservee-PMR »
P2     → PROPOSE « coût 113 » (standard : +100)
P5     → PROPOSE « coût 5 »   🏆 gagne (électrique, 5 cases de la sortie)
P10    → PROPOSE « coût 5 »   → REJECT (égalité : le plus petit numéro de place gagne)
```

> **Pourquoi c'est sûr ?** Le gestionnaire ne lance **qu'une enchère à la fois** (les voitures attendent dans une file).
> Et si une place n'est plus libre au moment d'être acceptée, elle répond `FAILURE` et le gestionnaire recommence.
> Résultat : **jamais deux voitures sur la même place**.

---

## 📨 7. Les messages FIPA-ACL

Un message entre agents, c'est comme une **lettre** : un expéditeur, un destinataire, une **intention** (le *performatif*),
un **contenu** et une étiquette de conversation (`conversation-id`).

| Intention | Ça veut dire… | Exemple dans le parking |
|---|---|---|
| `REQUEST` | « Fais ceci, s'il te plaît » | la voiture demande une place, son prix |
| `INFORM` | « Voici une information » | « va à la place 3 », « ça fait 1,500 DT » |
| `REFUSE` | « Non » | « désolé, c'est complet » |
| `AGREE` | « D'accord » | la voiture accepte de partir |
| `CFP` | « Appel d'offres » | « qui est libre ? » |
| `PROPOSE` | « Voici mon offre » | « je suis libre, à 3 pas » |
| `ACCEPT_PROPOSAL` / `REJECT_PROPOSAL` | « Offre retenue » / « refusée » | « place 3, c'est toi ! » |
| `QUERY_REF` | « Quelle est la valeur de… ? » | « quel est le tarif ? » |
| `FAILURE` | « Je n'ai pas pu » | la place a été prise entre-temps |

<details>
<summary><b>📋 Voir toutes les conversations du projet</b></summary>

| Conversation | Qui → qui | Performatifs | Contenu |
|---|---|---|---|
| `demande-place` | voiture → manager | REQUEST, puis INFORM ou REFUSE | `je-cherche-une-place` → `place-3` ou `complet` |
| Contract Net | manager ↔ places | CFP, PROPOSE / REFUSE, ACCEPT / REJECT, INFORM | nom de la voiture → distance → `place-3` |
| `stationner` | voiture → place | REQUEST, INFORM | `je-me-gare` → `garee` |
| `etat-place` | place → manager | INFORM | `LIBRE`, `RESERVEE;car-3`, `OCCUPEE;car-3` |
| `depart` | manager → voiture, voiture → place | REQUEST, AGREE, INFORM | `veuillez-partir`, `je-pars` → `liberee` |
| `prix` | voiture → caisse | REQUEST, INFORM | `45` (minutes) → `1.500` |
| `tarif` | manager → caisse | QUERY_REF, INFORM | texte du tarif |
| `paiement` | voiture → manager | INFORM | `place-3;45;1.500` |
</details>

---

## 📒 8. Les pages jaunes (DF)

Chaque agent **s'inscrit** dans l'annuaire de JADE (le *Directory Facilitator*) avec son service, puis les autres
le **cherchent** par type, comme on cherche « plombier » dans les pages jaunes.

| Service publié | Qui l'offre | Qui le cherche |
|---|---|---|
| `parking-manager` | ParkingManagerAgent | les voitures, les places |
| `parking-spot` | les 10 ParkingSpotAgent | le manager (pour l'appel d'offres) |
| `parking-payment` | PaymentAgent | les voitures, le manager |

> Grâce au DF, **personne n'a besoin de connaître le nom des autres à l'avance** : on peut ajouter 20 places,
> le gestionnaire les trouvera tout seul.

---

## 💰 9. Le calcul du prix

Le prix dépend du **type de place**, par **quart d'heure commencé** (minimum 1 quart d'heure).
Dans la simulation, **1 seconde = 1 minute**.

| Type | Places | Prix / ¼ h | Prix / heure |
|---|---|---:|---:|
| Standard | P2, P3, P9 | 0,500 DT | 2,000 DT |
| ♿ PMR | P1, P6 | 0,250 DT | 1,000 DT |
| ⚡ Électrique (recharge incluse) | P5, P10 | 0,750 DT | 3,000 DT |
| ☂ Couverte | P4, P7, P8 | 0,750 DT | 3,000 DT |

Exemples en place **standard** :

| Temps garé | Quarts d'heure commencés | Prix |
|---|:---:|---:|
| 5 min | 1 | **0,500 DT** |
| 15 min | 1 | **0,500 DT** |
| 16 min | 2 | **1,000 DT** |
| 45 min | 3 | **1,500 DT** |
| 1 h 10 | 5 | **2,500 DT** |

```java
// PaymentAgent.java
int quarts = (int) Math.ceil(minutes / 15.0);   // 20 min -> 2 quarts d'heure
if (quarts < 1) quarts = 1;                     // minimum : 1 quart d'heure
return quarts * type.prixQuartHeure;            // ex. 0,500 DT en standard, 0,750 DT en électrique
```

---

## 🖥️ 10. Les interfaces

### Tableau de bord (Java Swing)

![Tableau de bord Swing](docs/demo-smart-parking.gif)

| Plan avec types de places et trajet A\* | Page « AI Assistant » (raisonnement + RAG) |
|:---:|:---:|
| ![Tableau de bord avec trajet A*](docs/capture-dashboard-astar.png) | ![Assistant IA](docs/capture-assistant.png) |

| Zone | Ce qu'elle montre |
|---|---|
| **Menu de gauche** | Dashboard, **AI Assistant**, Reservations, Statistics (chiffres + courbe d'occupation), Agents Info, Settings, About |
| **AI Assistant** | la conversation avec le LLMManagerAgent : réponses, **raisonnement** (préférences, places classées, prix, sources RAG), suggestions cliquables |
| **4 indicateurs** | Total Places, Free Places, Occupied Places, Price / hour |
| **Parking Lot** | le parking vu de dessus : 🟩 libre, 🟥 occupée, badges PMR / EV / COUV., piliers, cône de travaux et **dernier trajet A\*** en violet |
| **Quick Actions** | *Add a Car* (nouvelle voiture) et *Leave Parking* (choix de la voiture qui part) |
| **Active Agents** | les 5 types d'agents, avec le nombre de voitures et de places |
| **Reservations** | voiture, place, heure d'entrée, prix (estimé puis payé), statut Reserved → Parked → Left |
| **Recent Activity** | les derniers événements ; *View All* ouvre le journal complet des agents |

### Vue 3D (navigateur)

![Vue 3D](docs/demo-3d.gif)

![Vue 3D avec trajet A* et assistant](docs/capture-3d-assistant.jpg)

- les voitures **entrent par la barrière** et **suivent le trajet A\*** (tracé en violet) jusqu'à **leur place** ;
- bornes de recharge, toits des places couvertes, marquages PMR, piliers et zone de travaux ;
- un panneau **🤖 Assistant IA** pour écrire une demande (même assistant que dans Swing) ;
- au départ, elles **reculent**, sortent par la **SORTIE**, et « **+1,000 DT** » s'affiche ;
- parking complet : la voiture s'arrête devant la barrière et **fait demi-tour** ;
- clic sur une voiture pour la choisir, boutons *Démo auto* et *Changer de vue*, rotation et zoom à la souris.

> Les interfaces **ne parlent jamais directement aux agents** : un clic devient un `GuiEvent` envoyé au
> `ParkingManagerAgent`, qui envoie ensuite les vrais messages JADE. Si on ferme le navigateur, le parking continue.

---

## 🚀 11. Installer et lancer

### Prérequis

- **Java 11 ou plus** (Java 17 ou 21 conseillé). Vérifier : `java -version` et `javac -version`
- Rien d'autre : **JADE est déjà fourni** dans `lib/jade.jar`

### Windows (PowerShell)

```powershell
cd C:\chemin\vers\SmartParking
.\build.bat            # 1) compiler (la première fois, ou après une modification)
.\run.bat              # 2) lancer le tableau de bord Swing
.\run.bat demo         #    ... avec des voitures automatiques
.\run3d.bat demo       #    ... + la vue 3D (http://localhost:8080) et l'architecture dynamique
.\run.bat sniffer      #    ... + le Sniffer de JADE (voir les messages ACL)
```

> Dans PowerShell, il faut toujours écrire `.\` devant le nom du script.

### Activer le LLM (optionnel)

Sans configuration, l'assistant fonctionne en **mode règles**. Pour utiliser un vrai LLM, définir les variables **dans la session PowerShell** avant de lancer :

```powershell
# Groq (clé gratuite sur https://console.groq.com)
$env:LLM_API_KEY = "votre-cle"
$env:LLM_MODEL   = "openai/gpt-oss-20b"        # valeur par défaut
.\run3d.bat demo

# ou Ollama en local (sans clé)
$env:LLM_BASE_URL = "http://localhost:11434/v1"
$env:LLM_MODEL    = "qwen2.5:7b"
.\run3d.bat
```

> 🔐 **Ne jamais écrire la clé dans un fichier du projet ni la pousser sur GitHub.** Le mode utilisé s'affiche dans la page *AI Assistant* et dans *Settings*.

### Linux / macOS

```bash
./build.sh
./run.sh demo          # ou ./run3d.sh demo
```

### Avec un IDE (Eclipse, IntelliJ, NetBeans)

1. Créer un projet Java et y copier le dossier `src/smartparking`.
2. Ajouter `lib/jade.jar` aux bibliothèques du projet.
3. Copier `src/web` dans le dossier des ressources (pour la 3D).
4. Lancer la classe `smartparking.Main` (argument `demo` ou `3d` si besoin).

### Les options

| Option | Effet |
|---|---|
| *(aucune)* | tableau de bord Swing, vous ajoutez les voitures vous-même |
| `demo` | les voitures arrivent et partent toutes seules (entre 5 et 10 voitures) |
| `3d` | démarre aussi le serveur Web : vue 3D sur **http://localhost:8080**, architecture sur **/architecture.html** |
| `sniffer` | ouvre le Sniffer de JADE |

---

## 📂 12. Les fichiers du projet

```
SmartParking/
├── src/smartparking/
│   ├── Main.java                     ← démarre JADE et crée la caisse, les 10 places, l'assistant et le manager
│   ├── Services.java                 ← pages jaunes (DF), noms des conversations, journal
│   ├── EtatParking.java              ← ce que la page 3D affiche (mis à jour par le manager)
│   ├── agents/
│   │   ├── LLMManagerAgent.java      ← 🧠 l'assistant IA (préférences, RAG, LLM ou règles)
│   │   ├── CarAgent.java             ← 🚗 la voiture
│   │   ├── ParkingSpotAgent.java     ← 🅿️ une place (Contract Net : répondant)
│   │   ├── ParkingManagerAgent.java  ← ⚙️ le gestionnaire (Contract Net : initiateur) + GuiAgent
│   │   └── PaymentAgent.java         ← 💰 la caisse
│   ├── model/
│   │   ├── PathFinder.java           ← 🧭 l'algorithme A*
│   │   ├── PlanParking.java          ← la grille 7×15, les types de places, le coût des offres
│   │   ├── Preferences.java          ← type, critère, durée
│   │   └── TypePlace.java            ← STANDARD, PMR, ELECTRIQUE, COUVERTE + tarifs
│   ├── llm/
│   │   ├── KnowledgeBase.java        ← 📚 le RAG (TF-IDF + cosinus)
│   │   ├── AgenticLoop.java, Tool.java ← boucle ReAct et outils du LLM
│   │   ├── LlmClient.java, OpenAiCompatibleClient.java ← client Groq / Ollama
│   │   └── Json.java, LlmErrors.java
│   ├── gui/
│   │   ├── ParkingFrame.java         ← le tableau de bord Swing
│   │   ├── AssistantPanel.java       ← la page « AI Assistant » (conversation)
│   │   ├── ParkingLotPanel.java      ← le parking vu de dessus (vert / rouge)
│   │   ├── Theme.java                ← couleurs, polices, cartes arrondies
│   │   └── Icones.java               ← icônes dessinées en Java2D (aucune image)
│   └── web/Web3DServer.java          ← petit serveur Web pour la 3D et l'architecture
├── src/knowledge/                    ← documents du RAG : reglement.md, tarifs.md, services.md, fonctionnement.md
├── src/web/
│   ├── index.html, app.js, style.css ← la vue 3D (Three.js) + panneau assistant
│   └── architecture.html             ← l'architecture dynamique (messages animés)
├── lib/jade.jar                      ← JADE 4.6 (licence LGPL)
├── docs/                             ← vidéo, animations, captures, diagramme
│   └── Architecture_SmartParking.html ← projet, technologies, architecture technique et métier
├── Explication_SmartParking.pdf      ← le code expliqué pas à pas (19 pages)
├── Explication_SmartParking.html     ← le projet expliqué très simplement, avec dessins
├── build.bat / run.bat / run3d.bat   ← Windows
└── build.sh / run.sh / run3d.sh      ← Linux / macOS
```

---

## 🧑‍💻 13. Le code expliqué

<details open>
<summary><b>🅿️ La place répond à l'appel d'offres</b> (<code>ParkingSpotAgent.java</code>)</summary>

```java
protected ACLMessage handleCfp(ACLMessage cfp) throws RefuseException {
    if (etat != Etat.LIBRE) {
        throw new RefuseException("place-non-libre");   // je suis prise : JADE envoie REFUSE
    }
    ACLMessage offre = cfp.createReply();
    offre.setPerformative(ACLMessage.PROPOSE);          // je suis libre : je fais une offre
    offre.setContent(String.valueOf(numero));           // mon offre = ma distance à l'entrée
    return offre;
}
```
</details>

<details>
<summary><b>⚙️ Le gestionnaire choisit la place la plus proche</b> (<code>ParkingManagerAgent.java</code>, simplifié)</summary>

```java
protected void handleAllResponses(Vector reponses, Vector acceptations) {
    for (Object o : reponses) {                              // 1) chercher la meilleure offre
        ACLMessage r = (ACLMessage) o;
        if (r.getPerformative() == ACLMessage.PROPOSE) {
            int distance = Integer.parseInt(r.getContent());
            if (distance < meilleureDistance) { meilleureDistance = distance; meilleure = r; }
        }
    }
    for (Object o : reponses) {                              // 2) ACCEPT à la meilleure, REJECT aux autres
        ACLMessage r = (ACLMessage) o;
        if (r.getPerformative() != ACLMessage.PROPOSE) continue;
        ACLMessage decision = r.createReply();
        decision.setPerformative(r == meilleure ? ACLMessage.ACCEPT_PROPOSAL : ACLMessage.REJECT_PROPOSAL);
        acceptations.add(decision);
    }
    // aucune offre -> REFUSE « complet » à la voiture
}
```
</details>

<details>
<summary><b>🚗 La voiture demande une place</b> (<code>CarAgent.java</code>)</summary>

```java
List<AID> managers = Services.chercher(this, Services.SERVICE_MANAGER);   // pages jaunes (DF)
ACLMessage demande = new ACLMessage(ACLMessage.REQUEST);
demande.addReceiver(managers.get(0));
demande.setConversationId(Services.CONV_DEMANDE_PLACE);
demande.setContent("je-cherche-une-place");
send(demande);
```
</details>

<details>
<summary><b>💰 La caisse lit un message et répond</b> (<code>PaymentAgent.java</code>)</summary>

```java
ACLMessage msg = receive(modele);           // le prochain message "prix" ou "tarif"
if (msg == null) { block(); return; }       // rien : l'agent s'endort jusqu'au prochain message
ACLMessage reponse = msg.createReply();     // réponse déjà adressée à l'expéditeur
int minutes = Integer.parseInt(msg.getContent().trim());
reponse.setPerformative(ACLMessage.INFORM);
reponse.setContent(String.format(Locale.US, "%.3f", calculerPrix(minutes)));
send(reponse);
```
</details>

<details>
<summary><b>🖥️ Un bouton de l'interface envoie un GuiEvent</b> (<code>ParkingFrame.java</code>)</summary>

```java
private void ajouterVoiture() {
    agent.postGuiEvent(new GuiEvent(this, ParkingManagerAgent.EVT_AJOUTER_VOITURE));
}
// ParkingManagerAgent.onGuiEvent(...) crée alors un nouvel agent :
getContainerController().createNewAgent("car-" + n, "smartparking.agents.CarAgent", null).start();
```
</details>

> **La règle d'or du code** : chaque agent **attend un message** (`receive()`), **regarde son intention**
> (REQUEST, INFORM…), **répond** (`createReply()` puis `send()`). S'il n'y a pas de message, il **s'endort** (`block()`).

---

## 🧪 14. Tester le projet

| Test | Comment faire | Résultat attendu |
|---|---|---|
| Arrivée | Cliquer 4 fois sur *Add a Car* | P2, P7, P3 puis P8 deviennent rouges (les plus proches de l'entrée ; P1 et P6 sont PMR) |
| Contract Net | Lire *Recent Activity* ou le journal | « Appel d'offres (CFP) à 10 places », « Meilleure : place-2 (coût 7,0) » |
| Assistant : réservation | *AI Assistant* → « Je veux une place électrique près de la sortie pour 2 heures » | raisonnement affiché, car-N créée, **P5** attribuée, trajet A\* en violet |
| Assistant : PMR | « Je suis handicapé, il me faut une place pour 1h30 » | **P1** attribuée, prix estimé 1,500 DT |
| Assistant : RAG | « Quels sont les tarifs ? » · « Puis-je rester la nuit ? » | réponse avec la source (`tarifs.md`, `reglement.md`) |
| Départ et prix | Attendre ~20 s, *Leave Parking*, choisir car-1 | P1 redevient verte ; CAR-1 passe à « Left » avec 1,000 DT |
| Réutilisation | *Add a Car* | la nouvelle voiture obtient P1 (libre et la plus proche) |
| Parking complet | Ajouter 11 voitures | « Parking full: car-11 turned away » |
| Démonstration | `.\run.bat demo` | les voitures arrivent et repartent toutes seules |
| 3D | `.\run3d.bat demo` | les voitures entrent, se garent, sortent ; demi-tour si complet |
| Architecture | http://localhost:8080/architecture.html | les messages CFP, PROPOSE, ACCEPT… animés en direct |
| Sniffer | `.\run.bat sniffer` | le Sniffer de JADE dessine les messages |

---

## 🛠️ 15. Dépannage

| Problème | Solution |
|---|---|
| `build.bat n'est pas reconnu` | Dans PowerShell, écrire `.\build.bat` |
| `javac n'est pas reconnu` | Installer un **JDK** (pas seulement un JRE) et cocher « Add to PATH » |
| `Cannot bind ... port 1099` | Une ancienne simulation tourne encore : `taskkill /F /IM java.exe` |
| La page `localhost:8080` ne s'ouvre pas | Lancer avec `.\run3d.bat` (et non `run.bat`) ; vérifier que le port 8080 est libre |
| Accents bizarres dans la console | `run.bat` fait déjà `chcp 65001` ; sinon le taper avant de lancer |
| L'assistant dit « LLM indisponible » | Clé ou modèle incorrect, ou pas d'Internet : il répond quand même par règles. Vérifier `$env:LLM_API_KEY` |
| La fenêtre est trop grande | Double-cliquer sur l'en-tête pour agrandir / réduire, ou utiliser le bouton ☐ |

---

## 📚 16. Documentation

| Document | Contenu |
|---|---|
| 📐 [`docs/Architecture_SmartParking.html`](docs/Architecture_SmartParking.html) | **le projet, les technologies, l'architecture métier et l'architecture technique**, le scénario message par message et comment lancer |
| 🎬 [`docs/demo-SmartParking.mp4`](docs/demo-SmartParking.mp4) | la vidéo de démonstration (1 min 26) |
| 📘 [`Explication_SmartParking.pdf`](Explication_SmartParking.pdf) | le code expliqué pas à pas, avec extraits du vrai code (19 pages ; version de base, avant l'assistant IA) |
| 🌐 [`Explication_SmartParking.html`](Explication_SmartParking.html) | le projet expliqué très simplement, avec dessins et mini-simulation (à télécharger puis ouvrir) |
| 🏗️ [`src/web/architecture.html`](src/web/architecture.html) | l'architecture dynamique |
| 📊 [`docs/sequence.png`](docs/sequence.png) | le diagramme de séquence complet |

---

## 🎓 17. Questions de soutenance

<details><summary><b>Pourquoi utiliser des agents ?</b></summary>

Chaque élément (voiture, place, caisse) est **autonome** et ne connaît que ses propres données. Ils coopèrent par
messages. On peut ajouter des places ou des voitures **sans changer le code** des autres.
</details>

<details><summary><b>Où est le Contract Net ?</b></summary>

Le **gestionnaire** est l'initiateur (`ContractNetInitiator`), les **places** sont les répondants
(`ContractNetResponder`). L'offre d'une place est un **coût** (trajet A\* + respect des préférences) ; le plus petit gagne.
</details>

<details><summary><b>Quelle différence entre le LLMManagerAgent et le ParkingManagerAgent ?</b></summary>

Le **LLMManagerAgent** *comprend et conseille* : il transforme une phrase en préférences, consulte le RAG et explique son raisonnement.
Le **ParkingManagerAgent** *agit* : lui seul lance le Contract Net, réserve la place et guide la voiture. L'assistant ne modifie jamais l'état
du parking ; il reçoit seulement une copie de l'état dans le `REQUEST`.
</details>

<details><summary><b>Qu'est-ce que le RAG ici ?</b></summary>

*Retrieval-Augmented Generation* : avant de répondre, l'assistant **retrouve** les passages pertinents de 4 documents (TF-IDF + similarité
cosinus) et s'en sert comme source. Avec un LLM, ces passages sont donnés au modèle via l'outil `rechercher_documentation` ; sans LLM, le passage est cité directement.
</details>

<details><summary><b>Pourquoi A* ?</b></summary>

Le parking a des obstacles (piliers, zone de travaux) : la distance « à vol d'oiseau » ne suffit pas. A\* trouve le plus court chemin sur la grille
en explorant d'abord les cases les plus prometteuses (`f = g + h`, `h` = distance de Manhattan, qui ne surestime jamais : le chemin trouvé est optimal).
</details>

<details><summary><b>Et si le LLM ne répond pas ?</b></summary>

L'assistant attrape l'erreur, l'explique dans son raisonnement (« LLM indisponible … → réponse par règles ») et répond avec ses règles :
le système multi-agent ne dépend jamais d'un service externe.
</details>

<details><summary><b>Comment évitez-vous de donner deux fois la même place ?</b></summary>

Une seule enchère à la fois (file d'attente + verrou `appelEnCours`), une réservation dès l'acceptation, et
`FAILURE` si la place a été prise entre-temps (le gestionnaire recommence).
</details>

<details><summary><b>Comment les agents se trouvent-ils ?</b></summary>

Par les **pages jaunes (DF)** : chaque agent publie son type de service (`parking-spot`, `parking-manager`,
`parking-payment`), les autres le cherchent avec `DFService.search`.
</details>

<details><summary><b>À quoi sert le conversation-id ?</b></summary>

À relier les messages d'une même discussion, pour que chaque comportement ne lise **que ses messages**
(et ne « vole » pas ceux du Contract Net).
</details>

<details><summary><b>Que se passe-t-il si le parking est complet ?</b></summary>

Toutes les places répondent `REFUSE` ; le gestionnaire répond `REFUSE « complet »` à la voiture, qui repart (`doDelete()`).
</details>

<details><summary><b>Pourquoi un GuiAgent ?</b></summary>

La fenêtre tourne dans un autre thread. `postGuiEvent` / `onGuiEvent` fait passer les clics dans le thread de
l'agent, de façon sûre ; l'agent met l'écran à jour avec `SwingUtilities.invokeLater`.
</details>

<details><summary><b>Les interfaces prennent-elles des décisions ?</b></summary>

Non. Ce sont des **affichages**. Toutes les décisions sont prises par les agents, par messages FIPA-ACL.
</details>

---

## 🔭 18. Pour aller plus loin

- **File d'attente** : quand c'est complet, la voiture réessaie toutes les 5 secondes au lieu de repartir
- **Places spéciales** : handicapé, véhicule électrique ; seules les places compatibles répondent au CFP
- **Offre plus riche** : distance + étage + ombre, au lieu de la seule distance
- **Tarif variable** : heures de pointe, abonnements
- **Plusieurs parkings** : la voiture lance elle-même un Contract Net entre plusieurs gestionnaires
- **Distribution** : lancer les places dans un autre conteneur JADE, sur une autre machine

---

## 👥 19. Auteurs et licences

| | |
|---|---|
| **Réalisé par** | ........................................ |
| **Encadré par** | ........................................ |
| **Cadre** | TP3 — Intelligence Artificielle Distribuée (IAD) |

- Code du projet : usage pédagogique
- [JADE](https://jade.tilab.com/) 4.6 : licence **LGPL** (`lib/JADE-LICENSE-LGPL.txt`)
- [Three.js](https://threejs.org/) : licence **MIT** (`src/web/lib/THREEJS-LICENSE.txt`)

<div align="center">

**Smart Parking** — Java · JADE · FIPA-ACL · Contract Net · Swing · Three.js

⭐ Si ce projet vous aide, laissez une étoile !

</div>
