#!/bin/bash
# EC2 user data (Ubuntu 24.04): install Docker Engine + Compose plugin from
# Docker's official apt repository and prepare the deploy directory.
set -euxo pipefail

export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y ca-certificates curl unattended-upgrades

install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
chmod a+r /etc/apt/keyrings/docker.asc
. /etc/os-release
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu ${VERSION_CODENAME} stable" \
  > /etc/apt/sources.list.d/docker.list

apt-get update
apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
systemctl enable --now docker

# Let the deploy user run docker without sudo.
usermod -aG docker ubuntu

# CI copies docker/, nginx/ and ci-cd/scripts/ here; .env and TLS certs are placed by an admin.
install -d -o ubuntu -g ubuntu /opt/billbuddy
