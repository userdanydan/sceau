# Qualification réglementaire – Sceau

Dernière qualification : **2026-10-11** (requalification avant distribution publique) · Skill `qualification-reglementaire`
· Précédente : 2026-10-07 (scénarios personnel / public / commercial). Établie à partir du code (`core/`, `signing/`,
`stamp/`, `desktopApp/`, `server/`), de `README.md`, `CLAUDE.md`, `docs/rgpd.md`, `docs/transparence.md`,
`docs/licences.md`, et de recherches en ligne (section 7).

> **Analyse d'orientation, pas un avis juridique.** Elle dit quels textes regarder, pourquoi, et ce qu'ils demandent.
> Les points marqués ❓ ou « juriste » (section 6) méritent l'avis d'un avocat (droit du numérique) avant la mise en
> téléchargement si l'auteur veut une sécurité juridique réelle. Les textes évoluent : requalifier à chaque changement
> de la section 8.

## 1. Le projet en 5 questions (nature au 2026-10-11)

**1. Que fait-il ?**
- **Appli de bureau** (Compose Desktop, macOS / Windows / Linux) : signe un PDF en **PAdES B-B** (DSS 6.5) avec la
  **clé de non-répudiation de la carte eID belge** via le module PKCS#11 du logiciel eID officiel **installé par
  l'utilisateur** (non embarqué : `SigningKeys.MIDDLEWARE`), ou avec une clé de démonstration. Ajoute un cachet visible
  (dessin de l'utilisateur fondu dans un QR, nom tiré du certificat, mention, date, identifiant) et une annexe de réserve.
  Le numéro de registre national, présent dans le certificat, n'est jamais extrait, affiché ni stocké (`SignerName`),
  mais il voyage dans chaque PDF signé (inhérent au certificat eID).
- **Site** `https://sceau-dan.duckdns.org` (Spring Boot + Postgres, VM Oracle Cloud Francfort, Caddy + Let's Encrypt,
  domaine DuckDNS) : page de téléchargement des installateurs ; **publication ouverte** (sans compte ni jeton) d'une
  page `/V/<ID>` affichant le **nom déclaré** du signataire, la **mention** (texte libre, non borné côté serveur à ce
  jour), le type de réserve, la date, pour 1 mois à 10 ans ; **code de retrait** par sceau gardé par l'appli ;
  **jeton d'administration** de l'auteur pour retirer un sceau abusif ; `/verifier` (contrôle d'intégrité d'un PDF
  déposé, en mémoire, hors ligne). Pas de cookie, pas de JavaScript, `noindex`, limitation de débit par IP en mémoire.
- Le nom publié **n'est jamais vérifié** : le certificat n'est pas rattaché à une autorité de confiance (décision du
  2026-10-07) ; n'importe qui peut publier une page au nom de n'importe qui.

**2. Pour qui ?** Le public (toute personne qui télécharge l'appli ; tout visiteur des pages `/V/<ID>`).

**3. Gratuit ou commercial ?** Gratuit, sans publicité, sans dons structurés, sans collecte de données à des fins
commerciales ; auteur = **particulier** domicilié en Belgique, sans activité commerciale déclarée (pas de numéro BCE).

**4. Distribué comment ?** Installateurs **non signés** (Apple / Microsoft) téléchargeables sur le site ; licence
annoncée **EUPL-1.2** (`Product.LICENSE_SPDX`, `LICENSE`) ; **dépôt de code privé** (incohérence, voir § 3.9).
Bibliothèques embarquées : DSS (LGPL-2.1+), PDFBox, ZXing (Apache-2.0), BouncyCastle (MIT), runtime Java (GPL-2.0+CPE).

**5. Données et fonctions sensibles ?** Signature électronique (qualifiée si carte eID), n° de registre national dans le
certificat, **contenus fournis par des tiers** (nom + mention publiés par n'importe qui), risque d'**usurpation
d'identité**. Pas d'IA, pas de paiement, pas de santé, pas de public mineur ciblé.

## 2. Tableau des textes

Légende : ✅ s'applique · ❌ ne s'applique pas · ❓ incertain. Colonne « Si commercial » : ce qui changerait en cas de
prix, publicité, dons structurés ou activité déclarée.

| Texte | Statut | Pourquoi | Obligations | Échéance | Si commercial | Skill |
|---|---|---|---|---|---|---|
| **RGPD** (2016/679) + loi belge du 30 juillet 2018 | ✅ (site) · ❌ (appli locale, pour l'auteur) | Site public : l'auteur détermine finalités et moyens des sceaux publiés, de `/verifier` et des IP de limitation de débit → **responsable du traitement** (art. 4.7). Publication sur Internet à un nombre indéterminé de personnes : pas d'exception domestique (CJUE *Lindqvist*, C-101/01). Appli : traite localement chez l'utilisateur, l'auteur n'y a aucun accès ; fournir un logiciel ne fait pas de l'éditeur un responsable du traitement. Les noms publiés peuvent être ceux de **tiers non consentants** (usurpation). | Notice (art. 13) avec **identité** et coordonnées du responsable (aujourd'hui « Dan » + e-mail : insuffisant, § 3.5) ; base légale : exécution des conditions d'utilisation (art. 6.1.b) pour le publiant, intérêt légitime (art. 6.1.f) pour la modération et la limitation de débit ; procédure d'effacement/opposition pour un tiers dont le nom est publié (art. 17, 21) ; DPA Oracle accepté ; journaux Caddy (constats 6, 7 de `docs/rgpd.md`). | Déjà applicable. **Avant mise en ligne.** | Inchangé. | `rgpd` |
| **Loi du 8 août 1983** (Registre national), art. 8 ; **loi du 19 juillet 1991** (cartes d'identité), art. 6 | ❓ (risque faible) | L'art. 8 soumet l'**utilisation** du n° de registre national à une autorisation ou à une loi. Sceau ne l'extrait, ne l'affiche, ne l'enregistre ni ne s'en sert comme identifiant ; il est transmis par le **titulaire lui-même** dans le certificat, comme pour toute signature eID. Le serveur `/verifier` analyse en mémoire des certificats qui le contiennent (sans le lire comme tel). Lire d'autres données de la puce (identité, adresse, photo) serait une autre affaire. | Garder la règle « jamais extrait, affiché, journalisé, stocké » (`CLAUDE.md`) ; ne lire que le certificat de signature ; avertir que le PDF expose le n° aux destinataires (fait) ; ne pas filtrer/indexer par numéro. | Déjà applicable. | Inchangé ; à faire confirmer si un traitement serveur du certificat est ajouté. | `rgpd` |
| **eIDAS** (910/2014 modifié par 2024/1183) + CDE livre XII | ✅ en tant qu'**outil de création** · ❌ prestataire de services de confiance | Une signature faite avec la clé de non-répudiation (certificat **qualifié**) et la puce eID (**dispositif qualifié**, QSCD) est une **signature qualifiée** (art. 3.12) à effet équivalent à la manuscrite (art. 25.2) ; l'application de création n'a pas à être certifiée (la certification vise le QSCD, art. 29-30). Sceau ne délivre ni certificat, ni horodatage, ni validation qualifiée ; `/verifier` est un contrôle d'intégrité, gratuit, non présenté comme une validation → pas un « service de confiance » (art. 3.16 : service *normalement fourni contre rémunération*). Le logiciel eID officiel est installé par l'utilisateur (non redistribué). | Ne jamais **garantir** la qualité de signature : « utilise la clé de signature qualifiée de votre carte » ; dire les limites (B-B sans horodatage, date de l'ordinateur, pas de validation du certificat, chemin carte testé ou non) ; ne pas utiliser le **label de confiance UE** (art. 23), ni « qualifié », « certifié », « eIDAS » comme qualité du service ; dire « non affilié à l'État belge / SPF BOSA » (fait). | En vigueur (2024/1183 depuis le 20 mai 2024). | Validation/horodatage offerts au public → statut de prestataire non qualifié (art. 24, 19a) et NIS2 : juriste. | `transparence-utilisateur` |
| **Digital Services Act** (2022/2065) | ❓ → **appliquer volontairement** | La publication ouverte = **stockage d'informations fournies par des tiers** = service d'**hébergement** (art. 3.g.iii). Mais le DSA ne vise que les « services de la société de l'information », c.-à-d. *normalement fournis contre rémunération* (art. 3.a renvoyant à la directive 2015/1535, art. 1.1.b). Un service gratuit, sans publicité, sans contrepartie, exploité par un particulier hors activité économique en sort **probablement** ; la rémunération peut toutefois être indirecte (jurisprudence CJUE) et la notion est interprétée largement. Pas une « plateforme en ligne » au sens fort (pas de diffusion au public organisée : `noindex`, pas de liste ni de recherche) ; même si c'en était une, la section 3 ne s'applique pas aux micro/petites entreprises (art. 19). | Si applicable (et de toute façon recommandé, coût faible) : **point de contact** électronique pour les autorités (art. 11) et pour les utilisateurs (art. 12) ; **conditions d'utilisation** avec règles de modération (art. 14) ; **mécanisme de notification** électronique (art. 16 : motifs, URL exacte, identité et e-mail du notifiant sauf infractions pédopornographiques, déclaration de bonne foi ; accusé de réception ; décision diligente) ; **exposé des motifs** du retrait au publiant (art. 17, seulement si ses coordonnées sont connues : ici le publiant est anonyme, donc en pratique non applicable, mais garder une trace motivée) ; signaler aux autorités une menace pour la vie ou la sécurité (art. 18). Rapport de transparence (art. 15) : micro-entreprises exemptées (art. 15.2). Hors DSA : sans connaissance effective d'un contenu illicite, pas de responsabilité ; après notification, retirer promptement (art. 6). | Applicable depuis le **17 février 2024**. Coordinateur belge : IBPT. | ✅ pleinement. | `transparence-utilisateur`, `securite-owasp` |
| **Cyber Resilience Act** (2024/2847) | ❌ (sous conditions) | Vise les produits « mis à disposition sur le marché » = fournis **dans le cadre d'une activité commerciale**, à titre gratuit ou onéreux (art. 3.22, considérants 15-19). Un particulier qui distribue gratuitement, sans monétisation (prix, services payants liés, publicité, données personnelles exploitées hors sécurité) n'est **pas un fabricant au sens du CRA** ; accepter des dons sans but lucratif ne rend pas l'activité commerciale (considérant 15). La position est **plus solide si le code source est publié** (logiciel libre au sens des considérants 18-19) ; pour un binaire gratuit mais fermé, l'exclusion repose seulement sur l'absence d'activité commerciale. | Aucune obligation légale. Bonnes pratiques (et preuve de diligence) : politique de signalement des vulnérabilités (`security.txt`, adresse), mises à jour de sécurité annoncées, SBOM, empreintes SHA-256 des installateurs. | Signalement ENISA (art. 14) depuis le **11 sept. 2026** ; reste le **11 déc. 2027**. | ✅ : marquage CE, SBOM, gestion des vulnérabilités, signalement 24 h/72 h. Le serveur serait une « solution de traitement de données à distance ». | `securite-owasp` |
| **Responsabilité du fait des produits** : directive 2024/2853 ; en vigueur aujourd'hui : loi belge du 25 février 1991 | ❌ (sous conditions) | Nouvelle directive : le logiciel est un produit, mais la responsabilité vise le « fabricant » qui **met sur le marché** (fourniture dans le cadre d'une activité commerciale) ; et elle **exclut le logiciel libre développé ou fourni en dehors d'une activité commerciale** (art. 2.2, considérant 14). Loi de 1991 (transposant la directive 85/374) : exonération si le produit n'a été ni fabriqué ni distribué dans un but économique ou dans le cadre de l'activité professionnelle (art. 8). Reste la **responsabilité pour faute** de droit commun (Code civil, livre 6, art. 6.5 s., en vigueur depuis le 1er janvier 2025), qu'aucune de ces exclusions n'écarte. | Diligence raisonnable (tests, avertissements, mises à jour, retrait d'une version défectueuse) ; clause de non-garantie (§ 3.6). | Transposition au plus tard le **9 déc. 2026**, applicable aux produits mis sur le marché après cette date ; Belgique : avant-projet approuvé le 18 juillet 2026, loi non encore adoptée (recherche du 2026-10-11). | ✅ responsabilité sans faute, non excluable par contrat. | `transparence-utilisateur`, `testing-strategy` |
| **Droit des contrats** (Code civil livre 5, art. 5.89 ; livre 6) | ✅ | Les conditions d'utilisation et la licence sont des **contrats à titre gratuit**. L'art. 5.89 §1 admet une clause d'exonération (y compris de la **faute lourde**, mais de façon **expresse**), en matière contractuelle **et extracontractuelle**, sauf : **faute intentionnelle** ; faute causant une **atteinte à la vie ou à l'intégrité physique** ; clause qui **vide le contrat de sa substance** (réputées non écrites). | Clause expresse, lisible, acceptée avant usage (§ 3.6). | Livre 5 en vigueur depuis le 1er janvier 2023 ; livre 6 depuis le 1er janvier 2025. | Inchangé, plus CDE livre VI. | `transparence-utilisateur` |
| **CDE livre VI** (pratiques du marché, clauses abusives art. VI.82-84) ; contenus numériques (Code civil, art. 1701/1 s., directive 2019/770) | ❌ | Ne s'appliquent qu'entre une **entreprise** (CDE art. I.1, 1° : personne qui poursuit de manière durable un but économique) et un consommateur. Un particulier sans but économique n'est pas une entreprise. | Aucune ; s'inspirer de la liste noire (art. VI.83) pour rester raisonnable. | — | ✅ : clauses noires (exclusion de responsabilité pour décès/dommage corporel, etc.), information précontractuelle, garantie de conformité. | — |
| **CDE livre XII** (art. XII.6 : informations à fournir par le prestataire d'un service de la société de l'information) | ❓ (probablement ❌) | Même critère de rémunération que le DSA. Si applicable : nom, **adresse géographique**, e-mail, n° BCE le cas échéant. | Recommandé quand même : identité de l'éditeur et contact (RGPD art. 13 l'exige de toute façon pour le responsable du traitement). | Applicable. | ✅ avec n° BCE. | `transparence-utilisateur` |
| **European Accessibility Act** (2019/882) + transposition belge | ❌ | Liste fermée de produits (ordinateurs, systèmes d'exploitation, terminaux…) et de services (commerce électronique, banque, communications, livres numériques, transport…) fournis aux consommateurs par des **opérateurs économiques**. Une appli de signature gratuite et un site de vérification ne sont pas listés ; pas d'opérateur économique. | Aucune ; WCAG 2.2 AA = bonne pratique (`docs/accessibilite.md`). | Applicable depuis le 28 juin 2025. | ❓ site de vente (micro-entreprises de services exemptées). | `accessibilite` |
| **NIS2** (2022/2555) + loi belge du 26 avril 2024 | ❌ | Ni entité d'un secteur listé ni prestataire de services de confiance. | — | — | ❓ si prestataire de confiance. | `securite-owasp` |
| **ePrivacy** (2002/58) + loi du 13 juin 2005 | ❌ | Aucun cookie ni traceur sur le site ; l'appli ne stocke que ses préférences, à la demande de l'utilisateur (strictement nécessaire). | Requalifier si analytics, captcha tiers, cookie de session. | — | Inchangé. | `rgpd` |
| **AI Act** (2024/1689 modifié par 2026/1744) | ❌ | Aucune IA dans le produit. | — | Art. 50 applicable depuis le 2 août 2026 (si IA ajoutée). | — | `transparence-utilisateur` |
| **Licences** : EUPL-1.2 (Sceau), LGPL-2.1+ (DSS), Apache-2.0, MIT, GPL+CPE (runtime Java) | ✅ | Distribution de binaires = distribution au sens des licences. **EUPL art. 3** : distribuer l'exécutable oblige le concédant à fournir le **code source** (copie lisible par machine ou dépôt « facilement et librement accessible » indiqué après la mention de droit d'auteur, tant que l'œuvre est distribuée). Dépôt privé + EUPL annoncée = promesse non tenue. **LGPL-2.1 § 6** : texte, accès au source de DSS « depuis le même endroit », remplaçabilité du jar, pas d'interdiction de rétro-ingénierie. EUPL art. 7-8 contient déjà une non-garantie et une exclusion de responsabilité (sauf faute intentionnelle et dommages directs aux personnes physiques ; réserve de la responsabilité légale du fait des produits) ; art. 14-15 : droit belge, tribunaux du domicile du concédant. | Publier le source de chaque version (dépôt public ou archive `sceau-<version>-sources.zip` à côté des installateurs) **ou** renoncer à l'EUPL ; héberger le source DSS 6.5 et le texte LGPL à côté des installateurs (Windows, Linux compris) ; procédure de remplacement de jar par OS ; NOTICE Apache reproduits ; `legal/` du runtime Java dans chaque paquet. | **Avant la mise en téléchargement.** | Inchangé. | `propriete-intellectuelle-licences` |
| **Marques, noms, emblèmes** (Convention Benelux PI, Convention de Paris art. 6ter ; Code pénal art. 231) | ❓ (risque faible) | « Sceau » est un mot courant, descriptif pour une appli de signature ; l'atteinte à une marque suppose un usage « dans la vie des affaires » (CBPI art. 2.20), absent ici. Les armoiries officielles (État, Régions, communes, ordres), le logo eID / « .be » de BOSA, le drapeau UE et le label de confiance UE ne doivent pas être utilisés. Les **dessins des utilisateurs** pourraient reproduire un emblème ou une œuvre protégée ; l'art. 231 Code pénal réprime le fait de prendre publiquement un nom qui n'est pas le sien (vise le publiant). | Recherche d'antériorité « Sceau » (TMview / BOIP) pour éviter un conflit futur ; mention « non affilié » ; interdictions dans les conditions d'utilisation. | — | Dépôt de marque à envisager ; vérification renforcée. | `propriete-intellectuelle-licences` |
| **Contrôle des exportations** (règlement 2021/821, cat. 5 partie 2) | ❌ | Logiciel cryptographique mis gratuitement à la disposition du public : exclu par la note générale relative au logiciel (« dans le domaine public »). | — | — | Revoir. | — |
| **Secteurs régulés** | ❌ | Aucun. | — | — | Actes notariés, marchés publics, santé : requalifier. | — |

## 3. Analyses détaillées

### 3.1 eIDAS : ce que Sceau peut et ne peut pas dire
- **Peut dire** : « Sceau signe avec la clé de signature de votre carte eID ; avec une carte valide, il en résulte en
  principe une signature électronique qualifiée au sens du règlement eIDAS (art. 25.2). »
- **Ne peut pas dire** : « signature qualifiée garantie », « conforme eIDAS », « certifié », « validé », « reconnu par
  l'État » ; ni présenter `/V/<ID>` ou `/verifier` comme une validation ou une preuve d'identité.
- **Limites à dire** : niveau B-B sans horodatage (date = horloge de l'ordinateur ; la preuve à long terme après expiration
  ou révocation du certificat n'est pas assurée) ; le certificat n'est pas contrôlé par Sceau ; la clé de démonstration
  produit une signature électronique simple (art. 25.1 : recevable mais sans présomption).
- **Carte eID par un logiciel tiers** : le logiciel eID (middleware, LGPL-3.0) est public et prévu pour être utilisé par des
  applications tierces via PKCS#11 ; Sceau ne le redistribue pas et ne fait que demander une signature, le PIN étant saisi
  par le titulaire. Aucune autorisation de BOSA n'est requise à notre connaissance pour ce seul usage ; aucune condition
  BOSA spécifique n'a été trouvée en ligne (❓). Ne pas utiliser les logos eID/BOSA.

### 3.2 Registre national
Voir tableau. L'interprétation « le titulaire transmet lui-même son certificat ; l'application ne l'utilise pas » est
raisonnable mais **non tranchée** (§ 6). Le seul point de friction côté serveur est `/verifier`, qui parse des certificats
de tiers : en mémoire, sans extraction ni stockage.

### 3.3 DSA et responsabilité de l'hébergeur
Même si le DSA ne s'applique probablement pas (absence de rémunération), l'auteur reste exposé, en droit commun, s'il
**laisse en ligne en connaissance de cause** une page illicite (usurpation d'identité, diffamation, injure, haine dans la
mention libre). La parade est la même que celle du DSA : un **canal de signalement**, une **décision rapide**, un
**retrait** (jeton d'administration, déjà prévu), une **trace** de la décision. Comme la mention est un texte libre publié
par n'importe qui, **borner sa longueur ou la limiter aux mentions prédéfinies** réduit fortement le risque (changement
de produit : à décider par l'auteur).

### 3.4 RGPD
Responsable : l'auteur pour le site. Points neufs avec la publication ouverte : (a) le publiant n'est pas identifié, le
nom publié peut être celui d'un tiers → procédure « ce n'est pas moi » (effacement art. 17, opposition art. 21) via le
formulaire de signalement ; (b) la durée de 10 ans est un choix de l'utilisateur, mais l'auteur doit dire qu'il ne la
garantit pas ; (c) la notice doit désigner le responsable par son identité (§ 3.5). Détails : `docs/rgpd.md`.

### 3.5 Mentions légales et identité de l'éditeur
- RGPD art. 13.1.a : « l'identité et les coordonnées du responsable du traitement ». Un prénom seul (« Dan ») ne permet
  pas d'identifier la personne : **nom complet** recommandé. L'adresse postale n'est pas exigée mot pour mot par l'art. 13
  (les lignes directrices du CEPD recommandent plusieurs moyens de contact) ; un e-mail fonctionnel est le minimum.
- CDE art. XII.6 (adresse géographique) et DSA art. 11-12 (point de contact électronique) : probablement non applicables
  à un particulier non commercial (❓) ; le point de contact électronique est de toute façon recommandé.
- Option pour ne pas publier son domicile : adresse postale **sur demande** ou boîte postale / domiciliation. À valider
  par un juriste si l'auteur veut se fonder sur l'inapplicabilité de l'art. XII.6.

### 3.6 Clause de non-garantie en droit belge
- Contrat à titre gratuit (licence, conditions d'utilisation) ; CDE livre VI non applicable (pas d'entreprise).
- Code civil art. 5.89 §1 : l'exonération est **valable**, y compris pour la **faute lourde si elle est expresse** ;
  elle est **réputée non écrite** pour la **faute intentionnelle**, pour la faute causant une **atteinte à la vie ou à
  l'intégrité physique**, et si elle **vide le contrat de sa substance**. Elle couvre aussi la responsabilité
  extracontractuelle entre les parties.
- Elle **ne lie pas les tiers** (destinataires d'un PDF signé, personne dont le nom est usurpé) : face à eux, seule la
  diligence de l'auteur le protège.
- Elle n'écarte pas les régimes impératifs s'ils devenaient applicables (responsabilité du fait des produits, RGPD
  art. 82).
- L'EUPL (art. 7-8) contient déjà une clause comparable et compatible ; les conditions d'utilisation la complètent pour
  le site et rendent les limites compréhensibles.

### 3.7 CRA et responsabilité du fait des produits
Hors champ tant que : gratuit, sans publicité, sans service payant lié, sans exploitation de données, auteur particulier.
**Publier le code source** renforce les deux exclusions (logiciel libre hors activité commerciale) et répond à l'EUPL.
Une seule de ces conditions rompue (même des dons structurés réguliers, un sponsor, une version « pro ») → requalifier.

### 3.8 Installateurs non signés
Aucune obligation légale de signature de code. Mais : risque de substitution (site compromis → installateur piégé),
avertissements Gatekeeper/SmartScreen. Publier les **empreintes SHA-256** (idéalement signées) et expliquer comment les
vérifier ; ne pas inciter à désactiver Gatekeeper globalement.

### 3.9 Licence du projet et dépôt privé
L'EUPL-1.2 est annoncée dans l'appli et le pied de page, mais le dépôt est privé : l'art. 3 de l'EUPL oblige à fournir le
source ou à indiquer un dépôt accessible quand on distribue l'exécutable. Deux voies cohérentes : (a) **publier le source**
de chaque version distribuée (recommandé : cohérent avec l'EUPL, la LGPL, le CRA et la directive 2024/2853) ; (b) ne pas
annoncer l'EUPL pour les binaires (tous droits réservés + obligations LGPL inchangées) — perd les exclusions « logiciel libre ».

## 4. Actions

### Avant la mise en téléchargement (bloquant)
| # | Action | Fondement | Skill |
|---|---|---|---|
| 1 | Publier le code source de la version distribuée (dépôt public ou archive à côté des installateurs) et l'indiquer après la mention de droit d'auteur — ou retirer l'EUPL | EUPL art. 3 ; renforce CRA/PLD | `propriete-intellectuelle-licences` |
| 2 | Héberger à côté des installateurs : texte LGPL-2.1, source DSS 6.5, procédure de remplacement des jars pour macOS, Windows, Linux ; NOTICE reproduits ; `legal/` du runtime Java | LGPL-2.1 § 6 ; Apache-2.0 § 4 ; GPL+CPE | `propriete-intellectuelle-licences` |
| 3 | Conditions d'utilisation (appli + site) avec non-garantie conforme à l'art. 5.89, règles de publication, interdictions, modération, fin possible du service ; acceptation dans l'appli avant la première publication | Code civil art. 5.89 ; DSA art. 14 (volontaire) | `transparence-utilisateur` |
| 4 | Page « Mentions légales / Contact » : nom complet de l'éditeur, statut de particulier non commercial, pays, e-mail ; hébergeur | RGPD art. 13.1.a ; CDE XII.6 (❓) ; DSA art. 11-12 (volontaire) | `transparence-utilisateur` |
| 5 | Formulaire (ou adresse dédiée) de **signalement d'abus**, avec les champs de l'art. 16 DSA ; procédure interne de traitement et de trace | DSA art. 16-17 (volontaire) ; RGPD art. 17, 21 | `transparence-utilisateur`, `rgpd` |
| 6 | Avertissements sur la page de téléchargement et dans l'appli (non signé, pas de garantie, valeur juridique, nom non vérifié, n° national dans le PDF) | Transparence ; diligence (responsabilité pour faute) | `transparence-utilisateur` |
| 7 | Notice de confidentialité mise à jour (publication ouverte, tiers dont le nom est publié, procédure d'effacement, responsable identifié, DuckDNS, Oracle) ; DPA Oracle accepté | RGPD art. 13, 28 | `rgpd` |
| 8 | Empreintes SHA-256 des installateurs publiées, adresse de signalement de vulnérabilités (`/.well-known/security.txt`) | Diligence ; bonne pratique CRA | `securite-owasp` |
| 9 | Contrôles complets `rgpd` et `securite` (sous-agents) + mention de conformité à jour | Jalons utilisateur | `rgpd`, `securite-owasp`, `mention-conformite` |

### Recommandé (non bloquant, à décider par l'auteur)
| # | Action | Pourquoi |
|---|---|---|
| 10 | Borner la longueur de la mention (et du nom) côté serveur, ou limiter la mention aux formules prédéfinies | Réduit le risque de contenu illicite (DSA, diffamation) ; constat 8 de `docs/rgpd.md` |
| 11 | Afficher sur `/V/<ID>` un lien « Signaler cette page » | DSA art. 16 ; usurpation |
| 12 | Recherche d'antériorité « Sceau » (TMview, BOIP) | Éviter un conflit de marque si le projet grandit |
| 13 | Assurance responsabilité civile vie privée : vérifier qu'elle couvre une activité bénévole en ligne | Risque résiduel § 5 |
| 14 | Horodatage (B-T) pour une preuve de date | eIDAS : valeur à long terme |

### Échéances à surveiller
- **9 déc. 2026** : transposition belge de la directive 2024/2853 (vérifier le texte adopté).
- **11 déc. 2027** : CRA complet (pertinent seulement si monétisation).

## 5. Risques qui restent à la charge personnelle de l'auteur
- **Responsabilité pour faute** (Code civil livre 6) envers les **tiers** (destinataires, personnes usurpées), qu'aucune
  clause ne couvre ; et envers les utilisateurs pour **faute intentionnelle** ou **atteinte à l'intégrité physique**
  (non excluables, art. 5.89).
- **Contenu publié par autrui** : passivité après un signalement (usurpation, diffamation).
- **RGPD** : amende ou injonction de l'APD en cas de manquement (notice, droits, sécurité, fuite) ; responsabilité
  civile art. 82.
- **Sécurité de la chaîne de distribution** : installateur piégé après compromission de la VM ou du domaine DuckDNS.
- **Continuité** : VM gratuite Oracle et DuckDNS peuvent cesser ; les QR imprimés dans des PDF signés mèneront alors
  nulle part (à dire dans les conditions).
- **Identité publiée** : publier son nom (et éventuellement une adresse) expose l'auteur personnellement.

## 6. Ce qui reste incertain (avis d'un juriste recommandé)
1. Le DSA et l'art. XII.6 CDE s'appliquent-ils à un service gratuit, sans publicité, exploité par un particulier ?
   (critère « normalement fourni contre rémunération »).
2. Adresse géographique : obligation de la publier, ou un e-mail suffit-il ?
3. Lecture du certificat eID (avec n° de registre national) par un logiciel privé et parsing serveur sur `/verifier` :
   compatibilité avec l'art. 8 de la loi du 8 août 1983 et l'art. 6 de la loi du 19 juillet 1991.
4. CRA / directive 2024/2853 si le source reste privé (binaire gratuit non libre).
5. Portée exacte de la clause d'exonération face à un utilisateur qui subit un préjudice économique (contrat signé avec
   une signature contestée) : « vider le contrat de sa substance » ?
6. Conditions BOSA éventuelles pour les applications tierces utilisant la carte eID (aucune trouvée).
7. Texte belge définitif de transposition de la directive 2024/2853 (non adopté au 2026-10-11).

## 7. Sources consultées
2026-10-11 :
- Code civil, livre 5, art. 5.89 (loi du 28 avril 2022), copie : https://etaamb.openjustice.be/fr/loi-du-28-avril-2022_n2022032058.html ;
  officiel : https://www.ejustice.just.fgov.be/cgi/article_body.pl?language=fr&caller=summary&pub_date=22-07-01&numac=2022032058 — **texte lu**.
- EUPL v1.2, texte officiel : https://interoperable-europe.ec.europa.eu/sites/default/files/inline-files/EUPL%20v1_2%20EN(1).txt — art. 3, 7, 8, 14, 15 **lus**.
- Directive 2024/2853 en Belgique (avant-projet du 18 juillet 2026, pas de loi adoptée trouvée) :
  https://www.linklaters.com/insights/blogs/productliabilitylinks/2026/belgium-moves-to-transpose-new-product-liability-directive ;
  https://cms.law/en/bel/legal-updates/transposition-time-update-on-the-eu-member-states-adoption-of-the-new-product-liability-directive — **secondaires**.
- Directive 2024/2853, considérant 14 et exclusion du logiciel libre hors activité commerciale (cité) :
  https://eclipse.org/lists/open-regulatory-compliance/msg00239.html — **secondaire** ; art. 2.2 à recouper sur EUR-Lex.
- DSA, définitions et champ (art. 3) : https://www.springlex.eu/en/packages/dsa/dsa-regulation/article-3/ — **secondaire** ;
  aucune source trouvée sur les services gratuits de particuliers.
- Logiciel eID (middleware) LGPL-3.0, source publique : https://packagehub.suse.com/packages/eid-mw/ ,
  https://github.com/Fedict/eid-mw — **secondaires** ; pas de conditions BOSA trouvées.
- Livre 6 du Code civil (en vigueur au 1er janvier 2025) : https://www.lexgo.be/en/news-and-articles/13733-la-responsabilite-extracontractuelle-nouveau-livre-6-du-code-civil-principales-nouveautes-en-pratique — **secondaire**.

2026-10-07 (toujours valables) : résumé CRA de la Commission (https://digital-strategy.ec.europa.eu/en/policies/cra-summary,
dates 11/09/2026 et 11/12/2027, **officiel**) ; règlement EUDI (https://digital-strategy.ec.europa.eu/en/policies/eudi-regulation,
**officiel**) ; Digital Omnibus IA 2026/1744 (Cuatrecasas, Gibson Dunn, **secondaires**) ; EAA en Belgique (Craftzing,
**secondaire**) ; avis APD n° 17/2021 (non lu en détail).

Non vérifié en ligne (mémoire, à recouper sur EUR-Lex / Moniteur) : numéros d'articles DSA 11-19, CRA art. 3.22 et
considérants 15-19, eIDAS art. 3.12, 3.16, 23, 25, 29-30 ; loi du 25 février 1991 art. 8 ; CDE art. I.1, VI.83, XII.6 ;
CBPI art. 2.20 ; loi du 8 août 1983 art. 8 et loi du 19 juillet 1991 art. 6 (texte consolidé non obtenu).

## 8. Changements qui imposent de requalifier
- Toute monétisation : prix, abonnement, publicité, dons réguliers structurés, sponsor, version payante → CRA,
  directive 2024/2853, CDE livre VI, DSA pleinement, CDE XII.6 avec n° BCE.
- Inscription de l'auteur comme indépendant ou création d'une société.
- Ajout d'un horodatage ou d'une validation offerte au public → eIDAS (prestataire), NIS2.
- Vérification de l'identité des publiants (lecture du certificat côté serveur) → RGPD, registre national.
- Comptes utilisateurs, cookies, analytics, captcha → ePrivacy, RGPD.
- Fonction d'IA (génération d'armoirie) → AI Act art. 50.
- Distribution par un magasin d'applications (Mac App Store, Microsoft Store) → conditions des magasins, statut de « trader » (DSA art. 30).
- Indexation, annuaire ou recherche des sceaux publiés → plateforme en ligne (DSA).
