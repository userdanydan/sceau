#!/bin/sh
# Génère .env (jamais commité) avec des secrets aléatoires pour la boucle locale.
# Ne remplace pas un .env existant : changer la clé maîtresse rendrait illisibles les sceaux déjà publiés.
set -eu
cd "$(dirname "$0")/.."
if [ -f .env ]; then echo ".env existe déjà, inchangé."; exit 0; fi
umask 077   # .env lisible par son seul propriétaire
{
  echo "SCEAU_DB_PASSWORD=$(openssl rand -hex 24)"
  echo "SCEAU_MASTER_KEY=$(openssl rand -base64 32)"
  echo "SCEAU_PUBLISH_TOKEN=$(openssl rand -hex 24)"
} > .env
echo ".env créé. Jeton de publication à coller dans l'appli Sceau :"
grep SCEAU_PUBLISH_TOKEN .env | cut -d= -f2
