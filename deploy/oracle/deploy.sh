#!/bin/sh
# Met en production le site de vérification. Lancé par le pipeline à chaque push sur main, une fois les tests verts
# (.github/workflows/ci.yml, job « deploy »), ou à la main depuis le Mac en secours :
#   SCEAU_HOST=<ip-publique> SCEAU_DOMAIN=<sous-domaine.duckdns.org> deploy/oracle/deploy.sh
# (ou `./gradlew deployProduction`, qui lance d'abord tous les tests : ciCheck).
#
#  1. refuse s'il reste des modifications non commitées : la production correspond toujours à un commit git ;
#  2. construit le jar (Gradle) puis l'image linux/arm64 qui l'emballe (deploy/oracle/Dockerfile ; architecture de
#     la VM Ampere, et des Mac Apple Silicon) ;
#  3. l'envoie par SSH (docker save | docker load), sans registre intermédiaire ;
#  4. sur la VM : génère les secrets au premier déploiement (ils n'en sortent jamais : on les relit dans
#     /opt/sceau/.env), puis redémarre avec la nouvelle image, données conservées ;
#  5. garde les 3 dernières images pour revenir en arrière :
#     ssh … "cd /opt/sceau && sed -i 's/^SCEAU_IMAGE_TAG=.*/SCEAU_IMAGE_TAG=<ancien>/' .env && docker compose --env-file .env -f deploy/oracle/compose.yaml up -d"
set -eu
: "${SCEAU_HOST:?adresse IP de la VM}"
: "${SCEAU_DOMAIN:?domaine du site}"
KEY="${SCEAU_SSH_KEY:-$HOME/.ssh/sceau_oracle}"
REMOTE="ubuntu@$SCEAU_HOST"
# Empreinte du serveur : depuis le pipeline, SCEAU_KNOWN_HOSTS désigne un fichier known_hosts qui la contient, et
# toute autre clé est refusée (un faux serveur ne recevrait ni l'image ni la configuration). Depuis le Mac, le
# known_hosts de l'utilisateur, qui la connaît depuis la première connexion.
if [ -n "${SCEAU_KNOWN_HOSTS:-}" ]; then
  SSH_OPTS="-i $KEY -o StrictHostKeyChecking=yes -o UserKnownHostsFile=$SCEAU_KNOWN_HOSTS"
else
  SSH_OPTS="-i $KEY -o StrictHostKeyChecking=accept-new"
fi
SSH="ssh $SSH_OPTS $REMOTE"
# Le domaine finit dans une commande exécutée sur la VM : seuls les caractères d'un nom de domaine sont admis.
case "$SCEAU_DOMAIN" in *[!a-z0-9.-]*|"") echo "SCEAU_DOMAIN invalide : $SCEAU_DOMAIN" >&2; exit 1 ;; esac
cd "$(dirname "$0")/../.."

if [ -n "$(git status --porcelain)" ]; then
  echo "Modifications non commitées : commite d'abord, la production doit correspondre à un commit git." >&2
  exit 1
fi
TAG="$(git rev-parse --short=12 HEAD)"

echo "1/4 Image sceau-server:$TAG (linux/arm64)…"
# Jar à jour (incrémental : immédiat si ciCheck vient de le construire), puis image qui ne fait que l'emballer.
./gradlew -q :server:bootJar
# Contexte de build minimal (le jar et le Dockerfile seulement) : .dockerignore exclut build/, et rien d'autre du
# dépôt n'a à entrer dans l'image.
CTX="$(mktemp -d)"; trap 'rm -rf "$CTX"' EXIT
mkdir -p "$CTX/server/build/libs" && cp server/build/libs/server.jar "$CTX/server/build/libs/" && cp deploy/oracle/Dockerfile "$CTX/"
docker build -q --platform linux/arm64 -t "sceau-server:$TAG" "$CTX" >/dev/null

$SSH 'test -d /opt/sceau' || { scp $SSH_OPTS -q deploy/oracle/setup-vm.sh "$REMOTE:/tmp/" && $SSH 'sh /tmp/setup-vm.sh'; }

echo "2/4 Envoi de l'image…"
docker save "sceau-server:$TAG" | gzip -1 | $SSH 'gunzip | sudo docker load -q'

echo "3/4 Configuration…"
# rsync ne crée pas les dossiers parents de la destination, et setup-vm.sh ne crée que /opt/sceau : sans ce mkdir,
# le tout premier déploiement échouait ici (« mkdir /opt/sceau/deploy/oracle failed »).
$SSH 'mkdir -p /opt/sceau/deploy/oracle /opt/sceau/scripts /opt/sceau/downloads'
rsync -az -e "ssh $SSH_OPTS" deploy/oracle/compose.yaml deploy/oracle/Caddyfile "$REMOTE:/opt/sceau/deploy/oracle/"
rsync -az -e "ssh $SSH_OPTS" scripts/init-env.sh "$REMOTE:/opt/sceau/scripts/"

echo "4/4 Redémarrage…"
$SSH "cd /opt/sceau && \
  if [ ! -f .env ]; then sh scripts/init-env.sh && echo 'SCEAU_DOMAIN=$SCEAU_DOMAIN' >> .env; else sh scripts/init-env.sh; fi && \
  (grep -q '^SCEAU_IMAGE_TAG=' .env && sed -i 's/^SCEAU_IMAGE_TAG=.*/SCEAU_IMAGE_TAG=$TAG/' .env || echo 'SCEAU_IMAGE_TAG=$TAG' >> .env) && \
  sudo docker compose --env-file .env -f deploy/oracle/compose.yaml up -d --remove-orphans && \
  sudo docker images sceau-server --format '{{.CreatedAt}} {{.Tag}}' | sort -r | tail -n +4 | cut -d' ' -f5 | \
    xargs -r -I{} sudo docker rmi -f sceau-server:{} >/dev/null"

echo "Vérification de https://$SCEAU_DOMAIN …"
for i in $(seq 1 30); do
  if curl -fsS "https://$SCEAU_DOMAIN/actuator/health" >/dev/null 2>&1; then echo "En ligne : version $TAG."; exit 0; fi
  sleep 5
done
echo "Le site ne répond pas en HTTPS (certificat en cours ? ports 80/443 ouverts ? DNS DuckDNS ?)." >&2
exit 1
