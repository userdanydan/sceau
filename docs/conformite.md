# Contrôle de conformité – Sceau
Source unique de la mention publique (README, écran « À propos », pied de page du site). Ne modifier qu'après un passage
réel des agents de contrôle. Les valeurs sont reprises dans le code par `Conformity` (`core/.../Product.kt`) : mettre à
jour les deux ensemble.

| | RGPD | Sécurité (OWASP) |
|---|---|---|
| Dernière vérification | 2026-10-07 | aucun passage de l'agent dédié (auto-contrôle dans [`docs/securite.md`](securite.md)) |
| Modèle | Claude Opus 5.5 (claude-opus-5-5) | — |
| Résultats | [docs/rgpd.md](rgpd.md) | — |
| Constats ouverts | élevé 0 · moyen 0 · mineur 1 | — |

Revues de transparence, d'accessibilité, de licences et de qualification réglementaire : 2026-10-07, même modèle
([transparence](transparence.md), [accessibilité](accessibilite.md), [licences](licences.md),
[qualification](qualification-reglementaire.md)).

Contrôle automatisé par IA : ni certification, ni audit juridique, ni test d'intrusion.

## Historique
- 2026-10-07 : contrôle RGPD, transparence, accessibilité, licences, qualification (Claude Opus 5.5) ; correctifs des lots A, B, C appliqués le même jour (constats RGPD 4 corrigé, 1 mineur ouvert).
