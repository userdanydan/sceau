#!/bin/sh
# Préparation unique d'une VM Oracle Cloud Ubuntu 24.04 (ARM) pour Sceau. Lancé par deploy.sh, en tant que `ubuntu`.
#  - Docker et compose depuis les dépôts Ubuntu (mis à jour par apt, rien de compilé à la main) ;
#  - mises à jour de sécurité automatiques ;
#  - pare-feu : les images Ubuntu d'Oracle n'autorisent que SSH dans iptables ; on ouvre 80/443 (en plus des
#    règles réseau d'Oracle, qui se règlent dans la console) ;
#  - SSH : clé uniquement, pas de connexion root.
set -eu
sudo apt-get update -q
sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -q docker.io docker-compose-v2 unattended-upgrades rsync
sudo usermod -aG docker ubuntu
sudo dpkg-reconfigure -f noninteractive unattended-upgrades

# Ouvre 80 et 443 avant la règle REJECT des images Oracle, et rend la règle persistante.
for port in 80 443; do
  sudo iptables -C INPUT -p tcp --dport "$port" -m state --state NEW -j ACCEPT 2>/dev/null ||
    sudo iptables -I INPUT 6 -p tcp --dport "$port" -m state --state NEW -j ACCEPT
done
sudo netfilter-persistent save

sudo sed -i 's/^#\?PasswordAuthentication .*/PasswordAuthentication no/; s/^#\?PermitRootLogin .*/PermitRootLogin no/' /etc/ssh/sshd_config
sudo systemctl reload ssh

sudo mkdir -p /opt/sceau && sudo chown ubuntu:ubuntu /opt/sceau
echo "VM prête."
