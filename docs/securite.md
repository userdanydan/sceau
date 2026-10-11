# Sécurité – Sceau
Dernière vérification : 2026-10-11 (sous-agent indépendant `securite`, modèle Claude Sonnet 5.5 `claude-sonnet-5-5`, 4e contrôle sur pièces,
jalon version 1.2.0 : empreinte du PDF publiée avec le sceau et comparaison sur `/verifier?ref=` ; tests `:core:jvmTest :signing:test :server:test` verts ;
GET public sur la production, qui sert encore une version antérieure)
· Référentiel : OWASP Top 10 (édition 2025), ASVS niveau 2 (niveau 3 pour la cryptographie des pages de sceau)

## Surface d'attaque
| Entrée | Qui peut l'atteindre | Contrôles |
|---|---|---|
| `POST /verifier` (PDF déposé) | Tout internaute (site public à terme) | 10 par minute et par IP ; 20 Mo max ; PDF traité en mémoire (jamais écrit sur disque), octets écrasés après réponse ; erreurs génériques ; vérification **sans aucun réseau** (voir « SSRF ») |
| `GET /V/<ID>-<CLÉ>`, `GET /V?id=`, `GET /` | Tout internaute | Référence analysée par `SealRef.parse` (identifiant 12 car. + clé d'accès 16 car., alphabet Crockford, tout le reste refusé) ; recherche par HMAC de l'identifiant, page déchiffrée avec la clé d'accès ; 404 identique (octet pour octet, essayé) pour « absent », « expiré », « sans clé » et « mauvaise clé » ; `/V?id=` ne redirige que vers une référence canonique ; HTML échappé (kotlinx.html) |
| `?lang=` (toutes les pages) | Tout internaute | `SiteLocaleResolver` : valeur retenue seulement si elle est dans `Tr.SUPPORTED` (fr, nl, de, en), sinon `Accept-Language` puis français ; aucun cookie ; `Texts.link` ne recopie que la langue validée |
| Réponse de l'autorité d'horodatage (appli) | Le réseau entre l'appli et `http://tsa.belgium.be/connect` | Voir « Horodatage » : réponse RFC 3161 non authentifiée par l'appli (constat ouvert) |
| `POST /api/seals` (publication) | **Tout internaute, sans authentification** (décision 2026-10-11) | `PublicationRules` (nom ≤ 200, mention ≤ 500, durée 1..120 mois, code de retrait 26 car. base 32, clé d'accès 16 car. base 32), identifiant 12 car., date ISO ; 20/heure/IP ; corps ≤ 64 Ko (Caddy) ; `documentSha256` NON borné (voir constats) |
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
| `GET/HEAD /V`, `/V/**` | 60/min | référence de 140 bits (identifiant 60 + clé d'accès 80) : devinette impraticable ; l'identifiant seul ne donne aucun contenu |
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

## Clé d'accès des pages de sceau (A01/A02, ASVS V6 niveau 3) — depuis la version 1.1.0
**Exigence de l'éditeur.** Un identifiant deviné ne doit donner aucun accès ; un vol de la base avec la clé maîtresse ne doit pas suffire.

**Mécanisme (lu dans le code, testé, essayé en local).**
- L'appli tire 10 octets de `SecureRandom` par sceau (`newAccessKey`, SealWorkflow.kt:145) → 16 caractères Crockford = 80 bits (`AccessKey`, SealId.kt:65-80),
  imprimés dans le QR (`/V/<ID>-<CLÉ>`) et sur le cachet. Le registre local ne garde l'URL que **sans** la clé (SealWorkflow.kt:128).
- Le serveur reçoit la clé à la publication, chiffre la page en AES-256-GCM sous `HKDF(encryptionRoot, salt "sceau-v1", info "seal:<ID>:<CLÉ>")`
  (SealVault.kt:88-96), et ne la stocke nulle part (colonnes : `lookup`, `nonce`, `ciphertext`, `expires_at`, `withdrawal_mac`, vérifié dans la base locale).
  Clé de ligne = HMAC(lookupKey, ID) seul ; AAD = clé de ligne ; nonce aléatoire de 96 bits par chiffrement.
- Séparation des domaines HKDF : les trois clés racines (`lookup`, `encryption`, `withdrawal`) ont des `info` distincts ; l'`info` par sceau est formé de deux
  champs de longueur fixe sur un alphabet sans `:` (validés avant usage) : pas d'ambiguïté de concaténation, pas de collision entre domaines.
- Lecture : `SealService.find` valide la forme, cherche par HMAC, déchiffre ; échec GCM = null = même 404 que « absent ».
  *Essai local (serveur 1.1.0)* : bonne référence 200 ; identifiant seul, mauvaise clé, identifiant inexistant → 404 de contenu identique (même empreinte MD5) ;
  saisie tolérante (`/v/abcdefghjk12-0123-4567-89ab-cdef`, espaces) acceptée ; `/V?id=<script>` → 400 échappé.
- Fuites de la clé examinées : `Referrer-Policy: no-referrer` (vérifié) ; pas de journal d'accès Caddy, et `request>uri` retiré des journaux d'erreur ;
  `org.springframework.web: ERROR` (application.yaml) ; Tomcat sans journal d'accès par défaut ; le lien `mailto:` de signalement ne contient que l'identifiant
  (vérifié dans la page rendue) ; `Cache-Control: no-store`. Restent, par nature d'une « URL-capacité » : l'historique du navigateur, les applis de lecture de QR
  (certaines envoient l'URL à un service d'analyse), et le PDF lui-même (la clé est imprimée dessus, c'est voulu).
- `SealRef.parse` : majuscules (`uppercase()` de Kotlin, insensible à la locale), retrait des espaces et tirets, substitution I/L→1, O→0, puis longueur exacte
  et alphabet contrôlés ; la redirection est reconstruite à partir des deux parties validées : ni injection d'en-tête, ni redirection hors du site.

**Ce que la conception garantit, et ses limites (raisonné).**
- Identifiant deviné seul : aucun contenu (vérifié). Il révèle encore l'**existence** d'un sceau par `DELETE` (204/403) et `POST` (409/201) — voir constat MINEUR.
- Base + clé maîtresse volées : pour lire un sceau il faut retrouver son identifiant (2^60, ou 2^60/N en visant N lignes à la fois par la clé de ligne) **et** sa clé
  d'accès (2^80 par sceau ; l'`info` contient l'identifiant, donc aucun calcul n'est mutualisable entre sceaux). Un essai coûte ~1 HMAC-SHA256 (l'extraction HKDF
  est constante, précalculable) + 1 bloc AES : ~2^82 compressions SHA-256 par sceau. Hors de portée d'un attaquant ordinaire, mais sous le seuil de 112 bits
  (NIST SP 800-131A / ASVS L3) — voir constat MINEUR.
- **Hors périmètre de la garantie** : un serveur compromis *en fonctionnement* voit passer les clés d'accès (à la publication et à chaque consultation). La garantie
  porte sur le vol de données au repos (base, sauvegarde, clé maîtresse), pas sur une prise de contrôle durable de la VM.
- Rejeu : une référence est un secret au porteur sans durée de vie propre (celle du sceau) ; la rejouer revient à la connaître. Pas d'état à protéger.
- Republication d'un identifiant avec une autre clé : refusée tant que la ligne existe (409, essayé). Après retrait ou expiration, l'identifiant est libre : qui détient
  le PDF peut republier (constat « usurpation », inchangé) ; qui ne connaît que l'identifiant et publie avec une autre clé ne change pas ce que montre le QR du document
  (la page sous la vraie clé reste 404).
- Lignes publiées avant 1.1.0 : chiffrées sous `info = "seal:<ID>"`, elles ne sont plus jamais lisibles (les QR imprimés par l'appli 1.0 n'ont pas de clé) et
  restent en base jusqu'à leur échéance. Voir constat MINEUR.

## Horodatage qualifié (A02/A08) — depuis la version 1.1.0
- **Signature (appli).** Signature eID en PAdES B-T : après la carte, `OnlineTSPSource` envoie l'empreinte SHA-256 de la valeur de signature à
  `http://tsa.belgium.be/connect` (QualifiedTimestamp.kt:23-26). Rien d'autre ne part (ni document, ni nom). Échec du service → erreur explicite
  (`ERROR_TIMESTAMP_UNAVAILABLE`), pas de repli silencieux en B-B, rien d'inscrit au registre (l'exception précède `registry.add`).
- **Ce que DSS vérifie de la réponse** (lu dans les sources de dss-service 6.5, `OnlineTSPSource.getTimeStampResponse`, et de dss-cades 6.5,
  `CAdESSignatureExtension`) : `TimeStampResponse.validate(request)` de BouncyCastle seulement, c.-à-d. statut, empreinte, politique et présence du certificat
  signataire. **Ni la signature du jeton, ni son certificat ne sont vérifiés**, et aucun nonce n'est envoyé (`nonceSource` nul par défaut). En HTTP clair, un
  intermédiaire réseau (Wi-Fi public, proxy, DNS) peut donc substituer un jeton signé par n'importe quelle clé, avec la date de son choix et un certificat au nom
  de BOSA. Voir constat MOYEN.
- **Vérification (site et appli).** `PadesVerifier.signatureTimestamp` (Pades.kt:195-196) retient le premier horodatage dont l'empreinte correspond
  (`isMessageImprintDataIntact`) ; ni l'intégrité de la signature du jeton (`isSignatureIntact`), ni l'autorité ne sont contrôlées, et le nom affiché est
  l'organisation inscrite dans le certificat du jeton. Le site l'affiche en vert « Date et heure certifiées par {autorité} : {date} » (Web.kt:367 ;
  appli : App.kt:332). Voir constat ÉLEVÉ. *Preuve* : `PadesTest` (« avec une autorité d'horodatage… ») passe avec `TestTsa`, autorité auto-signée de nom et
  de date arbitraires, et la vérification rend ce nom et cette date.
- Dépendances ajoutées (appli seulement) : dss-service 6.5, httpclient5 5.6.4, httpcore5/httpcore5-h2 5.4.3, commons-codec 1.18.0 : aucune vulnérabilité
  connue dans OSV (api.osv.dev, requête du 2026-10-11). Délais par défaut de `CommonsDataLoader` : 60 s connexion, 60 s réponse ; redirections suivies.
  `tsa.belgium.be` en HTTPS : non essayé (service tiers), à confirmer.

## Internationalisation du site (A03/A05)
`SharedMessageSource` (textes de `i18n/`, aucun `MessageFormat`) et `SiteLocaleResolver` (I18n.kt). `?lang=` n'est retenu que s'il est dans `Tr.SUPPORTED` ;
`Accept-Language` est analysé par `Locale.LanguageRange.parse` dans un `runCatching` (en-tête illisible → français) ; `setLocale` refuse (aucun cookie, aucune
session). Liens de langue : valeurs d'une liste fixe ; `Texts.link` n'ajoute que la langue validée ; champ caché du formulaire idem. *Essai local* :
`/?lang="><x` → 200 en français, aucune trace de la valeur dans la page. La page 429 utilise la même résolution. Aucun en-tête n'est construit à partir de
`lang`. Conforme.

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
Contrôle du 2026-10-11 (4e passage, version 1.2.0 ; les constats 1.1.0 sont inchangés). « Vérifié » = lu dans le code, test lancé, essai local ou GET réel ; « À confirmer » = raisonné, pas essayé
(pas d'accès à la VM ; la production sert encore la 1.0).
Totaux des constats **ouverts** (hors « Info » et hors lignes « Corrigé ») : CRITIQUE 0 · ÉLEVÉ 1 · MOYEN 9 · MINEUR 9 (recompté ligne par ligne le 2026-10-11 : la ligne « sceaux avant 1.1.0 » est close, 0 sceau en production).

| Gravité | Constat | Preuve | Proposition | Statut |
|---|---|---|---|---|
| ÉLEVÉ | **Installateurs non signés, intégrité non démontrable.** Les empreintes SHA-256 sont servies par le même serveur et le même domaine (DuckDNS, gratuit) que les fichiers : elles ne protègent que d'une corruption de transfert, pas d'un fichier remplacé (VM compromise, clé de déploiement volée, compte DuckDNS détourné, erreur de pipeline). La page demande en outre de passer outre Gatekeeper/SmartScreen. Un installateur piégé verrait le PIN eID saisi dans l'appli | publish-downloads.sh (calcul puis dépôt par la même clé) ; Web.kt `download` (`DL_UNSIGNED`, `fileList`) ; Caddyfile `handle_path /telechargements/*` | Second canal pour l'empreinte (page de release GitHub / dépôt, attestation de provenance `actions/attest-build-provenance`, vérifiable par `gh attestation verify`), signature GPG des `.deb` et des empreintes ; à terme notarisation Apple et signature Authenticode | Ouvert, décision à prendre |
| ÉLEVÉ | **Horodatage présenté comme « certifié » sans aucune vérification** (nouveau, 1.1.0, vérifié). Le site public et l'appli affichent en vert « Date et heure certifiées par {autorité} : {date} » pour tout horodatage dont l'empreinte correspond, sans contrôler la signature du jeton ni l'autorité ; le nom affiché est l'organisation écrite dans le certificat du jeton. Scénario : un fraudeur antidate un contrat en y ajoutant un jeton RFC 3161 qu'il signe lui-même avec un certificat « O=QTSP: FPS Policy and Support - BOSA » et la date voulue (ou recopie le vrai certificat de BOSA, la signature n'étant pas contrôlée) ; `/verifier` sur le domaine du produit déclare cette date « certifiée par » l'État belge. L'actif « honnêteté du résultat » est atteint | Pades.kt:179-182, 195-196 (`isMessageImprintDataIntact` seul) ; Web.kt:367 (`p("ok")`) ; App.kt:332 ; `verify.timestamp` ; preuve : `PadesTest` + `TestTsa` (autorité auto-signée, nom et date arbitraires, rendus tels quels) | Ne parler de date « certifiée » que si `isSignatureIntact && isSignatureValid` **et** le certificat du jeton est celui (épinglé) de l'autorité attendue ou se rattache à une racine embarquée (Belgium Root CA) ; sinon afficher en neutre « horodatage déclaré par {nom} (autorité non vérifiée) », comme pour le signataire, par une règle unique dans `core` (à côté de `TrustDisplay`) ; test avec un jeton auto-signé au nom de BOSA | Corrigé 2026-10-11 : `TimestampTrust` (ancre épinglée = « Timestamp CA » de BOSA, usage timeStamping, validité, signature du jeton) ; « certifiée » seulement si vrai, sinon « déclaré par … (non vérifié) » (core `TimestampDisplay`) ; DSS garde les octets des jetons (EXTRACT_TIMESTAMPS_ONLY). Tests : vrai jeton BOSA, faussaire au nom de BOSA, jeton altéré ; essai réel BOSA : certified=true |
| MOYEN | **Réponse d'horodatage non authentifiée à la signature** (nouveau, 1.1.0, lu dans les sources DSS). `OnlineTSPSource` en HTTP clair, sans nonce, ne vérifie ni la signature du jeton ni son certificat (`TimeStampResponse.validate` seul). Un intermédiaire réseau substitue un jeton à sa date et à son nom : le PDF du signataire porte un faux horodatage, que Sceau affiche « certifié » (voir ÉLEVÉ) et qu'un validateur sérieux rejettera (signature dévalorisée). Ou il bloque/retarde le service (60 s + 60 s) après la saisie du PIN | QualifiedTimestamp.kt:23-26 ; dss-service 6.5 `OnlineTSPSource.getTimeStampResponse` | Envelopper la `TSPSource` : après réception, `TimeStampToken.validate(…)` contre le certificat de l'unité d'horodatage de BOSA épinglé dans l'appli (ou sa chaîne jusqu'à Belgium Root CA), refus sinon ; `setNonceSource(SecureRandomNonceSource())` ; HTTPS si BOSA le propose (à confirmer) ; délais réduits (~15 s) | Corrigé 2026-10-11 : `VerifiedTspSource` (empreinte + certification par l'ancre BOSA avant d'écrire dans le PDF), nonce `SecureRandomNonceSource`, délais 15 s. HTTPS chez BOSA : non vérifié (service tiers) |
| MINEUR | **Entropie de la clé d'accès : 80 bits** (nouveau, raisonné). Suffit contre la devinette en ligne (60/min/IP) et contre un voleur ordinaire de la base + clé maîtresse (~2^82 opérations SHA-256 par sceau), mais reste sous les 112 bits attendus pour une protection cryptographique durable (NIST SP 800-131A, ASVS L3) : un attaquant aux moyens étatiques ciblant UN sceau précis (identifiant connu) le lit | SealId.kt:65-69 (`LENGTH = 16`, `RANDOM_BYTES = 10`) ; SealVault.kt:88-90 (HKDF rapide) | Passer à 23-26 caractères (115-130 bits) si le QR armorial le tolère ; sinon dériver par une fonction coûteuse (scrypt/Argon2id, ~20 ms) et garder la limite de débit ; ou accepter et l'écrire dans les décisions | Accepté 2026-10-11 (agent principal) : 80 bits par sceau sans mutualisation possible (sel = identifiant + clé maîtresse), hors de portée en ligne ; hors ligne il faut déjà la base ET la clé maîtresse. Plus long = QR plus dense. À revoir si l'exigence passe au niveau ASVS 3 |
| MINEUR | **Modération à l'aveugle** (nouveau, raisonné). Le signalement (`mailto:`) ne transmet que l'identifiant ; l'administrateur ne peut pas lire la page signalée sans la clé, et retire par identifiant seul : il ne peut ni vérifier un signalement, ni se défendre d'un faux signalement visant un sceau légitime | Web.kt:274-279 (`reportLink`) ; SceauServer.kt:167-174 (`withdraw` admin) | Demander au signalant de joindre la référence complète (ou une capture) dans le courriel et retirer seulement après lecture ; le dire dans `/conditions` | Décision à prendre |
| MINEUR | **Sceaux publiés avant 1.1.0 devenus illisibles** (nouveau, raisonné). Chiffrés sous `info = "seal:<ID>"`, ils ne s'ouvrent plus (ni migration ni chemin de lecture ancien) ; les QR imprimés par l'appli 1.0 mènent à « introuvable » et les lignes restent en base jusqu'à 10 ans (données mortes, retirables par code). L'appli 1.0 encore installée publie sans clé → 400 (échec sûr) | SealVault.kt:88-90 ; SceauServer.kt:154-158 ; PublicationRules (`AccessKey.isValid`) | Compter ces lignes en production avant déploiement ; soit les purger (migration Flyway) en prévenant, soit garder une lecture héritée en lecture seule jusqu'à leur échéance ; dans tous les cas l'écrire dans `docs/rgpd.md` | Vérifié 2026-10-11 : 0 sceau publié en production (requête sur la VM) : aucun sceau à migrer |
| MOYEN | **Faux « Ce PDF est bien le document scellé » (1.2.0, raisonné + code lu, PDF forgé non essayé).** `matchesDocument` accepte l'empreinte de tout préfixe `[0, signedLength)` donné par la `ByteRange` de n'importe quelle signature, **valide ou non** (`signedLength` est posé sans regarder `intact`), et `coversWholeDocument` ne lit que la `ByteRange`. Scénario : un destinataire garde le PDF scellé, y ajoute une mise à jour incrémentale qui change le texte visible (montant, date), puis une signature fantôme ou auto-signée couvrant la fin du fichier (`modifiedAfterLastSignature` devient faux). Le site affiche en vert « bien le document scellé du sceau X (…éventuellement contresigné) » en tête de résultat ; seuls les détails par signature disent « version antérieure ». Pour un document scellé sans signature (création en ligne), une fausse signature dont la plage s'arrête à la longueur d'origine suffit à obtenir le préfixe. Variante : la publication étant ouverte, un tiers publie un sceau dont `documentSha256` est l'empreinte d'un document qu'il ne possède pas au sens du cachet, et envoie le lien `/verifier?ref=…` : le vrai PDF est déclaré « bien le document scellé » de ce sceau (rejoint « Usurpation ») | Pades.kt:196, 225-229 ; Web.kt `compare` et la ligne `DocumentMatch.MATCH` de `verifyPage` | (1) Ne retenir `signedLength` que si la signature est `intact`. (2) Distinguer deux issues : empreinte du fichier entier (vert) et empreinte d'un préfixe seulement (neutre/orange : « la version scellée est le début de ce fichier, qui a été complété depuis : relisez les ajouts »), jamais vert quand `n` < taille. (3) Dire que la correspondance prouve l'identité du fichier, pas la véracité du nom du sceau. (4) Test : PDF scellé + mise à jour incrémentale + signature fantôme | Corrigé 2026-10-11 : seules les versions à signature intacte comptent ; EXACT (fichier entier, vert) distinct de SEALED_THEN_EXTENDED (orange, « ajouts à examiner ») ; message « même fichier, pas exactitude du nom » ; test : PDF scellé + ajout non signé + contre-signature |
| MINEUR | **Coût CPU de `matchesDocument` (1.2.0).** Un hash SHA-256 complet par longueur distincte (signatures + fichier + sans blancs) : un PDF de 20 Mo contenant N signatures (ou fausses `ByteRange` distinctes) coûte N x ~50 ms de plus que l'analyse DSS ; seulement si le sceau existe et se lit avec sa clé (sinon sortie avant tout hash) ; plafonné par 10 POST/min/IP et par le coût DSS par signature, qui domine. Pas de nouvel oracle ni de fuite de clé (voir « Vérifié ») | Pades.kt:225-229 ; Web.kt `compare` | Une seule passe : un `MessageDigest` cloné aux longueurs triées ; ou plafonner à 8 longueurs | Corrigé 2026-10-11 : au plus 8 versions et 16 blancs finaux comparés |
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
| MINEUR | **Oracle d'existence par l'identifiant seul** (contraire à l'exigence « un identifiant deviné ne donne rien », sans donner de contenu). `DELETE /api/seals/<ID>` : 204 si absent, 403 si présent avec un mauvais code ; `POST /api/seals` : 409 si l'identifiant existe (et 201 crée une ligne sinon). Essayé en local le 2026-10-11. Impact faible : 60 bits à deviner, 30/min et 20/h par IP | SceauServer.kt:139-146, 167-174 ; Web.kt `SealApi` | Même code pour absent et mauvais code (204 ou 403 dans les deux cas) ; pour la publication, accepter de répondre 409 (nécessaire à l'appli) mais compter ces requêtes avec LOOKUP | Ouvert |
| MINEUR | `release.yml` : un tag `v*.*.*` posé sur n'importe quel commit (branche non fusionnée, CI non vert) publie des installateurs sur le site officiel | release.yml (`on.push.tags`) | Vérifier que le commit est sur `main` et vert ; protéger les tags | Corrigé 2026-10-11 : le job vérifie que le commit du tag est sur `main` (`git merge-base --is-ancestor`) |
| MINEUR | `GET /telechargements/*` non limité en débit (installateurs ~100-200 Mo) : épuisement de la bande passante ou du quota ; anciennes versions jamais purgées (disque) | Caddyfile ; publish-downloads.sh (en-tête) | Cloudflare/CDN gratuit devant le domaine, ou purge ; surveiller le disque | Ouvert |
| MINEUR | `release.yml` interpole `${{ vars.SCEAU_DOMAIN }}` dans un `run:` (valeur d'administrateur, pas d'attaquant externe) | release.yml, étape « La page propose… » | Passer par `env:` | Corrigé 2026-10-11 : passé par `env:` |
| MINEUR | `StrictHostKeyChecking=accept-new` dans les scripts quand `SCEAU_KNOWN_HOSTS` est absent (usage depuis le Mac) : première clé acceptée sans contrôle. Le pipeline est strict | deploy.sh, publish-downloads.sh | Enregistrer l'empreinte (console Oracle) avant le premier usage | Ouvert (atténué en CI) |
| MINEUR | Pare-feu seulement IPv4 ; règles Docker enregistrées par `netfilter-persistent` ; IPv6 : compteur unique derrière docker-proxy | setup-vm.sh | Désactiver IPv6 dans le VCN ; tester un redémarrage | À confirmer |
| MINEUR | `Tr.invoke` substitue `{0}` puis `{1}` en cascade : un nom contenant `{1}` est remplacé (cosmétique, sortie échappée) | Tr.kt:19 | Substitution en une passe | Ouvert |
| MINEUR | Pas de sauvegarde de `.env` (perte de `SCEAU_MASTER_KEY` = tous les sceaux illisibles) ni de `db-data` | init-env.sh | Copie hors VM de `.env` ; décision sur la sauvegarde | Décision à prendre |
| Info | Aucune vraie signature eID testée sur les 3 systèmes (chemins PKCS#11 Windows/Linux non éprouvés) | SigningKeys.kt `candidates` | Essai sur machine réelle | Ouvert |
| Info | `RedirectView` de `/V?id=` construit un `Location` absolu à partir de l'en-tête `Host` (essai local : `Host: evil.example` → `Location: http://evil.example/V/<ID>-<CLÉ>`). Non exploitable en production : Caddy ne sert que le domaine configuré (essai : autre `Host` → 200 vide) et ignore un `X-Forwarded-Host` forgé (essai : `Location` reste sur le domaine) | Web.kt:139 | `RedirectView(…, contextRelative = true).apply { setHttp10Compatible(false) }` ou `server.tomcat.use-relative-redirects=true` (défense en profondeur) | Corrigé 2026-10-11 : redirection 303 relative (`Location: /V/…`), test avec `Host: evil.example` |
| Info | Boucle locale `docker compose up --build` cassée : `server/Dockerfile` ne copie pas le module `stamp` déclaré dans `settings.gradle.kts` (« Configuring project ':stamp' without an existing directory ») | server/Dockerfile:9-15 | Copier `stamp` (ou un script vide comme pour `desktopApp`) | Corrigé 2026-10-11 : `COPY stamp ./stamp` dans server/Dockerfile |
| Info | Après le déploiement de cette version, tester : 413 sur un corps de 100 Ko vers `/api/seals` ; `/%76erifier`, `/verifier;x`, `/api;x/seals` comptés ; `/telechargements/` traversée et types MIME (`attachment` + `nosniff`) ; `X-Forwarded-For` forgé ; `nmap` | | Essais à faire | À faire |

Corrigé le 2026-10-11 (tests unitaires verts ; essai en production restant) : limite de débit contournable par écriture du chemin (`RateLimitRule.canonicalPath`,
`RateLimiterTest`) ; corps JSON sans taille maximale (`request_body` de Caddy, syntaxe à valider au déploiement) ; préfixe `Bearer` non exigé (`startsWith(BEARER)`) ;
`SCEAU_DOMAIN` non validé (`deploy.sh`, `case … *[!a-z0-9.-]*`) ; `signerName`/`mentionText` non bornés (`PublicationRules`). Corrigé le 2026-10-07 : limitation de débit sur `/verifier`.

## Version 1.2.0 : comparaison du PDF au sceau (vérifié le 2026-10-11)
- Pas d'oracle d'existence : `compare` passe par `service.find(id, clé)` ; « absent », « expiré », « retiré » et « mauvaise clé » donnent tous `UNKNOWN_SEAL` (même texte) ; `MATCH`/`MISMATCH`/`NO_FINGERPRINT` exigent la clé de 80 bits. `GET /verifier?ref=` ne consulte pas la base (aucune différence de réponse selon l'existence). Seule différence mesurable : le temps (absent = pas de déchiffrement), inexploitable sans la clé.
- XSS / injection par `ref` : `SealRef.parse` (alphabet fermé, longueur exacte) ; la page ne réécrit que `SealRef.format(id, clé)` reconstruit (champ caché, lien, message) ; tout passe par kotlinx.html ; `Texts.link` gère le `?` déjà présent. Une référence invalide est ignorée sans message.
- Clé dans l'URL `GET /verifier?ref=` : réponse en `no-store`, `no-referrer`, CSP `default-src 'none'` (GET sur la production, 2026-10-11) ; pas de journal d'accès Caddy ni Tomcat ; POST : la clé voyage dans le corps. Restent l'historique du navigateur et la clé répétée dans le HTML du formulaire (même nature que l'URL du sceau).
- Empreinte publiée : 64 hex ou null (`PublicationRules`) ; comparaison en temps constant ; octets du PDF écrasés dans `finally`.
- Tests lancés : `:core:jvmTest :signing:test :server:test` verts.

## Vérifié le 2026-10-11 (conforme)
- **Version 1.1.0 (3e contrôle)** : clé d'accès tirée par `SecureRandom`, jamais stockée (ni base ni registre local), HKDF à domaines séparés, AES-256-GCM avec
  nonce aléatoire et AAD ; 404 identiques pour absent / sans clé / mauvaise clé (essai local) ; `SealRef.parse` sans injection possible ; `no-referrer`,
  `no-store`, CSP sans script présents sur la page d'un sceau (essai local) ; `mailto:` sans la clé ; `?lang=` validé ; journaux Spring Web au niveau ERROR ;
  dépendances ajoutées sans vulnérabilité connue (OSV) ; suites `:core:jvmTest :signing:test :server:test :desktopApp:jvmTest` vertes.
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
- 2026-10-11 : version 1.1.0 : clé d'accès de 80 bits par sceau (exigence de l'éditeur : identifiant deviné sans effet, base + clé maîtresse insuffisantes) ;
  horodatage qualifié BOSA (HTTP, RFC 3161). Limite assumée de la clé d'accès : un serveur compromis en fonctionnement voit passer les clés.
- 2026-10-11 : 3e contrôle indépendant (sous-agent `securite`, Claude Opus 5.5) au jalon 1.1.0 avant mise en production : 1 constat ÉLEVÉ nouveau (horodatage
  affiché « certifié » sans vérification), à corriger avant le déploiement.
- 2026-10-11 : 4e contrôle indépendant (sous-agent `securite`, Claude Sonnet 5.5) au jalon 1.2.0 : 1 constat MOYEN (faux « document scellé » par préfixe de signature non vérifiée ou ajout après coup) et 1 MINEUR (coût CPU des préfixes) ; aucun CRITIQUE, pas de nouvel oracle.
