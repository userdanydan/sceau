# Transparence envers l'utilisateur – Sceau

Dernière revue : 2026-10-07 · Version examinée : 1.0.0 (`desktopApp/build.gradle.kts:39`), site de vérification en
boucle locale · Méthode : skill `transparence-utilisateur`, lecture du code et des textes (`i18n/messages_fr.properties`).

**Verdict :** les textes sont dans l'ensemble honnêtes et précis (démo signalée en rouge, « Signé, mais pas publié »,
publication opt-in, effets des réserves expliqués). Mais **trois résultats promettent plus que la vérité** :
« Signature intacte – <nom> » se lit comme « signé par cette personne » alors que le certificat n'est pas contrôlé ;
le QR imprimé pointe par défaut vers `http://localhost:8080`, injoignable pour le destinataire ; et le site web n'affiche
même pas l'indication de confiance. Il manque aussi tout ce qui identifie le produit : version, écran « À propos »,
contact, licences. **À corriger avant toute distribution à un tiers.**

## Suivi des correctifs (2026-10-07)

Décision 2026-10-07 : validation par listes de confiance UE abandonnée par l'utilisateur.

| Constat | Statut |
|---|---|
| 1b (P1, P2) Confiance dans le certificat | **Abandonné** : la validation par les listes de confiance de l'UE n'est pas faite (voir la décision en tête de ce suivi). Le texte du lot A reste en vigueur. |
| 1 (P1, P2) Signature intacte sans contrôle d'identité | **Corrigé 2026-10-07** : « Document intact depuis la signature », « Nom inscrit dans le certificat : … » et « Certificat : non vérifié auprès d'une autorité reconnue — … » (appli et site `/verifier`), indication technique affichée, `verify.trust_note` supprimé ; `SignatureCheck.trusted` vaut `indication == TOTAL_PASSED` (jamais vrai hors ligne). `about.check_trust` et `web.footer_scope` conseillent le validateur de l'UE pour une vérification complète. |
| 2 (P3) QR vers localhost | **Corrigé 2026-10-07** (avertissement près du bouton Signer, règle `VerificationUrl.isLocalBase`). Reste ouvert : réserver les adresses locales à la clé de démo / cachet sans QR. |
| 3 Version, « À propos », contact | **Corrigé 2026-10-07** : bouton « À propos » (version du build, contact `Product`, licences, conformité) et pied de page du site. Ouvert : notes de version, déclaration d'accessibilité. |
| 4 Date non certifiée (P4) | Ouvert (dit dans « À propos », pas sur le résultat de signature ni sur le site). |
| 5 Valeur juridique, effets des réserves (P5, P6) | Partiel : « À propos » dit que Sceau ne donne pas de conseil juridique et que le chemin carte n'est pas testé ; README nuancé. Ouvert : ligne près de la mention. |
| 6 Démo invisible pour le destinataire (P7) | **Corrigé 2026-10-07** : ligne rouge « DÉMONSTRATION » sur le cachet ; « sans valeur légale » → « sans valeur de signature qualifiée » (fr/nl/en, site). |
| 7 Site qui « vérifie » (P8) | **Corrigé 2026-10-07** : accueil reformulé, page de sceau « Informations publiées par le signataire, non vérifiées par ce site », pied de page « données déclarées par le signataire ». |
| 8 Enregistrement annulé (P9) | **Corrigé 2026-10-07** : l'emplacement est demandé avant de signer ; annuler ne signe, n'enregistre et ne publie rien ; publication après l'écriture du fichier. |
| 9 Données côté appli | **Corrigé 2026-10-07** : avertissement avant la première signature eID (+ mention permanente), registre local et certificat décrits dans « À propos ». Ouvert : identité du responsable de traitement sur le site (contact ajouté en pied de page). |
| 10–14 Mineurs | Ouverts, sauf 12 (indication DSS toujours brute mais accompagnée d'un texte clair) et 14 (`docs/conformite.md` et `THIRD-PARTY-NOTICES` créés ; `docs/securite.md` et déclaration d'accessibilité restent à faire). |

