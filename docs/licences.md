# Licences et propriété intellectuelle — Sceau

> Dernière vérification : **2026-10-07** (skill `propriete-intellectuelle-licences`).
> Méthode : arbres de dépendances Gradle réels (`:desktopApp` `jvmRuntimeClasspath`, `:server` `runtimeClasspath`),
> licences lues **dans les POM** du cache Gradle (avec remontée des POM parents ; un seul POM lu sur Maven Central),
> contenu réel de `desktopApp/build/compose/binaries/main/app/Sceau.app` et de `server/build/libs/server.jar`
> (construit pour l'occasion avec `:server:bootJar`). Aucune modification du build.
> Ce document n'est pas un avis juridique : les points marqués **(à valider)** méritent un juriste avant une
> distribution commerciale.

## Mise à jour du 2026-10-11 : licence propriétaire gratuite, distribution macOS/Windows/Linux

- **Décision de l'éditeur (2026-10-11)** : Sceau quitte l'EUPL-1.2 pour une **licence propriétaire gratuite**
  (`LicenseRef-Sceau-Freeware`, fichier `LICENSE`, page `/conditions`) : usage gratuit, pas de modification ni de
  redistribution. Raison : le dépôt reste privé, et l'EUPL (art. 3) obligeait à fournir le code source de Sceau.
- **Conséquence qui reste** : EU DSS est sous **LGPL-2.1** quoi que décide Sceau. Fait : texte LGPL embarqué dans l'appli
  et publié à côté des installateurs ; **code source de DSS** (archives `-sources` officielles de chaque module livré,
  tâche `:desktopApp:dssSourcesZip`) publié à côté des installateurs par le pipeline ; jars DSS séparés et remplaçables,
  procédure par système dans `THIRD-PARTY-NOTICES.md`. La licence de Sceau dit expressément qu'elle ne restreint pas les
  composants libres (LGPL §6 : pas d'interdiction de modifier DSS ni de rétro-ingénierie pour déboguer cette modification).
- **Risque résiduel signalé par la qualification réglementaire** : l'exclusion « logiciel libre fourni hors activité
  commerciale » du Cyber Resilience Act et de la directive 2024/2853 ne profite plus à Sceau (code non publié). Reste
  l'absence d'activité commerciale (gratuit, sans publicité, particulier) : voir docs/qualification-reglementaire.md.
- **Nouvelles natives embarquées** : Skiko pour Windows (`skiko-windows-x64.dll`) et Linux (`libskiko-linux-x64.so`),
  même licence que pour macOS ; runtime Temurin 21 réduit par jlink pour chaque système (dossier `legal/` conservé).
- Ouvert : reproduire mot pour mot les fichiers NOTICE (§ 5) ; inventaire des dépendances à relancer au prochain contrôle.

## Suivi des correctifs (2026-10-07)

| Point | Statut |
|---|---|
| Licence du projet | ~~Décidée : EUPL-1.2~~ remplacée le 2026-10-11 par une licence propriétaire gratuite (voir ci-dessus). |
| Avis de tiers | **Livrés 2026-10-07** : `THIRD-PARTY-NOTICES.md` finalisé, embarqué dans l'appli (À propos → Licences). |
| Texte LGPL-2.1, source DSS, remplaçabilité | **Livrés 2026-10-07** : `licenses/LGPL-2.1.txt` (embarqué), source DSS 6.5 (tag 6.5) et procédure de remplacement d'un jar dans les avis. Ouvert : héberger une copie du source à côté du `.dmg` au moment de la distribution. |
| Icône | **Remplacée 2026-10-07** par un cachet de cire original (`desktopApp/icons/`). |
| Avertissement droits du dessin | **Corrigé 2026-10-07** (sous « Choisir un dessin… »). |
| Fichiers NOTICE (§ 5) | Ouvert : à reproduire mot pour mot avant distribution. |

## 1. Verdict

**Distribution possible, aucune licence bloquante.** Aucune dépendance GPL/AGPL embarquée dans le code applicatif.
Une seule famille copyleft compte vraiment : **EU DSS 6.5 (LGPL-2.1-or-later)**, embarqué proprement (jars séparés,
non modifiés) ; il impose des obligations précises **avant** de distribuer le `.dmg` (§ 4). Le serveur, hébergé et non
distribué, n'a d'obligation que si l'image Docker est publiée.

Ce qui manque aujourd'hui avant toute distribution :
1. Aucun avis de tiers n'est livré avec le `.dmg` (ni fichier, ni écran « Licences ») — brouillon :
   [`THIRD-PARTY-NOTICES.md`](../THIRD-PARTY-NOTICES.md).
2. Pas de texte LGPL ni d'accès au code source de DSS (les jars DSS ne contiennent aucun fichier de licence).
3. L'icône de l'appli est **l'icône par défaut de Compose** (logo d'un tiers).
4. Le projet n'a **pas de licence** (§ 7).
5. Aucun avertissement sur les droits du dessin fourni comme armoirie (§ 6.3).

## 2. Licence du projet

**Licence propriétaire gratuite** (`LicenseRef-Sceau-Freeware`) depuis le 2026-10-11 ; EUPL-1.2 du 2026-10-07 au
2026-10-11. Les options étudiées au § 7 sont conservées pour mémoire.

## 3. Dépendances embarquées

Inventaire complet (≈ 220 artefacts, nom/version/licence/URL) : [`THIRD-PARTY-NOTICES.md`](../THIRD-PARTY-NOTICES.md).
Répartition : Apache-2.0 ≈ 168 · LGPL-2.1-or-later 29 (tout DSS) · EDL-1.0/BSD-3 13 (JAXB, Jakarta) · MIT 6 ·
EPL-2.0/LGPL 2 (Logback) · BSD-2 1 · CC0/BSD-2 1 · EPL-2.0/GPL-2.0+CPE 1 · BSD-3 « nucléaire » 1.

### Premier niveau et transitives notables

| Dépendance | Version | Licence (lue dans le POM) | Où | Obligation à la distribution |
|---|---|---|---|---|
| EU DSS (`eu.europa.ec.joinup.sd-dss:*`, 29 modules dont `dss-pades-pdfbox`, `dss-token`, `dss-validation`, `specs-*`) | 6.5 | **LGPL-2.1-or-later** (POM parent `sd-dss` ; en-têtes des sources : « version 2.1 … or any later version ») | bureau + serveur | Voir § 4 : texte LGPL, code source ou offre, remplaçabilité, pas d'interdiction de rétro-ingénierie. |
| Apache PDFBox / PDFBox-IO / FontBox | 3.0.8 | Apache-2.0 | bureau + serveur | Licence + **NOTICE** (contient aussi les avis Adobe AFM/Glyph List, Unicode, TwelveMonkeys, ICC CC0). Embarque **Liberation Sans (OFL-1.1)**. |
| Bouncy Castle (`bcprov`, `bcpkix`, `bcutil` jdk18on) | 1.85 | Bouncy Castle Licence = MIT (confirmé sur bouncycastle.org) | bureau + serveur | Garder copyright + licence. |
| ZXing `core`, `javase` | 3.5.4 | Apache-2.0 | bureau | Licence (pas de NOTICE dans les jars). |
| jai-imageio-core (transitif de ZXing javase) | 1.4.0 | BSD-3-Clause + clause « nucléaire » (avertissement, pas une restriction d'usage pour Sceau) | bureau | Licence + NOTICE. |
| JAXB (`jaxb-runtime`, `jaxb-core`, `txw2`), `jakarta.xml.bind-api`, `istack-commons`, `jakarta.activation` | 3.0.x (bureau) / 4.0.x (serveur) | EDL-1.0 (= BSD-3-Clause) | bureau + serveur | Licence + NOTICE.md (Eclipse). |
| Compose Multiplatform (ui, foundation, material, material3, runtime, animation), androidx lifecycle/savedstate/navigationevent | 1.12.1 / 1.9.0 / 2.x | Apache-2.0 | bureau | Licence. |
| Skiko (+ `libskiko-macos-arm64.dylib`, qui lie **Skia**) | 0.150.1 | Apache-2.0 ; Skia BSD-3-Clause **(à valider : liste exacte des bibliothèques natives liées)** | bureau | Licence Skiko + avis de copyright Skia (BSD-3 exige leur reproduction dans la doc d'une distribution binaire). |
| Kotlin stdlib, kotlinx-coroutines, -serialization, -datetime, atomicfu | 2.4.20 / 1.11.0 / 0.7.1 / 0.28.0 | Apache-2.0 | bureau + serveur | Licence. |
| kotlinx-html, kotlin-reflect | 0.12.0 / 2.4.20 | Apache-2.0 | serveur | Licence. |
| Apache Commons Codec, IO, Lang3, Collections4, Logging (transitifs de DSS) | 1.18–1.21 / 2.22.0 / 3.20.0 / 4.6.0 / 1.4.0 | Apache-2.0 | bureau + serveur | Licence + **NOTICE**. |
| SLF4J API, jul-to-slf4j | 2.0.18 | MIT | bureau + serveur | Licence. |
| Spring Boot (starters webmvc, jdbc, flyway, actuator) / Spring Framework | 4.1.1 / 7.0.9 | Apache-2.0 | serveur | Licence + NOTICE (chaque jar). |
| Apache Tomcat Embed (core, el, websocket) | 11.0.24 | Apache-2.0 | serveur | Licence + NOTICE. |
| Jackson 3 (`tools.jackson`) / jackson-annotations | 3.1.5 / 2.21 | Apache-2.0 | serveur | Licence + NOTICE. |
| Micrometer, HikariCP, SnakeYAML, Log4j API/to-slf4j | 1.17.1 / 7.0.2 / 2.6 / 2.25.5 | Apache-2.0 | serveur | Licence (+ NOTICE Micrometer, Log4j). |
| **Logback** classic/core | 1.5.38 | **EPL-2.0 OR LGPL-2.1-only** (au choix) | serveur | Choisir EPL-2.0 ; en cas de distribution : licence + indication d'où obtenir le source. |
| Flyway core + database-postgresql | 12.4.0 | Apache-2.0 | serveur | Licence. |
| PostgreSQL JDBC | 42.7.13 | BSD-2-Clause | serveur | Copyright + licence. |
| jakarta.annotation-api | 3.0.0 | EPL-2.0 OR GPL-2.0 + Classpath Exception | serveur | Choisir EPL-2.0 ; licence + NOTICE. |
| HdrHistogram | 2.2.2 | CC0-1.0 OR BSD-2-Clause | serveur | Aucune (CC0). |
| checker-qual, jspecify, jetbrains annotations | — | MIT / Apache-2.0 | serveur (+ bureau) | Licence. |
| Runtime Java embarqué (Eclipse Temurin, jlink) | 21.0.8 | GPL-2.0 + **Classpath Exception** | bureau | La CPE couvre Sceau. Garder `runtime/Contents/Home/legal/` (**déjà présent** dans le bundle). |
| Image de base `eclipse-temurin:21-jre` (Ubuntu) | — | GPL-2.0+CPE (JRE) ; paquets Ubuntu sous GPL/LGPL/divers | serveur (Docker) | Seulement si l'image est **publiée** : sources des paquets GPL disponibles (fournies par Ubuntu, à référencer). |

Remarque : le bureau et le serveur embarquent **deux versions de JAXB** (3.0.2 vs 4.0.9) et de `commons-codec`
(1.18.0 vs 1.21.0) — sans effet sur les licences, simplement deux lignes dans l'inventaire.

## 4. Copyleft : ce que la LGPL de DSS impose

DSS est sous **LGPL-2.1-or-later** : Sceau peut choisir d'appliquer la 2.1 (moins exigeante que la 3, qui ajouterait
les « Installation Information » — pertinentes pour une appli signée/notariée). Sceau est une « œuvre qui utilise la
bibliothèque » (LGPL-2.1 § 5-6) : sa propre licence reste libre, à condition de respecter ce qui suit.

### (a) Le `.dmg` Compose Desktop — vérifié dans `Sceau.app`
- **Constaté** : les 29 jars DSS sont des fichiers séparés dans `Sceau.app/Contents/app/` (noms suffixés d'un
  hash par Compose, contenu non modifié), chargés via `Contents/app/Sceau.cfg` (104 lignes `app.classpath`). C'est le
  « mécanisme de bibliothèque partagée » de la LGPL-2.1 § 6(b) : **conforme sur le principe**.
- **Constaté** : aucun texte LGPL, aucun avis de tiers, aucun lien vers le source dans le bundle ou l'appli.
- **À faire avant distribution** :
  1. Livrer le texte de la **LGPL-2.1** et un avis visible « Sceau utilise EU DSS (© Commission européenne), sous
     LGPL-2.1-or-later » (fichier dans le `.dmg` / `Contents/Resources` et écran « À propos → Licences »).
  2. **Code source de DSS 6.5** : le plus sûr est d'héberger les jars `-sources` (Maven Central) ou l'archive du tag
     6.5 **au même endroit que le `.dmg`** (ex. assets de la release GitHub) — la LGPL-2.1 § 6(d) demande un accès
     « équivalent depuis le même endroit » ; un simple lien vers l'amont est toléré en pratique mais moins solide.
     À défaut : offre écrite valable 3 ans (§ 6(c)).
  3. **Remplaçabilité** : documenter comment substituer un jar DSS modifié : remplacer le fichier dans
     `Contents/app/` en gardant son nom (ou corriger `Sceau.cfg`), puis re-signer en ad hoc
     (`codesign --force --deep -s - Sceau.app`), car le bundle est signé (signature *adhoc* constatée) et la
     modification casse le sceau. Avec une future signature Developer ID + notarisation, garder cette procédure.
  4. **Licence/EULA de Sceau** : ne doit **pas interdire** la modification pour usage propre ni la
     rétro-ingénierie nécessaire au débogage de ces modifications (LGPL-2.1 § 6). À vérifier quel que soit le choix du § 7.
  5. Ne jamais fusionner DSS dans un « fat jar » obfusqué/minifié (ProGuard) sans réexaminer ces points.

### (b) L'image Docker du serveur — jar Spring Boot
- **Constaté** : `server.jar` contient 108 jars **séparés et intacts** dans `BOOT-INF/lib/` (DSS, Logback compris) :
  pas de fusion, remplaçabilité possible (repackager le jar).
- **Hébergement sur Render sans publier l'image = pas de distribution** : la LGPL (≠ AGPL) et l'EPL n'imposent rien
  pour un service en ligne. Les avis de tiers restent une bonne pratique (page « Licences » du site).
- **Si l'image est publiée** (Docker Hub, GHCR public) : mêmes obligations qu'au (a) pour DSS (texte, source,
  remplaçabilité), Logback sous EPL-2.0 (indiquer où obtenir le source), avis NOTICE Apache de Spring/Tomcat/Jackson…
  (déjà dans les jars, à agréger dans `/app/THIRD-PARTY-NOTICES`), et pour la couche Ubuntu/Temurin référencer les
  sources des paquets GPL.

### (c) Publication du code source de Sceau
- Aucune dépendance n'impose une licence à Sceau ; le dépôt ne contient pas de code tiers recopié (dépendances
  téléchargées par Gradle). Publier le dépôt n'ajoute pas d'obligation, mais **sans fichier LICENSE personne n'a le
  droit de réutiliser le code** (§ 7).
- Éviter GPL-2.0-only pour Sceau : incompatible avec les bibliothèques Apache-2.0.
- Vérifier avant publication que `.env`, certificats de démonstration et jetons ne sont pas versionnés
  (renvoi `docs/securite.md`).

## 5. Fichiers NOTICE (Apache-2.0 § 4(d))

- Jars avec NOTICE dans le `.dmg` : PDFBox, PDFBox-IO, FontBox, Commons Codec/Collections4/IO/Lang3/Logging,
  jai-imageio, JAXB/Jakarta/istack (NOTICE.md). Dans `server.jar` en plus : Spring (21 jars), Tomcat (3),
  Jackson (3), Micrometer (4), Log4j (2), Jakarta Annotation, Angus.
- **État** : les NOTICE ne sont présents **qu'à l'intérieur des jars** (`META-INF/`). Redistribuer un jar intact les
  transporte, mais la lecture prudente de l'Apache-2.0 demande un avis **lisible** livré avec l'œuvre : à agréger dans
  `THIRD-PARTY-NOTICES` (copié dans le `.dmg`) et/ou un écran « Licences ».
- Kotlin, Compose, Skiko, ZXing : pas de NOTICE dans leurs jars ; licence Apache-2.0 à fournir quand même.

## 6. Contenus qui ne sont pas du code

### 6.1 Polices
| Usage | Constat | Risque |
|---|---|---|
| Texte du tampon (PNG) : `Font(Font.SANS_SERIF, …)` dans `StampImage.kt` | Police logique Java → police **système** macOS, **rasterisée** dans l'image ; rien n'est embarqué ni redistribué. | Faible : la licence macOS permet d'afficher/imprimer avec les polices système ; un rendu raster n'est pas une redistribution. Inconvénient : rendu différent sur les futures versions Windows/Linux. Option : embarquer une police **OFL** (ex. Liberation Sans, déjà présente dans le jar PDFBox, ou Inter/Noto) → rendu identique partout, licence claire (OFL à citer). |
| Page d'annexe PDF : `Standard14Fonts` Helvetica / Helvetica-Bold (`PdfFiles.kt`) | Police **non embarquée** : le PDF ne contient que le nom ; PDFBox utilise les métriques AFM d'Adobe (licence permissive, dans le LICENSE de PDFBox). Le lecteur PDF substitue sa propre police. | Nul côté licence. « Helvetica » est une marque (Monotype), utilisée ici comme nom technique PDF. Si un jour PDF/A est visé, il faudra **embarquer** une police dont la licence l'autorise (OFL). |
| Site de vérification : `system-ui, -apple-system, "Segoe UI", sans-serif` | Aucune police web servie ni chargée d'un tiers. | Nul (et rien envoyé à Google Fonts : bon pour le RGPD). |

### 6.2 Images, icônes, logos
- **Icône `Sceau.icns` = icône par défaut de Compose Desktop** (empreinte MD5 identique à
  `default-compose-desktop-icon-mac.icns` du plugin `compose-gradle-plugin` 1.12.1, Apache-2.0). Le fichier est
  réutilisable, mais il représente le **logo Compose Multiplatform** (marque d'un tiers) : à remplacer par une icône
  propre (`nativeDistributions.macOS.iconFile`) avant distribution, pour ne pas suggérer un produit JetBrains.
- Aucune autre image, logo ou police dans les sources (`desktopApp/src`, `server/src/main/resources/static` ne contient
  que `style.css`).

### 6.3 Armoiries fournies par l'utilisateur
Sceau fond un dessin choisi par l'utilisateur dans le QR du cachet ; le dessin finit dans les PDF que **l'utilisateur**
diffuse. Constat : le serveur ne publie **pas** le dessin (seuls nom, mention, type de réserve, date — README).
Risques :
- **Droit d'auteur sur le dessin** : le blasonnement (la description héraldique) n'est pas protégé, mais **chaque
  dessin** d'armoirie l'est s'il est original (art. XI.165 CDE en Belgique ; jurisprudence CJUE *Infopaq*). Une
  armoirie trouvée en ligne ou dessinée par un héraldiste appartient à son auteur.
- **Emblèmes officiels** : armoiries, drapeaux et emblèmes d'États et d'organisations internationales (UE, ONU…)
  sont protégés par la **Convention de Paris, art. 6ter** (interdiction d'enregistrement et d'usage comme marque ou
  élément de marque sans autorisation) ; des règles nationales protègent en outre les armes du Royaume, des
  Régions, provinces et communes **(à valider : textes belges applicables)**. Sur un document signé, un « sceau »
  reprenant des armes publiques pourrait faire croire à un acte officiel (risque d'usurpation de signes officiels /
  tromperie) **(à valider)**.
- **Armoiries de familles** (y compris nobiliaires) : usurpation possible ; le droit aux armoiries est protégé comme
  un accessoire du nom par la jurisprudence belge et française **(à valider)**.
- **Recommandations** : texte à côté de « Choisir un dessin… » : « Utilisez un dessin dont vous détenez les droits.
  N'utilisez pas d'armoiries, drapeaux ou emblèmes officiels (État, Région, commune, UE, organisations
  internationales) ni les armoiries d'une autre famille. » ; ne jamais livrer de catalogue d'armoiries ; ne rien
  publier à la place de l'utilisateur (déjà le cas).

### 6.4 Terme « eID » et références à l'État belge
- Usage actuel **descriptif** (« Carte eID belge », « Logiciel eID … eid.belgium.be », description du bundle) : c'est
  un usage nominatif admissible pour désigner la carte compatible.
- À éviter : le logo eID, les armoiries/le drapeau belge, le logo BOSA/« .be » officiel, un nom ou un visuel qui
  suggère une appli officielle. Statut de marque de « eID » **non vérifié** (registres BOIP/EUIPO à consulter avant
  distribution commerciale).
- Recommandé : une phrase dans « À propos » et sur le site : « Sceau est un logiciel indépendant ; il n'est ni édité,
  ni approuvé par l'État belge ou BOSA. » (renvoi `docs/transparence.md`).

### 6.5 Futur modèle d'IA de génération d'armoiries (vérifié en ligne le 2026-10-07)
| Option | Licence | Conséquences |
|---|---|---|
| Stable Diffusion 1.x (et SDXL, licence « ++ » de la même famille) embarqué | **CreativeML OpenRAIL-M** | Usage commercial permis, sans redevance ; le concédant ne revendique **aucun droit sur les images** (§ 6). Mais les **restrictions d'usage (Annexe A)** doivent être reprises **comme clause opposable** dans la licence/les conditions de Sceau, et une **copie de la licence** remise aux utilisateurs (§ 5). |
| Stable Diffusion 3.x / 3.5 | Stability AI Community License | Gratuit pour un usage commercial **sous 1 M USD de revenu annuel**, au-delà licence Entreprise (source : stability.ai/license) ; autres obligations (attribution) **à vérifier** sur le texte. |
| FLUX.1 [schnell] | Apache-2.0 | Le plus simple : licence + NOTICE. |
| FLUX.1 [dev] | Non commerciale | **À exclure** si Sceau est distribué commercialement. |
| Service en ligne (API) | Conditions du fournisseur | Droits sur les sorties et restrictions selon le contrat ; envoi de données à un tiers (renvoi `docs/rgpd.md`). |

Dans tous les cas : droits d'auteur **incertains** sur une image générée sans apport créatif humain (critère
d'originalité de l'UE) ; risque qu'une sortie ressemble à une armoirie existante ou à un emblème officiel (§ 6.3) ;
marquage et mention « généré par IA » (AI Act art. 50, voir `docs/transparence.md`). Taille des poids (plusieurs Go)
à prendre en compte pour le `.dmg`.

### 6.6 Code produit avec une IA
Le code de Sceau est écrit avec un assistant IA : l'auteur reste responsable de ce qu'il publie. Pas de copie
manifeste de code tiers repérée dans ce passage (non systématique : pas d'outil de détection lancé).

## 7. Options de licence pour Sceau (à décider par l'auteur)

Toutes compatibles avec l'ensemble des dépendances (Apache-2.0, LGPL-2.1-or-later, EPL-2.0, MIT, BSD, EDL).

| Option | Effet | Pour | Contre |
|---|---|---|---|
| **Apache-2.0** | Permissive, avec licence de brevets | Même licence que ~75 % des dépendances ; réutilisation facile ; NOTICE simple. | N'empêche pas un tiers d'en faire un produit fermé. |
| **EUPL-1.2** | Copyleft « faible-moyen » de l'UE, couvre aussi l'usage en réseau (SaaS), valable dans toutes les langues de l'UE | Cohérent avec un outil eIDAS utilisant DSS (Commission) ; protège contre l'appropriation, y compris du serveur ; droit belge/UE. | Moins connue hors UE ; les contributions dérivées doivent rester EUPL (ou licence compatible listée). |
| **AGPL-3.0-or-later** | Copyleft fort, y compris pour un service en ligne | Garantit que toute version hébergée du site de vérification reste ouverte. | Repousse certains réutilisateurs ; impose d'offrir le source aux utilisateurs du site. |

(MIT reste possible comme variante plus courte d'Apache-2.0, sans clause de brevets.) Garder sa propre licence
« tous droits réservés » est aussi possible juridiquement, à condition de respecter le § 4(a)4 (pas d'interdiction
de rétro-ingénierie pour DSS).

## 8. Décisions et suivi

| Date | Décision / action | Statut |
|---|---|---|
| 2026-10-07 | Inventaire initial, brouillon `THIRD-PARTY-NOTICES.md` | Fait |
| 2026-10-07 | Choix de la licence du projet : EUPL-1.2 | Fait |
| 2026-10-11 | Licence propriétaire gratuite à la place de l'EUPL ; code source DSS et LGPL publiés avec les installateurs | Fait |
| 2026-10-07 | Avis de tiers + LGPL + source DSS livrés dans l'appli ; écran « Licences » | Fait (copie du source à héberger avec le `.dmg` : ouvert) |
| 2026-10-07 | Icône Compose remplacée | Fait |
| 2026-10-07 | Avertissement droits/emblèmes à côté du choix de dessin | Fait |
| — | Outil d'inventaire automatique (rapport de licences Gradle ou SBOM CycloneDX) — non ajouté (consigne : ne pas modifier le build) | À proposer |
