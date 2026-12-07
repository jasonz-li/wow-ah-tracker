#!/usr/bin/env bash
# One-time setup of a fresh Ubuntu 24.04 EC2 server. Run once, as:
#   sudo bash deploy/ec2-setup.sh
set -euo pipefail

echo "==> Installing Docker and Docker Compose from Ubuntu's own packages"
apt-get update -y
apt-get install -y docker.io docker-compose-v2
systemctl enable --now docker            # start Docker now and after every reboot

# Let the normal "ubuntu" user run docker without sudo (takes effect after re-login)
usermod -aG docker ubuntu

echo "==> Adding 2 GB of swap"
# Swap = disk space used as emergency memory. The server has only 1 GB of RAM;
# swap keeps a short memory spike from crashing the app.
if [ ! -f /swapfile ]; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab   # keep it after reboots
fi

echo "==> Done. Log out and back in (so the docker group applies), then:"
echo "    cd ~/wow-ah-tracker && nano .env   (see .env.production.example)"
echo "    ./deploy/deploy.sh"