## 1. Promesses implicites

| # | Écran / message / résultat | Ce que l'utilisateur pourrait conclure | Réalité (code) | Où c'est dit | Écart |
|---|---|---|---|---|---|
| P1 | Vérification, appli : `verify.intact` « Signature intacte – {0} » (`App.kt:271`), suivi de `verify.trust` « Confiance du certificat : INDETERMINATE » et `verify.trust_note` (`App.kt:275-277`) | « Ce document a été signé par {nom} » | Seule l'**intégrité** est contrôlée. Le nom vient du certificat, qui n'est **pas** rattaché à une liste de confiance (`Pades.kt:106`, vérificateur hors ligne `Pades.kt:118`). Un certificat auto-signé fabriqué avec n'importe quel nom (comme la clé de démo, `SigningKeys.kt:95`) donne exactement le même résultat qu'une vraie eID. La note dit que INDETERMINATE « est normal » : elle **banalise le seul signal** qui distinguerait un faux. | README « Limites connues » ; note dans l'appli, mais tournée de façon rassurante | **Élevé** |
| P2 | Vérification, site web `/verifier` (`Web.kt:149-157`) | Comme P1, avec en plus la caution d'un « site de vérification » | La page n'affiche **ni** `verify.trust`, **ni** `verify.trust_note`, **ni** d'avertissement démo : on lit seulement « Signature intacte – <nom> ». | Nulle part sur la page | **Élevé** |
| P3 | QR du cachet (`help.verification_base`), adresse par défaut `http://localhost:8080` (`SealController.kt:117,365`), acceptée par `VerificationUrl.isValidBase` (`core/.../SealId.kt:63`) | « Le destinataire pourra scanner le QR pour vérifier » | Le QR imprimé dans le PDF signé (donc **définitivement**) pointe vers la machine du signataire : injoignable pour quiconque d'autre. Rien ne l'indique au moment de signer, ni sur le cachet. | `help.verification_base` « La page de vérification sera mise en ligne plus tard » : dans la section Publication, loin du bouton Signer, et sans dire que le QR des documents signés **maintenant** ne marchera pas | **Élevé** |
| P4 | Cachet `stamp.date` « Le {0} », `verify.date`, `web.seal_date` « Date de signature » | « La date est certifiée » | Niveau PAdES **B-B** (`Pades.kt:52`) : date = horloge de l'ordinateur, modifiable, sans horodatage qualifié ; la validité à long terme (LTV) n'est pas assurée. | README « Limites connues » seulement ; rien dans l'appli ni sur le site | **Moyen** |
| P5 | Choix « Carte eID belge » (`key.eid`) ; README « Ce qui donne la valeur légale… signature électronique qualifiée (eIDAS art. 25.2) » | « Ma signature a la valeur d'une signature manuscrite, garantie par l'appli » | La clé eID est bien la clé non-répudiation (`SigningKeys.kt`, `chooseSigningEntry`), mais : B-B sans horodatage (P4), chemin carte **jamais essayé avec une vraie carte** (README), aucune vérification de confiance (P1). L'appli ne dit nulle part que ce n'est pas un conseil juridique. | README (affirmatif), « Limites connues » (en bas) | **Moyen** |
| P6 | Effets des réserves (`reservation.*_effect`, `help.reservation_*`), imprimés dans l'annexe signée (`annex.effect`) | « L'appli garantit l'effet juridique de ma réserve » | Ce sont des explications générales de droit des contrats, imprimées comme des affirmations dans un document signé ; leur effet réel dépend du contrat, du droit applicable et du juge. `help.mandatory_law` en dit une limite, pas les autres. | Partiellement (`help.mandatory_law`) | **Moyen** |
| P7 | Clé de démonstration : sélectionnée **par défaut** si le logiciel eID est absent (`SealController.kt:116`) ; `demo.warning` en rouge (`App.kt:224`) | Dans l'appli : clair. Pour le **destinataire** du PDF : un cachet ordinaire signé « Démo Sceau » | L'avertissement n'existe qu'à l'écran du signataire et sur la page web **si** le sceau est publié (`web.seal_demo`, `Web.kt:93`). Le cachet imprimé ne dit pas « démonstration – sans valeur légale » ; seul le nom « Démo Sceau » le suggère. | `demo.warning`, `web.seal_demo` | **Moyen** |
| P8 | Page de sceau `/V/<ID>` (`Web.kt:92-106`) et accueil `web.home_intro` « Ce site vérifie les sceaux… » | « Le site a vérifié ces informations » | Le site affiche ce que le signataire a lui-même envoyé (avec un jeton) ; il ne l'a confronté à aucun PDF ni certificat. | `web.seal_compare` (bon) et pied de page `web.privacy` « Le signataire la publie lui-même » ; « vérifie » dans l'accueil reste trop fort | **Moyen** |
| P9 | Résultat `result.signed` « Document signé – sceau {0} » quand on **annule** la boîte d'enregistrement (`SealController.kt:305-309`) | « C'est fait, mon fichier existe » | Rien n'est écrit sur disque, mais le sceau est inscrit au registre et, si la publication est activée, **déjà publié** (publication avant le choix du fichier, `SealController.kt:304`). | Absence de `result.saved` uniquement | **Moyen** |
| P10 | `publish.help` « Seuls le nom, la mention, le type de réserve et la date sont publiés, chiffrés sur le serveur » | « Personne ne peut lire mes données publiées » | Exact pour une fuite de la base ; mais la page publique est lisible par **quiconque connaît l'identifiant** (il est dans le QR, donc dans le PDF). Le marqueur « démo » est aussi publié (non mentionné). | `web.privacy` le dit côté site | Mineur |
| P11 | Case « Publier » (`publish.enable`, défaut décoché, `SealController.kt:126`) puis bouton Signer | — | Bon : opt-in, ce qui est publié est dit avant. Mais l'envoi se fait automatiquement à la signature, sans rappel près du bouton Signer de l'adresse contactée. | `publish.help` | Mineur |
| P12 | `verify.trust` affiche le code brut DSS (`INDETERMINATE`, `TOTAL_PASSED`) | Incompréhensible pour un non-spécialiste | Code anglais non traduit | `verify.trust_note` | Mineur |
| P13 | `withdraw.ok` « Retiré : la page de vérification n'existe plus. Le PDF signé reste valide. » | — | Exact et bien formulé (le QR du PDF mènera désormais à « Sceau introuvable »). | — | OK |
| P14 | `web.verify_intro` « vérifié en mémoire puis effacé » | — | Exact (`Web.kt:113-131`), vérification sans appel réseau (`Pades.kt:118`). | — | OK |

