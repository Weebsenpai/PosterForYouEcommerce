#!/usr/bin/env bash
# One-time setup of a fresh Ubuntu Oracle VM: Docker, swap file, firewall (80/443), then clones nothing (see DEPLOYMENT.md).
# Run on the VM:   bash bootstrap.sh
set -euo pipefail

echo "== Docker =="
if ! command -v docker >/dev/null; then
  curl -fsSL https://get.docker.com | sudo sh
  sudo usermod -aG docker "$USER"
fi

echo "== 2 GB swap (helps the Java build on small VMs) =="
if ! swapon --show | grep -q swapfile; then
  sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile
  sudo mkswap /swapfile && sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
fi

echo "== Firewall: open 80 and 443 (Oracle Ubuntu images block them by default) =="
sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 80  -j ACCEPT
sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 443 -j ACCEPT
sudo apt-get install -y iptables-persistent >/dev/null 2>&1 || true
sudo netfilter-persistent save || true

echo
echo "Done. Log out and back in once (so the docker group applies), then continue with DEPLOYMENT.md step 6."
