# Contrôle de conformité – Sceau
Source unique de la mention publique (README, écran « À propos », pied de page du site). Ne modifier qu'après un passage
réel des agents de contrôle. Les valeurs sont reprises dans le code par `Conformity` (`core/.../Product.kt`) : mettre à
jour les deux ensemble.

| | RGPD | Sécurité (OWASP) |
|---|---|---|
| Dernière vérification | 2026-10-11 | 2026-10-11 |
| Modèle | Claude Sonnet 5.5 (claude-sonnet-5-5) | Claude Opus 5.5 (claude-opus-5-5) pour la 1.1.0, Claude Sonnet 5.5 (claude-sonnet-5-5) pour la 1.2.0 |
| Résultats | [docs/rgpd.md](rgpd.md) | [docs/securite.md](securite.md) |
| Constats ouverts | élevé 0 · moyen 4 · mineur 9 | critique 0 · élevé 1 · moyen 8 · mineur 8 |

⚠ 1 constat de sécurité de gravité élevée ouvert, en cours de traitement (installateurs non signés, empreintes servies
par le même serveur) — voir [docs/securite.md](securite.md).

Qualification réglementaire : 2026-10-11, Claude Opus 5.5 (claude-opus-5-5) ([qualification](qualification-reglementaire.md)).
Transparence, accessibilité, licences : dernier contrôle complet le 2026-10-07 ([transparence](transparence.md),
[accessibilité](accessibilite.md), [licences](licences.md)) ; licences mises à jour le 2026-10-11 (changement de licence).

Contrôle automatisé par IA : ni certification, ni audit juridique, ni test d'intrusion.

## Historique
- 2026-10-07 : contrôle RGPD, transparence, accessibilité, licences, qualification (Claude Opus 5.5) ; correctifs des lots A, B, C appliqués le même jour (constats RGPD 4 corrigé, 1 mineur ouvert).
- 2026-10-11 : premiers contrôles par les sous-agents `rgpd` et `securite` (Claude Sonnet 5.5) avant la mise en ligne puis avant la distribution publique ; qualification réglementaire (Claude Opus 5.5). Correctifs du jour : contournement du limiteur, taille des corps, PDF complété après signature, notice, code de retrait effacé à l'échéance, actions épinglées, jeton d'administration régénéré.
- 2026-10-11 (version 1.1.0) : `rgpd` (Claude Sonnet 5.5) et `securite` (Claude Opus 5.5, conception cryptographique) ; constat élevé « horodatage dit certifié sans vérification » corrigé avant mise en ligne (ancre BOSA épinglée), textes inexacts corrigés, clé d'accès retirée du registre local.
- 2026-10-11 (version 1.2.0, lien page ↔ PDF) : `rgpd` et `securite` (Claude Sonnet 5.5) ; faux « document scellé » pour un PDF complété ensuite, corrigé avant mise en ligne.
