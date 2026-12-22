#!/usr/bin/env bash
# Lance le backend sur la base PostgreSQL de développement, migrations Flyway V1 à V5 comprises.
#
# Les paramètres sont passés en arguments de Spring, et non par DB_HOST ou FLYWAY_ENABLED :
# DotenvEnvironmentPostProcessor donne la priorité à .env sur les variables d'environnement.
# Le mot de passe est celui du docker-compose.yml (POSTGRES_PASSWORD, valeur locale par défaut).
set -euo pipefail

cd "$(dirname "$0")/../.."

URL='jdbc:postgresql://127.0.0.1:5432/ladafura?sslmode=disable'
MOT_DE_PASSE="${POSTGRES_PASSWORD:-ladafura-local}"

docker ps -q -f name='^ladafura-postgres$' | grep -q . || {
  echo "La base de développement n'est pas démarrée : lancez d'abord ./scripts/dev/base-locale.sh" >&2
  exit 1
}

exec ./mvnw spring-boot:run -Dspring-boot.run.arguments="--spring.datasource.url=${URL} --spring.datasource.username=ladafura --spring.datasource.password=${MOT_DE_PASSE} --spring.flyway.enabled=true --spring.jpa.hibernate.ddl-auto=validate"
