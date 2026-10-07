# Accessibilité – Sceau

Dernier contrôle : **7 octobre 2026**. Méthode : relecture du code fichier par fichier (check-list du skill
`accessibilite`), calcul des contrastes avec la formule WCAG 2.x (luminance relative sRGB) sur les couleurs réellement
définies (CSS, `StampImage`, jetons Material 3 1.9.0 extraits du jar `material3-desktop-1.9.0`), inspection du HTML
réellement servi par la boucle locale Docker (`/`, `/verifier`, `/V/AAAAAAAAAAAA`, en `fr` / `nl` / `de`).
**Non fait** : parcours VoiceOver réel, parcours clavier réel dans l'appli, axe-core, zoom 200 % mesuré, page d'un sceau
publié (aucune donnée publiée pour ce contrôle : relue sur le code seulement).

## Suivi des correctifs (2026-10-07)

| # | Constat | Statut |
|---|---|---|
| 1 | Placement au clavier | **Corrigé 2026-10-07** : cadre focusable déplacé aux flèches (Maj = grand pas, `Placement.keyStepPt/moved`) et quatre positions prédéfinies (`Placement.atPosition`). |
| 2 | Position et page invisibles au lecteur d'écran | **Corrigé 2026-10-07** : « Page 2 sur 3 » (aperçu), « Cachet, page 2, en bas à droite, taille 120 % » (cadre, aussi en texte, annoncé). |
| 3 | QR sans alternative textuelle | **Corrigé 2026-10-07** : ligne « Vérifier : hôte/v/ID » sur le cachet quand elle tient (≤ 40 caractères) ; sinon champ « Identifiant du sceau » sur l'accueil du site (`/V?id=…`). |
| 4 | Bouton du site en sombre | **Corrigé 2026-10-07** : `--on-accent:#12161d` (7,14:1). |
| 5 | Champ PIN sans nom | **Corrigé 2026-10-07** : libellé « Code PIN ». |
| 6 | Boutons ◀ ▶ | **Corrigé 2026-10-07** : noms « Page précédente / suivante ». |
| 7 | Case « Publier » | **Corrigé 2026-10-07** : `toggleable` + `Role.Checkbox`, texte cliquable. |
| 8 | Boîte PIN au clavier | **Corrigé 2026-10-07** : focus initial, Entrée valide, Échap annule. |
| 9 | Messages d'état | **Corrigé 2026-10-07** : `liveRegion` (assertif pour erreur et signature invalide). |
| 10 | Curseur de taille | **Corrigé 2026-10-07** : nom accessible. |
| 11 | Cadre en sombre | **Corrigé 2026-10-07** : couleur fixe #6750A4 (6,44:1), focus épaissi. |
| 12 | Annexe non balisée | **Ouvert** (volontairement reporté). |
| 13 | Cachet = image sans alternative dans le PDF | **Ouvert** (volontairement reporté ; l'adresse en texte du cachet n'est pas dans la structure du PDF). |
| 14 | Grille `dl` à 320 px | **Corrigé 2026-10-07** (empilement sous 30 rem). |
| 15, 16, 18 | `<main>`, erreur reliée au champ et titre « Erreur – », lien de retour sur la 404 | **Corrigés 2026-10-07** (+ titre `h2` « Résultat », 17). |
| 19–24 | Autres mineurs | Ouverts (22 `selectableGroup`, 23 focus, 24 zoom). |

Non vérifié au lecteur d'écran réel : toutes les corrections ci-dessus sont faites sur le code, le parcours VoiceOver
reste à faire.

## Référentiel visé

**WCAG 2.2 niveau AA**, tel que repris par la norme européenne **EN 301 549** (chapitre 9 pour le web, 11 pour le
logiciel non web, 10 pour les documents).

## Cadre légal probable

`docs/qualification-reglementaire.md` n'existe pas encore : qualification à faire (skill `qualification-reglementaire`).
En attendant, lecture probable :

