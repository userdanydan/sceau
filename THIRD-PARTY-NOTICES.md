# Avis de tiers (THIRD-PARTY NOTICES)

> Version du 2026-10-07, livrée avec l'application (écran « À propos » → « Licences »). Inventaire tiré de
> `./gradlew :desktopApp:dependencies --configuration jvmRuntimeClasspath` et
> `./gradlew :server:dependencies --configuration runtimeClasspath` ; licences lues dans les POM réels.
> Analyse et obligations : [`docs/licences.md`](docs/licences.md). Les textes complets des licences Apache-2.0,
> EPL-2.0, BSD, MIT, OFL-1.1 et GPL-2.0 + Classpath Exception sont ceux publiés aux adresses indiquées dans les
> tableaux ; le texte de la **LGPL-2.1** est livré ici même (`licenses/LGPL-2.1.txt`), les fichiers NOTICE sont
> dans les jars concernés (`META-INF/NOTICE*`, section 3).

Sceau © 2026 Daniel Dan, logiciel gratuit, tous droits réservés (licence `LicenseRef-Sceau-Freeware`, fichier
`LICENSE`, depuis le 2026-10-11 ; auparavant EUPL-1.2). Ce produit contient les composants tiers suivants, chacun sous
sa propre licence, que la licence de Sceau ne restreint pas.

