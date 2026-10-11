# Sceau

Application gratuite pour **macOS, Windows et Linux** qui **signe des PDF avec la carte eID belge**, avec un cachet
visible personnalisé : une **armoirie** (ton dessin fondu dans un QR code), le nom du signataire, la mention
(« Pour accord », « Pour accord sous réserve »…), la date et l'identifiant du sceau.

- **Télécharger, mode d'emploi avec la carte eID** : <https://sceau-dan.duckdns.org/telecharger>
- **Conditions d'utilisation et mentions légales** : <https://sceau-dan.duckdns.org/conditions>
- **Projet personnel de démonstration (portfolio)**, pas une activité commerciale. Éditeur : Daniel Dan, particulier.
  Logiciel gratuit, fourni **sans garantie**.

## Ce que fait la signature

- La signature est une **signature PAdES** (ETSI EN 319 142) faite avec la **clé de signature** de la carte eID
  (certificat qualifié « non-répudiation »), jamais la clé d'authentification : c'est une **signature électronique
  qualifiée**, qui a la même valeur juridique qu'une signature manuscrite dans toute l'UE (eIDAS, art. 25.2). Niveau
  **B-T** : la date et l'heure sont certifiées par le service d'horodatage qualifié de l'État belge (BOSA,
  `http://tsa.belgium.be/connect`, gratuit pour un usage non commercial ; seule une empreinte lui est envoyée). Limite :
  chemin carte pas encore essayé par l'éditeur avec une vraie carte. N'ont **pas** de valeur juridique : la clé de démonstration, la page publique d'un sceau
  (informations déclarées) et le contrôle d'intégrité du site (pas une validation eIDAS). Pas de conseil juridique.
- La **mention** et la **réserve** sont signées : dans la raison de la signature (/Reason), sur le cachet, et
  pour la réserve dans une **page d'annexe** ajoutée avant la signature, visible par l'autre partie.
- Une réserve a un **type**, dont l'effet est écrit dans l'annexe : *réserve de droits* (contester plus tard, sans
  accord de l'autre partie), *condition suspensive* (effets suspendus à un événement), *refus de clause*
  (contre-offre : pas de contrat sans acceptation de l'autre partie). Une réserve ne peut pas écarter une règle
  légale impérative. Ce qui suit (acceptation, nouvelle signature) se fait hors de l'appli.
- Le QR contient l'**URL de vérification** `HTTPS://SCEAU-DAN.DUCKDNS.ORG/V/<ID>-<CLÉ>` : l'identifiant (60 bits) et une
  **clé d'accès** aléatoire (80 bits), imprimés aussi sur le cachet. La page est chiffrée avec une clé dérivée de cette
  clé d'accès, que le serveur ne garde pas : une adresse devinée ne donne rien, même à qui volerait le serveur.
- **Lien page ↔ document** (depuis 1.2.0) : l'empreinte SHA-256 du PDF signé est publiée avec le sceau ; depuis la page
  du sceau, « Vérifier qu'un PDF est bien celui de ce sceau » dit si le fichier reçu est le document scellé (ou une
  version contresignée ensuite), et alerte sinon : un QR recopié sur un autre document est démasqué.
- Langues : français, néerlandais, allemand, anglais (appli et site ; textes dans `i18n/`, servis côté site par le
  `MessageSource` et le `LocaleResolver` de Spring, choix `?lang=` sans cookie).

## Utilisation (développement)

```bash
./gradlew :desktopApp:run                                # lancer en développement
./gradlew :desktopApp:packageDistributionForCurrentOS    # .dmg (macOS), .msi (Windows) ou .deb (Linux)
```

Pré-requis pour signer avec la carte : le logiciel eID officiel (eid.belgium.be), un lecteur de carte, le code PIN.
L'appli cherche la bibliothèque PKCS#11 du logiciel eID à son emplacement officiel sur chaque système
(`EidCard.candidates`). Sans lecteur, la **clé de démonstration** permet d'essayer (signature réelle, sans valeur ;
le cachet porte alors la ligne « DÉMONSTRATION »). Les installateurs ne sont pas signés par Apple ni Microsoft.

