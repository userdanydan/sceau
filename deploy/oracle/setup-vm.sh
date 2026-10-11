#!/bin/sh
# Préparation unique d'une VM Oracle Cloud Ubuntu 24.04 (ARM) pour Sceau. Lancé par deploy.sh, en tant que `ubuntu`.
#  - Docker et compose depuis les dépôts Ubuntu (mis à jour par apt, rien de compilé à la main) ;
#  - mises à jour de sécurité automatiques ;
#  - pare-feu : les images Ubuntu d'Oracle n'autorisent que SSH dans iptables ; on ouvre 80/443 (en plus des
#    règles réseau d'Oracle, qui se règlent dans la console). Compatible avec l'image standard et l'image « Minimal » ;
#  - SSH : clé uniquement, pas de connexion root.
set -eu
# Au premier démarrage, cloud-init et les mises à jour automatiques d'Ubuntu tiennent le verrou d'apt pendant
# quelques minutes : on attend qu'ils aient fini plutôt que d'échouer.
cloud-init status --wait >/dev/null 2>&1 || true
while sudo fuser /var/lib/dpkg/lock-frontend /var/lib/apt/lists/lock >/dev/null 2>&1; do sleep 5; done
sudo apt-get update -q
# iptables-persistent : absent de l'image « Minimal » ; présélectionné pour ne pas poser de question à l'installation.
echo 'iptables-persistent iptables-persistent/autosave_v4 boolean true' | sudo debconf-set-selections
echo 'iptables-persistent iptables-persistent/autosave_v6 boolean true' | sudo debconf-set-selections
sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -q docker.io docker-compose-v2 unattended-upgrades rsync \
  iptables iptables-persistent
sudo usermod -aG docker ubuntu
sudo dpkg-reconfigure -f noninteractive unattended-upgrades

# Ouvre 80 et 443 avant la règle REJECT des images Oracle, et rend la règle persistante.
for port in 80 443; do
  sudo iptables -C INPUT -p tcp --dport "$port" -m state --state NEW -j ACCEPT 2>/dev/null ||
    # Avant la règle REJECT si elle existe (images Oracle), sinon en tête de chaîne.
    sudo iptables -I INPUT "$(sudo iptables -L INPUT --line-numbers | awk '/REJECT/ {print $1; exit}' | grep . || echo 1)" \
      -p tcp --dport "$port" -m state --state NEW -j ACCEPT
done
sudo netfilter-persistent save

sudo sed -i 's/^#\?PasswordAuthentication .*/PasswordAuthentication no/; s/^#\?PermitRootLogin .*/PermitRootLogin no/' /etc/ssh/sshd_config
sudo systemctl reload ssh

sudo mkdir -p /opt/sceau && sudo chown ubuntu:ubuntu /opt/sceau
echo "VM prête."
