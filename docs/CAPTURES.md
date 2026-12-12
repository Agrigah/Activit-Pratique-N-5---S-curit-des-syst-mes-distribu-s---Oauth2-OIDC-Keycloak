# Captures à réaliser pour le rapport

| N° | Écran à capturer | Résultat attendu |
|---|---|---|
| 01 | docker images | Keycloak 19.0.3 |
| 02 | docker compose ps + logs | Services démarrés |
| 03 | Console admin | Connexion master |
| 04 | Sélection Realm | microservices-realm |
| 05 | Clients + configuration | Clients Postman et Angular |
| 06 | Users | user1 et admin1 |
| 07 | Realm roles | USER et ADMIN |
| 08 | Role mapping | Affectations correctes |
| 09 | Postman requête 01 | 200 password grant |
| 10 | Console Postman requête 02 | Claims access et refresh (masquer données sensibles) |
| 11 | Postman requête 03 | 200 refresh grant |
| 12 | Postman requête 04 | 200 client credentials |
| 13 | Realm settings Tokens | Access Token Lifespan modifié |
| 14 | Realm settings Sessions | SSO idle/max |
| 15 | Postman requête 06 | 401 sans token |
| 16 | Postman requêtes 07 et 08 | 200 lecture / 403 écriture USER |
| 17 | Postman requêtes 09 à 11 | ADMIN 201/200/204 |
| 18 | Postman requête 13 | Facture agrégée |
| 19 | Angular page de connexion | Redirection Keycloak |
| 20 | Angular user1 | Lecture seule |
| 21 | Angular admin1 | Formulaire Ajouter et suppression |
| 22 | Postman Collection Runner | Résultats des tests |

Masquer mots de passe, secrets et valeurs de tokens dans les captures. Insérer uniquement les captures réellement obtenues.
