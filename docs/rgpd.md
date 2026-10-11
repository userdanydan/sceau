# RGPD – Sceau
Dernière vérification : 2026-10-11 (contrôle avant 1re mise en ligne, par le sous-agent `rgpd`, Sonnet 5.5 / claude-sonnet-5-5 ; lecture du code, aucun accès à la VM) · Champ : personnel (appli locale) ; **public en ligne** pour le site de vérification (RGPD applicable, CJUE Lindqvist C-101/01)

## Inventaire des données personnelles
| Donnée | Finalité | Base légale | Où | Durée | Effacement |
|---|---|---|---|---|---|
| Nom et prénom du signataire (certificat eID) | Cachet visible, annexe, registre | Usage personnel (art. 2(2)(c)) ; pro : contrat / intérêt légitime | PDF signé, `seals.json` | PDF : celle du document ; registre : illimitée ⚠ | Aucun écran ⚠ |
| Certificat eID complet, dont n° de registre national (à confirmer sur une vraie carte) | Vérification de la signature PAdES | Inhérent à la signature eID | Embarqué dans le PDF signé (DSS), jamais affiché ni stocké par l'appli | Celle du document | — |
| Nom du fichier PDF (souvent nominatif) | Registre local | idem | `seals.json` | Illimitée ⚠ | Aucun écran ⚠ |
| Texte des réserves (peut citer des tiers) | Annexe signée, /Reason | idem | PDF signé, `seals.json` ⚠ | idem | idem |
| PIN eID | Déverrouiller la clé de signature | — | Mémoire uniquement, le temps de la saisie | Session | Jamais écrit |
| Chemin du dessin, langue, URL de vérification | Préférences | — | Préférences macOS (`be/sceau`) | Illimitée | Désinstallation |

