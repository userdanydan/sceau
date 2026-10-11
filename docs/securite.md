# Sécurité – Sceau
Dernière vérification : 2026-10-11 (sous-agent indépendant `securite`, modèle Sonnet 5.5 `claude-sonnet-5-5`, contrôle sur pièces
avant la première mise en ligne ; aucun accès à la VM ni à la production) · Référentiel : OWASP Top 10 (édition 2025), ASVS niveau 2

## Surface d'attaque
| Entrée | Qui peut l'atteindre | Contrôles |
|---|---|---|
| `POST /verifier` (PDF déposé) | Tout internaute (site public à terme) | 10 par minute et par IP ; 20 Mo max ; PDF traité en mémoire (jamais écrit sur disque), octets écrasés après réponse ; erreurs génériques ; vérification **sans aucun réseau** (voir « SSRF ») |
| `GET /V/<ID>`, `GET /` | Tout internaute | Identifiant validé par expression (`SEAL_ID`), recherche par HMAC, 404 identique pour « absent » et « expiré » ; HTML échappé (kotlinx.html) |
| `POST/DELETE /api/seals` | L'appli bureau (jeton Bearer) | Jeton ≥ 32 car., comparaison en temps constant ; réponses sans détail |
| PDF ouvert dans l'appli bureau | L'utilisateur | Lecture locale ; vérification identique à `/verifier` |
| Carte eID (PKCS#11) | L'utilisateur | PIN en mémoire seulement, effacé après usage |

## Limitation de débit (OWASP A04/A07)
`RateLimitFilter` + `FixedWindowLimiter` (fenêtre fixe d'une minute, compteurs par IP, sans dépendance) :

| Route | Limite par IP | Raison |
|---|---|---|
| `POST /verifier` | 10/min | vérification PDF coûteuse en CPU (VM à 1 cœur) |
| `/api/**` | 30/min | publication/retrait rares ; borne le devinage du jeton (~190 bits) |
| `GET/HEAD /V`, `/V/**` | 60/min | identifiant de 60 bits : énumération impraticable |
| tout le reste, dont `/actuator/health` | non limité | la sonde ne doit jamais recevoir 429 |

Dépassement : 429 + `Retry-After` + phrase i18n, rien de journalisé. Table bornée à 10 000 IP (pleine : nouvelles IP refusées, fail closed) ;
purge à chaque fenêtre et toutes les minutes. IPv6 comptée par préfixe /64 (sinon un abonné contournerait la limite avec ses 2^64 adresses).
*Adresse du client* : `getRemoteAddr()` seulement. Avec `SERVER_FORWARD_HEADERS_STRATEGY=native`, la valve `RemoteIpValve` de Tomcat
substitue l'adresse de `X-Forwarded-For` uniquement si la connexion vient d'un proxy de confiance ; par défaut ses `internalProxies` sont
les réseaux privés (10/8, 172.16/12, 192.168/16, 127/8, 169.254/16, IPv6 locales), ce qui couvre le réseau Docker où Caddy joint le serveur
(le serveur n'est pas publié sur Internet, seul Caddy l'est). Un client externe qui forgerait l'en-tête n'est pas cru, et Caddy
(`trusted_proxies` vide) le réécrit. *Limite assumée* : derrière un NAT d'entreprise, plusieurs personnes partagent un compteur ; un
attaquant à nombreuses adresses IPv4 n'est pas arrêté (la limite protège contre l'abus simple, pas contre un déni de service distribué).
*Preuve* : `RateLimiterTest`, `RateLimitIntegrationTest`.

## Exposition en production (`deploy/oracle/`)
Ports publiés : 80 et 443 de Caddy seulement (80 : défi Let's Encrypt et redirection). Serveur (8080) et Postgres (5432) : réseau interne
de compose, non publiés. HTTPS par Caddy + Let's Encrypt ; **HSTS** (1 an, sans preload) posé par Caddy ; en-têtes CSP, no-referrer,
no-store, Permissions-Policy posés par le serveur. **Aucun journal d'accès** (Caddy sans `log`) ; journaux Docker bornés (3 x 10 Mo).
Conteneur serveur en lecture seule, utilisateur non root.

## SSRF (OWASP A10)
**Menace.** Les adresses AIA (certificat émetteur), OCSP et CRL sont écrites dans les certificats embarqués dans le PDF
déposé, donc choisies par l'attaquant : sans précaution, un certificat forgé ferait appeler au serveur
`http://169.254.169.254/` (métadonnées cloud), un service interne, ou servirait à scanner un réseau.

**Mesure.** `PadesVerifier.offlineVerifier()` : AIA coupé (`aiaSource = null`), aucune source OCSP ni CRL ; la vérification
ne fait **aucun appel réseau**, quel que soit le PDF. Les PDF PAdES embarquent leur chaîne, rien n'est perdu.
*Preuve* : `PadesVerifierTest` (« la vérification ne suit jamais une adresse inscrite dans un certificat du document »).
Conséquence assumée : le certificat n'est jamais rattaché à une autorité reconnue (une signature eID apparaît INDETERMINATE,
affichée « non vérifié »).

## Actifs et menaces
| Actif | Menace | Mesure |
|---|---|---|
| Honnêteté du résultat | Un faux certificat présenté comme reconnu | Règle unique dans `core` (`TrustDisplay`) : « reconnu » seulement si DSS conclut `TOTAL_PASSED`, impossible hors ligne ; sinon « non vérifié auprès d'une autorité reconnue » |
| Serveur (réseau interne, métadonnées cloud) | SSRF par certificat forgé | Voir ci-dessus |
| Disponibilité du serveur | PDF volumineux | 20 Mo max |
| Données personnelles des signataires | Journaux DSS (noms, n° de registre) | `eu.europa.esig: OFF` dans `application.yaml` |

## Constats ouverts
Contrôle du 2026-10-11 (avant première mise en ligne). « Vérifié » = lu dans le code ou outil lancé ; « À confirmer » = raisonné, pas essayé
(Docker non disponible dans l'environnement du contrôle).

| Gravité | Constat | Preuve | Proposition | Statut |
|---|---|---|---|---|
| Important (avant mise en ligne) | Limite de débit contournable par l'écriture du chemin : `RateLimitRule.of` compare `requestURI` brut, alors que Spring route sur le chemin décodé et sans paramètres de chemin (`/%76erifier`, `/verifier;x`, `/api;x/seals`, `/%61pi/seals`). À confirmer par essai | RateLimitFilter.kt:77, :40-47 | Normaliser avant comparaison (décoder, retirer `;…`, fusionner `//`) ou, mieux, refuser en amont (Caddy `@bad path_regexp` ou filtre qui répond 400 si `%` ou `;` dans le chemin) ; test de non-régression | Corrigé 2026-10-11 : `RateLimitRule.canonicalPath` (retire `;…`, décode, ignore `//` et `.`, résout `..`) ; tests unitaires dans `RateLimiterTest`. Essai avec `curl` sur la production à faire après le déploiement |
| Important (avant mise en ligne) | `POST /api/seals` : corps JSON lu et désérialisé AVANT le contrôle du jeton, sans taille maximale (ni Tomcat, ni Caddy) : un anonyme peut envoyer un corps énorme (mémoire, OOM) | Web.kt:48-50, application.yaml (pas de limite hors multipart) | Caddy `request_body { max_size 25MB }` sur tout le site (et 64 Ko pour `/api/*`), et idéalement contrôle du jeton dans un filtre avant lecture du corps | Corrigé 2026-10-11 dans le `Caddyfile` : 21 Mo pour `/verifier`, 64 Ko partout ailleurs. Syntaxe non validée localement (ni Caddy ni Docker sur le Mac) : la valider au premier déploiement (`docker compose logs caddy`, puis un corps de 100 Ko sur `/api/seals`, qui doit recevoir 413). Contrôle du jeton avant lecture du corps : pas fait |
| Moyen | Pas de borne de concurrence ni de délai sur `PadesVerifier.verify` : 10/min et par IP, mais N IP en parallèle = N vérifications DSS de 20 Mo en mémoire sur 1 cœur ; PDF piégé (nombreuses révisions/signatures, objets imbriqués) sans délai maximal. Aucun essai de PDF piégé fait | Web.kt:189-199, Pades.kt:141 | `Semaphore` (2 vérifications simultanées, 503 sinon) + exécution avec délai (`Future.get(timeout)`) ; `mem_limit` sur le conteneur | Ouvert |
| Moyen | Limiteur fail-closed : 10 000 clés remplies par un attaquant ayant beaucoup d'IPv4 ou de /64 IPv6 (un /48 en donne 65 536) bloque `/verifier`, l'API (donc la publication de l'appli) et la lecture des sceaux pour tout nouvel arrivant | RateLimiter.kt:51-55 | Accepté si documenté ; atténuation : limite globale séparée, ou ne pas bloquer `/api` pour les IP déjà connues ; surveiller | Décision à prendre |
| Moyen | Images non épinglées et jamais mises à jour : `postgres:17-alpine`, `caddy:2`, `eclipse-temurin:21-jre` (tags mouvants) ; `docker compose up -d` ne tire pas de nouvelle version, donc Caddy/Postgres ne reçoivent aucun correctif de sécurité tant que personne ne fait `pull` | compose.yaml:7,42 ; Dockerfile:4 | Épingler par digest, `docker compose pull` périodique (ou Dependabot/Renovate sur les digests), `docker scout`/Trivy avant déploiement | Ouvert |
| Moyen | Durcissement des conteneurs incomplet : pas de `cap_drop: [ALL]`, `security_opt: [no-new-privileges:true]`, `mem_limit`/`pids_limit`, ni `healthcheck` du serveur ; `read_only` absent pour caddy et db | compose.yaml:24-40 | Ajouter ces options (serveur : `read_only` déjà là) | Ouvert |
| Moyen | SSH : la désactivation du mot de passe modifie `/etc/ssh/sshd_config`, mais sur Ubuntu 24.04 un fichier de `sshd_config.d/` (ex. 50-cloud-init.conf) est lu AVANT et l'emporte. Pas de vérification du résultat. À confirmer sur la VM | setup-vm.sh:31 | Ajouter `sudo sshd -T | grep -E 'passwordauthentication|permitrootlogin'` et échouer si différent de `no` ; écrire un drop-in `00-sceau.conf` | Ouvert |
| Mineur | `StrictHostKeyChecking=accept-new` : à la première connexion, la clé de l'hôte est acceptée sans contrôle (un MITM pourrait voir le jeton de publication affiché et les secrets générés) | deploy.sh:19 | Récupérer l'empreinte dans la console Oracle et l'enregistrer dans `known_hosts` avant le premier déploiement | Ouvert |
| Mineur | `SCEAU_DOMAIN` interpolé dans une commande distante entre apostrophes ; une valeur avec `'` casse ou injecte (entrée de l'opérateur seul, pas d'attaquant externe) ; domaine non mis à jour si `.env` existe déjà | deploy.sh:48 | Valider `^[a-z0-9.-]+$` au début du script | Ouvert |
| Mineur | Pare-feu : seulement IPv4 (`iptables`) ; `netfilter-persistent save` enregistre aussi les chaînes Docker (restauration au démarrage avant Docker, règles périmées possibles) ; SSH (22) ouvert au monde | setup-vm.sh:22-29 | Restreindre 22 à l'IP de l'opérateur dans la liste de sécurité Oracle ; désactiver IPv6 dans le VCN (sinon docker-proxy IPv6 donne à tous les clients IPv6 la même adresse 172.x : un seul compteur de débit) ; tester un redémarrage de la VM | À confirmer |
| Mineur | Le jeton est accepté sans préfixe `Bearer ` (`removePrefix` ne l'exige pas) ; taille des champs de `PublishRequest` non bornée (après authentification) | Web.kt:67 | Exiger `Bearer `, borner `signerName`/`mentionText` | Ouvert |
| Mineur | `Tr.invoke` remplace `{0}` puis `{1}` en cascade : un nom de signataire contenant `{1}` est substitué (cosmétique, la sortie reste échappée par kotlinx.html) | Tr.kt:19 | Substituer en une passe | Ouvert |
| Mineur | Secrets et base : pas de sauvegarde prévue de `.env` (la perte de `SCEAU_MASTER_KEY` rend tous les sceaux illisibles) ni du volume `db-data` ; jeton affiché dans le terminal au premier déploiement | init-env.sh:13-14 | Copie hors VM de `.env` (gestionnaire de mots de passe) ; décision de produit sur la sauvegarde | Décision à prendre |
| Info | Aucune vraie signature eID testée | | Essayer avec la carte de l'utilisateur | Ouvert |
| Info | Après déploiement, tester : `X-Forwarded-For` forgé ne contourne pas le compteur ; en-têtes (CSP, HSTS) présents ; ports 80/443 seuls ouverts (nmap depuis l'extérieur) ; `/actuator/env` = 404 | | Essais à faire par le propriétaire | À faire |

Corrigé : limitation de débit sur `/verifier` (2026-10-07).

## Vérifié le 2026-10-11 (conforme)
- Dépendances résolues du serveur (Tomcat 11.0.24, Spring Web 7.0.9, PDFBox 3.0.8, BouncyCastle 1.85, PostgreSQL 42.7.13, Flyway 12.4.0, Logback 1.5.38,
  Jackson 3.1.5, SnakeYAML 2.6, DSS 6.5, ZXing 3.5.4, commons-io 2.22.0) : aucune vulnérabilité connue dans OSV (api.osv.dev, requête du 2026-10-11).
- Adresse du client : Caddy (`trusted_proxies` vide) réécrit `X-Forwarded-For` ; `RemoteIpValve` ne croit l'en-tête que d'un proxy interne ; seul Caddy est publié (lu dans le code et la doc de Tomcat/Caddy ; essai réel à faire, voir ci-dessus).
- Jeton : comparaison `MessageDigest.isEqual`, ≥ 32 caractères, refus de démarrer sans secret ; SQL paramétré partout ; HTML échappé (kotlinx.html) ; chiffrement AES-256-GCM avec nonce aléatoire et AAD.
- Anti-SSRF : `aiaSource = null`, aucune source OCSP/CRL ; actuator réduit à `health` ; `.env` ignoré par git et par Docker ; secrets en `umask 077` ; utilisateur non root ; Postgres non publié.
- Multipart : 20 Mo, en mémoire, nombre de parties borné par défaut de Tomcat.

## Décisions
- 2026-10-07 : limitation de débit par IP en mémoire (fenêtre fixe), sans dépendance ; HSTS et absence de journal d'accès via Caddy.
- 2026-10-07 : vérification hors ligne, intégrité seule, aucun appel réseau (anti-SSRF).
- Décision 2026-10-07 : validation par listes de confiance UE abandonnée par l'utilisateur (le code et ses garde-fous, dont
  `OutboundGuard`, ont été retirés ; ils ne protégeaient que cette fonctionnalité).
- 2026-10-11 : premier contrôle indépendant (sous-agent `securite`) avant mise en ligne ; deux constats « important » à corriger avant d'ouvrir au public.