## Site de vérification

La page ouverte par le QR (`/V/<ID>`), « Vérifier un PDF signé » (`/verifier`), la page de téléchargement
(`/telecharger`), les conditions (`/conditions`) et la confidentialité (`/confidentialite`), servies par `server/`
(Spring Boot + Postgres 17).

**Publication ouverte, sans compte.** Toute copie de l'appli peut publier un sceau ; elle tire pour chacun un **code
de retrait** secret, gardé dans son registre local, qui seul permet de le retirer (le serveur n'en garde qu'une
empreinte HMAC). Le **jeton d'administration** (`SCEAU_ADMIN_TOKEN`, dans `.env` sur la VM, jamais dans l'appli) sert
à retirer un sceau abusif signalé :
`curl -X DELETE -H "Authorization: Bearer <jeton>" https://sceau-dan.duckdns.org/api/seals/<ID>`.

Boucle locale :

```bash
./scripts/init-env.sh            # une fois : .env avec des secrets aléatoires (lisible par toi seul)
docker compose up --build -d     # http://localhost:8080 (dans l'appli : adresse de vérification http://localhost:8080)
docker compose down              # arrêt (les sceaux publiés restent dans le volume db-data)
```

Protection des données publiées :
- seul ce que le cachet montre est publié (nom déclaré, mention, type de réserve, date), plus l'empreinte du code de retrait ;
- chiffré au repos (AES-256-GCM, une clé par sceau dérivée de son identifiant) : la base ne contient ni nom ni identifiant ;
- effacé automatiquement à l'échéance choisie (1 mois à 10 ans), ou dès le retrait ;
- un PDF déposé pour vérification reste en mémoire, n'est ni écrit sur disque ni journalisé ; **anti-SSRF** : les adresses
  inscrites dans les certificats ne sont jamais suivies : la vérification est **hors ligne**, sans aucun appel réseau
  ([docs/securite.md](docs/securite.md)). Elle contrôle l'intégrité, signale un PDF **complété après sa dernière
  signature**, et lit le nom inscrit dans le certificat sans le rattacher à une autorité reconnue (INDETERMINATE).

### Production et pipeline (GitHub Actions)

- **Serveur** : à chaque push sur `main`, `.github/workflows/ci.yml` lance `ciCheck` (tests, couverture, jar) puis, si
  c'est vert, `deploy/oracle/deploy.sh` met en production sur la VM Oracle (Francfort) et vérifie le HTTPS. Caddy devant
  le serveur (Let's Encrypt, HSTS, aucun journal d'accès, erreurs sans IP ni URL), seuls 80 et 443 exposés.
- **Appli** : changer `appVersion` (desktopApp/build.gradle.kts), committer, puis `git tag v<version> && git push --tags`.
  `.github/workflows/release.yml` construit et auto-teste les installateurs macOS, Windows et Linux, puis
  `deploy/oracle/publish-downloads.sh` les dépose sur la VM avec leurs empreintes SHA-256, le texte de la LGPL et le code
  source de DSS ; la page `/telecharger` les propose.
- Secrets GitHub du dépôt : `SCEAU_DEPLOY_SSH_KEY` (clé de déploiement dédiée), `SCEAU_KNOWN_HOSTS` (empreinte de la VM) ;
  variables : `SCEAU_HOST`, `SCEAU_DOMAIN`. En secours, depuis le Mac : `./gradlew deployProduction`.

## À propos, licences, contact

- Écran **À propos** dans l'appli : version, ce que valent la signature et la vérification, réseau et données,
  contact, contrôle de conformité, et **Licences…** (licence de Sceau, avis de tiers, LGPL-2.1 de EU DSS).
