# Lire le code de Sceau

Guide de lecture (environ 15 minutes). Les en-têtes de fichiers et les KDoc expliquent chaque règle en détail : ce
document dit **par où entrer, dans quel ordre lire, où vit chaque règle**, sans recopier le code. Les liens sont
relatifs à ce dossier ; les fonctions sont citées par nom plutôt que par numéro de ligne (qui bouge).

## 1. Le produit en 3 lignes, et le glossaire

Sceau est une appli macOS qui **signe un PDF avec la carte eID belge** (signature PAdES) et appose un **cachet visible** :
une armoirie (le dessin du signataire fondu dans un QR code), son nom, la mention, la date et l'identifiant du sceau.
Le QR ne contient qu'une URL courte (`/V/<ID>`) vers un **site de vérification** (Spring Boot + Postgres) où le sceau,
publié chiffré et à durée limitée, se relit. L'appli comme le site peuvent aussi **vérifier un PDF signé** (intégrité
et nom inscrit dans le certificat, hors ligne, sans rattacher le certificat à une autorité reconnue).

| Terme | Sens dans ce projet |
|---|---|
| **Sceau** (VDS) | L'ensemble « cachet visible + signature PAdES + page de vérification » d'une signature, désigné par un identifiant. « VDS » ne figure pas dans le code : on y dit *sceau* (`SealRecord`, `SealId`). |
| **Cachet** (ou tampon) | L'image apposée sur la page : QR armorial + lignes de texte ([`StampText`](../core/src/commonMain/kotlin/be/sceau/core/StampText.kt), dessiné par `StampImage`). Le code dit indifféremment *stamp*, *cachet*, *tampon*. |
| **Armoirie / QR armorial** | Le QR « en demi-teinte » : chaque module garde sa couleur en son centre (lisible par une machine), le reste montre le dessin ([`ArmorialQr`](../core/src/commonMain/kotlin/be/sceau/core/ArmorialQr.kt), technique *Halftone QR Codes*, ACM 2013). |
| **Mention** | Ce que le signataire déclare : « Pour accord », « Lu et approuvé », « Pour réception », « Pour accord sous réserve », ou texte libre ([`Mention`](../core/src/commonMain/kotlin/be/sceau/core/SignatureIntent.kt)). Signée dans le document, donc dans la langue choisie au moment de signer. |
| **Réserve** | Restriction à l'accord, écrite avant la signature, visible de l'autre partie (annexe, cachet, `/Reason`). Une réserve ne peut pas écarter une règle impérative. |
| **Les 3 types de réserve** | `RIGHTS` réserve de droits (contester plus tard, unilatérale) ; `SUSPENSIVE_CONDITION` condition suspensive (effets suspendus à un événement) ; `CLAUSE_REFUSAL` refus de clause = contre-offre (pas de contrat sans acceptation de l'autre partie). Voir `ReservationType`. |
| **PAdES** | Signature PDF avancée (ETSI EN 319 142). Sceau produit le niveau **B-B** (de base : signature + certificat) ; l'heure est celle de l'ordinateur, pas d'horodatage de confiance (B-T = étape suivante). |
| **Signature qualifiée (eIDAS)** | Signature électronique qualifiée, équivalente à la manuscrite (règlement eIDAS, art. 25.2) ; ici : faite avec la clé de signature de l'eID. Le chemin carte n'a pas encore été essayé avec une vraie carte, et Sceau ne donne pas de conseil juridique. |
| **Clé de non-répudiation** | La clé de la carte dont le certificat a l'usage `nonRepudiation` : la seule utilisée ; la clé d'authentification est écartée ([`SigningCertificates.chooseSigningEntry`](../signing/src/main/kotlin/be/sceau/signing/SigningKeys.kt)). |
| **PKCS#11 / middleware eID** | Interface standard d'accès aux cartes. Le logiciel eID officiel installe une bibliothèque PKCS#11 que la JVM charge (module `jdk.crypto.cryptoki`, `EidCard`). |
| **DSS** | EU DSS 6.5 (Digital Signature Service, bibliothèque de la Commission, LGPL-2.1) : signature PAdES, validation hors ligne. |
| **CLDR** | Conventions de dates par langue/pays, fournies par `java.time` ; le cachet formate la date en `fr_BE`/`nl_BE`/`en_BE` (`SealWorkflow.formatDate`). |
| **Base 32 de Crockford** | Alphabet sans I, L, O, U : l'identifiant du sceau (12 caractères = 60 bits) se lit sans confusion ([`SealId`](../core/src/commonMain/kotlin/be/sceau/core/SealId.kt)). |
| **QR alphanumérique** | Mode du QR (0-9, A-Z et quelques signes) plus dense que le mode octet : d'où l'URL **en majuscules** (`VerificationUrl.of`). |
| **Annexe** | Page(s) ajoutée(s) au PDF *avant* la signature pour énoncer la réserve et son effet (`PdfFiles.withAnnex`). |
| **Registre** | Fichier JSON local des sceaux émis, minimal (`SealRegistry`, `SealRecord`). |
| **Rétention** | Durée de publication d'un sceau sur le site : 1 à 120 mois (`Retention`). |
| **Anti-SSRF** | Un PDF déposé ne doit jamais faire appeler à notre serveur une adresse de son choix : AIA coupé, aucune source OCSP/CRL : la vérification ne fait aucun appel réseau. |

## 2. Carte des modules

Déclarés dans [`settings.gradle.kts`](../settings.gradle.kts) ; versions dans `gradle/libs.versions.toml`.

| Module | Rôle | Dépend de | N'y va pas |
|---|---|---|---|
| [`core/`](../core) (KMP, cible JVM seule pour l'instant) | Règles pures : mentions et réserves, `SealId`/`VerificationUrl`, `StampText`, `TextLayout`, `Placement`, `ArmorialQr` (demi-teinte), `TrustDisplay`, `Retention`, `Tr`/`K` (i18n), `Product`/`Conformity`. | `kotlinx-serialization` seulement | Toute API JVM/AWT/PDF/réseau (`commonMain` reste portable), tout texte en dur. |
| [`signing/`](../signing) (JVM) | Signature et vérification PAdES (`PadesSigner`, `PadesVerifier`), sources de clés (`EidCard`, `DemoKey`), choix du certificat. Partagé par l'appli et le serveur. | `core`, DSS, BouncyCastle | Interface, PDFBox de mise en page, tout ce qui est propre à une plateforme (hormis le chemin du middleware eID). |
| [`desktopApp/`](../desktopApp) (Compose Desktop) | Appli macOS, Windows, Linux : déroulé de signature (`SealWorkflow`), état d'écran (`SealController`), publication et code de retrait (`Publication.kt`), dossiers de données par système (`AppDirs`), autotest, interface (`ui/`), empaquetage .dmg/.msi/.deb et code source de DSS (`dssSourcesZip`, build.gradle.kts). | `core`, `signing`, `stamp`, Compose | Règles métier (elles sont dans `core`) ; `ui/` n'a aucune logique et est exclu de la couverture. |
| [`stamp/`](../stamp) (JVM) | Rendu du cachet : QR armorié (`ArmorialQrImage`), image du cachet (`StampImage`), PDF (`PdfFiles` : annexe, rendu). | `core`, PDFBox, ZXing | Toute règle métier (dans `core`). |
| [`server/`](../server) (Spring Boot 4) | Site de vérification : `/V/<ID>`, `/verifier`, `/telecharger` (`web/Downloads.kt`), `/conditions`, `/confidentialite`, API `/api/seals` (publication ouverte, retrait par code), limitation de débit par IP (`web/RateLimiter.kt`, `web/RateLimitFilter.kt`), chiffrement au repos (`vault/SealVault`), purge. | `core`, `signing`, Postgres 17, Flyway | Tout ce qui lit un PDF autrement qu'en mémoire ; tout stockage d'identifiant ou de nom en clair. |

Hors Gradle : [`i18n/`](../i18n) (textes fr/nl/en, source de `K.*`), [`docker-compose.yml`](../docker-compose.yml) et
[`scripts/init-env.sh`](../scripts/init-env.sh) (boucle locale), [`.github/workflows/`](../.github/workflows) (pipeline :
`ci.yml` tests puis mise en production, `release.yml` installateurs), [`deploy/oracle/`](../deploy/oracle) (VM, Caddy,
`deploy.sh`, `publish-downloads.sh`), [`docs/`](.) (RGPD, sécurité, licences, transparence,
accessibilité, qualification réglementaire, conformité).

Sens des dépendances : `desktopApp` et `server` -> `stamp` et `signing` -> `core`. `core` ne connaît personne.

*Validation par listes de confiance de l'UE* : abandonnée par l'utilisateur (décision 2026-10-07) ; la vérification reste hors ligne.

## 3. Par où commencer : 7 fichiers, du domaine vers la technique

1. [`core/.../SignatureIntent.kt`](../core/src/commonMain/kotlin/be/sceau/core/SignatureIntent.kt) : le cœur juridique. Mentions, trois types de réserve, `problems()` (ce qui empêche de signer), `reasonText()`.
2. [`core/.../SealId.kt`](../core/src/commonMain/kotlin/be/sceau/core/SealId.kt) : identifiant du sceau (Crockford, 60 bits) et URL de vérification en majuscules (`VerificationUrl`).
3. [`core/.../Product.kt`](../core/src/commonMain/kotlin/be/sceau/core/Product.kt) : identité du produit (contact défini une fois) et `TrustDisplay` : ce qu'on a le droit de dire d'un certificat (jamais « reconnu » hors ligne).
4. [`core/.../Placement.kt`](../core/src/commonMain/kotlin/be/sceau/core/Placement.kt) et [`ArmorialQr.kt`](../core/src/commonMain/kotlin/be/sceau/core/ArmorialQr.kt) : clic d'aperçu vers rectangle PDF (piège de l'axe y), échelle du cachet, demi-teinte du QR.
5. [`signing/.../SigningKeys.kt`](../signing/src/main/kotlin/be/sceau/signing/SigningKeys.kt) puis [`Pades.kt`](../signing/src/main/kotlin/be/sceau/signing/Pades.kt) : d'où vient la clé (eID ou démonstration), comment on signe, comment on vérifie et pourquoi la vérification est verrouillée contre le SSRF.
6. [`desktopApp/.../SealWorkflow.kt`](../desktopApp/src/jvmMain/kotlin/be/sceau/desktop/SealWorkflow.kt) : l'orchestration ordonnée de la signature (le seul ordre cohérent), plus le registre.
7. [`server/.../SceauServer.kt](../server/src/main/kotlin/be/sceau/server/SceauServer.kt), [`vault/SealVault.kt`](../server/src/main/kotlin/be/sceau/server/vault/SealVault.kt) et [`web/Web.kt`](../server/src/main/kotlin/be/sceau/server/web/Web.kt) : publication, chiffrement au repos, pages publiques.

Ensuite, selon le besoin : [`SealController.kt`](../desktopApp/src/jvmMain/kotlin/be/sceau/desktop/SealController.kt) (état d'écran), [`PdfFiles.kt`](../stamp/src/main/kotlin/be/sceau/stamp/PdfFiles.kt) (annexe), [`ui/App.kt`](../desktopApp/src/jvmMain/kotlin/be/sceau/desktop/ui/App.kt) (écrans, sans règle).

## 4. Parcours principal : « signer un PDF » de bout en bout

Dans [`desktopApp/src/jvmMain/kotlin/be/sceau/desktop/`](../desktopApp/src/jvmMain/kotlin/be/sceau/desktop) sauf mention.

1. **Clic** : `ui/App.kt:SignatureSection` : le bouton « Signer… » (désactivé tant que `SealController.blockingReason()` n'est pas nul) appelle `SealController.sign { saveFile(...) }`. La boîte d'enregistrement est un `FileDialog` natif (`saveFile`).
2. **Contrôleur** : `SealController.sign`.
   - Sans PDF ouvert ou sans cachet placé : retour.
   - Première signature avec la carte : `eidNoticePending` bloque et mémorise la demande ; `confirmEidNotice` la relance (le certificat eID, avec le numéro de registre national, est embarqué dans le PDF).
   - **Où enregistrer est demandé avant tout** : annuler = rien signé, rien au registre, rien publié.
   - Sur le thread `io`, choix de la source : `EidCard { askPin() }` (le PIN est réclamé par `askPin`, dialogue répondu par `answerPin`) ou `DemoKey`.
3. **Déroulé** : `SealWorkflow.sign(Input, SigningKeySource)`, dans cet ordre :
   1. *Contrôles, avant d'ouvrir la carte* (un refus ne coûte jamais un essai de PIN) : `SignatureIntent.problems()` ; `VerificationUrl.isValidBase` ; `PdfFiles.isSigned` (pas d'annexe sur un PDF déjà signé) ; `PdfFiles.pageSizes` ; `PadesSigner.checkPlacement` (cachet qui chevauche une signature). Chaque refus lève `SealWorkflow.Refused(clé)`.
   2. *Clé* : `keySource.open()` puis `SigningCertificates.chooseSigningEntry` (clé de non-répudiation) et `SigningCertificates.displayName` (jamais le numéro de registre national, `SignerName.display`).
   3. *Annexe* : `PdfFiles.withAnnex` (mise en page par `TextLayout.wrap`/`paginate`) : le PDF préparé est définitif.
   4. *Empreinte* : `PdfFiles.sha256(prepared)`.
   5. *Instant* : `clock()` tronqué à la seconde (la signature PDF a une résolution d'une seconde).
   6. *Identifiant* : `SealId.fromDigest(sha256(empreinte + instant))` : re-signer donne un nouveau sceau.
   7. *URL* : `VerificationUrl.of(base, id)` (majuscules) et `VerificationUrl.displayAddress` (adresse lisible, si elle tient).
   8. *Cachet* : `StampText.lines` ; `seal/ArmorialQrImage.render` (modules ZXing -> `ArmorialQr.compose`) ; `seal/StampImage.render` (échelle `Placement.scaleOf`) puis `StampImage.png`.
   9. *PAdES* : `signing/.../Pades.kt:PadesSigner.sign` : niveau B-B, `/Reason` = `SignatureIntent.reasonText`, champ placé par `Placement.topOffsetPt` (DSS compte depuis le haut) ; seule étape qui touche la carte (`token.sign` : le PIN est demandé ici).
   10. *Registre* : `SealRegistry.add(SealRecord)` (JSON minimal) ; `PublishedSeal` est construit avec exactement ce que le cachet montre. Résultat : `SealWorkflow.Output`.
4. **Retour dans le contrôleur** : `target.writeBytes` (en cas d'échec d'écriture, `SealRegistry.remove`) ; si « Publier » est coché, `SealController.publish` -> `Publication.kt:SealPublisher.publish` (`POST /api/seals`, sans authentification, avec un code de retrait neuf `SealPublisher.newWithdrawalCode`, seulement si
les conditions sont acceptées) puis `SealRegistry.markPublished` (code gardé au registre) ; enfin `PadesVerifier.verify(signedPdf)` (hors ligne) alimente `checks`, affichés par `ui/App.kt:ResultSection`.
5. **Côté serveur** (si publication) : `web/Web.kt:SealApi.publish` -> `SceauServer.kt:SealService.publish` (durée par `Retention.isValid`, forme de l'identifiant, nom non vide) -> `SealVault.seal` (HMAC pour la clé de ligne, HKDF + AES-256-GCM par sceau) -> `SealRepository.insert` (table `published_seal`, migration `server/src/main/resources/db/migration/V1__published_seals.sql`).
6. **`finally`** : les PIN remis à la carte sont écrasés en mémoire ; les erreurs deviennent des messages par `SigningErrors.messageKey`.

## 4 bis. Deux parcours de vérification

**Vérifier un sceau (QR -> site).** Le téléphone scanne le QR (`HTTPS://…/V/<ID>`) -> `server/.../web/Web.kt:Pages.seal`
(route `/V/{sealId}` et `/v/{sealId}`, insensible à la casse) -> `SceauServer.kt:SealService.find` (forme de l'identifiant,
puis `SealVault.lookup` -> `SealRepository.find`, qui ignore les lignes expirées -> `SealVault.open`, qui renvoie null si
la donnée ne s'authentifie pas). Trouvé : la page montre signataire, mention, type de réserve, date et échéance, avec un
avertissement pour une clé de démonstration. Sinon : 404 identique pour inconnu, expiré ou retiré. La saisie à la main passe
par `Pages.lookup` (`/V?id=`, `SealId.normalize`). Le lecteur est invité à **comparer** avec le PDF, car le site ne détient
pas le document.

**Vérifier un PDF déposé.** *Site* : `Pages.verifyForm` / `Pages.verify` (`POST /verifier`) lit le fichier en mémoire,
appelle `PadesVerifier.verify(bytes)` et écrase les octets
(`finally`). *Appli* : « Vérifier un PDF » dans `ui/App.kt:SignatureSection` -> `SealController.verify(file)` -> même
`PadesVerifier.verify`. Dans les deux cas, une alerte précède le détail si `PadesVerifier.modifiedAfterLastSignature` (aucune
signature ne couvre la fin du fichier : PDF complété après coup). Chaque `SignatureCheck` porte `intact`, le nom lu dans le
certificat et l'indication DSS ; `SignatureCheck.trusted` (vrai seulement pour `TOTAL_PASSED`, donc jamais hors ligne) choisit le
texte via `TrustDisplay.messageKey`. La réponse est « intégrité seule, certificat non vérifié auprès d'une autorité reconnue ».

## 5. Où vit chaque règle métier

| Règle | Fichier | Test qui la prouve |
|---|---|---|
| Un accord sous réserve exige de choisir le type de réserve | [`SignatureIntent.kt`](../core/src/commonMain/kotlin/be/sceau/core/SignatureIntent.kt) | `SignatureIntentTest` : `un accord sous réserve exige de choisir le type de réserve` |
| Un accord simple ne peut pas porter de réserves | `SignatureIntent.kt` | `SignatureIntentTest` : `un accord simple ne peut pas porter de réserves, il se contredirait` |
| Un accusé de réception n'admet que la réserve de droits | `SignatureIntent.kt` (`Mention.allowedReservationTypes`) | `SignatureIntentTest` : `un accusé de réception n'admet qu'une réserve de droits, ni condition ni contre-offre` |
| Condition suspensive et refus de clause doivent dire sur quoi ils portent | `SignatureIntent.kt` (`textRequired`) | `SignatureIntentTest` : `une condition ou un refus de clause doit dire sur quoi il porte` |
| La réserve entière est dans la raison de la signature | `SignatureIntent.kt` (`reasonText`) | `SignatureIntentTest` : `la raison de la signature porte le type et le texte complet de la réserve` |
| L'identifiant = 60 premiers bits de l'empreinte, base 32 de Crockford | [`SealId.kt`](../core/src/commonMain/kotlin/be/sceau/core/SealId.kt) | `SealIdTest` : `l'identifiant du sceau est les 60 premiers bits de l'empreinte en base 32 de Crockford` |
| L'URL du QR est en majuscules (mode alphanumérique dense) | `SealId.kt` (`VerificationUrl.of`) | `SealIdTest` : `l'URL de vérification est en majuscules pour que le QR utilise le mode alphanumérique dense` |
| HTTPS exigé, sauf machine locale / réseau privé | `SealId.kt` (`VerificationUrl.isValidBase`) | `SealIdTest` : `le http simple n'est accepté que pour la machine locale et le réseau privé` |
| Re-signer le même document donne un nouveau sceau | [`SealWorkflow.kt`](../desktopApp/src/jvmMain/kotlin/be/sceau/desktop/SealWorkflow.kt) | `SealWorkflowTest` : `re-signer le même document donne un nouveau sceau` |
| La date du cachet et la date signée sont le même instant | `SealWorkflow.kt` | `SealWorkflowTest` : `la date du tampon et la date signée sont le même instant` |
| Une déclaration invalide est refusée avant de toucher la carte | `SealWorkflow.kt` | `SealWorkflowTest` : `une déclaration invalide est refusée avant de toucher la carte` |
| Pas d'annexe de réserves sur un PDF déjà signé | `SealWorkflow.kt` + `PdfFiles.isSigned` | `SealWorkflowTest` : `des réserves ne peuvent pas être annexées à un PDF déjà signé` |
| Un cachet qui couvre une signature existante est refusé avant la carte | `SealWorkflow.kt` + `PadesSigner.checkPlacement` | `SealWorkflowTest` : `un tampon qui couvre une signature existante est refusé avant de solliciter la carte` |
| La réserve est signée dans la raison **et** dans l'annexe | `SealWorkflow.kt` + `PdfFiles.withAnnex` | `SealWorkflowTest` : `les réserves sont signées à la fois dans la raison et dans la page d'annexe` |
| Le cachet d'une clé de démonstration porte « DÉMONSTRATION » | [`StampText.kt`](../core/src/commonMain/kotlin/be/sceau/core/StampText.kt) | `StampTextTest` : `le cachet d'une clé de démonstration se termine par DÉMONSTRATION, celui d'une vraie clé n'en porte pas` |
| Le tampon est dans la page ; l'axe y PDF est inversé par rapport à l'écran | [`Placement.kt`](../core/src/commonMain/kotlin/be/sceau/core/Placement.kt) | `PlacementTest` : `le tampon reste entièrement dans la page` ; `DSS reçoit la distance depuis le haut de la page, pas la coordonnée y du PDF` |
| Échelle du cachet entre 75 et 200 % (QR lisible) | `Placement.kt` (`StampScale`) | `PlacementTest` : `l'échelle reste entre 75 et 200 pour cent` |
| Le QR armorial reste lisible quel que soit le dessin | [`ArmorialQr.kt`](../core/src/commonMain/kotlin/be/sceau/core/ArmorialQr.kt) | `ArmorialQrTest` : `chaque module montre sa propre couleur sur au moins 60 pour cent de sa surface, même sur un dessin sombre` ; `ArmorialQrImageTest` : `le QR armorial reste lisible quel que soit le dessin` |
| Clé de signature = clé de non-répudiation | [`SigningKeys.kt`](../signing/src/main/kotlin/be/sceau/signing/SigningKeys.kt) | `SigningCertificatesTest` : `la clé de signature est celle certifiée pour la non-répudiation` ; `un jeton sans clé de non-répudiation ne peut pas signer de documents` |
| Le numéro de registre national n'est jamais lu ni imprimé | [`SignerName.kt`](../core/src/commonMain/kotlin/be/sceau/core/SignerName.kt) | `SignerNameTest` : `le tampon montre les prénoms et le nom du certificat eID` |
| Un octet modifié après la signature la rend invalide | [`Pades.kt`](../signing/src/main/kotlin/be/sceau/signing/Pades.kt) | `PadesTest` : `un octet modifié après la signature rend la signature invalide` |
| Aucune requête réseau vers une adresse inscrite dans un certificat (anti-SSRF) | `Pades.kt` (`PadesVerifier.offlineVerifier`) | `PadesVerifierTest` : `la vérification ne suit jamais une adresse inscrite dans un certificat du document (anti-SSRF)` |
| Un certificat n'est « reconnu » que si DSS conclut TOTAL_PASSED, sinon « non vérifié auprès d'une autorité reconnue » | [`Product.kt`](../core/src/commonMain/kotlin/be/sceau/core/Product.kt) (`TrustDisplay.messageKey`) + `Pades.kt` (`SignatureCheck.trusted`) | `ProductTest` : `un certificat n'est présenté comme reconnu que si la validation l'établit, sinon il est dit non vérifié` ; `PadesVerifierTest` : `seule la conclusion TOTAL_PASSED de DSS présente le certificat comme reconnu` |
| Un sceau publié vit de 1 mois à 10 ans | [`PublishedSeal.kt`](../core/src/commonMain/kotlin/be/sceau/core/PublishedSeal.kt) (`Retention`) | `RetentionTest` : `un sceau publié vit entre un mois et dix ans` ; `VerificationSiteTest` : `un sceau publié n'est jamais écrasé, une durée invalide est refusée` |
| Publication ouverte, jamais sans code de retrait ; champs bornés, date lisible | [`PublishedSeal.kt`](../core/src/commonMain/kotlin/be/sceau/core/PublishedSeal.kt) (`PublicationRules`), `SceauServer.kt` (`SealService.publish`) | `PublicationRulesTest` ; `VerificationSiteTest` : `n'importe quelle copie de l'appli publie sans compte ni jeton, mais jamais sans code de retrait` ; `une date illisible, un nom trop long…` |
| Seul le code de retrait du sceau (ou l'administrateur) le retire ; le serveur n'en garde qu'un HMAC | `SceauServer.kt` (`SealService.withdraw`), `SealVault.withdrawalMac`, `Web.kt` (`SealApi`) | `VerificationSiteTest` : `seul le code de retrait du sceau le retire…` ; `l'administrateur retire un sceau abusif…` ; `SealVaultTest` : `l'empreinte du code de retrait ne vaut que pour son sceau et son code` |
| Le code de retrait est tiré par l'appli, gardé au registre (600), effacé au retrait | `Publication.kt`, `SealController.kt`, `SealWorkflow.kt` (`SealRegistry`), [`AppDirs.kt`](../desktopApp/src/jvmMain/kotlin/be/sceau/desktop/AppDirs.kt) | `SealControllerTest` : `publier sans compte garde le code de retrait au registre…` ; `AppDirsTest` |
| Pas de publication sans accord aux conditions en vigueur (`Product.TERMS_DATE`) | `SealController.kt` (`termsAccepted`) | `SealControllerTest` : `sans accord aux conditions d'utilisation en vigueur…` |
| Un PDF complété après sa dernière signature est signalé | `Pades.kt` (`PadesVerifier.modifiedAfterLastSignature`) | `PadesTest` : `un PDF complété après sa signature est signalé…` ; `VerificationSiteTest` : `un PDF complété après sa signature est signalé en alerte…` |
| Signature avec la carte horodatée par une autorité qualifiée (B-T) ; la date certifiée est montrée à la vérification | `Pades.kt` (`PadesSigner`, `SignatureCheck.timestampTime`), [`QualifiedTimestamp.kt`](../desktopApp/src/jvmMain/kotlin/be/sceau/desktop/QualifiedTimestamp.kt) | `PadesTest` : `avec une autorité d'horodatage, la date certifiée est celle de l'autorité…` (autorité locale `TestTsa`) |
| Une page de sceau ne se lit qu'avec sa clé d'accès (80 bits), jamais stockée | core `SealId.kt` (`AccessKey`, `SealRef`), `SealVault.kt`, `SceauServer.kt` (`SealService.find`) | `AccessKeyTest` ; `SealVaultTest` : `sans la clé d'accès du sceau…` ; `VerificationSiteTest` : `sans la bonne clé d'accès, une page existante est indiscernable…` ; `la clé d'accès n'est stockée nulle part…` |
| Langue d'une page : `?lang=`, puis `Accept-Language`, puis français ; sans cookie ; textes d'i18n par le `MessageSource` | [`I18n.kt`](../server/src/main/kotlin/be/sceau/server/web/I18n.kt) | `I18nTest` ; `RateLimitIntegrationTest` : `la langue se choisit dans le pied de page, sans cookie…` |
| La page d'un sceau relie au PDF scellé : son empreinte SHA-256 est publiée ; un PDF déposé depuis la page est dit « exactement le document scellé », « scellé au début puis complété », ou différent | `SealWorkflow.kt` (`publishable.documentSha256`), `Pades.kt` (`PadesVerifier.compareDocument`, `SignatureCheck.signedLength`), `Web.kt` (`Pages.compare`, `/verifier?ref=`) | `PadesTest` : `le PDF scellé correspond à son empreinte publiée…` ; `un PDF complété ou contresigné après le sceau n'est jamais dit identique…` ; `VerificationSiteTest` : `depuis la page du sceau, le PDF reçu est reconnu…` ; `sans empreinte publiée ou sans la bonne clé…` |
| Bibliothèque eID cherchée seulement aux emplacements officiels de chaque système | `SigningKeys.kt` (`EidCard.candidates`) | `EidMiddlewareTest` |
| La page Télécharger n'affiche que des fichiers au nom sûr et à l'empreinte bien formée | [`Downloads.kt`](../server/src/main/kotlin/be/sceau/server/web/Downloads.kt) | `DownloadCatalogTest` |
| Le sceau est chiffré au repos ; ni nom ni identifiant en clair | [`SealVault.kt`](../server/src/main/kotlin/be/sceau/server/vault/SealVault.kt) | `SealVaultTest` : `ni le nom ni l'identifiant n'apparaissent dans ce qui est stocké` ; `VerificationSiteTest` : `la base ne contient ni le nom du signataire ni l'identifiant du sceau en clair` |
| Une donnée altérée ne se déchiffre pas ; HKDF conforme à la RFC 5869 | `SealVault.kt` | `SealVaultTest` : `sans le bon identifiant ou avec une donnée altérée, rien ne se déchiffre` ; `HKDF suit le RFC 5869 (vecteur de test 1)` |
| Un sceau expiré n'est plus montré, puis purgé | [`SceauServer.kt`](../server/src/main/kotlin/be/sceau/server/SceauServer.kt) (`SealService`) | `VerificationSiteTest` : `à l'échéance, le sceau n'est plus montré puis la purge l'efface` |
| Retrait : la réponse ne dit pas si le sceau existait | `Web.kt` (`SealApi.withdraw`) | `VerificationSiteTest` : `seul le code de retrait du sceau le retire, et la réponse ne révèle pas s'il existait` |
| Un identifiant mal formé n'est même pas cherché | `SceauServer.kt` (`SealService.SEAL_ID`) | `VerificationSiteTest` : `un identifiant mal formé n'est même pas cherché` |
| Au plus n requêtes par IP et par fenêtre, puis refus avec `Retry-After` ; fenêtre suivante, IP indépendantes, purge, table bornée | [`RateLimiter.kt`](../server/src/main/kotlin/be/sceau/server/web/RateLimiter.kt) (`FixedWindowLimiter`) | `RateLimiterTest` : `les n premières requêtes d'une fenêtre passent et la suivante est refusée` ; `la fenêtre suivante repart de zéro` ; `deux adresses distinctes ont des compteurs indépendants` ; `les adresses dont la fenêtre est finie sont purgées de la mémoire` ; `la table est bornée, …` |
| Limites : `POST /verifier` 10/min, `POST /api/seals` 20/heure, reste de `/api` 30/min, `/V` 60/min ; chemin normalisé (`canonicalPath`) ; la santé jamais ; IPv6 par préfixe /64 | [`RateLimitFilter.kt`](../server/src/main/kotlin/be/sceau/server/web/RateLimitFilter.kt) (`RateLimitRule`, `RateLimitFilter`), `RateLimiter.kt` (`ClientKey`) | `RateLimiterTest` : `chaque route a sa catégorie et la santé n'est jamais limitée` ; `RateLimitIntegrationTest` : `après 10 dépôts par minute, le suivant reçoit 429 avec Retry-After…` ; `la sonde de santé n'est jamais limitée` |
| La notice de confidentialité nomme le responsable et décrit chaque traitement, en 3 langues | `Web.kt` (`Pages.privacy`), textes `privacy.*` | `RateLimitIntegrationTest` : `la page de confidentialité nomme le responsable, couvre chaque traitement, et n'est pas limitée` ; `chaque page renvoie vers la confidentialité depuis son pied de page` |
| Les pages ne disent pas plus que ce qu'elles savent (données déclarées ; intégrité, pas eIDAS) | `Web.kt`, textes `web.seal_declared`, `web.verify_scope` | `RateLimitIntegrationTest` : `la page d'un sceau dit que les données sont déclarées, et le contrôle de PDF qu'il ne valide pas…` |
| Pages publiques : pas de cache, pas d'indexation, pas de script | `Web.kt` (`SecurityHeaders`) | `VerificationSiteTest` : `les pages publiques ne sont ni mises en cache, ni indexées, ni scriptables` |
| Le registre local reste minimal ; un fichier corrompu ne bloque pas | `SealWorkflow.kt` (`SealRegistry`) | `SealWorkflowTest` : `un registre ancien format est réécrit sans nom de fichier, nom ni réserves dès sa lecture` ; `un registre corrompu est mis de côté au lieu de bloquer les signatures` |
| Annuler le choix de l'emplacement ne signe, n'enregistre et ne publie rien | [`SealController.kt`](../desktopApp/src/jvmMain/kotlin/be/sceau/desktop/SealController.kt) | `SealControllerTest` : `annuler le choix de l'emplacement ne signe rien, n'enregistre rien, ne publie rien` |
| Ce qui est publié = ce que le cachet montre | `SealWorkflow.kt` + [`Publication.kt`](../desktopApp/src/jvmMain/kotlin/be/sceau/desktop/Publication.kt) | `SealWorkflowTest` : `ce qui peut être publié est ce que le cachet montre, et la démo est marquée` ; `SealPublisherTest` : `la publication n'envoie aucun identifiant de compte, seulement ce que le cachet montre et le code de retrait` |
| Erreurs de carte traduites en actions (PIN, carte bloquée, pas de lecteur) | [`SigningErrors.kt`](../desktopApp/src/jvmMain/kotlin/be/sceau/desktop/SigningErrors.kt) | `SigningErrorsTest` : `une carte bloquée se distingue d'un PIN erroné` |

## 6. Conventions

- **Langue** : code, KDoc et commentaires en français ; style *literate programming* (en-tête de fichier, KDoc des règles,
  constantes métier nommées et justifiées, commentaires de « pourquoi »). Un changement sans cette explication est incomplet.
- **i18n** : jamais de texte en dur. Les textes vivent dans [`i18n/messages_{fr,nl,en}.properties`](../i18n). La tâche
  `:core:generateMessages` (voir [`core/build.gradle.kts`](../core/build.gradle.kts)) génère `be.sceau.core.i18n.K` (constantes
  de clés) et les tables lues par `Tr`. Elle **échoue le build** si une langue a une clé en moins ou en trop, ou un `{n}`
  différent de la langue de référence (la première par ordre alphabétique des fichiers). `Tr.forLocale("nl-BE")` ne garde que
  la langue ; une langue inconnue retombe sur le français. La mention et les lignes du cachet sont *signées* : la langue
  choisie au moment de signer est celle de la déclaration.
- **Fichiers générés** (ne pas modifier, ni committer à la main) : `K` et `Messages.kt` dans
  `core/build/generated/i18n/` ; `BuildInfo` (`BuildInfo.VERSION`) dans `desktopApp/build/generated/buildinfo/`, produit par
  `:desktopApp:generateBuildInfo` depuis `appVersion` de [`desktopApp/build.gradle.kts`](../desktopApp/build.gradle.kts) (une seule
  source pour le paquet macOS et l'écran « À propos ») ; licences copiées par `:desktopApp:bundleLegal` dans les ressources.
- **Noms de tests** : phrases en français entre backticks qui énoncent la règle (« la raison de la signature porte le type et
  le texte complet de la réserve »). Règle métier ajoutée ou modifiée = test unitaire ; bug corrigé = test de non-régression.
- **Erreurs** : une action refusée par une règle lève `SealWorkflow.Refused(messageKey)` (rien n'a été signé) ; les erreurs
  techniques passent par `SigningErrors.messageKey`, qui fouille toute la chaîne des causes ; les écrans montrent une clé de
  message traduite, jamais une trace. Sur le serveur, les réponses d'API sont des codes HTTP sans détail (401/409/400/204).
- **Horloge injectée** : `SealWorkflow(registry, clock, zone)`, et le bean `Clock` du serveur
  (`TestInfra.MutableClock` côté tests) : jamais de `sleep`, le temps se fige ou avance dans les tests.
- **Réglages et secrets** : `Settings` (interface, [`SealController.kt`](../desktopApp/src/jvmMain/kotlin/be/sceau/desktop/SealController.kt))
  pour les préférences (`MacPreferences` : préférences Java, sur chaque système ; mémoire en test). L'appli n'a plus de
  secret commun : chaque sceau publié a son code de retrait, gardé dans le registre local lisible par son seul
  propriétaire (`AppDirs.ownerOnly`). Côté serveur, les secrets viennent de l'environnement (`SCEAU_MASTER_KEY`,
  `SCEAU_ADMIN_TOKEN`) et le serveur refuse de démarrer sans eux (`AppProperties`).
- **Couverture** : gate de 80 % des lignes (Kover) sur `core`, `signing`, `stamp`, `desktopApp` et `server` ; `ui/` et les `@Composable`
  sont exclus. Ne jamais baisser le seuil.
- **Réseau en test** : jamais de vrai réseau (la vérification est hors ligne ; la publication est simulée par `FakePublisher`).

## 7. Pièges connus et décisions non évidentes

Les pièges principaux, à connaître avant de modifier le code :

- Spring + data class Kotlin : pas de valeurs par défaut sur `AppProperties` et `kotlin-reflect` requis.
- Tests qui figent l'horloge : `DemoKey(validFrom = …)` antérieur à l'instant figé (DSS refuse un certificat pas encore valide).
- DSS place les champs depuis le coin **haut**-gauche : toujours passer par `Placement.topOffsetPt`.
- DSS a besoin de `dss-cms-object` et `dss-policy-jaxb` à l'exécution (erreurs « No implementation found for CMSGenerator », « Unable to load the policy »).
- Runtime macOS réduit : un module JDK manquant ne se voit qu'à la première signature de l'appli empaquetée ; `Sceau --self-test`
  le détecte, et il faut alors l'ajouter dans `modules(...)` de `desktopApp/build.gradle.kts`.
- Clé eID : toujours la clé de non-répudiation, jamais celle d'authentification ; le certificat contient le numéro de registre
  national : ne jamais l'afficher ni l'enregistrer (`SignerName`, `SealRecord`).
- Le démon Gradle tourne sur JDK 21 (`gradle/gradle-daemon-jvm.properties`) ; le JDK hôte n'est pas utilisé.
- Pages avec `/Rotate` : le placement suppose une page non tournée (limite connue).
- Vérification : jamais d'AIA ni de requête de révocation (verrou anti-SSRF dans `PadesVerifier.offlineVerifier`). La validation par
  listes de confiance de l'UE a été abandonnée (décision 2026-10-07).

## 8. Exécuter et tester

Pré-requis : **JDK 21** (le wrapper Gradle l'impose pour le démon), **Docker** pour les tests du serveur (Testcontainers,
Postgres 17) et pour la boucle locale ; pour signer avec la carte : logiciel eID officiel, lecteur, code PIN.

```bash
./gradlew :desktopApp:run                                   # lancer l'appli (clé de démonstration sans lecteur)
./gradlew :core:jvmTest --tests '*SealIdTest*'              # itération ciblée (idem :desktopApp:jvmTest, :signing:test)
./gradlew :core:jvmTest :signing:test :desktopApp:jvmTest :server:test \
          :core:koverVerify :signing:koverVerify :desktopApp:koverVerify :server:koverVerify   # suite complète + gate (Docker requis)
./scripts/init-env.sh && docker compose up --build -d       # site de vérification sur http://localhost:8080 (127.0.0.1 seulement)
./gradlew :desktopApp:packageDmg                            # paquet macOS, puis :
desktopApp/build/compose/binaries/main/app/Sceau.app/Contents/MacOS/Sceau --self-test
```

`--self-test` signe et vérifie un PDF vierge avec la clé de démonstration, sans fenêtre, sur le runtime réduit de l'appli
empaquetée.
