# Sécurité – Sceau
Dernière vérification : 2026-10-07 (auto-contrôle de l'agent de développement ; le sous-agent `securite` n'est pas encore
passé) · Référentiel : OWASP Top 10 (édition 2025), ASVS niveau 2

## Surface d'attaque
| Entrée | Qui peut l'atteindre | Contrôles |
|---|---|---|
| `POST /verifier` (PDF déposé) | Tout internaute (site public à terme) | 20 Mo max ; PDF traité en mémoire (jamais écrit sur disque), octets écrasés après réponse ; erreurs génériques ; vérification **sans aucun réseau** (voir « SSRF ») |
| `GET /V/<ID>`, `GET /` | Tout internaute | Identifiant validé par expression (`SEAL_ID`), recherche par HMAC, 404 identique pour « absent » et « expiré » ; HTML échappé (kotlinx.html) |
| `POST/DELETE /api/seals` | L'appli bureau (jeton Bearer) | Jeton ≥ 32 car., comparaison en temps constant ; réponses sans détail |
| PDF ouvert dans l'appli bureau | L'utilisateur | Lecture locale ; vérification identique à `/verifier` |
| Carte eID (PKCS#11) | L'utilisateur | PIN en mémoire seulement, effacé après usage |

## SSRF (OWASP A10)
**Menace.** Les adresses AIA (certificat émetteur), OCSP et CRL sont écrites dans les certificats embarqués dans le PDF
déposé, donc choisies par l'attaquant : sans précaution, un certificat forgé ferait appeler au serveur
`http://169.254.169.254/` (métadonnées cloud), un service interne, ou servirait à scanner un réseau.

**Mesure.** `PadesVerifier.offlineVerifier()` : AIA coupé (`aiaSource = null`), aucune source OCSP ni CRL ; la vérification
ne fait **aucun appel réseau**, quel que soit le PDF. Les PDF PAdES embarquent leur chaîne, rien n'est perdu.
*Preuve* : `PadesVerifierTest` (« la vérification ne suit jamais une adresse inscrite dans un certificat du document »).
Conséquence assumée : le certificat n'est jamais rattaché à une autorité reconnue (une signature eID apparaît INDETERMINATE,
affichée « non vérifié »).

## Actifs et menaces
| Actif | Menace | Mesure |
|---|---|---|
| Honnêteté du résultat | Un faux certificat présenté comme reconnu | Règle unique dans `core` (`TrustDisplay`) : « reconnu » seulement si DSS conclut `TOTAL_PASSED`, impossible hors ligne ; sinon « non vérifié auprès d'une autorité reconnue » |
| Serveur (réseau interne, métadonnées cloud) | SSRF par certificat forgé | Voir ci-dessus |
| Disponibilité du serveur | PDF volumineux | 20 Mo max |
| Données personnelles des signataires | Journaux DSS (noms, n° de registre) | `eu.europa.esig: OFF` dans `application.yaml` |

## Constats ouverts
| Gravité | Constat | Proposition | Statut |
|---|---|---|---|
| Mineur | Pas de limitation de débit sur `/verifier` | À ajouter avant la mise en ligne (déjà noté au README) | Ouvert |
| Info | Aucune vraie signature eID testée | Essayer avec la carte de l'utilisateur | Ouvert |

## Décisions
- 2026-10-07 : vérification hors ligne, intégrité seule, aucun appel réseau (anti-SSRF).
- Décision 2026-10-07 : validation par listes de confiance UE abandonnée par l'utilisateur (le code et ses garde-fous, dont
  `OutboundGuard`, ont été retirés ; ils ne protégeaient que cette fonctionnalité).