- **European Accessibility Act** (directive 2019/882, transposée en Belgique, applicable depuis le 28 juin 2025) : il
  vise des produits et services listés (commerce électronique, services bancaires, livres numériques, transport,
  communications…). Une appli de signature de PDF distribuée gratuitement par un particulier et un site de vérification
  sans transaction **ne semblent pas** entrer dans ces catégories ; ce serait à revoir si Sceau devenait un service
  commercial (vente, abonnement) ou intégré à un service bancaire ou de commerce.
- **Directive 2016/2102** (secteur public) : non applicable tant que l'éditeur n'est pas un organisme public.
- Conséquence : pas d'obligation de déclaration d'accessibilité identifiée à ce jour ; WCAG 2.2 AA reste visé parce
  que signer un document (et vérifier une signature) ne doit exclure personne, en particulier les personnes aveugles ou
  malvoyantes, nombreuses parmi les usagers de l'eID.

## État par écran

| Écran / document | État | Résumé |
|---|---|---|
| Appli bureau – colonne de réglages (`App.kt`) | Partiel | Choix radio bien exposés ; case « Publier », champ PIN, curseur sans nom accessible ; messages d'état non annoncés. |
| Appli bureau – aperçu de page et placement du cachet | **Non conforme** | Placement uniquement à la souris (clic), page et position non annoncées, boutons ◀ ▶ sans nom. |
| Appli bureau – boîte PIN | Partiel | Champ sans libellé, pas de focus initial, pas de validation par Entrée. |
| Site – accueil `/` | Conforme (à confirmer à l'outil) | `lang`, `h1`, titre, lien explicite. Pas de `<main>`. |
| Site – `/verifier` | Partiel | Libellé englobant correct ; bouton à 2,54:1 en mode sombre. |
| Site – page d'un sceau `/V/<ID>` | Partiel (code) | `dl/dt/dd` sémantiques ; grille à deux colonnes fragile à 320 px ; bouton du formulaire non concerné. |
| Site – 404 sceau introuvable | Conforme, mineur | Titre et `h1` explicites ; aucun lien de retour. |
| PDF – annexe de réserves (`PdfFiles.kt`) | Partiel | Vrai texte (Helvetica, extractible) ; PDF non balisé, pas de langue ni de titre. |
| PDF – cachet visible (`StampImage.kt`) | Partiel | Contrastes bons ; image de texte sans alternative ; adresse du QR absente en clair. |

## Contrastes calculés

Seuils : texte 4,5:1 (3:1 pour ≥ 18 pt ou 14 pt gras) ; éléments graphiques et bords de contrôles 3:1.

| Paire | Rapport | Verdict |
|---|---|---|
| Site clair : `--text` #1c2330 sur `--card` #fff | 15,76:1 | OK |
| Site clair : `--muted` #5b6475 sur #fff (dt, pied de page, `.muted`) | 5,96:1 | OK |
| Site clair : `--accent` #1f5fbf (liens) sur #fff | 6,09:1 | OK |
| Site clair : `--error` #b42318 / `--ok` #1b7f3b sur #fff | 6,57:1 / 5,07:1 | OK |
| Site clair : texte sur `--warn` #fff4d6 | 14,38:1 | OK |
| Site clair : bouton #fff sur `--accent` #1f5fbf | 6,09:1 | OK |
| Site sombre : `--text` #e6e9ef sur `--card` #1b212b | 13,29:1 | OK |
| Site sombre : `--muted` #9aa3b2 / `--accent` #6ea2ff sur #1b212b | 6,36:1 / 6,37:1 | OK |
| Site sombre : `--error` #ff8a80 / `--ok` #6fd08c sur #1b212b | 7,08:1 / 8,53:1 | OK |
| Site sombre : texte sur `--warn` #3a2f12 | 10,82:1 | OK |
| **Site sombre : bouton #fff sur `--accent` #6ea2ff** | **2,54:1** | **Échec 1.4.3** |
| Cachet : `INK` #1c2330 sur blanc (nom, mention, en gras) | 15,76:1 | OK |
| Cachet : `MUTED` #5b6475 sur blanc (autres lignes, cadre) | 5,96:1 | OK |
| Appli M3 clair : `onSurface` #1d1b20 sur `background` #fef7ff | 16,23:1 | OK |
| Appli M3 clair : `onSurfaceVariant` #49454f (Hint) sur `background` / `surfaceVariant` #e7e0ec / Card #e6e0e9 | 8,88 / 7,24 / 7,21:1 | OK |
| Appli M3 clair : `error` #b3261e sur `background` / Card | 6,21 / 5,04:1 | OK |
| Appli M3 clair : `primary` #6750a4 (TextButton ◀ ▶) sur `surfaceVariant` | 4,99:1 | OK |
| Appli M3 clair : `onPrimary` sur `primary` (Button) | 6,44:1 | OK |
| Appli M3 clair : `outline` #79747e (bords de champs) sur `background` | 4,33:1 | OK (≥ 3:1) |
| Appli M3 clair : cadre et poignée du cachet `primary` sur la page blanche | 6,44:1 | OK |
| Appli M3 sombre : `onSurfaceVariant` #cac4d0 sur `background` #141218 / `surfaceVariant` #49454f | 10,91 / 5,48:1 | OK |
| Appli M3 sombre : `error` #f2b8b5 sur `background` / Card #36343b | 10,89 / 7,19:1 | OK |
| Appli M3 sombre : `onPrimary` #381e72 sur `primary` #d0bcff | 7,71:1 | OK |
| **Appli M3 sombre : cadre et poignée du cachet `primary` #d0bcff sur la page PDF blanche** | **1,70:1** | **Échec 1.4.11** |

Les couleurs ne portent jamais seules l'information : chaque erreur ou avertissement est aussi un texte explicite
(« Signature INVALIDE… », « QR illisible… », « Attention : … »).

## Constats

### Élevé

1. **Placement du cachet impossible au clavier** (WCAG 2.1.1) – `App.kt:314` (`detectTapGestures` seul moyen de
   déplacer le cachet), `SealController.kt:216` (`placeStamp` ne reçoit que des coordonnées de clic). Sans souris, le
   cachet reste à la position par défaut de la dernière page (`SealController.kt:207`) : impossible de signer à un autre
   endroit ou sur une autre page, et une signature existante qui occupe cet endroit bloque la signature
   (`problem.stamp_overlaps`).
   *Correctif* : rendre le cadre du cachet focusable (`Modifier.focusable()` + `onKeyEvent`) et le déplacer aux
   flèches (pas de quelques points, Maj+flèche pour un grand pas), avec une fonction core `Placement.moved(rect, page,
   dx, dy)` testée ; ajouter un bouton « Placer le cachet sur cette page » et quelques positions prédéfinies (bas
   droite, bas gauche, à côté de la dernière signature) sous forme de choix radio. Le redimensionnement a déjà son
   alternative clavier : le curseur (`App.kt:345`), qui satisfait aussi 2.5.7 pour la poignée.
2. **Position du cachet et contenu de la page invisibles pour un lecteur d'écran** (1.1.1, 1.3.1) – `App.kt:316`,
   `App.kt:326` (`contentDescription = null` sur la page et le cachet) et aucun texte ne dit où se trouve le cachet.
   *Correctif* : `semantics { contentDescription = "Cachet sur la page 3 de 4, en bas à droite" ; stateDescription =
   "taille 100 %" }` sur le cadre (texte i18n calculé par une fonction core qui situe le rectangle en tiers de page),
   et ce même texte affiché en clair sous l'aperçu.
3. **QR sans alternative textuelle complète** (1.1.1 ; recommandation du skill pour les images à forte valeur) –
   `StampText.kt:22` n'imprime que « Sceau <ID> », pas l'adresse encodée dans le QR ; le site n'offre aucun champ pour
   saisir un identifiant (`Web.kt:76-79` : accueil sans formulaire). Une personne qui ne peut pas scanner (malvoyante
   avec une copie papier, pas de smartphone) ne peut pas retrouver la page sans connaître le schéma `/v/<id>`.
   *Correctif* : ajouter une ligne courte « Vérifier : <hôte>/v/<ID> » au cachet (ou remplacer la ligne « Sceau <ID> »),
   et un formulaire « Identifiant du sceau » sur `/` qui redirige vers `/v/<id>`.
4. **Bouton du site illisible en mode sombre** (1.4.3) – `style.css:16` (`color:#fff`) avec `--accent:#6ea2ff`
   (`style.css:3`) : 2,54:1. *Correctif* : en sombre, texte du bouton `#12161d` sur `#6ea2ff` (7,14:1), par exemple
   via une variable `--on-accent` définie dans les deux thèmes.
5. **Champ PIN sans nom accessible** (1.3.1, 3.3.2, 4.1.2) – `App.kt:402-406` : `OutlinedTextField` sans `label` ;
   le texte d'invite (`App.kt:401`) n'est pas relié. VoiceOver annonce « champ de texte sécurisé » sans dire lequel, sur
   l'étape la plus sensible (trois erreurs bloquent la carte).
   *Correctif* : `label = { Text(c.tr(K.PIN_TITLE)) }` (ou une clé `field.pin`), `supportingText` pour
   l'avertissement, et voir le constat 8 pour le focus et la touche Entrée.

### Moyen

6. **Boutons « ◀ ▶ » sans libellé** (1.1.1, 2.4.6, 4.1.2) – `App.kt:296`, `App.kt:298` : le lecteur d'écran lit le
   nom Unicode du caractère (« triangle noir pointant vers la gauche ») ou rien. *Correctif* : `Modifier.semantics {
   contentDescription = c.tr(K.PREVIEW_PREVIOUS / PREVIEW_NEXT) }` (nouvelles clés « Page précédente » / « Page
   suivante » dans les trois langues), ou icônes `Icons.AutoMirrored…` avec `contentDescription`.
7. **Case « Publier » sans libellé relié, texte non cliquable** (1.3.1, 4.1.2, 2.5.8) – `App.kt:192-195` : `Checkbox`
   et `Text` voisins mais distincts. *Correctif* : même motif que `Choice` : `Row(Modifier.toggleable(value, role =
   Role.Checkbox, onValueChange = …))` contenant `Checkbox(checked, onCheckedChange = null)` et le texte.
8. **Boîte PIN peu utilisable au clavier** (2.1.1, 2.4.3) – `App.kt:395-413` : pas de `FocusRequester` (il faut
   tabuler jusqu'au champ), pas de `keyboardActions` (Entrée ne valide pas), Échap ne ferme pas. *Correctif* : focus
   initial sur le champ (`LaunchedEffect` + `requestFocus`), `KeyboardActions(onDone = …)` quand le PIN est assez long,
   `onPreviewKeyEvent` pour Échap → annuler.
9. **Messages d'état non annoncés** (4.1.3) – `App.kt:152`, `App.kt:241-246` (signature en cours, erreur),
   `App.kt:259` (résultat de publication), `ResultSection` (`App.kt:250-281`) : textes qui apparaissent sans
   `liveRegion`. Un utilisateur de VoiceOver ne sait pas que la signature a réussi, échoué ou qu'elle attend la carte.
   *Correctif* : `Modifier.semantics { liveRegion = LiveRegionMode.Polite }` sur ces textes (`Assertive` pour
   `c.error` et « Signature INVALIDE »).
10. **Curseur « Taille du cachet » sans nom accessible** (1.3.1, 4.1.2) – `App.kt:344-351` : le libellé est un `Text`
    voisin. Le `Slider` Material 3 gère les flèches (support clavier intégré, à confirmer manuellement). *Correctif* :
    `Modifier.semantics { contentDescription = c.tr(K.STAMP_SIZE) }` sur le `Slider` (la valeur en % est déjà
    exposée par le composant).
11. **Cadre et poignée du cachet à 1,70:1 en mode sombre** (1.4.11) – `App.kt:324`, `App.kt:367` :
    `colorScheme.primary` (#d0bcff en sombre) dessiné sur la page PDF, qui reste blanche. *Correctif* : une couleur
    fixe indépendante du thème pour ce qui se superpose à la page (ex. #6750a4, 6,44:1 sur blanc), ou un double trait
    clair/foncé.
12. **Annexe de réserves non balisée** (EN 301 549 ch. 10, 1.3.1, 3.1.1) – `PdfFiles.kt:56-108` : pages ajoutées sans
    structure (`StructTreeRoot`, `MarkInfo`), sans `/Lang` ni titre ; si le PDF d'origine est balisé, l'annexe y
    devient un contenu « hors structure ». Le texte est réel et extractible (bon point), donc un lecteur d'écran le
    lit dans l'ordre d'écriture la plupart du temps. *Correctif* : avec PDFBox, contenu marqué (`beginMarkedContent`
    avec MCID) sous des éléments `H1` / `P`, `/Lang` = langue de l'interface, `MarkInfo /Marked true` ; au minimum
    poser `/Lang` et le titre si le document n'en a pas. Avant la signature uniquement (comme l'annexe elle-même).
13. **Cachet = image de texte sans alternative dans le PDF** (1.1.1, 1.4.5) – `StampImage.kt:38-77` rend tout le
    texte en PNG ; seul `/Reason` (mention, lisible dans le panneau des signatures) en porte une partie. *Correctif* :
    créer le champ de signature avec PDFBox avant le hachage, avec `/TU` (infobulle, nom accessible du champ) et
    `/Contents` reprenant les lignes du cachet et l'adresse de vérification, puis faire signer ce champ existant par DSS
    (paramètre de nom de champ) ; à tester contre la vérification PAdES existante.
14. **Grille `dl` fragile en largeur 320 px** (1.4.10) – `style.css:8` (`grid-template-columns:max-content 1fr`) : à
    320 px il reste ~250 px utiles ; le libellé « Signé électroniquement par » en `max-content` écrase la colonne des
    valeurs (nom long sur une seule « colonne » étroite). *Correctif* : `@media (max-width: 30rem) { dl { display:block }
    dd { margin-bottom:8px } }`.

### Mineur

15. **Pas de repère `<main>`** (1.3.1, 2.4.1) – `Web.kt:171-176` : `div.page`. *Correctif* : `main("page") { … }`.
16. **Erreur de formulaire non reliée au champ et absente du titre** (3.3.1) – `Web.kt:148` : le texte d'erreur est
    clair mais placé après le formulaire, sans `aria-describedby`, et le `<title>` reste « Vérifier un PDF signé ».
    *Correctif* : préfixer le titre par « Erreur – », placer l'erreur avant le formulaire (ou `role="alert"` – le site
    n'ayant pas de script, l'ordre suffit).
17. **Résultats de vérification sans titre de section** (1.3.1, 2.4.6) – `Web.kt:149-157` et `App.kt:264-279` :
    un `h2` « Résultat » permettrait d'y sauter directement au lecteur d'écran.
18. **404 sans lien de retour** (2.4.5) – `Web.kt:89` : ajouter le lien « Vérifier un PDF signé » / l'accueil.
19. **Poignée de redimensionnement 14 dp** (2.5.8) – `App.kt:366` : sous 24 px, mais l'exception « fonction équivalente »
    s'applique (curseur). L'agrandir à 24 dp faciliterait le geste.
20. **Petits caractères du cachet** – `StampImage.kt:28-30` : 4,3 à 7,2 pt à l'échelle par défaut, l'identifiant
    étant en `MUTED`. Hors WCAG pour l'impression, mais un identifiant à recopier mérite au moins ~6 pt et l'encre
    foncée.
21. **Noms de langue lus dans la langue de l'interface** (3.1.2) – `App.kt:229` : « Nederlands » prononcé à la
    française. Compose desktop n'expose pas la langue d'un nœud ; à accepter (dérogation) ou ajouter le nom traduit.
22. **Groupe de choix radio non déclaré** – `App.kt:128-130`, `App.kt:209-211`, `App.kt:228-231` : ajouter
    `Modifier.selectableGroup()` au conteneur de chaque groupe pour que le lecteur d'écran annonce « 1 sur 5 ».
23. **Indicateur de focus Material discret** (2.4.7) – état de focus M3 = voile de faible opacité ; à vérifier au
    clavier, renforcer par une bordure au focus sur `Choice` si peu visible.
24. **Taille du texte fixe dans l'appli** (1.4.4) – colonne de 420 dp (`App.kt:86`), pas de zoom intégré ; macOS
    n'a pas de réglage global de taille de texte suivi par Compose. *Correctif possible* : raccourcis ⌘+ / ⌘−
    appliquant un facteur à `LocalDensity.fontScale`.

## Ce qui est déjà bon

- Site : `lang` suit `Accept-Language` (`Web.kt:162`, vérifié : `fr`, `nl`, repli `fr` pour `de`), `<title>` et `h1`
  identiques et propres à chaque page, `viewport` sans blocage du zoom, HTML natif, aucun JavaScript, aucune
  animation, libellé englobant le champ fichier (`Web.kt:145`), `required` natif, liens soulignés (style du navigateur
  conservé), focus du navigateur non supprimé, mode sombre via `prefers-color-scheme`, tous les textes du site au-dessus
  de 4,5:1 (sauf le bouton en sombre), pas de délai imposé, erreurs d'envoi expliquées en texte (`Web.kt:125`, `139`).
- Appli : `Choice` (`App.kt:417-426`) est le bon motif (`selectable` + `Role.RadioButton` + `RadioButton(onClick =
  null)`, nœuds fusionnés) ; tous les champs de saisie sauf le PIN ont un `label` ; tailles de texte de la typographie
  Material (en sp) ; thème clair/sombre selon le système (`Main.kt:38`) ; contrastes Material 3 tous conformes
  (sauf le cadre du cachet en sombre) ; information jamais portée par la seule couleur ; pas de délai à la saisie du
  PIN ; dialogues natifs macOS pour ouvrir/enregistrer (accessibles par VoiceOver) ; redimensionnement par curseur en
  alternative au glisser (2.5.7) ; motif du blocage de la signature affiché en texte (`App.kt:245`).
- PDF : annexe en vrai texte (Helvetica standard, extractible, recherchable), lignes de type et d'effet de la réserve
  en toutes lettres ; cachet très contrasté (15,76:1 et 5,96:1) ; mention aussi dans `/Reason`, lisible dans le panneau
  des signatures des lecteurs PDF.

## Dérogations

Aucune acceptée à ce jour (le constat 21 en est candidat).

## Tests à ajouter

- Serveur (`VerificationSiteTest`) : assertions sur `lang`, unicité du `h1`, `<main>`, `<label>` englobant l'input.
- e2e : axe-core (`@axe-core/playwright`) sur `/`, `/verifier`, une page de sceau et la 404, en clair et en sombre.
- Appli : tests Compose (`runComposeUiTest`) via l'arbre sémantique : `onNodeWithContentDescription("Page suivante")`,
  champ PIN trouvé par son libellé, déplacement du cachet aux flèches.
- Manuel à chaque jalon : parcours complet ouvrir → placer → signer au clavier seul, puis avec VoiceOver.

## Signaler un problème

Ouvrir une issue sur le dépôt GitHub du projet (à indiquer dans le README et sur le site quand il sera public).
