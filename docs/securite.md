# Sécurité – Sceau
Dernière vérification : 2026-10-11 (sous-agent indépendant `securite`, modèle Sonnet 5.5 `claude-sonnet-5-5`, 2e contrôle sur pièces :
distribution publique de l'appli, publication ouverte, pipeline GitHub Actions ; tests `:core:jvmTest :signing:test :server:test` lancés et verts ;
aucun accès à la VM ; la production sert encore l'ancienne version, `/telecharger` y répond 404) · Référentiel : OWASP Top 10 (édition 2025), ASVS niveau 2

## Surface d'attaque
| Entrée | Qui peut l'atteindre | Contrôles |
|---|---|---|
| `POST /verifier` (PDF déposé) | Tout internaute (site public à terme) | 10 par minute et par IP ; 20 Mo max ; PDF traité en mémoire (jamais écrit sur disque), octets écrasés après réponse ; erreurs génériques ; vérification **sans aucun réseau** (voir « SSRF ») |
| `GET /V/<ID>`, `GET /` | Tout internaute | Identifiant validé par expression (`SEAL_ID`), recherche par HMAC, 404 identique pour « absent » et « expiré » ; HTML échappé (kotlinx.html) |
| `POST /api/seals` (publication) | **Tout internaute, sans authentification** (décision 2026-10-11) | `PublicationRules` (nom ≤ 200, mention ≤ 500, durée 1..120 mois, code de retrait 26 car. base 32), identifiant 12 car., date ISO ; 20/heure/IP ; corps ≤ 64 Ko (Caddy) ; `documentSha256` NON borné (voir constats) |
| `DELETE /api/seals/<ID>` (retrait) | Détenteur du code de retrait du sceau (130 bits, HMAC côté serveur, `MessageDigest.isEqual`) ou jeton d'administration | Préfixe `Bearer ` exigé ; 30/min/IP ; ligne publiée avant V2 : administrateur seul |
| `GET /telecharger`, `/conditions` | Tout internaute | Texte i18n ; noms de fichier et empreintes du manifeste filtrés par expression (`DownloadCatalog`) ; liens `mailto:` encodés (RFC 6068) |
| `GET /telechargements/*` | Tout internaute | Caddy `file_server` en lecture seule sur `/srv/downloads`, sans `browse`, `Content-Disposition: attachment`, `nosniff`, CSP `default-src 'none'` ; PAS de limite de débit |
| CI/CD GitHub Actions | Quiconque a un accès en écriture au dépôt (privé) | Voir « Pipeline » |
| PDF ouvert dans l'appli bureau | L'utilisateur | Lecture locale ; vérification identique à `/verifier` |
| Carte eID (PKCS#11) | L'utilisateur | PIN en mémoire seulement, effacé après usage |

## Limitation de débit (OWASP A04/A07)
`RateLimitFilter` + `FixedWindowLimiter` (fenêtre fixe d'une minute, compteurs par IP, sans dépendance) :

| Route | Limite par IP | Raison |
|---|---|---|
| `POST /verifier` | 10/min | vérification PDF coûteuse en CPU (VM à 1 cœur) |
| `POST /api/seals` | 20/heure | publication ouverte : borne le remplissage de la base depuis une adresse (~480 lignes/jour) |
| autres `/api/**` (retrait) | 30/min | borne le devinage du code de retrait (130 bits) et du jeton d'administration (~190 bits) |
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

## Publication ouverte et retrait (A01/A04, ASVS V4)
Depuis le 2026-10-11 n'importe quelle copie de l'appli publie. Contrôles lus dans le code : `SealService.publish` (SceauServer.kt) refuse
tout ce qui sort de `PublicationRules`, un identifiant hors `^[0-9A-HJKMNP-TV-Z]{12}$` et une date non ISO ; l'insertion est `on conflict do nothing`
(409, jamais d'écrasement) ; le code de retrait n'est jamais stocké (HMAC avec clé dérivée HKDF, lié à la clé de ligne) ; la comparaison est en temps
constant ; un mauvais code donne 403 sans effet. Le HTML des pages est échappé (kotlinx.html), CSP sans script : le nom et la mention
arbitraires ne peuvent pas exécuter de code. *Limites* : voir les constats « usurpation » et « remplissage ».

## Pipeline (A08, supply chain)
- `ci.yml` : `permissions: contents read` ; `pull_request` n'a accès à aucun secret (les secrets de dépôt ne sont pas transmis aux forks, et le dépôt est privé) ;
  le job `deploy` n'a lieu que pour un `push` sur `main` après `check`. Clé SSH écrite en `chmod 600`, supprimée en fin de job (`if: always()`),
  `known_hosts` fourni en secret et `StrictHostKeyChecking=yes` (`deploy.sh` et `publish-downloads.sh`, blocs `SSH_OPTS`).
- Injection : les valeurs externes (`GITHUB_REF_NAME`) passent par des variables d'environnement entre guillemets, et la version est validée
  (`*[!0-9.]*` dans `publish-downloads.sh`, égalité tag = `appVersion` dans `release.yml`). Une seule interpolation directe dans un `run:` :
  `${{ vars.SCEAU_DOMAIN }}` (release.yml, étape « La page propose… »), valeur d'un administrateur du dépôt.
- Noms de fichiers publiés : `publish-downloads.sh` refuse tout caractère hors `[A-Za-z0-9._-]` ; `DownloadCatalog` refiltre.

## Actifs et menaces
| Actif | Menace | Mesure |
|---|---|---|
| Honnêteté du résultat | Un faux certificat présenté comme reconnu | Règle unique dans `core` (`TrustDisplay`) : « reconnu » seulement si DSS conclut `TOTAL_PASSED`, impossible hors ligne ; sinon « non vérifié auprès d'une autorité reconnue » |
| Serveur (réseau interne, métadonnées cloud) | SSRF par certificat forgé | Voir ci-dessus |
| Disponibilité du serveur | PDF volumineux | 20 Mo max |
| Données personnelles des signataires | Journaux DSS (noms, n° de registre) | `eu.europa.esig: OFF` dans `application.yaml` |

## Constats ouverts
Contrôle du 2026-10-11 (2e passage). « Vérifié » = lu dans le code, test lancé ou GET réel ; « À confirmer » = raisonné, pas essayé (pas d'accès à la VM ;
la production n'a pas encore la nouvelle version : le Caddyfile et `/telecharger` ne peuvent pas être essayés).
Totaux : CRITIQUE 0 · ÉLEVÉ 1 · MOYEN 10 · MINEUR 9 (hors « Info »).

| Gravité | Constat | Preuve | Proposition | Statut |
|---|---|---|---|---|
| ÉLEVÉ | **Installateurs non signés, intégrité non démontrable.** Les empreintes SHA-256 sont servies par le même serveur et le même domaine (DuckDNS, gratuit) que les fichiers : elles ne protègent que d'une corruption de transfert, pas d'un fichier remplacé (VM compromise, clé de déploiement volée, compte DuckDNS détourné, erreur de pipeline). La page demande en outre de passer outre Gatekeeper/SmartScreen. Un installateur piégé verrait le PIN eID saisi dans l'appli | publish-downloads.sh (calcul puis dépôt par la même clé) ; Web.kt `download` (`DL_UNSIGNED`, `fileList`) ; Caddyfile `handle_path /telechargements/*` | Second canal pour l'empreinte (page de release GitHub / dépôt, attestation de provenance `actions/attest-build-provenance`, vérifiable par `gh attestation verify`), signature GPG des `.deb` et des empreintes ; à terme notarisation Apple et signature Authenticode | Ouvert, décision à prendre |
| MOYEN | **Usurpation / retrait inefficace.** La première publication d'un identifiant gagne, et rien ne lie la page au PDF. Qui détient un PDF cacheté dont le sceau n'est PAS (ou plus) publié (signataire qui a décliné la publication, sceau retiré, publication échouée hors ligne, expiré) peut publier sous cet identifiant un autre nom et une autre mention : le QR du document mène à un mensonge. Un sceau retiré par son signataire (droit à l'effacement) peut être republié par n'importe quel destinataire du PDF | SceauServer.kt `SealService.publish` (aucun lien avec le document ; `on conflict do nothing`) et `withdraw` (suppression sans trace) | Publier avant de remettre le PDF et signaler l'échec ; après retrait, garder une trace minimale non réversible (HMAC de l'identifiant seul) pour interdire la republication, à arbitrer avec le RGPD ; la page dit déjà « déclaré » | Ouvert, décision à prendre |
| MOYEN | **Remplissage de la base.** `documentSha256` (et enums) n'est pas contrôlé : une ligne peut peser ~64 Ko (limite Caddy), 20 lignes/h/IP = 1,3 Mo/h/IP ; pas de plafond global, durée jusqu'à 10 ans, IPv6 /64 ou botnet contournent la limite par IP. Contenu libre (nom 200, mention 500 car. : propos d'hameçonnage affichés sur le domaine du produit, caractères de contrôle/bidi non filtrés) | PublishedSeal.kt (`documentSha256`, `PublicationRules.isAcceptable` sans contrôle de ce champ) ; Web.kt `SealApi.publish` | Valider `documentSha256` (`^[0-9a-f]{64}$` ou null) ; refuser caractères de contrôle et U+202A..202E / U+2066..2069 ; plafond global de lignes (429 au-delà) et alerte | Corrigé en partie 2026-10-11 : `documentSha256` = SHA-256 ou rien, nom et mention sans caractères de contrôle ni de mise en forme invisibles (`PublicationRules.isPlainText`, `PublicationRulesTest`). Ouvert : plafond global de lignes |
| MOYEN | **Actions épinglées par tag mobile, pas par SHA** : `actions/checkout@v7`, `setup-java@v6`, `gradle/actions/setup-gradle@v6`, `docker/setup-qemu-action@v4`, `upload-artifact@v7`, `download-artifact@v8`. Une action tierce compromise ou un tag réécrit s'exécute dans les jobs `deploy`/`publish` qui détiennent la clé SSH root-équivalente de la VM | ci.yml ; release.yml | Épingler par SHA de commit (commentaire de version) et Dependabot `github-actions` | Corrigé 2026-10-11 : toutes les actions épinglées par SHA (commentaire de version), `.github/dependabot.yml` (github-actions, hebdomadaire) |
| MOYEN | **Clé de déploiement trop puissante et partagée.** Une seule clé (`SCEAU_DEPLOY_SSH_KEY`) sert au déploiement et à la publication des installateurs ; elle ouvre `ubuntu@VM`, qui exécute `sudo docker …` : root de fait, donc `.env` (clé maîtresse, mot de passe de base), la base, les installateurs. Les jobs qui la lisent exécutent du code du dépôt (`./gradlew`), sans environnement GitHub protégé ni approbation | ci.yml (étape « Clé de déploiement ») ; deploy.sh ; publish-downloads.sh | Deux clés : celle de publication restreinte dans `authorized_keys` (`restrict,command="…"`) à l'écriture de `/opt/sceau/downloads` ; pour le déploiement, un utilisateur limité à `docker compose` ; protéger `main` (revue, pas de force-push) et les tags `v*` | Ouvert |
| MOYEN | **Ancien jeton de publication devenu jeton d'administration** : `init-env.sh` renomme `SCEAU_PUBLISH_TOKEN` en `SCEAU_ADMIN_TOKEN` sans changer la valeur. Elle a été affichée au premier déploiement, copiée dans le trousseau Mac et dans des appli d'avant le 2026-10-11, et permet maintenant de retirer n'importe quel sceau | init-env.sh (bloc « Migration unique ») | Régénérer le jeton à ce déploiement et le tenir hors de l'appli | Corrigé 2026-10-11 : `init-env.sh` supprime l'ancien jeton et tire un nouveau `SCEAU_ADMIN_TOKEN` à la migration (essayé sur un .env factice) |
| MOYEN | Pas de borne de concurrence ni de délai sur `PadesVerifier.verify` (N IP en parallèle = N analyses DSS de 20 Mo sur 1 cœur) ; PDF piégé sans délai maximal | Web.kt `verify`, Pades.kt | `Semaphore` (2 simultanées, 503 sinon) + délai ; `mem_limit` | Ouvert |
| MOYEN | Limiteur fail-closed : 10 000 clés remplies (nombreuses IPv4 / `/64` IPv6) bloquent `/verifier`, l'API et la lecture pour tout nouvel arrivant ; avec la publication ouverte, la publication des vrais signataires échoue aussi | RateLimiter.kt:51-55 | Limite globale séparée, ou ne pas bloquer les IP déjà connues ; surveiller | Décision à prendre |
| MOYEN | Images non épinglées et jamais mises à jour (`postgres:17-alpine`, `caddy:2`, `eclipse-temurin:21-jre`) ; `up -d` ne tire pas de correctif | compose.yaml ; Dockerfile | Digest + `docker compose pull` périodique ou Renovate ; Trivy | Ouvert |
| MOYEN | Durcissement des conteneurs incomplet : pas de `cap_drop: [ALL]`, `no-new-privileges`, `mem_limit`/`pids_limit`, `healthcheck` du serveur ; `read_only` absent pour caddy et db | compose.yaml | Ajouter ces options | Ouvert |
| MOYEN | SSH : sur Ubuntu 24.04, `sshd_config.d/*` peut l'emporter sur `/etc/ssh/sshd_config` ; pas de vérification (à confirmer sur la VM). Port 22 ouvert au monde | setup-vm.sh | `sshd -T` en échec si `passwordauthentication`/`permitrootlogin` ≠ `no` ; drop-in `00-sceau.conf` ; fail2ban | Ouvert |
| MINEUR | **Détection des ajouts après signature contournable en partie** : `modifiedAfterLastSignature` est faux dès qu'UNE signature couvre la fin du fichier. Un tiers qui complète le document puis le signe avec son propre certificat (même auto-signé) supprime l'alerte ; la signature du premier signataire reste « intacte » sans dire qu'elle ne couvre plus ce qu'on lit (le 2e signataire reste affiché). Fail-closed lu pour : `ByteRange` de taille ≠ 4, plage incohérente (`isSignatureByteRangeValid`), octets non blancs après la signature ; blancs finaux tolérés | Pades.kt (`coveredEnd`, `modifiedAfterLastSignature`, `significantLength`) | Signaler par signature « version antérieure » (`coversWholeDocument` déjà calculé) ; exploiter la détection de modifications de DSS ; test à 2 signatures | Corrigé 2026-10-11 : chaque signature qui ne couvre pas la fin du fichier est dite « version antérieure » (site et appli, `verify.earlier_version`) ; test à deux signatures dans `SealWorkflowTest` |
| MINEUR | `DELETE /api/seals/<ID>` : 204 pour un identifiant absent, 403 pour un identifiant présent avec un mauvais code : oracle d'existence sans le code (30/min/IP, hors du compteur de `/V`) | SceauServer.kt `withdraw` ; Web.kt `SealApi.withdraw` | Même réponse dans les deux cas, ou compter dans LOOKUP | Ouvert |
| MINEUR | `release.yml` : un tag `v*.*.*` posé sur n'importe quel commit (branche non fusionnée, CI non vert) publie des installateurs sur le site officiel | release.yml (`on.push.tags`) | Vérifier que le commit est sur `main` et vert ; protéger les tags | Corrigé 2026-10-11 : le job vérifie que le commit du tag est sur `main` (`git merge-base --is-ancestor`) |
| MINEUR | `GET /telechargements/*` non limité en débit (installateurs ~100-200 Mo) : épuisement de la bande passante ou du quota ; anciennes versions jamais purgées (disque) | Caddyfile ; publish-downloads.sh (en-tête) | Cloudflare/CDN gratuit devant le domaine, ou purge ; surveiller le disque | Ouvert |
| MINEUR | `release.yml` interpole `${{ vars.SCEAU_DOMAIN }}` dans un `run:` (valeur d'administrateur, pas d'attaquant externe) | release.yml, étape « La page propose… » | Passer par `env:` | Corrigé 2026-10-11 : passé par `env:` |
| MINEUR | `StrictHostKeyChecking=accept-new` dans les scripts quand `SCEAU_KNOWN_HOSTS` est absent (usage depuis le Mac) : première clé acceptée sans contrôle. Le pipeline est strict | deploy.sh, publish-downloads.sh | Enregistrer l'empreinte (console Oracle) avant le premier usage | Ouvert (atténué en CI) |
| MINEUR | Pare-feu seulement IPv4 ; règles Docker enregistrées par `netfilter-persistent` ; IPv6 : compteur unique derrière docker-proxy | setup-vm.sh | Désactiver IPv6 dans le VCN ; tester un redémarrage | À confirmer |
| MINEUR | `Tr.invoke` substitue `{0}` puis `{1}` en cascade : un nom contenant `{1}` est remplacé (cosmétique, sortie échappée) | Tr.kt:19 | Substitution en une passe | Ouvert |
| MINEUR | Pas de sauvegarde de `.env` (perte de `SCEAU_MASTER_KEY` = tous les sceaux illisibles) ni de `db-data` | init-env.sh | Copie hors VM de `.env` ; décision sur la sauvegarde | Décision à prendre |
| Info | Aucune vraie signature eID testée sur les 3 systèmes (chemins PKCS#11 Windows/Linux non éprouvés) | SigningKeys.kt `candidates` | Essai sur machine réelle | Ouvert |
| Info | Après le déploiement de cette version, tester : 413 sur un corps de 100 Ko vers `/api/seals` ; `/%76erifier`, `/verifier;x`, `/api;x/seals` comptés ; `/telechargements/` traversée et types MIME (`attachment` + `nosniff`) ; `X-Forwarded-For` forgé ; `nmap` | | Essais à faire | À faire |

Corrigé le 2026-10-11 (tests unitaires verts ; essai en production restant) : limite de débit contournable par écriture du chemin (`RateLimitRule.canonicalPath`,
`RateLimiterTest`) ; corps JSON sans taille maximale (`request_body` de Caddy, syntaxe à valider au déploiement) ; préfixe `Bearer` non exigé (`startsWith(BEARER)`) ;
`SCEAU_DOMAIN` non validé (`deploy.sh`, `case … *[!a-z0-9.-]*`) ; `signerName`/`mentionText` non bornés (`PublicationRules`). Corrigé le 2026-10-07 : limitation de débit sur `/verifier`.

## Vérifié le 2026-10-11 (conforme)
- Dépendances résolues du serveur (Tomcat 11.0.24, Spring Web 7.0.9, PDFBox 3.0.8, BouncyCastle 1.85, PostgreSQL 42.7.13, Flyway 12.4.0, Logback 1.5.38,
  Jackson 3.1.5, SnakeYAML 2.6, DSS 6.5, ZXing 3.5.4, commons-io 2.22.0) : aucune vulnérabilité connue dans OSV (api.osv.dev, requête du 2026-10-11).
- Adresse du client : Caddy (`trusted_proxies` vide) réécrit `X-Forwarded-For` ; `RemoteIpValve` ne croit l'en-tête que d'un proxy interne ; seul Caddy est publié (lu dans le code et la doc de Tomcat/Caddy ; essai réel à faire, voir ci-dessus).
- Jeton : comparaison `MessageDigest.isEqual`, ≥ 32 caractères, refus de démarrer sans secret ; SQL paramétré partout ; HTML échappé (kotlinx.html) ; chiffrement AES-256-GCM avec nonce aléatoire et AAD.
- Anti-SSRF : `aiaSource = null`, aucune source OCSP/CRL ; actuator réduit à `health` ; `.env` ignoré par git et par Docker ; secrets en `umask 077` ; utilisateur non root ; Postgres non publié.
- Multipart : 20 Mo, en mémoire, nombre de parties borné par défaut de Tomcat.
- Retrait : code 130 bits, HMAC lié à la ligne, `MessageDigest.isEqual`, ligne d'avant V2 non retirable sans jeton d'administration ; jeton admin ≥ 32 car. exigé au démarrage.
- Bibliothèque PKCS#11 (`EidCard.candidates`) : chemins absolus fixes, dans des dossiers réservés à l'administrateur (`/Library`, `System32`, `/usr/lib*`), jamais de
  recherche dans le PATH, le dossier courant ou le dossier utilisateur : pas de chargement d'une bibliothèque piégée sans droits administrateur.
- `AppDirs` : registre dans le dossier utilisateur du système, `rw-------` sous macOS/Linux.
- Caddy `file_server` : `handle_path` retire le préfixe, pas de `browse`, `attachment` + `nosniff` + CSP vide ; noms limités par le script à `[A-Za-z0-9._-]`
  (pas de traversée par le nom) ; Caddy normalise les chemins (GET de production avec `%2e%2e` : 400). Essai réel du nouveau Caddyfile impossible avant déploiement.
- Journaux Caddy : adresse, URI et en-têtes retirés (config lue) ; pas de journal d'accès.
- Production (GET du 2026-10-11) : HSTS, CSP, nosniff, no-referrer, no-store présents ; `/actuator/env` et `/.env` en 404 ; `/actuator/health` seul exposé.
- Tests : `:core:jvmTest :signing:test :server:test` verts le 2026-10-11 (Docker disponible).

## Décisions
- 2026-10-07 : limitation de débit par IP en mémoire (fenêtre fixe), sans dépendance ; HSTS et absence de journal d'accès via Caddy.
- 2026-10-07 : vérification hors ligne, intégrité seule, aucun appel réseau (anti-SSRF).
- Décision 2026-10-07 : validation par listes de confiance UE abandonnée par l'utilisateur (le code et ses garde-fous, dont
  `OutboundGuard`, ont été retirés ; ils ne protégeaient que cette fonctionnalité).
- 2026-10-11 : premier contrôle indépendant (sous-agent `securite`) avant mise en ligne ; deux constats « important » à corriger avant d'ouvrir au public.
- 2026-10-11 : publication ouverte sans authentification, retrait par code de retrait par sceau (HMAC) ou jeton d'administration ; installateurs non signés servis par la VM avec empreintes (risque : constat ÉLEVÉ) ; déploiement et publication par GitHub Actions avec une clé SSH dédiée.
- 2026-10-11 : 2e contrôle indépendant (sous-agent `securite`) au jalon « distribution publique + production automatique ».