- Logiciel indépendant, non approuvé par l'État belge ni par le SPF BOSA.
- Contact : Daniel Dan, helloihaveaquestion@laposte.net (défini une seule fois : `Product` dans `core/`).
- Licence : **gratuit, tous droits réservés** (`LicenseRef-Sceau-Freeware`, [`LICENSE`](LICENSE), depuis le
  2026-10-11 ; auparavant EUPL-1.2). Composants tiers : [`THIRD-PARTY-NOTICES.md`](THIRD-PARTY-NOTICES.md) ; EU DSS
  (LGPL-2.1, [`licenses/LGPL-2.1.txt`](licenses/LGPL-2.1.txt)) : son code source est publié à côté des installateurs
  (`:desktopApp:dssSourcesZip`), et ses jars restent remplaçables dans le dossier de l'appli.
- Icône : cachet de cire dessiné pour Sceau (`desktopApp/icons/MakeIcon.java` → `sceau.icns`, `sceau.ico`, `sceau.png`).

## Lire le code

Pour comprendre le projet sans lire tout le code (vocabulaire, modules, parcours d'une signature et d'une vérification,
règles métier et leurs tests) : [docs/lire-le-code.md](docs/lire-le-code.md).

## Tests

```bash
./gradlew ciCheck      # tests et couverture des 5 modules + jar du serveur ; Docker requis (Testcontainers)
./gradlew :desktopApp:createDistributable && \
  desktopApp/build/compose/binaries/main/app/Sceau.app/Contents/MacOS/Sceau --self-test   # appli empaquetée (macOS)
```

## Limites connues

- Niveau PAdES **B-T** avec la carte (horodatage qualifié BOSA, connexion internet nécessaire pour signer) ; la clé de
  démonstration reste en B-B. Pas encore de niveau B-LT/B-LTA (validation à très long terme).
- La vérification est **hors ligne, intégrité seule** (« Signature intacte », plus une alerte si le PDF a été complété
  après sa dernière signature) : le nom affiché est celui
  inscrit dans le certificat et l'appli comme le site disent « non vérifié auprès d'une autorité reconnue ». Une signature
  eID apparaît INDETERMINATE. La validation par les listes de confiance de l'UE a été abandonnée (décision 2026-10-07).
- **Pas encore essayé avec une vraie signature eID** : aucune n'était disponible ; le chemin carte n'a jamais été essayé avec
  une vraie carte (aucun lecteur branché pendant le développement).
- Site de vérification : limitation de débit par IP (10/min sur `/verifier`, 20/heure pour publier, 30/min sur le reste de
  `/api`, 60/min sur `/V`). Une seule instance, pas de sauvegarde automatique de la base (voir docs/revues/2026-10-11.md).
- macOS : seulement les Mac à puce Apple (pas de version Intel). Installateurs non signés par Apple ni Microsoft.
- Pages avec rotation (/Rotate) : le placement suppose une page non tournée.

## Contrôle de conformité

La conformité RGPD et la sécurité applicative (référentiel OWASP) de ce projet sont contrôlées par des agents IA
(sous-agents indépendants `rgpd` et `securite`), exécutés avec les modèles **Claude Sonnet 5.5 (claude-sonnet-5-5)**
pour le RGPD et **Claude Opus 5.5 (claude-opus-5-5)** pour la sécurité.
Source unique : [docs/conformite.md](docs/conformite.md).

- Dernière vérification RGPD : 2026-10-11 — résultats : [docs/rgpd.md](docs/rgpd.md)
- Dernière vérification sécurité : 2026-10-11 — résultats : [docs/securite.md](docs/securite.md)
- Constats ouverts — RGPD : 0 élevé, 4 moyen, 9 mineur · Sécurité : 0 critique, 1 élevé, 8 moyen, 8 mineur

⚠ 1 constat de gravité élevée ouvert, en cours de traitement — voir le détail dans [docs/securite.md](docs/securite.md).

Qualification réglementaire : 2026-10-11, Claude Opus 5.5 (claude-opus-5-5) — [docs/qualification-reglementaire.md](docs/qualification-reglementaire.md).

Il s'agit d'un contrôle automatisé par IA : ce n'est ni une certification, ni un audit juridique, ni un test
d'intrusion, et il ne garantit pas l'absence de non-conformité ou de vulnérabilité.
