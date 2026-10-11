#!/bin/sh
# Publie une version de l'appli sur la page /telecharger : dépose sur la VM les installateurs et les fichiers de
# licence, puis le manifeste qui les décrit (nom, taille, empreinte SHA-256), lu par le serveur (DownloadCatalog).
# Lancé par le pipeline de publication (.github/workflows/release.yml), ou à la main :
#   SCEAU_HOST=<ip> deploy/oracle/publish-downloads.sh <version> <dossier contenant .dmg, .msi, .deb, LGPL, sources DSS>
#
# Ordre voulu : les fichiers d'abord, le manifeste en dernier, et par renommage (atomique sur un même disque). Un
# visiteur ne voit donc jamais un lien vers un fichier pas encore arrivé, ni un manifeste à moitié écrit.
# Les anciennes versions restent sur la VM (rien n'est effacé) : un lien déjà partagé continue de fonctionner.
set -eu
: "${SCEAU_HOST:?adresse IP de la VM}"
VERSION="${1:?version, par exemple 1.0.0}"
DIR="${2:?dossier des fichiers}"
case "$VERSION" in *[!0-9.]*|"") echo "version invalide : $VERSION" >&2; exit 1 ;; esac

KEY="${SCEAU_SSH_KEY:-$HOME/.ssh/sceau_oracle}"
if [ -n "${SCEAU_KNOWN_HOSTS:-}" ]; then
  SSH_OPTS="-i $KEY -o StrictHostKeyChecking=yes -o UserKnownHostsFile=$SCEAU_KNOWN_HOSTS"
else
  SSH_OPTS="-i $KEY -o StrictHostKeyChecking=accept-new"
fi
REMOTE="ubuntu@$SCEAU_HOST"

# Genre de chaque fichier d'après son extension : c'est ce qui le range sous macOS, Windows, Linux ou Licences.
kind() {
  case "$1" in
    *.dmg) echo mac ;; *.msi) echo windows ;; *.deb) echo linux ;;
    LGPL*.txt) echo lgpl ;; dss-sources*.zip) echo dss-source ;;
    *) echo "" ;;
  esac
}

MANIFEST="$(mktemp)"; trap 'rm -f "$MANIFEST"' EXIT
{
  printf '{"version":"%s","files":[' "$VERSION"
  SEP=""
  for f in "$DIR"/*; do
    name="$(basename "$f")"; k="$(kind "$name")"
    [ -n "$k" ] || continue
    # Noms sûrs seulement : ils finissent dans un lien de la page (le serveur les refiltre de toute façon).
    case "$name" in *[!A-Za-z0-9._-]*) echo "nom refusé : $name" >&2; exit 1 ;; esac
    size="$(wc -c < "$f" | tr -d ' ')"
    sha="$( (sha256sum "$f" 2>/dev/null || shasum -a 256 "$f") | cut -d' ' -f1)"
    printf '%s{"kind":"%s","name":"%s","bytes":%s,"sha256":"%s"}' "$SEP" "$k" "$name" "$size" "$sha"
    SEP=","
  done
  printf ']}\n'
} > "$MANIFEST"
cat "$MANIFEST"

ssh $SSH_OPTS "$REMOTE" 'mkdir -p /opt/sceau/downloads'
for f in "$DIR"/*; do
  [ -n "$(kind "$(basename "$f")")" ] && rsync -a -e "ssh $SSH_OPTS" "$f" "$REMOTE:/opt/sceau/downloads/"
done
rsync -a -e "ssh $SSH_OPTS" "$MANIFEST" "$REMOTE:/opt/sceau/downloads/manifest.json.tmp"
ssh $SSH_OPTS "$REMOTE" 'chmod 644 /opt/sceau/downloads/* && mv /opt/sceau/downloads/manifest.json.tmp /opt/sceau/downloads/manifest.json'
echo "Version $VERSION publiée sur /telecharger."
