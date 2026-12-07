#!/usr/bin/env bash
# Start the app, or update it to the newest image CI published. Run on the EC2
# server from the project folder:  ./deploy/deploy.sh
set -euo pipefail
cd "$(dirname "$0")/.."

if [ ! -f .env ]; then
  echo "Missing .env - copy .env.production.example to .env and fill it in first." >&2
  exit 1
fi
chmod 600 .env                       # only this user may read the secrets

COMPOSE="docker compose -f docker-compose.prod.yml"
$COMPOSE pull                        # download the newest image from ghcr.io
$COMPOSE up -d                       # (re)start only what changed
docker image prune -f > /dev/null    # delete old image versions to save disk

echo "Waiting for the app to report healthy..."
for i in $(seq 1 30); do
  if curl -fs http://localhost:8080/actuator/health > /dev/null; then
    echo "App is UP: http://$(curl -fs --max-time 2 https://checkip.amazonaws.com || echo '<server-ip>'):8080/houses"
    exit 0
  fi
  sleep 5
done
echo "App did not become healthy in time. Check: $COMPOSE logs app" >&2
exit 1
