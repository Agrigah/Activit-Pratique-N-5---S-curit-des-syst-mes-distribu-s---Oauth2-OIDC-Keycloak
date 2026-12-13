# Sécurisation d'une architecture microservices avec Keycloak 19

**Documentation personnalisée pour Agrigah Aya**  
Master SDIA · ENSET Mohammedia  
TP — Sécurité des systèmes distribués

![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-6DB33F?logo=springboot&logoColor=white)
![Angular](https://img.shields.io/badge/Angular-18-DD0031?logo=angular&logoColor=white)
![Keycloak](https://img.shields.io/badge/Keycloak-19.0.3-4D4D4D?logo=keycloak&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)
![Postman](https://img.shields.io/badge/Postman-API%20Tests-FF6C37?logo=postman&logoColor=white)

Documentation du projet pédagogique de référence, correspondant aux consignes du TP : configuration de Keycloak, expérimentation d'OAuth 2.0 et OpenID Connect avec Postman, puis sécurisation d'une architecture Spring Boot / Angular.

> **Périmètre :** données métier en mémoire, routage statique (sans Eureka), configuration locale de démonstration. Les schémas décrivent le code fourni, pas des résultats d'exécution. Ce projet n'est pas une reproduction exacte des vidéos du TP.

## Sommaire

- [Démarrage rapide](#1-démarrage-rapide-sous-windows)
- [Architecture et schémas](#2-architecture)
- [Partie 1 — Keycloak](#3-partie-1--keycloak-19)
- [Partie 2 — Spring et Angular](#4-partie-2--spring-et-angular)
- [Compte rendu et captures](#5-compte-rendu-et-captures-réelles)
- [Structure du projet](#6-structure)
- [Dépannage](#7-dépannage)
- [Publication GitHub](#8-publication-github-optionnelle)
- [Références](#références)

## Objectifs pédagogiques

- Créer une realm, des clients, des utilisateurs et des rôles dans Keycloak 19.
- Tester Password Grant, Refresh Token et Client Credentials via Postman.
- Comprendre le contenu des JWT et modifier les paramètres de durée de vie.
- Valider les JWT et les rôles dans la Gateway et chaque service Spring.
- Intégrer Angular à Keycloak via Authorization Code avec PKCE S256.
- Déployer les six conteneurs à l'aide de Docker Compose.

## 1. Démarrage rapide sous Windows

Prérequis : Docker Desktop démarré (conteneurs Linux), Docker Compose v2 ou supérieur, accès Internet pour télécharger les dépendances. Postman pour les tests. Aucun Maven, Node ou JDK local n'est indispensable avec Docker.

Dans PowerShell, placez-vous dans le dossier extrait contenant `compose.yaml` :

```powershell
docker compose config
docker compose up -d --build
docker compose ps
docker compose logs -f keycloak
```

Attendre que Keycloak et les applications Spring aient terminé leur démarrage. `Ctrl+C` quitte uniquement le suivi des logs. Vérifier également `docker compose logs --tail=50 gateway-service` et `docker compose logs --tail=50 angular-front`.

| Application | URL |
|---|---|
| Keycloak | http://localhost:8180 |
| Administration Keycloak | http://localhost:8180/admin/ |
| Angular | http://localhost:4200 |
| Gateway | http://localhost:8088 |
| Health Gateway | http://localhost:8088/actuator/health |

Les trois microservices métier écoutent le port 8080 **dans leurs conteneurs**. Ils ne sont pas exposés directement sur Windows. Ouvrir les URL avec `localhost`, pas `127.0.0.1` (redirect URI et issuer exacts).

### Comptes de démonstration

| Compte | Mot de passe | Rôle |
|---|---|---|
| admin | admin123 | Administration du serveur Keycloak (realm master) |
| user1 | User123! | USER (lecture) |
| admin1 | Admin123! | USER + ADMIN (lecture et écriture) |

Realm : `microservices-realm`. Client confidentiel Postman : `microservices-client`. Secret : `tp-secret-local-2026`. Client public Angular : `angular-client` (pas de secret).

**Sécurité :** ces identifiants et Keycloak 19 sont uniquement destinés à un TP sur localhost. Ne pas exposer ce projet sur Internet. Les versions sont anciennes et le mode `start-dev` n'est pas un déploiement de production. En production : versions maintenues, TLS, rotation des secrets, stockage sécurisé, base de données et surveillance. Password Grant est utilisé uniquement parce que demandé par le TP ; Angular utilise Authorization Code + PKCE S256.

## 2. Architecture

### 2.1 Architecture globale — six conteneurs Docker

```mermaid
flowchart TB
    subgraph HOST["Machine Windows — localhost"]
        U[Utilisateur / navigateur]
        P[Postman]
    end
    subgraph DOCKER["Réseau Docker Compose"]
        A["Angular + Nginx<br/>4200 → 80"]
        K["Keycloak 19.0.3<br/>8180 → 8080"]
        G["Spring Cloud Gateway<br/>8088 → 8080"]
        C["Customer Service<br/>8080 interne"]
        I["Inventory Service<br/>8080 interne"]
        B["Billing Service<br/>8080 interne"]
        V[(Volume Keycloak)]
        A -->|Proxy /api/ + JWT| G
        G -->|/api/customers| C
        G -->|/api/products| I
        G -->|/api/bills| B
        B -->|REST + JWT| C
        B -->|REST + JWT| I
        G -. JWKS .-> K
        C -. JWKS .-> K
        I -. JWKS .-> K
        B -. JWKS .-> K
        K --- V
    end
    U -->|Interface web| A
    U <-->|OIDC + PKCE| K
    P -->|Demandes de tokens| K
    P -->|API + Bearer JWT| G
    classDef identity fill:#dbeafe,stroke:#2563eb,color:#172554
    classDef service fill:#dcfce7,stroke:#16a34a,color:#14532d
    classDef front fill:#fce7f3,stroke:#db2777,color:#831843
    classDef edge fill:#ffedd5,stroke:#ea580c,color:#7c2d12
    class K,V identity
    class C,I,B service
    class A front
    class G edge
```

Les ports 4200, 8180 et 8088 sont publiés uniquement sur la boucle locale. Les services métier ne sont accessibles directement que sur le réseau Docker. La Gateway et chaque microservice valident le JWT indépendamment ; ils récupèrent les clés publiques via JWKS (avec mise en cache), sans demander à Keycloak une authentification à chaque requête.

### 2.2 Modèle des identités Keycloak

```mermaid
flowchart TD
    M["Realm master"] --> SA["admin : administrateur Keycloak"]
    R["Realm microservices-realm"] --> C1["microservices-client<br/>Confidentiel"]
    R --> C2["angular-client<br/>Public + PKCE S256"]
    R --> U1[user1]
    R --> U2[admin1]
    R --> RU[USER]
    R --> RA[ADMIN]
    C1 --> SC[Compte de service]
    C1 --> G1[Password / Refresh / Client Credentials]
    C2 --> G2[Authorization Code + PKCE / Refresh]
    U1 -->|Attribué| RU
    U2 -->|Attribué| RU
    U2 -->|Attribué| RA
    SC -->|Attribué| RU
    C1 --> AUD["Audience : microservices-api"]
    C2 --> AUD
```

Le compte `admin` sert à administrer Keycloak. Le compte `admin1` possède les rôles métier USER et ADMIN ; il ne devient pas administrateur de la console Keycloak pour autant.

### 2.3 Authentification Angular — Authorization Code + PKCE

```mermaid
sequenceDiagram
    autonumber
    actor U as Utilisateur
    participant A as Angular / navigateur
    participant K as Keycloak
    participant N as Nginx
    participant G as Gateway
    participant C as Customer Service
    U->>A: Ouvrir localhost:4200
    A->>K: Redirection /auth + code_challenge S256
    K-->>U: Formulaire de connexion
    U->>K: Identifiants
    K-->>A: Redirection avec authorization code
    A->>K: Code + code_verifier (endpoint token)
    K-->>A: Access token + Refresh token
    A->>N: GET /api/customers + Bearer JWT
    N->>G: Transmettre la requête et le JWT
    G->>G: Vérifier signature, issuer, audience, dates et rôles
    G->>C: GET /api/customers + Bearer JWT
    C->>C: Valider le JWT et les rôles
    C-->>G: 200 OK + données clients
    G-->>N: Réponse JSON
    N-->>A: Réponse JSON
    A-->>U: Afficher les clients
```

Le client Angular est public : aucun secret client dans le navigateur. Les tokens sont conservés en mémoire par l'adaptateur Keycloak ; `updateToken(15)` est appelé avant les requêtes API.

### 2.4 Tests OAuth 2.0 avec Postman

```mermaid
sequenceDiagram
    autonumber
    participant P as Postman
    participant K as Keycloak /token
    participant G as Gateway
    P->>K: grant_type=password + identifiants + secret client
    K-->>P: Access token + Refresh token
    P->>G: GET /api/customers + access token
    G-->>P: 200 OK si JWT et rôle valides
    P->>K: grant_type=refresh_token + refresh token + secret
    K-->>P: Nouveau access token et refresh token
    P->>K: grant_type=client_credentials + client ID et secret
    K-->>P: Access token du compte de service
    P->>G: GET /api/customers + token du compte de service
    G-->>P: 200 OK si rôle USER présent
```

Password Grant est conservé pour l'exercice pédagogique. Le Refresh Token est envoyé uniquement à Keycloak ; Client Credentials ne représente pas un utilisateur humain et ne fournit normalement pas de Refresh Token.

### 2.5 Structure du JWT et contrôle des accès

```mermaid
flowchart TB
    T[Access Token JWT] --> H["Header : alg, typ, kid"]
    T --> P["Payload : iss, sub, aud, exp, iat, realm_access.roles"]
    T --> S[Signature cryptographique]
    R[Requête /api/**] --> X{Bearer token valide ?}
    X -->|Non| E1[401 Unauthorized]
    X -->|Oui| Y{Méthode GET ?}
    Y -->|Oui| Z{USER ou ADMIN ?}
    Y -->|Non| W{ADMIN ?}
    Z -->|Oui| OK[Accès autorisé]
    W -->|Oui| OK
    Z -->|Non| E2[403 Forbidden]
    W -->|Non| E2
    classDef denied fill:#fee2e2,stroke:#dc2626,color:#7f1d1d
    classDef allowed fill:#dcfce7,stroke:#16a34a,color:#14532d
    class E1,E2 denied
    class OK allowed
```

Validation : signature RS256, dates de validité, issuer `http://localhost:8180/realms/microservices-realm`, audience `microservices-api`. Les rôles du claim `realm_access.roles` sont convertis en autorités Spring `ROLE_USER` et `ROLE_ADMIN`. Le décodage d'un token ne prouve pas sa validité. Une autorisation positive ne garantit pas que la route existe ou que le traitement métier réussira.

### 2.6 Communication interservices — agrégation d'une facture

```mermaid
sequenceDiagram
    autonumber
    participant A as Angular / Postman
    participant G as Gateway
    participant B as Billing Service
    participant C as Customer Service
    participant I as Inventory Service
    A->>G: GET /api/bills/1 + JWT
    G->>B: GET /api/bills/1 + JWT
    B->>C: GET /api/customers/1 + même JWT
    C-->>B: Client
    B->>I: GET /api/products/1 + même JWT
    I-->>B: Produit et prix
    B->>B: Calcul total = prix × quantité (2)
    B-->>G: Facture agrégée
    G-->>A: JSON de la facture
```

Le service Billing transmet le token de l'appelant via `RestClient` ; chaque service cible effectue sa propre validation. Les factures sont en lecture seule dans ce TP.

### 2.7 Cycle de vie des tokens

```mermaid
flowchart LR
    L[Authentification] --> T[Access Token]
    L --> R[Refresh Token]
    T --> A[Appel API protégé]
    T --> E[Expiration]
    E --> F{Session et refresh valides ?}
    R --> F
    F -->|Oui| K[Keycloak /token]
    K --> N[Nouvel Access Token]
    N --> A
    F -->|Non| L
```

| Paramètre | Configuration initiale | Test demandé |
|---|---|---|
| Access Token Lifespan | 5 min | 1 min |
| SSO Session Idle | 10 min | Vérifier l'expiration par inactivité |
| SSO Session Max | 30 min | Vérifier la limite maximale de session |

Les limites de session encadrent le renouvellement du token ; les tests détaillés figurent dans la Partie 1.

## 3. Partie 1 — Keycloak 19

Le fichier `keycloak/microservices-realm-realm.json` est importé automatiquement au premier démarrage. Le volume conserve ensuite la configuration. Vérifiez les étapes ci-dessous dans la console, ou recréez-les manuellement dans une realm de test séparée.

1. Télécharger : `docker pull quay.io/keycloak/keycloak:19.0.3` ; `docker images`.
2. Démarrer : `docker compose up -d keycloak` ; `docker compose logs keycloak`.
3. Se connecter à la console admin (admin/admin123).
4. Sélectionner `microservices-realm` dans la liste des realms. Pour une création manuelle : Create realm, saisir le nom, Create.
5. Clients : vérifier `microservices-client` (OpenID Connect, Client authentication ON, Direct access grants ON, Service accounts roles ON, Standard flow OFF) ; onglet Credentials : secret. Vérifier `angular-client` (Client authentication OFF, Standard flow ON, Direct access grants OFF, redirect URI `http://localhost:4200/*`, Web origins `http://localhost:4200`, PKCE S256). Les libellés peuvent varier légèrement avec l'interface de Keycloak 19.
6. Users : vérifier `user1`, `admin1`. Pour créer un utilisateur, Add user, puis Credentials > Set password, Temporary OFF.
7. Realm roles : créer ou vérifier `USER` et `ADMIN`.
8. Users > utilisateur > Role mapping > Assign role : USER pour user1 ; USER et ADMIN pour admin1. Clients > microservices-client > Service accounts roles : attribuer USER au compte de service. Si le test 14 renvoie 403, vérifier cette dernière affectation.
9. Vérifier le mapper d'audience dans chaque client, Client scopes > scope dédié du client > Mappers : type Audience, Included Custom Audience `microservices-api`, Add to access token ON. Le scope `roles` doit être un scope par défaut afin que `realm_access.roles` figure dans les tokens. Le JSON fournit déjà ces paramètres.

### Postman : authentification et JWT

Importer `postman/Keycloak-TP.postman_collection.json`. Les variables de collection sont préconfigurées. Ouvrir les requêtes dans l'ordre ou exécuter Run collection. Les scripts enregistrent les tokens localement dans les variables de collection ; ne pas publier une collection exportée contenant des tokens actifs.

Endpoint : `POST http://localhost:8180/realms/microservices-realm/protocol/openid-connect/token`

Dans Body > x-www-form-urlencoded :

| Password grant | Refresh grant | Client credentials |
|---|---|---|
| grant_type=password | grant_type=refresh_token | grant_type=client_credentials |
| client_id=microservices-client | client_id=microservices-client | client_id=microservices-client |
| client_secret=tp-secret-local-2026 | client_secret=tp-secret-local-2026 | client_secret=tp-secret-local-2026 |
| username=user1 | refresh_token=valeur du refresh | — |
| password=User123! | — | — |

La réponse attendue au password grant est HTTP 200 avec `access_token`, `refresh_token`, `expires_in`, `refresh_expires_in` et `token_type`. Client credentials authentifie un compte de service et renvoie normalement uniquement un access token. Il ne représente pas l'utilisateur humain.

**Analyse JWT :** exécuter la requête 02, ouvrir View > Show Postman Console : les deux payloads JSON y sont affichés. Un JWT a trois segments (header, payload, signature). Le décodage n'est PAS une validation cryptographique. `iss` est l'émetteur ; `sub` l'identifiant du sujet ; `aud` le destinataire ; `exp` l'expiration ; `iat` la date d'émission ; `azp` le client ; `realm_access.roles` les rôles (sur l'access token). Le refresh token est destiné à Keycloak, jamais aux API métier. Ne pas partager les tokens avec un décodeur externe.

### Modifier les durées

Realm settings > Tokens : Access Token Lifespan initialement 5 minutes (300 s), changer à 1 minute. Realm settings > Sessions : SSO Session Idle 10 minutes, SSO Session Max 30 minutes ; ces paramètres encadrent la validité de la session/du refresh token. Client settings > Advanced peut contenir des overrides. Sauvegarder et relancer la requête 01 : `expires_in` doit refléter la nouvelle durée. Attendre l'expiration d'un token sans le rafraîchir puis appeler la requête 07 : un 401 est attendu après le délai de tolérance d'horloge (Spring Security applique par défaut 60 s). Lancer la requête 03 avant expiration de la session, puis 07 : 200 attendu. Les tokens déjà émis ne changent pas rétroactivement. Remettre ensuite 5 minutes pour exécuter la collection complète.

## 4. Partie 2 — Spring et Angular

### Endpoints (via Gateway)

| Méthode | Route | Rôle autorisé |
|---|---|---|
| GET | `/api/customers` ou `/api/customers/{id}` | USER, ADMIN |
| POST | `/api/customers` | ADMIN |
| PUT / DELETE | `/api/customers/{id}` | ADMIN |
| GET | `/api/products` ou `/api/products/{id}` | USER, ADMIN |
| POST | `/api/products` | ADMIN |
| PUT / DELETE | `/api/products/{id}` | ADMIN |
| GET | `/api/bills` ou `/api/bills/1` | USER, ADMIN |

Exemples de corps JSON : client `{"name":"Ali","email":"ali@example.test"}` ; produit `{"name":"Souris","price":120}`. La facture pédagogique agrège le client 1, le produit 1 et une quantité de 2 ; elle vaut initialement 11000 MAD. Éviter de supprimer les données d'ID 1 avant ce test. Le module Billing est en lecture seule.

### Tests à exécuter

La collection Postman contient 16 requêtes : password USER, analyse JWT, refresh, client credentials, password ADMIN, accès anonyme 401, lecture USER 200, écriture USER 403, création ADMIN 201, modification ADMIN 200, suppression ADMIN 204, produits, facture agrégée, compte de service, mauvais mot de passe et mauvais secret. Les codes sont des **résultats attendus**, à vérifier sur votre machine. Pour vérifier l'audience, examiner `aud` dans le token. Pour vérifier que la Gateway ne suffit pas à elle seule, lire les `SecurityConfig.java` des trois services : la même validation et les règles d'autorisation y sont appliquées.

### Angular

1. Ouvrir http://localhost:4200. Redirection automatique vers la page de login Keycloak.
2. Se connecter comme `user1`. Vérifier les onglets Clients, Produits, Factures ; aucun formulaire de modification n'est visible.
3. Se déconnecter (la page protégée redirige vers la connexion), se connecter comme `admin1`. Vérifier les boutons Ajouter et Supprimer pour clients/produits.
4. Ajouter un client, constater HTTP 201, puis le supprimer (HTTP 204).
5. Le contrôle réel des accès est effectué côté Spring, pas uniquement par la visibilité des boutons Angular.

## 5. Compte rendu et captures réelles

Voir `docs/CAPTURES.md` pour les 22 preuves à produire. Ne pas présenter des résultats attendus comme des tests exécutés.

### 5.1 Captures du site et des tests

| Capture | Écran | Vérification attendue |
|---|---|---|
| 01 | Page de connexion Keycloak | Redirection depuis Angular |
| 02–04 | Angular — user1 : clients, produits, factures | HTTP 200 et lecture seule |
| 05–07 | Angular — admin1 : clients, produits, factures | HTTP 200 ; formulaire sur clients et produits |
| 08 | Console Keycloak — Clients | Deux clients OIDC |
| 09 | Console Keycloak — Users | user1 et admin1 |
| 10 | Console Keycloak — Realm roles | USER et ADMIN |
| 11 | Rapport Newman / Postman | Codes HTTP et assertions réellement obtenus |

Les captures peuvent être réalisées manuellement (Windows : `Win + Maj + S`) ou au moyen du script séparé `captures-keycloak.py`, s'il est disponible. Dans le dossier du projet en cours d'exécution :

```powershell
python -m pip install playwright
python -m playwright install chromium
python "$HOME\Downloads\captures-keycloak.py"
```

Le script nécessite Python, et Node.js/npx pour Newman. Les résultats sont enregistrés dans `docs/captures/`. Il n'est pas inclus dans les 40 fichiers du projet de référence. Pour exécuter les tests indépendamment du script : importer la collection dans Postman et utiliser Collection Runner, ou lancer `npx --yes newman run postman/Keycloak-TP.postman_collection.json` dans un terminal privé. Ne pas partager la sortie brute, susceptible de contenir des informations sensibles.

### 5.2 Galerie à compléter après exécution

Les images ci-dessous ne sont pas fournies avec ce README. Une fois les captures réellement obtenues, ajouter les fichiers dans `docs/captures/` et retirer les marqueurs de commentaire HTML autour des liens correspondants pour les afficher sur GitHub.

<!--
#### Connexion Keycloak
![Connexion Keycloak](docs/captures/01-login-keycloak.png)

#### Interface Angular — USER
![Clients en lecture seule](docs/captures/02-angular-user-clients.png)
![Produits en lecture seule](docs/captures/03-angular-user-produits.png)
![Factures](docs/captures/04-angular-user-factures.png)

#### Interface Angular — ADMIN
![Gestion des clients](docs/captures/05-angular-admin-clients.png)
![Gestion des produits](docs/captures/06-angular-admin-produits.png)
![Consultation des factures](docs/captures/07-angular-admin-factures.png)

#### Console Keycloak
![Clients](docs/captures/08-keycloak-clients.png)
![Utilisateurs](docs/captures/09-keycloak-users.png)
![Roles](docs/captures/10-keycloak-roles.png)

#### Tests de sécurité
![Résultats réels Newman](docs/captures/11-newman-resultats.png)
-->

Avant publication, masquer les mots de passe, secrets, JWT actifs et toute donnée privée. Ajouter uniquement les captures réelles vérifiées.

### 5.3 Grille des 16 tests Postman

| N° | Scénario | HTTP attendu |
|---|---|---|
| 01 | Password USER | 200 |
| 02 | Décodage des JWT et découverte OIDC | 200 |
| 03 | Refresh Token | 200 |
| 04 | Client Credentials | 200 |
| 05 | Password ADMIN | 200 |
| 06 | Accès sans token | 401 |
| 07 | USER — consultation clients | 200 |
| 08 | USER — création interdite | 403 |
| 09 | ADMIN — création client | 201 |
| 10 | ADMIN — modification client | 200 |
| 11 | ADMIN — suppression client | 204 |
| 12 | USER — consultation produits | 200 |
| 13 | USER — facture et propagation JWT | 200 |
| 14 | Compte de service — consultation produits | 200 |
| 15 | Mot de passe incorrect | 400 |
| 16 | Secret client incorrect | 401 |

Ces valeurs sont les résultats attendus de la collection ; les résultats observés restent à renseigner après exécution.

## 6. Structure

Arborescence complète des 40 fichiers du ZIP de référence (hors fichiers générés à l’exécution). Les noms des packages Java restent inchangés pour préserver la compatibilité avec le code.

```text
microservices-security-keycloak/
├── backend/
│   ├── billing-service/
│   │   ├── src/main/
│   │   │   ├── java/com/atiqaessayouti/billingservice/
│   │   │   │   ├── Application.java
│   │   │   │   ├── BillingController.java
│   │   │   │   └── SecurityConfig.java
│   │   │   └── resources/
│   │   │       └── application.properties
│   │   └── pom.xml
│   ├── customer-service/
│   │   ├── src/main/
│   │   │   ├── java/com/atiqaessayouti/customerservice/
│   │   │   │   ├── Application.java
│   │   │   │   ├── CustomerController.java
│   │   │   │   └── SecurityConfig.java
│   │   │   └── resources/
│   │   │       └── application.properties
│   │   └── pom.xml
│   ├── gateway-service/
│   │   ├── src/main/
│   │   │   ├── java/com/atiqaessayouti/gatewayservice/
│   │   │   │   ├── Application.java
│   │   │   │   └── SecurityConfig.java
│   │   │   └── resources/
│   │   │       └── application.properties
│   │   └── pom.xml
│   ├── inventory-service/
│   │   ├── src/main/
│   │   │   ├── java/com/atiqaessayouti/inventoryservice/
│   │   │   │   ├── Application.java
│   │   │   │   ├── ProductController.java
│   │   │   │   └── SecurityConfig.java
│   │   │   └── resources/
│   │   │       └── application.properties
│   │   └── pom.xml
│   ├── .dockerignore
│   ├── Dockerfile
│   └── pom.xml
├── docs/
│   └── CAPTURES.md
├── frontend/
│   ├── src/
│   │   ├── app.html
│   │   ├── index.html
│   │   ├── main.ts
│   │   └── styles.css
│   ├── .dockerignore
│   ├── angular.json
│   ├── Dockerfile
│   ├── nginx.conf
│   ├── package.json
│   ├── proxy.conf.json
│   └── tsconfig.json
├── keycloak/
│   └── microservices-realm-realm.json
├── postman/
│   └── Keycloak-TP.postman_collection.json
├── .gitignore
├── compose.yaml
├── README.md
└── start.ps1
```

| Couche | Technologies |
|---|---|
| Identité | Keycloak 19.0.3, OAuth 2.0, OpenID Connect |
| Backend | Java 21, Maven, Spring Boot 3.3.5, Spring Security |
| Gateway | Spring Cloud 2023.0.3, Spring Cloud Gateway |
| Frontend | Angular 18.2, TypeScript, keycloak-js 19.0.3, Nginx |
| Déploiement | Docker, Docker Compose |
| Tests | Postman, JWT, codes HTTP |

## 7. Dépannage

- Port occupé : `Get-NetTCPConnection -LocalPort 8180,8088,4200 -ErrorAction SilentlyContinue`. Arrêter le processus/conteneur concurrent si approprié ; garder les ports prévus pour que redirect URI et issuer restent cohérents.
- Si un ancien conteneur `keycloak19` utilise 8180 : `docker stop keycloak19` (si ce conteneur existe et peut être arrêté).
- 401 : vérifier le token, `iss` exact `http://localhost:8180/realms/microservices-realm`, expiration, audience, clés JWKS. Ne pas désactiver les validations pour masquer une erreur.
- 403 : rôle non attribué, token obtenu avant changement de rôle, mapper/scope absent. Obtenir un nouveau token.
- 502/503 : inspecter `docker compose ps` et `docker compose logs --tail=100 gateway-service billing-service customer-service inventory-service`. Vérifier que les services sont démarrés.
- Une realm déjà existante dans le volume n'est pas réimportée au redémarrage. Corriger dans la console ou réinitialiser avec `docker compose down -v` (efface les données Keycloak de ce projet), puis `docker compose up -d --build`.
- Arrêt normal sans perte de configuration Keycloak : `docker compose down`.

## 8. Publication GitHub (optionnelle)

Dépôt de référence du code : [atiqaessayouti/microservices-security-keycloak](https://github.com/atiqaessayouti/microservices-security-keycloak). Cette documentation est personnalisée pour Agrigah Aya ; elle ne modifie ni la paternité du code ni les packages Java existants. Pour une publication personnelle, utiliser un dépôt autorisé et conserver les crédits du projet de référence.

Pour mettre à jour ce README dans un dépôt Git déjà initialisé :

```powershell
git status
git add README.md
git commit -m "docs: documentation Keycloak et architecture microservices"
git push origin main
```

Ne pas réinitialiser le dépôt ni forcer le push. Vérifier avant publication qu'aucun token actif ni secret réel n'est présent. Les identifiants fournis sont uniquement des exemples de laboratoire.

## Conclusion

Ce TP illustre une architecture à authentification centralisée, séparation des responsabilités et contrôle des accès côté serveur. La distinction entre USER et ADMIN, le renouvellement des tokens et la propagation du JWT entre services constituent les points clés à démontrer. La validation finale nécessite le démarrage des conteneurs et la vérification des résultats sur la machine locale.

## Références

- Vidéos de l'énoncé : https://www.youtube.com/watch?v=GkdfhMiok3c ; https://www.youtube.com/watch?v=33B_nQgQaSs ; https://www.youtube.com/watch?v=YQRYMKbfJTA
- Keycloak 19.0.3 : https://github.com/keycloak/keycloak/releases/tag/19.0.3
- Spring Security JWT : https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html
- Spring Cloud : https://spring.io/blog/2024/07/11/spring-cloud-2023-0-3-aka-leyton-has-been-released

**État de validation à la livraison :** vérifications statiques des fichiers JSON, XML et YAML ; compilation Maven, build Angular et tests Docker/Postman non exécutés dans l'environnement de génération (Docker/Maven indisponibles, réseau npm inaccessible). Les étapes ci-dessus permettent la validation réelle sur votre machine.