## 2. Check-list (points 1 à 10)

| # | Point | État | Constat |
|---|---|---|---|
| 1 | Ce que fait le produit, en une phrase, au premier usage | ✗ appli / ✓ site | L'appli s'ouvre sur « Ouvrez un PDF pour commencer » (`preview.empty`) sans phrase de présentation. Le site a `web.home_intro`. |
| 2 | Limites et valeur, là où l'on décide | Partiel | Démo : ✓ (rouge, au choix de la clé). Date non horodatée, QR local : ✗ ; contrôle de confiance : ✓ depuis 2026-10-07 (« non vérifié auprès d'une autorité reconnue » dit clairement) (README seulement, ou note banalisante). Site `/verifier` : ✗ (P2). |
| 3 | Données | Partiel | Publication : ✓ (`publish.help`), site : ✓ (`web.privacy`, avec l'APD). Appli : rien sur le registre local `~/Library/Application Support/Sceau/seals.json`, ni sur le certificat (avec n° de registre national, à confirmer) embarqué dans le PDF et lisible par les destinataires (`docs/rgpd.md`, constat 4). Pas de lien vers une notice de confidentialité de l'appli. Site : pas d'identité du responsable de traitement (exigée par le RGPD art. 13 avant mise en ligne). |
| 4 | Réseau et tiers | ✓ | Publication et retrait : opt-in, échecs dits (« Signé, mais pas publié… »). Vérification hors ligne, aucun appel réseau (pas d'AIA, pas d'OCSP/CRL), dite dans « À propos » (`about.network_verify`). Aucun autre contact. |
| 5 | IA | Sans objet aujourd'hui | Voir § 3 pour la génération d'armoirie envisagée. |
| 6 | Pas de schémas trompeurs | ✓ | Publication décochée par défaut ; conservation par défaut 12 mois (`Retention.DEFAULT_MONTHS`), choix visibles ; « Annuler » du PIN présent (bouton texte, moins visible que « Signer » : acceptable). Défaut « clé de démo » sans middleware : acceptable car averti en rouge. |
| 7 | Erreurs | ✓ en grande partie | Messages précis et actionnables (PIN, carte bloquée, middleware, PDF déjà signé, chevauchement). Manques : enregistrement annulé (P9) ; `error.unexpected` affiche le message technique brut (`SealController.kt:313`, cf. `docs/rgpd.md` constat 5). |
| 8 | Version et changements | ✗ | Version 1.0.0 seulement dans le build ; affichée nulle part (ni fenêtre, ni menu, ni site). Pas de notes de version. Le titre de fenêtre est « Sceau ». |
| 9 | Qui contacter | ✗ | Aucun responsable, aucune adresse, aucun canal de signalement (sécurité, accessibilité, données), ni dans l'appli ni sur le site. `vendor = "Sceau"` (`desktopApp/build.gradle.kts:41`). |
| 10 | Mentions prévues ailleurs | ✗ | Pas d'écran « À propos » ni de menu ; pas de `docs/conformite.md` (skill `mention-conformite`), pas de `docs/securite.md` (pourtant cité par `CLAUDE.md`), pas de `THIRD-PARTY-NOTICES` alors que l'appli embarque DSS (LGPL 2.1), PDFBox, ZXing… (skill `propriete-intellectuelle-licences`), pas de déclaration d'accessibilité (skill `accessibilite`). |

## 3. Usages d'IA

| Usage | Statut | Signalement |
|---|---|---|
| Aucun dans le produit (appli, site) | — | Rien à afficher sur ce point, sinon la mention de conformité (ci-dessous). |
| Contrôle RGPD / sécurité par des agents IA | Processus de développement | À annoncer via la mention « Contrôle de conformité » (skill `mention-conformite`) : modèle, date, constats ouverts — et dire que ce contrôle **n'est pas une certification ni un audit**. |
| Génération d'armoirie par IA | **Envisagée** | Voir ci-dessous. |

**Si l'armoirie est générée par IA (AI Act, règlement (UE) 2024/1689, art. 50) :**
- Art. 50(2) (fournisseur d'un système qui génère des images) : marquage **lisible par machine** du dessin produit
  (métadonnées C2PA / IPTC `DigitalSourceType = trainedAlgorithmicMedia` dans le PNG du dessin ; le cachet dans le PDF
  peut porter une indication équivalente dans les métadonnées de l'image). Si Sceau appelle un modèle tiers, vérifier ce
  que le fournisseur marque déjà et ne pas l'effacer en recompressant l'image.
- Avant la génération : « Le dessin sera créé par une intelligence artificielle (<nom du service/modèle>). Votre
  description sera envoyée à <service, pays> » — opt-in, avec l'envoi réseau annoncé (point 4) et `docs/rgpd.md` à jour.
- Sur l'aperçu de l'armoirie : « Dessin généré par IA ». Laisser l'utilisateur le retoucher ou le remplacer.
- Avertir que le dessin généré peut ressembler à une armoirie, un logo ou un emblème existant ; ne pas reproduire
  d'armoiries officielles (renvoi skill `propriete-intellectuelle-licences`).
- L'art. 50(4) (deepfakes) ne s'applique a priori pas à un dessin décoratif ; une mention visible reste recommandée.
- **Date d'application** (recherche en ligne du 2026-10-07, sources secondaires) : les obligations de l'art. 50
  s'appliquent depuis le **2 août 2026** ; le « Digital Omnibus » sur l'IA aurait accordé jusqu'au **2 décembre 2026**
  pour le marquage lisible par machine des systèmes génératifs **déjà sur le marché avant le 2 août 2026** — ce délai ne
  bénéficierait pas à une fonctionnalité lancée après. **À confirmer au Journal officiel** avant la mise en œuvre.

## 4. Constats priorisés

### Élevé
1. **« Signature intacte – <nom> » sans contrôle d'identité** (P1, P2). Proposition : séparer les deux informations et
   ne plus banaliser INDETERMINATE.
   - `verify.intact` → « Document intact depuis la signature. »
   - nouveau : « Nom indiqué dans le certificat : {0} — **non vérifié** : Sceau ne contrôle pas encore que ce certificat
     a été émis par une autorité reconnue (carte eID, prestataire qualifié). Pour une vérification complète, utilisez
     le validateur de l'UE (ec.europa.eu/digital-building-blocks/DSS/webapp-demo/validation). »
   - `verify.trust_note` → « Résultat « INDETERMINATE » : l'origine du certificat n'a pas été vérifiée. Un certificat
     fabriqué avec n'importe quel nom donnerait le même résultat. »
   - Site `/verifier` : afficher les mêmes lignes que l'appli (`Web.kt:152-156`), plus l'avertissement démo si le
     certificat est celui de la clé de démo.
2. **QR vers localhost dans des PDF définitifs** (P3). Proposition : au moment de signer avec une adresse locale,
   afficher près du bouton « Signer » : « Le QR de ce document mène à une adresse locale (localhost) : il ne
   fonctionnera pour personne d'autre que vous, et ce document ne pourra pas être corrigé ensuite. » ; idéalement,
   réserver les adresses locales à la clé de démo, ou permettre un cachet sans QR tant que le site public n'existe pas.
3. **Pas de version, d'« À propos », de contact** (check-list 8, 9, 10). Proposition : menu macOS « Sceau → À propos
   de Sceau » avec le texte du § 5 ; même contenu (version du serveur, contact, responsable) en pied de page du site
   avant toute mise en ligne.

### Moyen
4. **Date non certifiée** (P4) : sur le résultat de signature et sur la page web, ajouter « Date donnée par l'horloge de
   l'ordinateur du signataire, sans horodatage par un tiers. »
5. **Valeur juridique et effets des réserves** (P5, P6) : une ligne près de la mention : « Sceau explique les effets
   habituels de ces mentions ; ce n'est pas un conseil juridique. En cas d'enjeu, consultez un juriste. » Dans le
   README, nuancer « Ce qui donne la valeur légale » (B-B, chemin carte non testé).
6. **Démo invisible pour le destinataire** (P7) : ajouter au cachet une ligne « DÉMONSTRATION – sans valeur légale »
   quand la clé de démo est utilisée (texte signé, donc i18n + `StampText`).
7. **Site qui « vérifie »** (P8) : `web.home_intro` → « Ce site affiche ce que le signataire a publié pour un sceau, et
   vérifie l'intégrité d'un PDF signé que vous déposez. » ; sur la page de sceau : « Informations publiées par le
   signataire, non vérifiées par ce site. »
8. **Enregistrement annulé** (P9) : message « Signé, mais **pas enregistré** : aucun fichier n'a été écrit » (+ « déjà
   publié : pensez à le retirer » le cas échéant) ; idéalement publier après l'enregistrement.
9. **Données côté appli** (check-list 3) : dans « À propos », dire où est le registre local et que le PDF signé contient
   le certificat complet ; avertissement avant la première signature eID (`docs/rgpd.md` constat 4). Identité du
   responsable de traitement sur le site avant mise en ligne.

### Mineur
10. Phrase de présentation au premier lancement (`preview.empty` → « Sceau signe vos PDF avec votre carte eID et y
    appose un cachet. Ouvrez un PDF pour commencer. »).
11. `publish.help` : « … visibles par toute personne qui scanne le QR ; le marqueur « démonstration » est aussi publié. »
12. Traduire les indications DSS (`INDETERMINATE` → « origine non vérifiée », `TOTAL_PASSED` → « certificat reconnu »).
13. Masquer les détails techniques de `error.unexpected` (et `SERIALNUMBER=`), proposer « Signalez-le à <contact> ».
14. Créer `docs/conformite.md`, `docs/securite.md`, `THIRD-PARTY-NOTICES` (DSS LGPL 2.1 : avis et possibilité de
    remplacer la bibliothèque) et la déclaration d'accessibilité, liés depuis « À propos ».

## 5. Écran « À propos » (texte proposé)

> **Sceau** — version 1.0.0 (<date de build>)
>
> Sceau signe vos PDF avec votre carte d'identité belge (eID) et y appose un cachet visible : votre nom, votre mention
> (« Pour accord »…), vos réserves éventuelles en annexe et un QR code de vérification.
>
> **Ce que vaut la signature**
> - Avec la carte eID, la signature est faite par la clé de signature de votre carte (signature électronique
>   qualifiée au sens d'eIDAS). Sceau ne donne pas de conseil juridique : les effets des mentions et réserves expliqués
>   dans l'appli sont généraux.
> - La date est celle de votre ordinateur ; elle n'est pas horodatée par un tiers (niveau PAdES B-B).
> - La **clé de démonstration** produit une vraie signature technique, **sans aucune valeur légale**.
>
> **Ce que vaut la vérification**
> - Sceau vérifie que le document n'a pas été modifié depuis la signature.
> - Sceau lit le nom inscrit dans le certificat mais **ne vérifie PAS** qu'il vient d'une autorité reconnue : ce nom peut être
>   fabriqué par n'importe qui. Pour une vérification complète, utilisez le validateur de l'Union européenne.
>   Essayé avec une vraie carte eID : non, pas encore.
>
> **Réseau et données**
> - Sceau ne contacte aucun serveur, sauf si vous cochez « Publier » (le nom, la mention, le type de réserve et la
>   date sont alors envoyés à l'adresse de vérification indiquée, et conservés pour la durée choisie).
> - La vérification d'un PDF se fait sur votre ordinateur, hors ligne : aucun serveur n'est contacté.
> - Le PDF signé contient votre certificat eID, lisible par ceux à qui vous l'envoyez.
> - Sceau garde la liste de vos sceaux dans `~/Library/Application Support/Sceau/seals.json` (identifiant, empreinte,
>   mention, date). Aucune télémétrie, aucune mesure d'audience.
> - Le site de vérification n'est pas encore en ligne : le QR des documents signés aujourd'hui avec une adresse locale
>   ne fonctionnera que sur votre ordinateur.
>
> **Contact** — <nom du responsable>, <adresse e-mail> · Signaler un problème de sécurité, d'accessibilité ou de
> données : <adresse>.
>
> Contrôle de conformité : RGPD et sécurité contrôlés par des agents IA (<modèle>), dernière vérification <date> ;
> ce contrôle n'est ni une certification ni un audit. · Licences des composants tiers · Déclaration d'accessibilité ·
> Notes de version.

Sur le site, le même bloc réduit en pied de page : version du serveur, responsable et contact, lien « Confidentialité »
(texte actuel `web.privacy` + identité du responsable), limites de la vérification.

## 6. Historique des revues
- 2026-10-07 : première revue (version 1.0.0, site local). 3 élevés, 6 moyens, 5 mineurs. Aucun correctif appliqué
  (en attente d'accord).
