#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# AppofferNoty — Cópia versionada de mapping.txt e símbolos nativos (release)
# Uso:
#   bash scripts/copy-mapping.sh            # lê versionCode de app/build.gradle.kts
#   bash scripts/copy-mapping.sh 5          # informa o versionCode explicitamente
# ==============================================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
GRADLE_FILE="${ROOT_DIR}/app/build.gradle.kts"
MAPPING_DIR="${ROOT_DIR}/app/build/outputs/mapping/release"
MAPPING_SRC="${MAPPING_DIR}/mapping.txt"
SYMBOLS_DIR="${ROOT_DIR}/app/build/outputs/native-debug-symbols/release"
SYMBOLS_SRC="${SYMBOLS_DIR}/native-debug-symbols.zip"

if [[ $# -ge 1 && -n "${1:-}" ]]; then
  VERSION_CODE="$1"
else
  VERSION_CODE="$(grep -E '^[[:space:]]*versionCode[[:space:]]*=[[:space:]]*[0-9]+' "${GRADLE_FILE}" | head -n 1 | sed -E 's/.*=[[:space:]]*([0-9]+).*/\1/')"
fi

if [[ -z "${VERSION_CODE}" || ! "${VERSION_CODE}" =~ ^[0-9]+$ ]]; then
  echo "ERRO: Não foi possível identificar um versionCode numérico em ${GRADLE_FILE}." >&2
  exit 1
fi

if [[ ! -f "${MAPPING_SRC}" ]]; then
  echo "ERRO: Arquivo de desofuscação não encontrado em: ${MAPPING_SRC}" >&2
  echo "Execute o build de release primeiro (ex.: gradle :app:bundleRelease)." >&2
  exit 1
fi

MAPPING_DEST="${MAPPING_DIR}/mapping-v${VERSION_CODE}.txt"
cp "${MAPPING_SRC}" "${MAPPING_DEST}"
echo "OK: mapping.txt copiado para ${MAPPING_DEST} ($(wc -c < "${MAPPING_DEST}") bytes)"

if [[ -f "${SYMBOLS_SRC}" ]]; then
  SYMBOLS_DEST="${SYMBOLS_DIR}/native-debug-symbols-v${VERSION_CODE}.zip"
  cp "${SYMBOLS_SRC}" "${SYMBOLS_DEST}"
  echo "OK: native-debug-symbols.zip copiado para ${SYMBOLS_DEST} ($(wc -c < "${SYMBOLS_DEST}") bytes)"
else
  echo "INFO: Símbolos nativos (${SYMBOLS_SRC}) não encontrados neste ambiente (gerados automaticamente quando NDK e CMake estão presentes no build)."
fi
