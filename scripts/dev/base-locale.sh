#!/usr/bin/env bash
# Démarre la base PostgreSQL de développement : service `postgres` du docker-compose.yml
# racine (conteneur ladafura-postgres, 127.0.0.1:5432, base `ladafura`).
#   ./base-locale.sh                  démarre la base (la crée si besoin)
#   ./base-locale.sh --reinitialiser  supprime la base locale et ses données, puis la recrée
set -euo pipefail

RACINE="$(cd "$(dirname "$0")/../../.." && pwd)"
COMPOSE=(docker compose -f "${RACINE}/docker-compose.yml")
CONTENEUR=ladafura-postgres
BASE=ladafura
UTILISATEUR=ladafura

if [[ "${1:-}" == "--reinitialiser" ]]; then
  "${COMPOSE[@]}" down -v >/dev/null 2>&1 || true
  echo "Base de développement supprimée."
fi

"${COMPOSE[@]}" up -d postgres >/dev/null

for _ in $(seq 1 60); do
  if docker exec "$CONTENEUR" pg_isready -U "$UTILISATEUR" -d "$BASE" >/dev/null 2>&1; then
    echo "Base prête : 127.0.0.1:5432/${BASE}"
    exit 0
  fi
  sleep 2
done
echo "La base n'a pas démarré à temps." >&2
exit 1
