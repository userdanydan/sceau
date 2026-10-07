# Qualification réglementaire – Sceau

Dernière qualification : 2026-10-07 · Skill `qualification-reglementaire` · Établie à partir du code (`core/`, `signing/`,
`desktopApp/`, `server/`), de `README.md`, `CLAUDE.md` et `docs/rgpd.md`.

> **Analyse d'orientation, pas un avis juridique.** Elle sert à savoir *quels* textes regarder et *quand*. Dès qu'un
> scénario « public » ou « commercial » devient concret (surtout si le site de vérification sert à d'autres signataires
> ou si l'appli est vendue), faire valider par un juriste (droit du numérique / eIDAS). Les dates ont été vérifiées en
> ligne le 2026-10-07 ; les textes évoluent : requalifier avant chaque changement de scénario.

## 1. Le projet en 5 questions

**1. Que fait-il ?** (vérifié dans le code)
- Appli de bureau macOS (Compose Desktop) qui signe un PDF en **PAdES B-B** (DSS 6.5, `signing/Pades.kt`,
  `SignatureLevel.PAdES_BASELINE_B`) avec la **clé de non-répudiation** de la carte eID belge via PKCS#11
  (`SigningCertificates.chooseSigningEntry`), ou avec une **clé de démonstration** auto-générée (`DemoKey`).
- Ajoute un cachet visible : « armoirie » (dessin de l'utilisateur fondu dans un QR, `ArmorialQr`), nom tiré du
  certificat (jamais le `SERIALNUMBER` = n° de registre national, `SignerName`), mention, date, identifiant du sceau ;
  une réserve typée (réserve de droits, condition suspensive, refus de clause) est écrite dans une **page d'annexe
  ajoutée avant la signature** et dans `/Reason`.
- Tient un registre local minimal (`seals.json`, `SealRecord`).
- Peut publier sur un **site de vérification** (Spring Boot + Postgres, `server/`) un `PublishedSeal` : nom, mention,
  type de réserve, date, marqueur démo. Chiffré au repos (HKDF + AES-256-GCM par sceau), clé de ligne HMAC, purge
  automatique à l'échéance choisie (1 à 120 mois), retrait à la demande. **Un seul jeton de publication** : seul
  l'exploitant du serveur peut publier.
- Le site affiche `/V/<ID>` (ce qui a été *déclaré* par l'appli, pas recalculé depuis une signature) et `/verifier`
  (contrôle d'un PDF déposé, en mémoire, hors ligne : intégrité et nom inscrit dans le certificat ; le certificat n'est
  jamais rattaché à une autorité reconnue, une signature eID reste « non vérifiée »). Aucun cookie, aucun JavaScript, aucun analytics, `noindex`.
- Actuellement : serveur en boucle locale Docker (`127.0.0.1:8080`) uniquement.

**2. Pour qui ?** Aujourd'hui : l'auteur seul (projet personnel). Envisagé : d'autres personnes (proches, public),
éventuellement contre paiement.

**3. Gratuit ou commercial ?** Gratuit et non distribué aujourd'hui. Les scénarios futurs sont traités séparément
(section 3).

**4. Distribué comment ?** Aujourd'hui : build local (`packageDmg`, non signé Apple). Envisagé : site en ligne
(Oracle Cloud ou Render), installeurs Windows/Linux, peut-être dépôt public.

**5. Données et fonctions sensibles ?**
- **Signature électronique qualifiée** (eID) → eIDAS.
- **Numéro de registre national** présent dans le certificat eID, donc **embarqué dans chaque PDF signé** (inhérent à
  la signature PAdES) et présent dans les PDF déposés sur `/verifier` (traité en mémoire, jamais affiché ni stocké).
- **Données personnelles** : nom du signataire (publié sur le site), noms de fichiers et réserves (registre local),
  PIN (mémoire seulement).
- **Contenus de tiers** : uniquement si d'autres signataires publient sur le serveur (pas possible aujourd'hui : jeton
  unique).
- **IA** : pas aujourd'hui ; envisagée (Stable Diffusion local pour générer l'armoirie).
- Pas de paiement, pas de santé, pas de public mineur ciblé.

## 2. Tableau des textes

Légende : ✅ s'applique · ❌ ne s'applique pas · ❓ à confirmer. Colonnes P / G / C = scénario **P**ersonnel (actuel),
public **G**ratuit, **C**ommercial.

| Texte | P | G | C | Pourquoi | Obligations principales | Échéance | Skill qui vérifie |
|---|---|---|---|---|---|---|---|
| **RGPD** (2016/679) + loi belge du 30 juillet 2018 | ❓ | ✅ | ✅ | P : l'appli locale relève de l'exception domestique (art. 2.2.c), **mais** dès que le site est en ligne, un nom accessible à quiconque a l'URL sort probablement de cette exception (jurisprudence CJUE *Lindqvist*, C-101/01 : publication sur Internet à un nombre indéfini de personnes) ; l'accès limité par l'identifiant + `noindex` plaide en sens inverse → à confirmer. G/C : l'exploitant est responsable du traitement pour les sceaux publiés et pour les PDF déposés (qui contiennent des données de tiers, dont le n° national). | Notice de confidentialité, base légale, minimisation (déjà en place), durée (déjà en place), DPA et région UE de l'hébergeur (Oracle/Render), registre des traitements, droits des personnes, sécurité (HTTPS, limitation de débit). | Déjà applicable (depuis 2018). Avant toute mise en ligne. | `rgpd` (voir `docs/rgpd.md`) |
| **Loi du 8 août 1983** (Registre national) et **loi du 19 juillet 1991** (cartes d'identité) | ❓ | ❓ | ❓ | Le n° national figure dans le certificat de signature eID ; il est **transmis par le titulaire lui-même** à chaque destinataire du PDF (fonctionnement normal de l'eID) et l'appli ne le lit, n'affiche ni ne stocke jamais (`SignerName`, `SealRecord`). L'utilisation du n° national par un tiers exige une base légale/autorisation (art. 8 loi 1983) ; la lecture électronique de la carte est encadrée (art. 6 §4 loi 1991). Une appli qui se contente d'utiliser la fonction de signature prévue par l'État ne semble pas « utiliser » le numéro, mais ce point n'a pas été tranché ici. Côté serveur, `/verifier` voit passer le certificat en mémoire. | Ne jamais extraire, afficher, journaliser ni stocker le n° national (règle déjà dans `CLAUDE.md`) ; avertir l'utilisateur que le PDF signé expose son n° national aux destinataires (constat 4 de `docs/rgpd.md`) ; ne pas lire d'autres données de la puce (photo, adresse). | Déjà applicable. | `rgpd` |
| **eIDAS 2** (910/2014 modifié par 2024/1183) + **CDE livre XII** (loi du 21 juillet 2016) | ✅ (signataire) | ✅ (signataire) / ❓ (prestataire) | ❓ → probablement ✅ (prestataire) | P : l'auteur est **utilisateur** d'une signature qualifiée (certificat qualifié + dispositif qualifié = puce eID), effet équivalent à la signature manuscrite (art. 25.2). L'appli est une « application de création de signature », qui n'a pas à être certifiée (la certification vise le dispositif QSCD, art. 30). G/C : un « service de confiance » est un service **normalement fourni contre rémunération** qui consiste notamment en la **validation** de signatures (art. 3.16). Gratuit et personnel → a priori non ; commercial, ou présenté au public comme un service de validation → **prestataire de services de confiance non qualifié** (obligations de gestion des risques et de notification des incidents à l'organe de contrôle, art. 19a introduit par 2024/1183 ; en Belgique : SPF Économie). | Ne pas présenter `/verifier` comme une « validation » eIDAS tant que les listes de confiance ne sont pas contrôlées (« contrôle d'intégrité ») ; dire que `/V/<ID>` affiche des données **déclarées** par le signataire, pas vérifiées ; ajouter l'horodatage qualifié (PAdES B-T/B-LT) pour la preuve à long terme ; corriger « sans valeur légale » pour la clé démo (une signature simple a une valeur probante, art. 25.1 : dire « sans valeur de signature qualifiée »). Si C : faire qualifier le statut de prestataire par un juriste avant lancement. | Règlement 2024/1183 en vigueur depuis le **20 mai 2024** ; portefeuilles EUDI à fournir par les États **fin 2026** (pas une obligation pour Sceau, mais futur concurrent/canal : le portefeuille doit offrir la signature qualifiée gratuite aux particuliers). | `transparence-utilisateur`, `securite-owasp` |
| **AI Act** (2024/1689 modifié par le Digital Omnibus 2026/1744) | ❌ aujourd'hui ; ❓ avec IA | ✅ avec IA | ✅ avec IA | Aucune IA dans le code actuel. Avec Stable Diffusion intégré, Sceau devient **fournisseur d'un système d'IA générant des images** → art. 50.2 (marquage lisible par machine des contenus générés) ; ce n'est pas un système à haut risque. L'exemption « logiciel libre » (art. 2.12) **ne couvre pas** l'art. 50. Usage purement personnel et non professionnel : l'exemption de l'art. 2.10 vise les déployeurs ; pour un fournisseur qui met le système en service pour son seul usage, portée pratique faible → à confirmer. L'exception « fonction d'assistance à l'édition standard / pas de modification substantielle » (art. 50.2) est peu probable si SD transforme le dessin. | Marquer l'armoirie générée (métadonnées / filigrane robuste, compatible avec la lisibilité du QR), informer l'utilisateur, vérifier la licence du modèle (skill PI), maîtrise de l'IA (art. 4, adouci par l'omnibus : « soutenir » la formation). | Art. 50 applicable depuis le **2 août 2026** ; sursis au **2 décembre 2026** pour l'art. 50.2 seulement pour les systèmes mis sur le marché avant le 2 août 2026 (ne concerne pas une fonction ajoutée maintenant). Haut risque reporté au 2 déc. 2027 / 2 août 2028 (non pertinent). | `transparence-utilisateur`, `propriete-intellectuelle-licences` |
| **Cyber Resilience Act** (2024/2847) | ❌ | ❓ | ✅ | Sceau est un « produit comportant des éléments numériques » (connexion à un dispositif : lecteur de carte ; à un réseau : publication). Le CRA vise la **mise à disposition sur le marché dans le cadre d'une activité commerciale, gratuite ou payante**. P : pas de mise sur le marché. G : logiciel libre publié sans monétisation → hors champ (considérants 18-19) ; logiciel gratuit mais fermé, ou accompagné de services payants/dons structurés → à confirmer. C : s'applique ; le serveur peut entrer dans le champ comme « solution de traitement de données à distance » du produit. Catégorie : probablement produit « par défaut » (auto-évaluation) — à confirmer au regard de l'annexe III (identité, PKI). | Sécurité dès la conception, analyse de risque, SBOM, gestion des vulnérabilités et mises à jour pendant la période de support, documentation, marquage CE, **signalement à l'ENISA (24 h / 72 h / 14 j)** des vulnérabilités activement exploitées et incidents graves. | Signalement (art. 14) depuis le **11 septembre 2026**, y compris pour les produits mis sur le marché avant 2027 ; application complète le **11 décembre 2027**. | `securite-owasp`, `propriete-intellectuelle-licences` (SBOM) |
| **European Accessibility Act** (2019/882) + transposition belge dans le CDE | ❌ | ❌ | ❓ | Ne vise que des produits et services listés fournis aux consommateurs (commerce électronique, banque, livres numériques, transport, communications…). Un outil de signature n'est pas listé ; le site de vérification gratuit non plus. C : le **site de vente** de l'appli serait un service de commerce électronique ; les **micro-entreprises** prestataires de services (< 10 personnes et ≤ 2 M€) sont exemptées. | Si C hors micro-entreprise : EN 301 549 / WCAG 2.2 AA sur le parcours d'achat, déclaration d'accessibilité. Bonne pratique dans tous les cas (le PDF généré, le cachet, l'appli). | Applicable depuis le **28 juin 2025**. | `accessibilite` |
| **NIS2** (2022/2555) + loi belge du 26 avril 2024 | ❌ | ❌ | ❓ | Vise des entités de secteurs listés, en général au-delà des seuils de taille ; **exception : les prestataires de services de confiance sont visés quelle que soit leur taille**. Ne devient pertinent que si Sceau est qualifié de prestataire de confiance (ligne eIDAS). | Enregistrement auprès du CCB, mesures de gestion des risques, notification d'incidents. | Loi belge en vigueur depuis le 18 octobre 2024 (à confirmer). | `securite-owasp` |
| **Digital Services Act** (2022/2065) | ❌ | ❓ | ✅ | Aujourd'hui seul l'exploitant publie (jeton unique) : pas de contenu de tiers. Dès que d'autres signataires publient leurs sceaux, le serveur **héberge des informations fournies par des tiers** → service d'hébergement. Ce n'est probablement pas une « plateforme en ligne » (pas de diffusion au public : accès par identifiant, `noindex`). Risque concret : `/V/<ID>` affiche le nom **déclaré** par l'appli, sans le recouper avec une signature → usurpation possible (faux sceau au nom d'autrui). | Points de contact (art. 11-12), conditions générales (art. 14), mécanisme de signalement et motivation des décisions (art. 16-17) ; idéalement : n'accepter qu'un sceau dont le nom est extrait d'une signature vérifiée. | Applicable depuis le 17 février 2024. | `securite-owasp`, `transparence-utilisateur` |
| **ePrivacy** (2002/58) + loi belge du 13 juin 2005 | ❌ | ❌ | ❌ | Aucun cookie, aucun script, aucun traceur sur le site (`SecurityHeaders`, CSP `default-src 'none'`) ; l'appli ne stocke que ses préférences sur l'appareil de l'utilisateur, à sa demande (strictement nécessaire). À requalifier si un analytics, un cookie de session (comptes) ou un captcha tiers est ajouté. | Consentement préalable pour tout traceur non strictement nécessaire. | Déjà applicable. | `rgpd` |
| **Responsabilité du fait des produits** (2024/2853) | ❌ | ❓ | ✅ | Le logiciel est un « produit ». P : pas de mise sur le marché. G : le logiciel libre fourni hors activité commerciale est exclu ; un logiciel gratuit diffusé largement sans être libre → à confirmer. C : responsabilité sans faute pour les dommages causés par un défaut (dont perte/corruption de données à usage non professionnel ; le pur préjudice économique, ex. contrat perdu, n'est en principe pas couvert). Mises à jour de sécurité = partie de la sécurité attendue. | Assurer les mises à jour, documenter les limites (B-B, INDETERMINATE), conserver des preuves de conception (tests, revues). | Transposition au plus tard le **9 décembre 2026** ; s'applique aux produits mis sur le marché **après** cette date. Belgique : avant-projet de loi approuvé le 18 juillet 2026, au Conseil d'État. | `transparence-utilisateur`, `testing-strategy` |
| **Droit de la consommation** (CDE livre VI) + contenus numériques (directive 2019/770, ancien Code civil) | ❌ | ❓ | ✅ | P : aucun consommateur. G : pas de contrat à titre onéreux ; mais la directive 2019/770 s'applique aussi quand le consommateur « paie » avec des données personnelles au-delà du nécessaire (ce n'est pas le cas aujourd'hui). C : vente à des consommateurs. | Information précontractuelle, conditions générales claires, droit de rétractation (perte possible pour contenu numérique avec accord exprès), garantie de conformité et mises à jour, identification de l'entreprise (BCE). | Déjà applicable. | `transparence-utilisateur` |
| **Secteurs régulés** (santé, finance, mineurs) | ❌ | ❌ | ❌ | Aucun. À requalifier si Sceau visait des actes réglementés (actes notariés, marchés publics, documents médicaux, signature pour des mineurs). | — | — | — |
| *Propriété intellectuelle* (hors tableau du skill, signalé) | ❓ | ✅ | ✅ | Licences des dépendances (DSS LGPL, PDFBox, ZXing Apache…), licence du modèle d'IA, dessins fournis par l'utilisateur ; le mot « armoirie » ne doit pas conduire à reproduire des emblèmes officiels (État, communes, ordres). | NOTICE, SBOM, licence du projet. | Avant toute distribution. | `propriete-intellectuelle-licences` |

## 3. Verdict par scénario

### P – Personnel (situation actuelle : appli locale, serveur en boucle locale)
- **S'applique** : eIDAS en tant que **signataire** (rien à faire, sinon être honnête sur la valeur : B-B sans
  horodatage) ; règles sur le n° national (déjà respectées dans le code).
- **Ne s'applique pas** : AI Act, CRA, EAA, NIS2, DSA, ePrivacy, directive 2024/2853, droit de la consommation.
- **À confirmer** : RGPD dès que le site est **mis en ligne**, même pour ses seuls sceaux (publication d'un nom sur
  Internet). Prudence : appliquer le RGPD dès la mise en ligne (c'est déjà quasiment fait : `docs/rgpd.md`).

### G – Public gratuit (d'autres personnes utilisent l'appli et/ou publient sur le site)
- **S'applique** : RGPD comme responsable du traitement (notice, DPA hébergeur, région UE, droits) ; DSA
  (hébergement) si d'autres publient ; AI Act art. 50.2 dès que l'IA est intégrée (même en logiciel libre).
- **À confirmer** : CRA et directive 2024/2853 (dépend de la licence et de l'absence de monétisation : publication
  en logiciel libre non monétisé = hors champ) ; statut eIDAS de « service de validation » (gratuit → a priori non).
- **Précision (2026-10-07)** : `/verifier` ne contrôle que l'intégrité et lit le nom du certificat ; il n'affiche jamais
  « reconnu » ni « qualifié », ce qui l'éloigne d'un service de validation au sens eIDAS (art. 32-33). La validation par les
  listes de confiance de l'UE a été abandonnée par l'utilisateur (décision 2026-10-07).
- **Point dur** : le site affiche un nom déclaré, non vérifié → risque d'usurpation et de confusion avec une
  validation officielle.

### C – Commercial (appli vendue ou service payant)
- **S'applique** : RGPD, CRA (signalement déjà en vigueur, conformité complète au 11/12/2027), directive 2024/2853
  (produits mis sur le marché après le 9/12/2026), droit de la consommation, DSA si hébergement de sceaux de tiers,
  AI Act art. 50 si IA.
- **Probable** : eIDAS 2 – prestataire de services de confiance non qualifié (validation) ⇒ **NIS2** quelle que soit
  la taille. **Juriste recommandé avant lancement.**
- **À confirmer** : EAA pour le site de vente (micro-entreprise exemptée).

## 4. Obligations prioritaires et échéances

| Priorité | Obligation | Scénario | Échéance |
|---|---|---|---|
| 1 | RGPD avant mise en ligne : notice, DPA + région UE de l'hébergeur (Render = société US : vérifier transferts), HTTPS, limitation de débit, logs sans IP complète | G, C (et P en ligne) | **Avant la mise en ligne** |
| 2 | Honnêteté eIDAS : `/V/<ID>` = données déclarées ; `/verifier` = contrôle d'intégrité, pas validation qualifiée ; valeur de la clé démo ; avertissement « le PDF expose votre n° national » | Tous, surtout G/C | Avant la mise en ligne |
| 3 | AI Act art. 50.2 : marquage des armoiries générées + information de l'utilisateur | Dès l'ajout de l'IA (G/C, et P à confirmer) | **Applicable dès l'intégration** (art. 50 en vigueur depuis le 2 août 2026) |
| 4 | CRA : processus de gestion des vulnérabilités, SBOM, signalement ENISA 24 h/72 h | C (G si non libre ou monétisé) | Signalement **depuis le 11 sept. 2026** (si déjà sur le marché) ; tout le reste **11 déc. 2027** |
| 5 | Responsabilité produits : mises à jour, documentation des limites, preuves de conception | C (G à confirmer) | Produits mis sur le marché **après le 9 déc. 2026** |

## 5. Ce qui reste à confirmer
- Exception domestique RGPD pour une page en ligne accessible seulement par identifiant (P en ligne).
- Lecture de la carte eID par une appli privée au regard de l'art. 6 §4 de la loi du 19 juillet 1991 et
  de l'art. 8 de la loi du 8 août 1983 (n° national dans le certificat transmis par le titulaire).
- Statut eIDAS du site de vérification s'il est ouvert à des tiers (service de confiance « normalement fourni contre
  rémunération » ?) et, par ricochet, NIS2.
- CRA / directive 2024/2853 pour une distribution gratuite **non libre** (binaire fermé) ou avec dons.
- Catégorie CRA (par défaut vs annexe III).
- AI Act pour un fournisseur qui n'utilise le générateur que pour lui-même.
- Date d'entrée en vigueur de la loi belge NIS2 (18 octobre 2024, non revérifiée ici).
- Textes EUR-Lex : les pages EUR-Lex n'ont pas pu être lues par l'outil (rendu JavaScript) ; les dates AI Act /
  omnibus et EAA reposent sur des sources secondaires concordantes → à recouper sur EUR-Lex.

## 6. Sources consultées (2026-10-07)
- Commission européenne, *The Cyber Resilience Act – Summary* :
  https://digital-strategy.ec.europa.eu/en/policies/cra-summary (dates 11/06/2026, 11/09/2026, 11/12/2027 ;
  logiciel libre non mis sur le marché hors champ) — **source officielle, confirmé**.
- Commission européenne, *CRA – Reporting obligations* : https://digital-strategy.ec.europa.eu/en/policies/cra-reporting
- Commission européenne, *European Digital Identity Regulation* :
  https://digital-strategy.ec.europa.eu/en/policies/eudi-regulation (2024/1183 en vigueur le 20/05/2024,
  portefeuilles fin 2026) — **source officielle, confirmé**.
- EUR-Lex 2024/1689, 2024/2847, 2026/1744 : https://eur-lex.europa.eu/eli/reg/2024/1689/oj ,
  https://eur-lex.europa.eu/eli/reg/2024/2847/oj , https://eur-lex.europa.eu/eli/reg/2026/1744/oj/eng — contenu
  non lisible par l'outil.
- Digital Omnibus IA (règlement 2026/1744, JO du 24/07/2026, en vigueur le 27/07/2026 ; art. 50.2 sursis au
  02/12/2026 pour les systèmes antérieurs au 02/08/2026 ; haut risque 02/12/2027 et 02/08/2028) : Cuatrecasas,
  https://www.cuatrecasas.com/en/spain/intellectual-property/art/digital-omnibus-ai-has-been-published ;
  Gibson Dunn, https://www.gibsondunn.com/eu-ai-act-omnibus-agreement — **sources secondaires**.
- Directive 2024/2853 en Belgique (avant-projet approuvé le 18/07/2026, échéance 09/12/2026) : Linklaters,
  https://www.linklaters.com/insights/blogs/productliabilitylinks/2026/belgium-moves-to-transpose-new-product-liability-directive ;
  communiqué fédéral https://news.belgium.be/fr/node/44916/pdf — **semi-officiel**.
- EAA en Belgique (application 28/06/2025, exemption micro-entreprises, SPF Économie) : Craftzing,
  https://www.craftzing.com/our-insights/articles/european-accessibility-act-in-belgium-compliance-complaints-penalties
  — **source secondaire**.
- Loi du 19 juillet 1991, art. 6 §4 : avis de l'Autorité de protection des données (ex. avis n° 17/2021),
  https://autoriteprotectiondonnees.be/publications/avis-n-17-2021.pdf — non lu en détail → à confirmer.

## 7. Changements qui imposent de requalifier
- Mise en ligne du site de vérification (Oracle Cloud ou Render) → RGPD plein, choix de région/DPA.
- Ouverture de la publication à d'autres signataires (plusieurs jetons, comptes) → DSA, RGPD (responsable pour
  autrui), eIDAS (service de validation ?), comptes = cookies/sessions (ePrivacy).
- Intégration de Stable Diffusion (ou d'un service d'IA distant) → AI Act art. 50, licence du modèle, RGPD si
  service distant.
- Distribution de binaires (dmg/msi/AppImage, magasins d'applis) ou dépôt public → licences, CRA/2024/2853 selon
  licence et monétisation.
- Toute monétisation (prix, abonnement, dons structurés, publicité) → CRA, 2024/2853, droit de la consommation,
  eIDAS/NIS2, EAA (site de vente).
- Horodatage qualifié (B-T) via un prestataire tiers → nouveau flux sortant (RGPD) et contrat.
- Prise en charge du portefeuille EUDI ou d'autres cartes eID européennes.
