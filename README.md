# Sceau

Application macOS pour **signer ses PDF avec la carte eID belge**, avec un cachet visible personnalisé :
une **armoirie** (ton dessin fondu dans un QR code), le nom du signataire, la mention (« Pour accord »,
« Pour accord sous réserve »…), la date et l'identifiant du sceau.

## Ce que fait la signature

- La signature est une **signature PAdES** (ETSI EN 319 142) faite avec la **clé de signature** de la carte eID
  (certificat « non-répudiation »), c'est-à-dire une signature électronique qualifiée (eIDAS art. 25.2).
  Le chemin carte n'a pas encore été essayé avec une vraie carte, et Sceau ne donne pas de conseil juridique.
  Elle se vérifie dans Adobe Reader ou avec le validateur de l'UE.
- La **mention** et la **réserve** sont signées : dans la raison de la signature (/Reason), sur le cachet, et
  pour la réserve dans une **page d'annexe** ajoutée avant la signature, visible par l'autre partie.
- Une réserve a un **type**, dont l'effet est écrit dans l'annexe : *réserve de droits* (contester plus tard, sans
  accord de l'autre partie), *condition suspensive* (effets suspendus à un événement), *refus de clause*
  (contre-offre : pas de contrat sans acceptation de l'autre partie). Une réserve ne peut pas écarter une règle
  légale impérative. Ce qui suit (acceptation, nouvelle signature) se fait hors de l'appli.
- Le QR ne contient qu'une **URL de vérification** courte (`HTTPS://…/V/<ID>`), pour rester lisible malgré le dessin.
  La page de vérification (phase 2) n'est pas encore en ligne.

## Utilisation

```bash
./gradlew :desktopApp:run            # lancer en développement
./gradlew :desktopApp:packageDmg     # desktopApp/build/compose/binaries/main/dmg/Sceau-1.0.0.dmg
```

Pré-requis pour signer avec la carte : le logiciel eID officiel (eid.belgium.be), un lecteur de carte, le code PIN.
Sans lecteur, la **clé de démonstration** permet d'essayer (signature réelle, sans valeur de signature qualifiée ; le cachet porte alors la ligne « DÉMONSTRATION »).

L'appli n'est pas signée par un certificat Apple Developer : au premier lancement, clic droit → Ouvrir.

## Site de vérification (boucle locale Docker)

La page ouverte par le QR (`/V/<ID>`) et une page « Vérifier un PDF signé » (`/verifier`), servies par `server/`
(Spring Boot + Postgres 17), joignables seulement depuis la machine (port lié à `127.0.0.1`).

```bash
./scripts/init-env.sh            # une fois : .env avec des secrets aléatoires (lisible par toi seul)
docker compose up --build -d     # http://localhost:8080
docker compose down              # arrêt (les sceaux publiés restent dans le volume db-data)
```

Dans l'appli : section « Page de vérification » → adresse `http://localhost:8080`, cocher « Publier », coller le
jeton affiché par `init-env.sh` (rangé dans le trousseau macOS). Après signature, le sceau est publié ; le bouton
« Retirer » l'efface du serveur.

Protection des données publiées :
- seul ce que le cachet montre est publié (nom, mention, type de réserve, date) ;
- chiffré au repos (AES-256-GCM, une clé par sceau dérivée de son identifiant) : la base ne contient ni nom ni identifiant ;
- effacé automatiquement à l'échéance choisie (1 mois à 10 ans), ou dès le retrait ;
- un PDF déposé pour vérification reste en mémoire, n'est ni écrit sur disque ni journalisé ; **anti-SSRF** : les adresses
  inscrites dans les certificats ne sont jamais suivies : la vérification est **hors ligne**, sans aucun appel réseau
  ([docs/securite.md](docs/securite.md)). Elle contrôle l'intégrité et lit le nom inscrit dans le certificat, sans le
  rattacher à une autorité reconnue : une signature eID apparaît « INDETERMINATE » (non vérifiée) ; pour une vérification
  complète, utiliser le validateur de l'Union européenne.

### Production (Oracle Cloud, Francfort)

`deploy/oracle/` contient la mise en ligne : VM Oracle (UE), Caddy devant le serveur (HTTPS Let's Encrypt, HSTS, **aucun
journal d'accès**), seuls les ports 80 et 443 exposés. Voir `deploy/oracle/compose.yaml` et `deploy/oracle/deploy.sh`.
Le serveur y limite le débit par adresse IP (en mémoire seulement, jamais journalisée) et publie sa notice sur
`/confidentialite`.

## À propos, licences, contact

- Écran **À propos** dans l'appli (bouton en haut du panneau gauche) : version, ce que valent la signature et la
  vérification, réseau et données, contact, contrôle de conformité, et **Licences…** (licence du projet, avis de tiers,
  LGPL-2.1 de EU DSS, livrés dans l'appli).
- Logiciel indépendant, non approuvé par l'État belge ni par le SPF BOSA.
- Contact : Dan, helloihaveaquestion@laposte.net (défini une seule fois : `Product` dans `core/`).
- Licence du projet : **EUPL-1.2** ([`LICENSE`](LICENSE), texte officiel en français). Composants tiers :
  [`THIRD-PARTY-NOTICES.md`](THIRD-PARTY-NOTICES.md) ; EU DSS (LGPL-2.1, [`licenses/LGPL-2.1.txt`](licenses/LGPL-2.1.txt)) :
  sources <https://github.com/esig/dss> (tag 6.5), procédure pour remplacer un jar dans les avis de tiers.
- Icône : cachet de cire dessiné pour Sceau (`desktopApp/icons/MakeIcon.java` → `sceau.icns`).

## Lire le code

Pour comprendre le projet sans lire tout le code (vocabulaire, modules, parcours d'une signature et d'une vérification,
règles métier et leurs tests) : [docs/lire-le-code.md](docs/lire-le-code.md).

## Tests

```bash
./gradlew :core:jvmTest :signing:test :desktopApp:jvmTest :server:test \
          :core:koverVerify :signing:koverVerify :desktopApp:koverVerify :server:koverVerify      # Docker requis (Testcontainers)
desktopApp/build/compose/binaries/main/app/Sceau.app/Contents/MacOS/Sceau --self-test   # appli empaquetée
```

## Limites connues

- Niveau PAdES **B-B** : la date de signature est celle de l'ordinateur (pas d'horodatage qualifié, B-T à venir).
- La vérification est **hors ligne, intégrité seule** (« Document intact depuis la signature ») : le nom affiché est celui
  inscrit dans le certificat et l'appli comme le site disent « non vérifié auprès d'une autorité reconnue ». Une signature
  eID apparaît INDETERMINATE. La validation par les listes de confiance de l'UE a été abandonnée (décision 2026-10-07).
- **Pas encore essayé avec une vraie signature eID** : aucune n'était disponible ; le chemin carte n'a jamais été essayé avec
  une vraie carte (aucun lecteur branché pendant le développement).
- Site de vérification : limitation de débit par IP en place (10/min sur `/verifier`, 30/min sur `/api`, 60/min sur `/V`) ;
  la production (HTTPS) est décrite dans `deploy/oracle/`. Le serveur n'a pas de répartition de charge : une seule instance.
- Pages avec rotation (/Rotate) : le placement suppose une page non tournée.

## Contrôle de conformité

Le RGPD, la transparence, l'accessibilité et les licences de ce projet ont été contrôlés par des agents IA, exécutés
avec le modèle **Claude Opus 5.5 (claude-opus-5-5)**. Source unique : [docs/conformite.md](docs/conformite.md).

- Dernière vérification RGPD : 2026-10-07 — résultats : [docs/rgpd.md](docs/rgpd.md)
- Transparence, accessibilité, licences, qualification réglementaire : 2026-10-07 —
  [transparence](docs/transparence.md), [accessibilité](docs/accessibilite.md), [licences](docs/licences.md),
  [qualification](docs/qualification-reglementaire.md)
- Sécurité (OWASP) : pas encore de passage de l'agent dédié ; [docs/securite.md](docs/securite.md) tient la surface d'attaque et l'anti-SSRF (auto-contrôle).
- Constats RGPD ouverts : 0 élevé, 0 moyen, 1 mineur.

Il s'agit d'un contrôle automatisé par IA : ce n'est ni une certification, ni un audit juridique, ni un test
d'intrusion, et il ne garantit pas l'absence de non-conformité ou de vulnérabilité.
