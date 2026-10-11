# RGPD – Sceau
Dernière vérification : 2026-10-11 (contrôle au jalon « distribution publique + déploiement automatique », sous-agent `rgpd`, Sonnet 5.5 / claude-sonnet-5-5 ; lecture du code non commité et GET publics, aucun accès à la VM) · Champ : personnel (appli locale) ; **public en ligne** pour le site de vérification (RGPD applicable, CJUE Lindqvist C-101/01)

## Inventaire des données personnelles
| Donnée | Finalité | Base légale | Où | Durée | Effacement |
|---|---|---|---|---|---|
| Nom et prénom du signataire (certificat eID) | Cachet visible, annexe, registre | Usage personnel (art. 2(2)(c)) ; pro : contrat / intérêt légitime | PDF signé, `seals.json` | PDF : celle du document ; registre : illimitée ⚠ | Aucun écran ⚠ |
| Certificat eID complet, dont n° de registre national (à confirmer sur une vraie carte) | Vérification de la signature PAdES | Inhérent à la signature eID | Embarqué dans le PDF signé (DSS), jamais affiché ni stocké par l'appli | Celle du document | — |
| Nom du fichier PDF (souvent nominatif) | Registre local | idem | `seals.json` | Illimitée ⚠ | Aucun écran ⚠ |
| Texte des réserves (peut citer des tiers) | Annexe signée, /Reason | idem | PDF signé, `seals.json` ⚠ | idem | idem |
| PIN eID | Déverrouiller la clé de signature | — | Mémoire uniquement, le temps de la saisie | Session | Jamais écrit |
| Code de retrait du sceau (secret, 130 bits ; pas une donnée personnelle en soi, mais clé d'effacement des données publiées) | Retirer sa propre publication sans compte | Exécution du service demandé | `seals.json` en clair, droits 600 (macOS/Linux), profil utilisateur (Windows) ; côté serveur : HMAC seulement (`withdrawal_mac`) | Jusqu'au retrait ; **reste dans le registre après l'échéance du sceau** (constat 17) | Effacé au retrait depuis l'appli |
| Acceptation des conditions (version du texte) | Preuve locale que l'utilisateur a été informé avant de publier | Intérêt légitime | Préférences de l'appli, local seulement | Illimitée | Désinstallation |
| Courriel de signalement (nom, adresse e-mail, motif, explication du déclarant ; peut citer le nom d'un tiers) | Instruire un signalement (usurpation, contenu illicite) et répondre | Intérêt légitime / obligation de traiter un contenu illicite signalé | Boîte `helloihaveaquestion@laposte.net` (hors du site) | **Non définie** (constat 14) | Manuel |
| Chemin du dessin, langue, URL de vérification | Préférences | — | Préférences macOS (`be/sceau`) | Illimitée | Désinstallation |

## Flux sortants
| Destination | Données envoyées | Pourquoi | Région / DPA |
|---|---|---|---|
| Serveurs des autorités de certification (adresses AIA des certificats, ex. SPF BOSA pour l'eID) | Adresse IP, requête du certificat émetteur (pas le document) | `CommonCertificateVerifier` de DSS active `DefaultAIASource` par défaut | À décider (constat 3) |
| GitHub (Microsoft, USA) : CI et déploiement (`.github/workflows`) | Code source, secrets du dépôt (clé SSH de déploiement, empreinte du serveur, IP de la VM), images/installateurs construits, rapports de test (7 j, si échec). **Aucune donnée de visiteur ni de signataire** : le serveur ne renvoie rien au pipeline hors le test de santé HTTPS | Tests, construction, `deploy.sh` par SSH, dépôt des installateurs | USA ; DPA GitHub / cadre UE-US à confirmer (constat 16) |
| Aucun autre (pas de télémétrie, pas de journal : SLF4J sans implémentation) | — | — | — |

La vérification d'un PDF (appli et site) est **hors ligne** : aucun appel réseau, l'adresse IP de l'utilisateur n'est révélée à aucun tiers par la vérification.

## Constats ouverts
| Gravité | Constat | Proposition | Statut |
|---|---|---|---|
| Élevé | 1. `seals.json` garde nom de fichier et texte des réserves, en clair, sans durée ni effacement | Registre minimal (`SealRecord`) ; anciens champs effacés dès la lecture | Corrigé 2026-10-07 (écran « Mes sceaux » : à faire) |
| Élevé | 2. Les sceaux de démo sont enregistrés comme les vrais ; re-signer le même PDF réutilise le même identifiant | Marqueur `demo` (affiché sur la page publique) ; identifiant = empreinte + instant | Corrigé 2026-10-07 |
| Moyen | 3. Appels réseau AIA implicites lors de la vérification | Vérification 100 % hors ligne (`offlineVerifier`), AIA toujours coupé | Corrigé 2026-10-07 |
| Moyen | 4. Le PDF signé expose le certificat (n° national) aux destinataires | Avertissement avant la 1re signature eID ; vérifier sur une vraie carte | Corrigé 2026-10-07 (dialogue avant la première signature eID, mémorisé, mention courte permanente) ; vérification sur une vraie carte : ouverte |
| Mineur | 5. Message d'erreur inattendu affiché tel quel (pourrait contenir le DN du certificat) | Masquer `SERIALNUMBER=…` dans les messages affichés | Attend accord |
| Mineur | 6. Journaux Caddy : le `Caddyfile` filtre désormais `remote_ip`, `remote_port`, `client_ip`, `uri`, `headers` et exclut `http.stdlib` (où figure « TLS handshake error from IP ») ; la notice a été alignée. Reste à constater le résultat réel (`docker compose logs caddy` après une erreur 502 et une erreur TLS) ; `request>host`/`method` subsistent (sans portée) | Vérifier après déploiement | Corrigé dans le code (`Caddyfile:9-22`), à confirmer sur la VM |
| Important | 7. DPA Oracle : la notice affirme un accord de traitement et des clauses contractuelles types « prévues dans cet accord » ; l'acceptation du DPA dans la console Oracle n'est pas constatée. DuckDNS, Oracle/transferts et identité complète du responsable : ajoutés à la notice (corrigé) | Accepter le DPA, vérifier la formulation (CCT ou cadre UE-US) avant mise en ligne | Notice corrigée ; DPA : ouvert (action de l'utilisateur) |
| Mineur | 8. Bornes de `signerName`/`mentionText` et validation de `signedAt` | `PublicationRules.isAcceptable` (200/500 car.) + `isInstant` (`SceauServer.kt:140`) | Corrigé 2026-10-11 |
| Mineur | 9. Effacement Postgres logique : lignes supprimées remanentes jusqu'à autovacuum/WAL ; aucune sauvegarde prévue (bon pour la conservation, mais perte de la clé maîtresse ou de la base = sceaux illisibles) ; chiffrement du disque Oracle non vérifié | Documenter ; confirmer le chiffrement au repos des volumes Oracle (par défaut chez Oracle, à confirmer) | À confirmer |
| Mineur | 10. Limitation de débit : si Docker/Caddy masquait l'IP réelle (adresse de passerelle), tous les visiteurs partageraient un seul compteur (10 dépôts/min pour tous) ; effet disponibilité, pas RGPD | Après déploiement, tester depuis deux IP | À confirmer |
| Mineur | 11. Mention de conformité (`Conformity` dans `Product.kt`, README, pied de page du site) encore à « 2026-10-07, Claude Opus 5.5, 0/0/1 » | Mettre à jour avec les chiffres ci-dessous (après relecture) | À faire par l'agent principal |
| Mineur | 12. Textes i18n `privacy.web_*`/`web.seal_web_*` (création de sceau sur le site, code de retrait, empreinte) présents mais aucun point d'entrée dans `Web.kt` ni dans `privacy()` | Ne pas déployer cette fonctionnalité sans contrôle dédié (le PDF ne quitte pas le navigateur ; le site reçoit nom et dessin) | Hors périmètre de cette mise en ligne |
| Important | 13. La notice (`privacy.seal_body`, `messages_fr.properties:224`) dit que les données sont chiffrées « avec l'empreinte du code de retrait ». Faux : la clé de chiffrement dérive de la clé maîtresse et de l'identifiant (`SealVault.kt:84`) ; le code de retrait ne sert qu'à l'HMAC de retrait (`SealVault.withdrawalMac`). Une notice inexacte contredit l'art. 13 | Reformuler : « chiffrées avec une clé du serveur ; seule une empreinte du code de retrait est gardée, jamais le code » (3 langues) | Corrigé 2026-10-11 (agent principal) : « chiffrées avec une clé propre au sceau ; à côté, le serveur ne garde qu'une empreinte du code de retrait », fr/nl/en |
| Important | 14. Signalements : le courriel reçu (nom, adresse, motif du déclarant, parfois nom du tiers concerné) arrive dans la boîte de l'éditeur ; ni la notice, ni les conditions ne disent finalité, base, durée, destinataire (La Poste, hébergeur du courriel, UE) ; aucune durée de conservation ; aucun délai de traitement (« après examen »). Les droits (`privacy.rights_body`) ne précisent pas qu'il faut indiquer l'adresse exacte de la page (le serveur ne retrouve pas un sceau par nom : clé de ligne = HMAC de l'identifiant) ni qu'une pièce d'identité peut être demandée (art. 12(6)) | Ajouter une rubrique « Signalements et contact » (durée proposée : 12 mois après clôture, puis suppression du courriel), un délai cible, la précision sur l'adresse de page | Ouvert |
| Important | 15. Publication ouverte à tout le monde (`SceauServer.kt:138`, `Web.kt:53`) : n'importe qui peut publier une page avec le nom d'un tiers (usurpation, diffamation) ; le « consentement du signataire » cité comme base légale ne vaut pas pour le nom d'une autre personne, qui l'apprend seulement si on lui montre le QR. Seuls garde-fous : conditions, avertissement dans l'appli, limite 20/h/IP, signalement. Pas de mise en balance écrite ni d'AIPD (art. 35, publication de données) documentées | Décision de l'utilisateur : (a) assumer, avec une courte mise en balance écrite (intérêt légitime de l'éditeur à héberger, intermédiaire passif, retrait rapide) et un délai de réponse tenu ; (b) ou limiter (confirmation par courriel, nom restreint au CN du certificat côté serveur, etc.). Tenir un compteur de signalements | Ouvert, décision requise |
| Important | 16. GitHub (Microsoft, USA) détient la clé SSH qui donne un accès shell (donc docker/root) à la VM, où se trouvent la clé maîtresse et toutes les données (`ci.yml:57-70`, `release.yml:113-120`). Aucune donnée personnelle ne passe par GitHub (vérifié), mais un compte ou une action compromis (actions référencées par étiquette `@v7`, non par empreinte) = accès à tout, art. 32. Pas de DPA/cadre de transfert documenté pour GitHub | Protéger `main` (2FA, revue), épingler les actions par SHA, clé dédiée à restreindre (utilisateur sans sudo ni docker n'est pas possible avec le script actuel : au moins `from=`/`command=` ou cadre allégé), documenter GitHub comme sous-traitant (DPA GitHub, DPF) ; voir aussi agent `securite` | Ouvert |
| Mineur | 17. Le code de retrait reste dans `seals.json` (en clair) après l'échéance et la purge du sceau côté serveur (`SealRegistry.markPublished` ne l'efface qu'au retrait) ; inclus dans les sauvegardes du poste ; pas d'écran pour supprimer une entrée | Effacer le code quand l'échéance est passée (stocker l'échéance dans `SealRecord`) ; écran « Mes sceaux » | Corrigé 2026-10-11 pour l'effacement : `SealRecord.publishedUntil`, `SealRegistry.all()` efface le code à l'échéance (test `SealWorkflowTest` : `à l'échéance de la publication, le registre efface de lui-même le code de retrait`). Écran « Mes sceaux » : ouvert |
| Mineur | 18. Le site en ligne (GET 2026-10-11) sert encore l'ancienne version : `/telecharger`, `/conditions` en 404, notice sans DuckDNS/Oracle, pied « Licence EUPL-1.2 », mention « Opus 5.5, 2026-10-07 » | Se résout par le déploiement, à re-vérifier ensuite par GET | Constaté |

## Exigences phase 2 (page de vérification, Oracle)
Minimisation (nom, date, mention, « avec réserves », empreinte ; ni réserves ni nom de fichier) · région UE + DPA Oracle ·
notice de confidentialité (faite : `/confidentialite`) · retrait d'un sceau publié · durée de conservation · HTTPS, limitation de débit, logs sans IP complète,
aucun analytics.

## Site de vérification (boucle locale)
| Donnée | Où | Protection | Durée |
|---|---|---|---|
| Sceau publié : nom, mention, type de réserve, date, démo | Postgres `published_seal` | Chiffré AES-256-GCM (clé par sceau = HKDF(clé maîtresse, identifiant)), clé de ligne = HMAC de l'identifiant | Choisie (1–120 mois), purge horaire, retrait immédiat |
| PDF déposé pour vérification | Mémoire du serveur | Jamais écrit (seuil multipart > taille max), effacé après réponse, non journalisé | Durée de la requête |
| Code de retrait (par sceau) | Registre local `seals.json` 600 ; serveur : HMAC(clé dérivée, clé de ligne + code), comparaison en temps constant | Base volée ≠ pouvoir de retrait ; 130 bits ; retrait limité à 30/min/IP | Jusqu'au retrait côté appli |
| Jeton d'administration (`SCEAU_ADMIN_TOKEN`) | `.env` 0600 sur la VM seulement, jamais dans l'appli | Sert à la modération (retrait) | Jusqu'à rotation |
| Adresse IP du visiteur (pour la limitation de débit : 10/min `POST /verifier`, 20/h `POST /api/seals`, 30/min reste de `/api`, 60/min `/V`) | Mémoire du serveur seulement (`FixedWindowLimiter`) ; IPv6 réduite à son préfixe /64 | Jamais écrite sur disque ni journalisée ; table bornée à 10 000 entrées ; purge à chaque fenêtre et chaque minute | Une minute (fenêtre) + au plus une minute avant balayage ; base légale : intérêt légitime (sécurité du service) |
| Journal d'accès | Aucun : Caddy sans directive `log` de site, serveur sans journal de requêtes ; journal d'erreurs Caddy filtré (IP, URI, en-têtes retirés ; `http.stdlib` exclu), 3 x 10 Mo | — | Rotation par taille |

### Hébergement et tiers (production)
| Acteur | Rôle | Données | Région |
|---|---|---|---|
| Oracle Cloud Infrastructure (VM Ampere A1) | Hébergeur (sous-traitant) : serveur, Postgres, Caddy | Tout ce que traite le site (sceaux chiffrés, trafic réseau) | Francfort (UE) ; DPA Oracle à accepter dans la console |
| Let's Encrypt (via Caddy) | Autorité de certificats HTTPS | Nom de domaine seulement ; aucune donnée de visiteur | UE/États-Unis (le domaine est public) |
| Journaux Caddy / Docker (VM) | Erreurs techniques, 3 x 10 Mo | Filtrés dans le `Caddyfile` ; résultat à confirmer (constat 6) | VM Francfort |
| DuckDNS | DNS du nom de domaine | Requêtes DNS de résolution (envoyées par les résolveurs des visiteurs) ; aucune donnée du site ; ajouté à la notice | À identifier |

Notice publique : `GET /confidentialite` (3 langues), lien dans le pied de page de chaque page ; texte à maintenir en phase avec ce tableau.

## Vérifié le 2026-10-11 (lecture du code, sans accès à la VM)
- Pages publiques : `/V/<ID>` n'affiche que nom déclaré, mention, type de réserve, date, démo, échéance (`Web.kt:135-152`) ; le n° de registre national n'est lu nulle part (`SignerName.kt`, `Pades.kt:149` : prénom/nom/CN seulement) ; `/verifier` renvoie nom du certificat, date, mention, uniquement à la personne qui dépose.
- Aucun appel de journalisation dans `server/src/main` ; `eu.europa.esig: OFF`, `pdfbox: ERROR` (`application.yaml:39-45`) ; pas de journal d'accès Spring/Tomcat ; erreurs de vérification avalées (`runCatching`, `Web.kt:193`).
- PDF déposé : en mémoire (`file-size-threshold` 25 Mo > max 20 Mo, `application.yaml:22-27`), `/tmp` du conteneur en tmpfs et système de fichiers en lecture seule (`compose.yaml:42-43`), copie des octets écrasée (la copie interne du multipart est libérée par le ramasse-miettes, sans persistance).
- Vérification hors ligne : `aiaSource = null` (`Pades.kt:138`).
- Limitation de débit : IP en mémoire seulement, IPv6 réduite au /64, table bornée, purge planifiée ; aucun log (`RateLimitFilter.kt`, `RateLimiter.kt`). `getRemoteAddr()` après substitution par Tomcat (`SERVER_FORWARD_HEADERS_STRATEGY=native`, proxys privés seulement).
- Chiffrement : AES-256-GCM, clé par sceau HKDF, clé de ligne HMAC, nonce aléatoire, AAD = clé de ligne (`SealVault.kt`) ; table sans donnée en clair (`V1__published_seals.sql`) ; purge horaire + `find` filtre les expirés ; retrait `DELETE /api/seals/{id}` ; rétention 1-120 mois (`PublishedSeal.kt:55-70`).
- Secrets : `.env` ignoré par git et jamais dans l'historique, créé en 0600 (`init-env.sh`), compose refuse de démarrer sans eux (`:?`), serveur refuse jeton < 32 caractères ou clé < 32 octets ; comparaison du jeton en temps constant ; base non publiée ; seul Caddy expose 80/443 ; conteneur non root.
- Pas de cookie ni de session ; CSP `default-src 'none'`, `no-referrer`, `no-store`, `noindex`.
- À confirmer hors dépôt : règles du réseau Oracle (22/80/443 seulement), DPA Oracle accepté, contenu réel des journaux Caddy, chiffrement du volume.

## Décisions
- 2026-10-11 : publication ouverte sans compte (décision de l'éditeur) ; licence propriétaire gratuite ; constats 14 et 15 à arbitrer.
- 2026-10-07 : limitation de débit par IP, en mémoire seulement, jamais journalisée ; page de confidentialité publique ; textes des pages recadrés (données « déclarées », contrôle d'intégrité et non validation eIDAS).
- Décision 2026-10-07 : validation par listes de confiance UE abandonnée par l'utilisateur ; la vérification reste hors ligne, sans aucun flux sortant (les flux vers la Commission, les États membres et les serveurs de révocation n'existent pas).
- 2026-10-07 : exigence utilisateur — ne prendre que le nécessaire, chiffrer le sensible, effacer à la volée, sécurité de l'entrée à l'effacement.
- 2026-10-07 : types de réserve ajoutés ; aucune nouvelle donnée personnelle (le type est enregistré avec le texte de la réserve, déjà inventorié — constat 1 inchangé).
- 2026-10-07 : contrôle RGPD systématique demandé par l'utilisateur (skill `rgpd`).

## Vérifié le 2026-10-11 (jalon distribution publique)
- Publication ouverte : `POST /api/seals` sans authentification (`Web.kt:53-59`), corps ≤ 64 Ko (Caddy), 20/h/IP, code de retrait de forme imposée (26 car. base32, `PublicationRules.kt`), retrait par code ou jeton admin en temps constant (`Web.kt:62-72`, `SealVault.withdrawalMatches`). Base : `withdrawal_mac` (HMAC, V2) ; ancien enregistrement sans empreinte = retrait par l'admin seulement (`SceauServer.kt:165-166`).
- Aucune donnée du signataire autre que nom déclaré, mention, type de réserve, date, démo n'est envoyée (`PublishedSeal`) ; le n° de registre national n'est lu nulle part.
- Pas de nouvelle écriture de données personnelles côté serveur : lien « Signaler » = `mailto:` prérempli (URL de la page seulement), le site ne stocke rien.
- `/telecharger` et `/telechargements/` : fichiers publics, aucun cookie, aucun journal d'accès ; Caddy force `attachment` et `nosniff`.
- Pipeline : `permissions: contents: read`, secrets non transmis aux PR de forks, `deploy` seulement sur push `main`, clé SSH supprimée en fin de job, empreinte du serveur vérifiée (`StrictHostKeyChecking=yes`), `.env` généré et gardé sur la VM (jamais envoyé) ; le dépôt est privé (comment. `ci.yml`).
- Notice : les durées (IP : mémoire, 1 h au plus ; sceaux : 1 mois-10 ans), tiers (Oracle, DuckDNS, Let's Encrypt), absence de cookie correspondent au code, sauf constat 13.