**Remplacer EU DSS (LGPL-2.1, section 6).** Les bibliothèques de Sceau sont des fichiers `.jar` séparés, que vous
pouvez remplacer par une version modifiée de DSS compatible : macOS `Sceau.app/Contents/app/`, Windows
`%LOCALAPPDATA%\Sceau\app\` (installation pour l'utilisateur), Linux `/opt/sceau/lib/app/`. Le code source de la
version de DSS livrée et le texte de la LGPL-2.1 sont téléchargeables sur https://sceau-dan.duckdns.org/telecharger.

## 1. Composants hors Maven

| Composant | Version | Licence | Livré dans | Source / licence |
|---|---|---|---|---|
| Eclipse Temurin (OpenJDK), runtime réduit par jlink | 21.0.8 | GPL-2.0-only WITH Classpath-exception-2.0 (+ composants listés dans `runtime/Contents/Home/legal/`) | bureau (`Sceau.app/Contents/runtime`) ; serveur (image `eclipse-temurin:21-jre`) | <https://adoptium.net/> · <https://openjdk.org/legal/gplv2+ce.html> |
| Skia (lié dans la bibliothèque native Skiko : `libskiko-macos-arm64.dylib`, `skiko-windows-x64.dll`, `libskiko-linux-x64.so`) | via Skiko 0.150.1 | BSD-3-Clause (à confirmer : autres bibliothèques natives liées) | bureau | <https://skia.org/> · <https://github.com/JetBrains/skiko> |
| Adobe Font Metrics (AFM) des 14 polices standard PDF (dans `pdfbox.jar`) | via PDFBox 3.0.8 | Licence Adobe AFM (permissive, conserver l'avis) | bureau + serveur | voir `META-INF/LICENSE` de `pdfbox-3.0.8.jar` |
| Liberation Sans Regular (`LiberationSans-Regular.ttf`, dans `pdfbox.jar`) | via PDFBox 3.0.8 | OFL-1.1 | bureau + serveur | <https://github.com/liberationfonts/liberation-fonts> |
| Adobe Glyph List, Zapf Dingbats Glyph List, CMaps Adobe (dans `pdfbox.jar`/`fontbox.jar`) | via PDFBox 3.0.8 | BSD-3-Clause (Adobe) | bureau + serveur | voir `META-INF/LICENSE` de PDFBox |
| Données Unicode (BidiMirroring, Scripts) | via PDFBox/FontBox 3.0.8 | Unicode-DFS | bureau + serveur | <https://www.unicode.org/license.txt> |
| Profil ICC CGATS001Compat-v2-micro | via PDFBox 3.0.8 | CC0-1.0 | bureau + serveur | <https://github.com/saucecontrol/Compact-ICC-Profiles> |
| ~~Icône par défaut de Compose Desktop~~ | compose-gradle-plugin 1.12.1 | Remplacée le 2026-10-07 par l'icône propre de Sceau (`desktopApp/icons/sceau.icns`, dessin original, sans emblème officiel) | bureau | — |

## 2. Bibliothèques Java/Kotlin (Maven)

« bureau » = jars dans `Sceau.app/Contents/app/` ; « serveur » = jars dans `server.jar` (`BOOT-INF/lib/`).
Quelques lignes sont des modules de métadonnées Kotlin Multiplatform (sans jar propre) : gardées par simplicité.
`spring-boot-jarmode-tools` (Apache-2.0) est ajouté par `bootJar` en plus de cette liste.

| Artefact | Version | Licence (SPDX) | Livré dans | Licence |
|---|---|---|---|---|
| `androidx.annotation:annotation-jvm` | 1.9.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.annotation:annotation` | 1.9.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.arch.core:core-common` | 2.2.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.collection:collection-jvm` | 1.5.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.collection:collection` | 1.5.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.compose.runtime:runtime-annotation-jvm` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.compose.runtime:runtime-annotation` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.compose.runtime:runtime-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.compose.runtime:runtime-retain-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.compose.runtime:runtime-retain` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.compose.runtime:runtime-saveable-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.compose.runtime:runtime-saveable` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.compose.runtime:runtime` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.lifecycle:lifecycle-common-jvm` | 2.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.lifecycle:lifecycle-common` | 2.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.lifecycle:lifecycle-runtime-compose-desktop` | 2.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.lifecycle:lifecycle-runtime-compose` | 2.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.lifecycle:lifecycle-runtime-desktop` | 2.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.lifecycle:lifecycle-runtime` | 2.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.lifecycle:lifecycle-viewmodel-compose-desktop` | 2.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.lifecycle:lifecycle-viewmodel-compose` | 2.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.lifecycle:lifecycle-viewmodel-desktop` | 2.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.lifecycle:lifecycle-viewmodel-savedstate-desktop` | 2.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.lifecycle:lifecycle-viewmodel-savedstate` | 2.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.lifecycle:lifecycle-viewmodel` | 2.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.navigationevent:navigationevent-compose-desktop` | 1.1.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.navigationevent:navigationevent-compose` | 1.1.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.navigationevent:navigationevent-desktop` | 1.1.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.navigationevent:navigationevent` | 1.1.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.savedstate:savedstate-compose-desktop` | 1.4.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.savedstate:savedstate-compose` | 1.4.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.savedstate:savedstate-desktop` | 1.4.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `androidx.savedstate:savedstate` | 1.4.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `ch.qos.logback:logback-classic` | 1.5.38 | EPL-2.0 OR LGPL-2.1-only | serveur | <https://logback.qos.ch/license.html> |
| `ch.qos.logback:logback-core` | 1.5.38 | EPL-2.0 OR LGPL-2.1-only | serveur | <https://logback.qos.ch/license.html> |
| `com.fasterxml.jackson.core:jackson-annotations` | 2.21 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `com.github.jai-imageio:jai-imageio-core` | 1.4.0 | BSD-3-Clause (avec clause nucléaire) | bureau | <https://github.com/jai-imageio/jai-imageio-core/blob/master/LICENSE.txt> |
| `com.google.zxing:core` | 3.5.4 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `com.google.zxing:javase` | 3.5.4 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `com.sun.activation:jakarta.activation` | 2.0.1 | BSD-3-Clause (EDL-1.0) | bureau | <https://www.eclipse.org/org/documents/edl-v10.php> |
| `com.sun.istack:istack-commons-runtime` | 4.0.1 | BSD-3-Clause (EDL-1.0) | bureau | <https://www.eclipse.org/org/documents/edl-v10.php> |
| `com.sun.istack:istack-commons-runtime` | 4.1.2 | BSD-3-Clause (EDL-1.0) | serveur | <https://www.eclipse.org/org/documents/edl-v10.php> |
| `com.zaxxer:HikariCP` | 7.0.2 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `commons-codec:commons-codec` | 1.18.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `commons-codec:commons-codec` | 1.21.0 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `commons-io:commons-io` | 2.22.0 | Apache-2.0 | bureau+serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `commons-logging:commons-logging` | 1.4.0 | Apache-2.0 | bureau+serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `eu.europa.ec.joinup.sd-dss:dss-alert` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-cades` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-cms-object` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-cms` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-crl-parser-x509crl` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-crl-parser` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-detailed-report-jaxb` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-diagnostic-jaxb` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-document` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-enumerations` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-i18n` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-jaxb-common` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-jaxb-parsers` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-model` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-pades-pdfbox` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-pades` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-policy-jaxb` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-simple-certificate-report-jaxb` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-simple-report-jaxb` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-spi` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-token` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-utils-apache-commons` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-utils` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-validation` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:dss-xml-common` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:specs-trusted-list-v211` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:specs-validation-report` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:specs-xades` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `eu.europa.ec.joinup.sd-dss:specs-xmldsig` | 6.5 | LGPL-2.1-or-later | bureau+serveur | <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html> |
| `io.micrometer:micrometer-commons` | 1.17.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `io.micrometer:micrometer-core` | 1.17.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `io.micrometer:micrometer-jakarta9` | 1.17.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `io.micrometer:micrometer-observation` | 1.17.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `jakarta.activation:jakarta.activation-api` | 2.1.4 | BSD-3-Clause (EDL-1.0) | serveur | <https://www.eclipse.org/org/documents/edl-v10.php> |
| `jakarta.annotation:jakarta.annotation-api` | 3.0.0 | EPL-2.0 OR GPL-2.0-with-classpath-exception | serveur | <https://www.eclipse.org/legal/epl-2.0> |
| `jakarta.xml.bind:jakarta.xml.bind-api` | 3.0.1 | BSD-3-Clause (EDL-1.0) | bureau | <https://www.eclipse.org/org/documents/edl-v10.php> |
| `jakarta.xml.bind:jakarta.xml.bind-api` | 4.0.5 | BSD-3-Clause (EDL-1.0) | serveur | <https://www.eclipse.org/org/documents/edl-v10.php> |
| `org.apache.commons:commons-collections4` | 4.6.0 | Apache-2.0 | bureau+serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.apache.commons:commons-lang3` | 3.20.0 | Apache-2.0 | bureau+serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.apache.logging.log4j:log4j-api` | 2.25.5 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.apache.logging.log4j:log4j-to-slf4j` | 2.25.5 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.apache.pdfbox:fontbox` | 3.0.8 | Apache-2.0 | bureau+serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.apache.pdfbox:pdfbox-io` | 3.0.8 | Apache-2.0 | bureau+serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.apache.pdfbox:pdfbox` | 3.0.8 | Apache-2.0 | bureau+serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.apache.tomcat.embed:tomcat-embed-core` | 11.0.24 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.apache.tomcat.embed:tomcat-embed-el` | 11.0.24 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.apache.tomcat.embed:tomcat-embed-websocket` | 11.0.24 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.bouncycastle:bcpkix-jdk18on` | 1.85 | MIT (Bouncy Castle Licence) | bureau+serveur | <https://www.bouncycastle.org/about/license/> |
| `org.bouncycastle:bcprov-jdk18on` | 1.85 | MIT (Bouncy Castle Licence) | bureau+serveur | <https://www.bouncycastle.org/about/license/> |
| `org.bouncycastle:bcutil-jdk18on` | 1.85 | MIT (Bouncy Castle Licence) | bureau+serveur | <https://www.bouncycastle.org/about/license/> |
| `org.checkerframework:checker-qual` | 3.55.1 | MIT | serveur | <https://opensource.org/license/mit> |
| `org.eclipse.angus:angus-activation` | 2.0.3 | BSD-3-Clause (EDL-1.0) | serveur | <https://www.eclipse.org/org/documents/edl-v10.php> |
| `org.flywaydb:flyway-core` | 12.4.0 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.flywaydb:flyway-database-postgresql` | 12.4.0 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.glassfish.jaxb:jaxb-core` | 3.0.2 | BSD-3-Clause (EDL-1.0) | bureau | <https://www.eclipse.org/org/documents/edl-v10.php> |
| `org.glassfish.jaxb:jaxb-core` | 4.0.9 | BSD-3-Clause (EDL-1.0) | serveur | <https://www.eclipse.org/org/documents/edl-v10.php> |
| `org.glassfish.jaxb:jaxb-runtime` | 3.0.2 | BSD-3-Clause (EDL-1.0) | bureau | <https://www.eclipse.org/org/documents/edl-v10.php> |
| `org.glassfish.jaxb:jaxb-runtime` | 4.0.9 | BSD-3-Clause (EDL-1.0) | serveur | <https://www.eclipse.org/org/documents/edl-v10.php> |
| `org.glassfish.jaxb:txw2` | 3.0.2 | BSD-3-Clause (EDL-1.0) | bureau | <https://www.eclipse.org/org/documents/edl-v10.php> |
| `org.glassfish.jaxb:txw2` | 4.0.9 | BSD-3-Clause (EDL-1.0) | serveur | <https://www.eclipse.org/org/documents/edl-v10.php> |
| `org.hdrhistogram:HdrHistogram` | 2.2.2 | CC0-1.0 OR BSD-2-Clause | serveur | <https://github.com/HdrHistogram/HdrHistogram/blob/master/LICENSE.txt> |
| `org.jcommander:jcommander` | 1.85 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains:annotations` | 13.0 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains:annotations` | 23.0.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.androidx.lifecycle:lifecycle-common` | 2.9.6 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose-desktop` | 2.9.6 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose` | 2.9.6 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.androidx.lifecycle:lifecycle-runtime` | 2.9.6 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.androidx.navigationevent:navigationevent-compose-desktop` | 1.1.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.androidx.navigationevent:navigationevent-compose` | 1.1.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.androidx.savedstate:savedstate-compose-desktop` | 1.3.6 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.androidx.savedstate:savedstate-compose` | 1.3.6 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.androidx.savedstate:savedstate` | 1.3.6 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.animation:animation-core-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.animation:animation-core` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.animation:animation-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.animation:animation` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.annotation-internal:annotation` | 1.9.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.collection-internal:collection` | 1.9.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.desktop:desktop-jvm-macos-arm64` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.desktop:desktop-jvm` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.desktop:desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.foundation:foundation-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.foundation:foundation-layout-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.foundation:foundation-layout` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.foundation:foundation` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.material:material-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.material:material-ripple-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.material:material-ripple` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.material:material` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.material3:material3-desktop` | 1.9.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.material3:material3` | 1.9.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.runtime:runtime-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.runtime:runtime-saveable-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.runtime:runtime-saveable` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.runtime:runtime` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-backhandler-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-backhandler` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-geometry-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-geometry` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-graphics-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-graphics` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-text-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-text` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-tooling-preview-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-tooling-preview` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-unit-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-unit` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-util-desktop` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui-util` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.compose.ui:ui` | 1.12.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.kotlin:kotlin-reflect` | 2.4.20 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.kotlin:kotlin-stdlib` | 2.4.20 | Apache-2.0 | bureau+serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.kotlinx:atomicfu-jvm` | 0.28.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.kotlinx:atomicfu` | 0.28.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm` | 1.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core` | 1.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.kotlinx:kotlinx-coroutines-swing` | 1.11.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.kotlinx:kotlinx-datetime-jvm` | 0.7.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.kotlinx:kotlinx-datetime` | 0.7.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.kotlinx:kotlinx-html-jvm` | 0.12.0 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.kotlinx:kotlinx-serialization-core-jvm` | 1.11.0 | Apache-2.0 | bureau+serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.kotlinx:kotlinx-serialization-core` | 1.11.0 | Apache-2.0 | bureau+serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.kotlinx:kotlinx-serialization-json-jvm` | 1.11.0 | Apache-2.0 | bureau+serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.kotlinx:kotlinx-serialization-json` | 1.11.0 | Apache-2.0 | bureau+serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.runtime:jbr-api` | 1.9.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.skiko:skiko-awt-runtime-macos-arm64` | 0.150.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.skiko:skiko-awt` | 0.150.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jetbrains.skiko:skiko` | 0.150.1 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jspecify:jspecify` | 1.0.0 | Apache-2.0 | bureau | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.jspecify:jspecify` | 1.0.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.postgresql:postgresql` | 42.7.13 | BSD-2-Clause | serveur | <https://jdbc.postgresql.org/license/> |
| `org.slf4j:jul-to-slf4j` | 2.0.18 | MIT | serveur | <https://opensource.org/license/mit> |
| `org.slf4j:slf4j-api` | 2.0.18 | MIT | bureau+serveur | <https://opensource.org/license/mit> |
| `org.springframework:spring-aop` | 7.0.9 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework:spring-beans` | 7.0.9 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework:spring-context` | 7.0.9 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework:spring-core` | 7.0.9 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework:spring-expression` | 7.0.9 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework:spring-jdbc` | 7.0.9 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework:spring-tx` | 7.0.9 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework:spring-web` | 7.0.9 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework:spring-webmvc` | 7.0.9 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-actuator-autoconfigure` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-actuator` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-autoconfigure` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-flyway` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-health` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-http-converter` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-jackson` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-jdbc` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-micrometer-metrics` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-micrometer-observation` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-persistence` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-servlet` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-sql` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-starter-actuator` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-starter-flyway` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-starter-jackson` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-starter-jdbc` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-starter-logging` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-starter-micrometer-metrics` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-starter-tomcat-runtime` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-starter-tomcat` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-starter-webmvc` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-starter` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-tomcat` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-transaction` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-web-server` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot-webmvc` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.springframework.boot:spring-boot` | 4.1.1 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `org.yaml:snakeyaml` | 2.6 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `tools.jackson.core:jackson-core` | 3.1.5 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |
| `tools.jackson.core:jackson-databind` | 3.1.5 | Apache-2.0 | serveur | <https://www.apache.org/licenses/LICENSE-2.0> |

## 3. Fichiers NOTICE à reproduire (Apache-2.0 § 4(d) et assimilés)

Contenu à copier mot pour mot depuis le `META-INF/NOTICE*` du jar indiqué :

- **Bureau et serveur** : Apache PDFBox, PDFBox-IO, FontBox 3.0.8 ; Apache Commons Codec, Collections4, IO,
  Lang3, Logging ; Jakarta XML Binding API, JAXB Runtime/Core, TXW2, istack-commons, Jakarta Activation (NOTICE.md,
  Eclipse Foundation).
- **Bureau seulement** : jai-imageio-core 1.4.0.
- **Serveur seulement** : Spring Framework 7.0.9 et Spring Boot 4.1.1 (tous les modules), Apache Tomcat Embed 11.0.24
  (core, el, websocket), Jackson 3.1.5 / jackson-annotations 2.21, Micrometer 1.17.1, Apache Log4j API /
  log4j-to-slf4j 2.25.5, Jakarta Annotation API 3.0.0, Angus Activation 2.0.3.

## 4. Code source des bibliothèques LGPL

**EU DSS 6.5** (`eu.europa.ec.joinup.sd-dss:*`, © Commission européenne, LGPL-2.1-or-later ; Sceau l'utilise
sous la LGPL-2.1, dont le texte est dans `licenses/LGPL-2.1.txt`) est utilisé **sans modification**, sous forme de
jars séparés.

- Code source correspondant : <https://github.com/esig/dss>, étiquette (tag) `6.5`. Les jars `-sources` sont aussi sur
  Maven Central : <https://repo1.maven.org/maven2/eu/europa/ec/joinup/sd-dss/>.
- **Remplacer DSS par une version modifiée** (LGPL-2.1 § 6) : les jars DSS sont des fichiers séparés dans
  `Sceau.app/Contents/app/` (noms `dss-*.jar`, suffixés d'un hash par Compose). Remplacez-en un par votre version en
  gardant exactement le même nom de fichier, puis re-signez le paquet : `codesign --force --deep -s - Sceau.app`
  (la modification casse la signature du paquet, qui est « ad hoc »). Sceau n'interdit ni cette modification pour votre
  usage, ni la rétro-ingénierie nécessaire pour la déboguer.

Logback 1.5.38 (serveur seulement) : double licence EPL-2.0 / LGPL-2.1-only ; Sceau l'utilise sous EPL-2.0.
Source : <https://github.com/qos-ch/logback> (version 1.5.38).