## Flux sortants
| Destination | Données envoyées | Pourquoi | Région / DPA |
|---|---|---|---|
| Serveurs des autorités de certification (adresses AIA des certificats, ex. SPF BOSA pour l'eID) | Adresse IP, requête du certificat émetteur (pas le document) | `CommonCertificateVerifier` de DSS active `DefaultAIASource` par défaut | À décider (constat 3) |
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
| Important | 6. Caddy : « pas de journal d'accès » est vrai, mais ses journaux d'exécution (`docker compose logs caddy`, json-file 3 x 10 Mo, sans limite de durée) contiennent en général l'IP du client pour les erreurs TLS (« TLS handshake error from IP ») et, pour les erreurs de proxy (serveur arrêté pendant un déploiement : 502), la requête avec `remote_ip` et l'URI, donc l'identifiant `/V/<ID>`. À confirmer sur la VM (non vérifié ici). La page Confidentialité (« aucun journal d'accès ») est alors inexacte | Au choix : (a) Caddyfile global `log { level ERROR }` + filtre retirant `request>remote_ip`/`request>uri` (`format filter { fields { request>remote_ip delete  request>uri delete } }`) ; (b) `logging` de caddy limité à ~1 Mo et 1 fichier + purge à chaque déploiement ; (c) corriger la notice (« journaux d'erreur techniques, jusqu'à 7 jours »). Vérifier après déploiement avec `docker compose logs caddy` | Ouvert, avant mise en ligne ou notice corrigée |
| Important | 7. Page Confidentialité incomplète sur les tiers : DuckDNS absent ; Oracle (maison mère américaine : accès support/transfert possible, chap. V) non mentionné ; DPA Oracle « à accepter » pas encore fait ; responsable = prénom + e-mail seulement | Ajouter DuckDNS (résolution DNS du domaine ; ne reçoit pas de données du site), préciser Oracle (hébergeur, Francfort, DPA/clauses types ou cadre UE-US à confirmer dans la console Oracle), accepter le DPA avant mise en ligne ; vérifier que l'identité du responsable suffit (art. 13(1)(a)) | Ouvert, avant mise en ligne |
| Mineur | 8. `SealService.publish` ne borne pas la longueur de `signerName`/`mentionText` et ne valide pas `signedAt` (`Instant.parse` à l'affichage : une valeur invalide donnerait une 500 sur la page publique) ; accès réservé au porteur du jeton | Longueurs maximales + parse de `signedAt` à la publication | Ouvert |
| Mineur | 9. Effacement Postgres logique : lignes supprimées remanentes jusqu'à autovacuum/WAL ; aucune sauvegarde prévue (bon pour la conservation, mais perte de la clé maîtresse ou de la base = sceaux illisibles) ; chiffrement du disque Oracle non vérifié | Documenter ; confirmer le chiffrement au repos des volumes Oracle (par défaut chez Oracle, à confirmer) | À confirmer |
| Mineur | 10. Limitation de débit : si Docker/Caddy masquait l'IP réelle (adresse de passerelle), tous les visiteurs partageraient un seul compteur (10 dépôts/min pour tous) ; effet disponibilité, pas RGPD | Après déploiement, tester depuis deux IP | À confirmer |
| Mineur | 11. Mention de conformité (`Conformity` : date 2026-10-07, « Claude Opus 5.5 », 0/0/1 constats) obsolète après ce contrôle ; aucun contrôle sécurité encore | Mettre à jour après relecture : date 2026-10-11, modèle `Claude Sonnet 5.5 (claude-sonnet-5-5)`, constats RGPD ouverts : 0 élevé, 2 importants (6, 7), 5 mineurs (5, 8, 9, 10, 12) | À faire par l'agent principal |
| Mineur | 12. Textes i18n `privacy.web_*`/`web.seal_web_*` (création de sceau sur le site, code de retrait, empreinte) présents mais aucun point d'entrée dans `Web.kt` ni dans `privacy()` | Ne pas déployer cette fonctionnalité sans contrôle dédié (le PDF ne quitte pas le navigateur ; le site reçoit nom et dessin) | Hors périmètre de cette mise en ligne |

## Exigences phase 2 (page de vérification, Oracle)
Minimisation (nom, date, mention, « avec réserves », empreinte ; ni réserves ni nom de fichier) · région UE + DPA Oracle ·
notice de confidentialité (faite : `/confidentialite`) · retrait d'un sceau publié · durée de conservation · HTTPS, limitation de débit, logs sans IP complète,
aucun analytics.

## Site de vérification (boucle locale)
| Donnée | Où | Protection | Durée |
|---|---|---|---|
| Sceau publié : nom, mention, type de réserve, date, démo | Postgres `published_seal` | Chiffré AES-256-GCM (clé par sceau = HKDF(clé maîtresse, identifiant)), clé de ligne = HMAC de l'identifiant | Choisie (1–120 mois), purge horaire, retrait immédiat |
| PDF déposé pour vérification | Mémoire du serveur | Jamais écrit (seuil multipart > taille max), effacé après réponse, non journalisé | Durée de la requête |
| Jeton de publication | Trousseau macOS (appli), `.env` 0600 (serveur) | Jamais en clair dans les préférences | Jusqu'à rotation |
| Adresse IP du visiteur (pour la limitation de débit : 10/min `POST /verifier`, 30/min `/api`, 60/min `/V`) | Mémoire du serveur seulement (`FixedWindowLimiter`) ; IPv6 réduite à son préfixe /64 | Jamais écrite sur disque ni journalisée ; table bornée à 10 000 entrées ; purge à chaque fenêtre et chaque minute | Une minute (fenêtre) + au plus une minute avant balayage ; base légale : intérêt légitime (sécurité du service) |
| Journal d'accès | Aucun : Caddy sans directive `log`, serveur sans journal de requêtes | — | — |

### Hébergement et tiers (production)
| Acteur | Rôle | Données | Région |
|---|---|---|---|
| Oracle Cloud Infrastructure (VM Ampere A1) | Hébergeur (sous-traitant) : serveur, Postgres, Caddy | Tout ce que traite le site (sceaux chiffrés, trafic réseau) | Francfort (UE) ; DPA Oracle à accepter dans la console |
| Let's Encrypt (via Caddy) | Autorité de certificats HTTPS | Nom de domaine seulement ; aucune donnée de visiteur | UE/États-Unis (le domaine est public) |
| Journaux Caddy / Docker (VM) | Erreurs TLS et proxy, 3 x 10 Mo | Possiblement IP et URI `/V/<ID>` (constat 6, à confirmer) | VM Francfort |
| DuckDNS | DNS du nom de domaine | Requêtes DNS de résolution (envoyées par les résolveurs des visiteurs) ; aucune donnée du site ; pas dans la notice (constat 7) | À identifier |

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
- 2026-10-07 : limitation de débit par IP, en mémoire seulement, jamais journalisée ; page de confidentialité publique ; textes des pages recadrés (données « déclarées », contrôle d'intégrité et non validation eIDAS).
- Décision 2026-10-07 : validation par listes de confiance UE abandonnée par l'utilisateur ; la vérification reste hors ligne, sans aucun flux sortant (les flux vers la Commission, les États membres et les serveurs de révocation n'existent pas).
- 2026-10-07 : exigence utilisateur — ne prendre que le nécessaire, chiffrer le sensible, effacer à la volée, sécurité de l'entrée à l'effacement.
- 2026-10-07 : types de réserve ajoutés ; aucune nouvelle donnée personnelle (le type est enregistré avec le texte de la réserve, déjà inventorié — constat 1 inchangé).
- 2026-10-07 : contrôle RGPD systématique demandé par l'utilisateur (skill `rgpd`).
