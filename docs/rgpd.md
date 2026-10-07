# RGPD – Sceau
Dernière vérification : 2026-10-07 (correctifs appliqués le même jour) · Champ : personnel (phase 1, appli locale) ; public en ligne en phase 2 (page de vérification)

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

## Exigences phase 2 (page de vérification, Oracle)
Minimisation (nom, date, mention, « avec réserves », empreinte ; ni réserves ni nom de fichier) · région UE + DPA Oracle ·
notice de confidentialité · retrait d'un sceau publié · durée de conservation · HTTPS, limitation de débit, logs sans IP complète,
aucun analytics.

## Site de vérification (boucle locale)
| Donnée | Où | Protection | Durée |
|---|---|---|---|
| Sceau publié : nom, mention, type de réserve, date, démo | Postgres `published_seal` | Chiffré AES-256-GCM (clé par sceau = HKDF(clé maîtresse, identifiant)), clé de ligne = HMAC de l'identifiant | Choisie (1–120 mois), purge horaire, retrait immédiat |
| PDF déposé pour vérification | Mémoire du serveur | Jamais écrit (seuil multipart > taille max), effacé après réponse, non journalisé | Durée de la requête |
| Jeton de publication | Trousseau macOS (appli), `.env` 0600 (serveur) | Jamais en clair dans les préférences | Jusqu'à rotation |

## Décisions
- Décision 2026-10-07 : validation par listes de confiance UE abandonnée par l'utilisateur ; la vérification reste hors ligne, sans aucun flux sortant (les flux vers la Commission, les États membres et les serveurs de révocation n'existent pas).
- 2026-10-07 : exigence utilisateur — ne prendre que le nécessaire, chiffrer le sensible, effacer à la volée, sécurité de l'entrée à l'effacement.
- 2026-10-07 : types de réserve ajoutés ; aucune nouvelle donnée personnelle (le type est enregistré avec le texte de la réserve, déjà inventorié — constat 1 inchangé).
- 2026-10-07 : contrôle RGPD systématique demandé par l'utilisateur (skill `rgpd`).
