#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
TEMPLATE="${REPO_ROOT}/docker/.env.example"
TARGET="${REPO_ROOT}/docker/.env"

if [[ -e "${TARGET}" ]]; then
  echo "Refusing to overwrite existing ${TARGET}." >&2
  echo "Delete or move it first if you want to regenerate local secrets." >&2
  exit 1
fi

if [[ ! -f "${TEMPLATE}" ]]; then
  echo "Template file not found: ${TEMPLATE}" >&2
  exit 1
fi

if ! command -v openssl >/dev/null 2>&1; then
  echo "openssl is required to generate random secrets." >&2
  exit 1
fi

JWT_SECRET="$(openssl rand -hex 32)"
DB_PASSWORD="$(openssl rand -hex 32)"
GRAFANA_PASSWORD="$(openssl rand -hex 32)"

cp "${TEMPLATE}" "${TARGET}"
chmod 600 "${TARGET}"

# Portable in-place replacement (macOS & Linux)
tmp_file="$(mktemp)"
sed \
  -e "s|^POSTGRES_PASSWORD=.*|POSTGRES_PASSWORD=${DB_PASSWORD}|" \
  -e "s|^SPRING_DATASOURCE_PASSWORD=.*|SPRING_DATASOURCE_PASSWORD=${DB_PASSWORD}|" \
  -e "s|^APP_JWT_SECRET=.*|APP_JWT_SECRET=${JWT_SECRET}|" \
  -e "s|^GRAFANA_ADMIN_PASSWORD=.*|GRAFANA_ADMIN_PASSWORD=${GRAFANA_PASSWORD}|" \
  "${TARGET}" > "${tmp_file}"
mv "${tmp_file}" "${TARGET}"
chmod 600 "${TARGET}"

echo "Created ${TARGET} with random local secrets (permissions: 600)."
echo "Start the stack with:"
echo "  docker compose --env-file docker/.env up --build"
