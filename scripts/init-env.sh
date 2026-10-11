#!/bin/sh
# Génère .env (jamais commité) avec des secrets aléatoires : boucle locale, et VM de production (lancé par deploy.sh).
# Ne remplace pas un .env existant : changer la clé maîtresse rendrait illisibles les sceaux déjà publiés.
#
# SCEAU_ADMIN_TOKEN : jeton de l'administrateur du site, pour retirer un sceau abusif signalé. Il ne sert pas à publier
# (publication ouverte depuis le 2026-10-11) et ne va jamais dans l'appli. Il se relit sur la machine, dans .env.
set -eu
cd "$(dirname "$0")/.."
if [ -f .env ]; then
  # Migration unique : avant le 2026-10-11, un jeton commun SCEAU_PUBLISH_TOKEN servait à publier ; il a été affiché
  # et copié dans des appli. Il est supprimé, et le jeton d'administration est tiré à neuf (jamais l'ancienne valeur).
  if grep -q '^SCEAU_PUBLISH_TOKEN=' .env; then
    sed -i.bak '/^SCEAU_PUBLISH_TOKEN=/d' .env && rm -f .env.bak
    echo "SCEAU_ADMIN_TOKEN=$(openssl rand -hex 24)" >> .env
    echo ".env : ancien jeton de publication supprimé, nouveau SCEAU_ADMIN_TOKEN généré."
  else
    echo ".env existe déjà, inchangé."
  fi
  exit 0
fi
umask 077   # .env lisible par son seul propriétaire
{
  echo "SCEAU_DB_PASSWORD=$(openssl rand -hex 24)"
  echo "SCEAU_MASTER_KEY=$(openssl rand -base64 32)"
  echo "SCEAU_ADMIN_TOKEN=$(openssl rand -hex 24)"
} > .env
echo ".env créé (secrets lisibles par son seul propriétaire)."
