#!/usr/bin/env bash
# Copy .env.<environment> thanh .env cho 1 service backend
# (Spring Boot chi doc dung ten file .env).
#
# Usage:
#   ./scripts/use-env.sh online_learning_core development
#   ./scripts/use-env.sh notification production

set -euo pipefail

SERVICE="${1:-}"
ENVIRONMENT="${2:-}"

usage() {
  echo "Usage: $0 <online_learning_core|notification> <development|production>" >&2
  exit 1
}

if [[ -z "$SERVICE" || -z "$ENVIRONMENT" ]]; then
  usage
fi

case "$SERVICE" in
  online_learning_core) SERVICE_DIR="source_code/servers/online_learning_core" ;;
  notification) SERVICE_DIR="source_code/servers/services/notification" ;;
  *) usage ;;
esac

case "$ENVIRONMENT" in
  development|production) ;;
  *) usage ;;
esac

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SOURCE_FILE="$ROOT_DIR/$SERVICE_DIR/.env.$ENVIRONMENT"
TARGET_FILE="$ROOT_DIR/$SERVICE_DIR/.env"

if [[ ! -f "$SOURCE_FILE" ]]; then
  echo "Khong tim thay $SOURCE_FILE" >&2
  exit 1
fi

cp "$SOURCE_FILE" "$TARGET_FILE"
echo "Da copy $SOURCE_FILE -> $TARGET_FILE"
