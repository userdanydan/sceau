#!/bin/sh
# Déploie (ou met à jour) le site de vérification sur la VM Oracle, depuis le Mac.
#   SCEAU_HOST=<ip-publique> SCEAU_DOMAIN=<sous-domaine.duckdns.org> deploy/oracle/deploy.sh
# Les secrets sont générés SUR la VM au premier déploiement (.env en 0600) et n'en sortent jamais ; le jeton de
# publication est affiché une fois, à coller dans l'appli.
set -eu
: "${SCEAU_HOST:?adresse IP de la VM}"
: "${SCEAU_DOMAIN:?domaine du site}"
KEY="${SCEAU_SSH_KEY:-$HOME/.ssh/sceau_oracle}"
SSH="ssh -i $KEY -o StrictHostKeyChecking=accept-new ubuntu@$SCEAU_HOST"
cd "$(dirname "$0")/../.."

$SSH 'test -d /opt/sceau' || { scp -i "$KEY" deploy/oracle/setup-vm.sh "ubuntu@$SCEAU_HOST:/tmp/" && $SSH 'sh /tmp/setup-vm.sh'; }

# Seul ce que le build du serveur utilise part sur la VM (ni l'appli bureau, ni les docs, ni les secrets locaux).
rsync -az --delete -e "ssh -i $KEY" \
  --exclude build/ --exclude .gradle/ --exclude .kotlin/ --exclude .idea/ --exclude '*.iml' --exclude .env \
  gradlew gradle settings.gradle.kts build.gradle.kts gradle.properties i18n core signing server deploy scripts \
  "ubuntu@$SCEAU_HOST:/opt/sceau/"

$SSH "cd /opt/sceau && \
  if [ ! -f .env ]; then sh scripts/init-env.sh && echo 'SCEAU_DOMAIN=$SCEAU_DOMAIN' >> .env; fi && \
  sg docker -c 'docker compose --env-file .env -f deploy/oracle/compose.yaml up --build -d'"
echo "Déployé. Vérification : https://$SCEAU_DOMAIN/actuator/health"
