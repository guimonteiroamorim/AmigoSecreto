#!/usr/bin/env bash
# =============================================================================
# Script de preparacao do realm Keycloak (amigo-secreto)
#
# Gera deploy/keycloak/realm-amigo-secreto.json a partir do template versionado
# deploy/keycloak/realm-amigo-secreto.template.json usando as variaveis do .env.
#
# IMPORTANTE:
# - Execute este script SEMPRE ANTES do `docker compose up -d` para garantir que
#   o arquivo exista no host e o Docker nao crie um diretorio vazio no bind mount.
# - Arquitetura Keycloak 100% invisivel: no futuro backend Quarkus, fluxos de
#   redefinicao de senha e verificacao de e-mail devem usar tokens proprios com
#   hash SHA-256 e telas no Angular — NUNCA usar `execute-actions-email` do Keycloak.
# =============================================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/../.." && pwd)"
cd "${ROOT_DIR}"

ENV_FILE=".env"
TEMPLATE_FILE="deploy/keycloak/realm-amigo-secreto.template.json"
OUTPUT_FILE="deploy/keycloak/realm-amigo-secreto.json"

if [ ! -f "${ENV_FILE}" ]; then
  echo "ERRO: Arquivo ${ENV_FILE} nao encontrado na raiz do projeto." >&2
  echo "Copie .env.example para .env e preencha segredos fortes antes de continuar." >&2
  exit 1
fi

if [ ! -f "${TEMPLATE_FILE}" ]; then
  echo "ERRO: Template ${TEMPLATE_FILE} nao encontrado." >&2
  exit 1
fi

if [ -d "${OUTPUT_FILE}" ]; then
  echo "ERRO: ${OUTPUT_FILE} e um diretorio (provavelmente criado pelo Docker sem o arquivo existir)." >&2
  echo "Remova o diretorio com 'rm -rf ${OUTPUT_FILE}' e execute este script novamente." >&2
  exit 1
fi

# Carrega variaveis do .env removendo eventuais CR (\r) de edicao no Windows
while IFS= read -r raw_line || [ -n "${raw_line}" ]; do
  line="${raw_line%$'\r'}"
  case "${line}" in
    ""|\#*) continue ;;
  esac
  if [[ "${line}" =~ ^([A-Za-z_][A-Za-z0-9_]*)=(.*)$ ]]; then
    key="${BASH_REMATCH[1]}"
    val="${BASH_REMATCH[2]}"
    # Remove aspas simples ou duplas envolvendo o valor inteiro, se houver
    if [[ "${val}" =~ ^\"(.*)\"$ ]]; then
      val="${BASH_REMATCH[1]}"
    elif [[ "${val}" =~ ^\'(.*)\'$ ]]; then
      val="${BASH_REMATCH[1]}"
    fi
    export "${key}=${val}"
  fi
done < "${ENV_FILE}"

# Validacao de variaveis obrigatorias
REQUIRED_VARS=(
  "POSTGRES_DB"
  "POSTGRES_USER"
  "POSTGRES_PASSWORD"
  "KC_BOOTSTRAP_ADMIN_USERNAME"
  "KC_BOOTSTRAP_ADMIN_PASSWORD"
  "KC_BACKEND_CLIENT_SECRET"
  "INIT_ADMIN_EMAIL"
  "INIT_ADMIN_PASSWORD"
)

for var_name in "${REQUIRED_VARS[@]}"; do
  var_val="${!var_name:-}"
  if [ -z "${var_val}" ]; then
    echo "ERRO: Variavel obrigatoria '${var_name}' nao definida ou vazia em ${ENV_FILE}." >&2
    exit 1
  fi
  if [[ "${var_val}" == CHANGE_ME* ]]; then
    echo "ERRO: Variavel '${var_name}' ainda contem valor de exemplo (${var_val}). Atualize ${ENV_FILE}." >&2
    exit 1
  fi
done

# Funcao auxiliar: encontra Python disponivel (python3 ou python)
find_python() {
  if command -v python3 >/dev/null 2>&1 && python3 --version >/dev/null 2>&1; then
    echo "python3"
  elif command -v python >/dev/null 2>&1 && python --version >/dev/null 2>&1; then
    echo "python"
  else
    echo ""
  fi
}

PYTHON_BIN="$(find_python)"
TMP_OUTPUT="${OUTPUT_FILE}.tmp"
trap 'rm -f "${TMP_OUTPUT}"' EXIT

if [ -n "${PYTHON_BIN}" ]; then
  "${PYTHON_BIN}" - "${TEMPLATE_FILE}" "${TMP_OUTPUT}" <<'PYEOF'
import json
import os
import re
import sys

template_path, output_path = sys.argv[1], sys.argv[2]

with open(template_path, "r", encoding="utf-8") as f:
    content = f.read()

replacements = {
    "${KC_BACKEND_CLIENT_SECRET}": os.environ["KC_BACKEND_CLIENT_SECRET"],
    "${INIT_ADMIN_EMAIL}": os.environ["INIT_ADMIN_EMAIL"],
    "${INIT_ADMIN_PASSWORD}": os.environ["INIT_ADMIN_PASSWORD"],
}

for placeholder, value in replacements.items():
    # Garante que o valor nao quebre a sintaxe JSON ao substituir dentro de strings
    escaped = json.dumps(value)[1:-1]
    content = content.replace(placeholder, escaped)

remaining = re.findall(r"\$\{[A-Za-z0-9_]+\}", content)
if remaining:
    sys.stderr.write(f"ERRO: Placeholders nao substituidos encontrados: {sorted(set(remaining))}\n")
    sys.exit(1)

try:
    parsed = json.loads(content)
except json.JSONDecodeError as exc:
    sys.stderr.write(f"ERRO: JSON gerado e invalido: {exc}\n")
    sys.exit(1)

# Sanidade basica dos requisitos de invisibilidade do Keycloak
assert parsed.get("realm") == "amigo-secreto", "Realm inesperado"
assert parsed.get("registrationAllowed") is False, "registrationAllowed deve ser false"
assert parsed.get("resetPasswordAllowed") is False, "resetPasswordAllowed deve ser false"
assert parsed.get("verifyEmail") is False, "verifyEmail deve ser false"
assert parsed.get("rememberMe") is False, "rememberMe deve ser false"

with open(output_path, "w", encoding="utf-8", newline="\n") as f:
    f.write(content)
PYEOF
elif command -v node >/dev/null 2>&1; then
  node - "${TEMPLATE_FILE}" "${TMP_OUTPUT}" <<'JSEOF'
const fs = require("fs");

const [templatePath, outputPath] = process.argv.slice(2);
let content = fs.readFileSync(templatePath, "utf8");

const replacements = {
  "${KC_BACKEND_CLIENT_SECRET}": process.env.KC_BACKEND_CLIENT_SECRET,
  "${INIT_ADMIN_EMAIL}": process.env.INIT_ADMIN_EMAIL,
  "${INIT_ADMIN_PASSWORD}": process.env.INIT_ADMIN_PASSWORD,
};

for (const [placeholder, value] of Object.entries(replacements)) {
  const escaped = JSON.stringify(value).slice(1, -1);
  content = content.split(placeholder).join(escaped);
}

const remaining = content.match(/\$\{[A-Za-z0-9_]+\}/g);
if (remaining && remaining.length > 0) {
  console.error("ERRO: Placeholders nao substituidos encontrados:", [...new Set(remaining)]);
  process.exit(1);
}

let parsed;
try {
  parsed = JSON.parse(content);
} catch (err) {
  console.error("ERRO: JSON gerado e invalido:", err.message);
  process.exit(1);
}

if (
  parsed.realm !== "amigo-secreto" ||
  parsed.registrationAllowed !== false ||
  parsed.resetPasswordAllowed !== false ||
  parsed.verifyEmail !== false ||
  parsed.rememberMe !== false
) {
  console.error("ERRO: Validacao de seguranca do realm falhou.");
  process.exit(1);
}

fs.writeFileSync(outputPath, content.replace(/\r\n/g, "\n"), "utf8");
JSEOF
elif command -v envsubst >/dev/null 2>&1; then
  envsubst '${KC_BACKEND_CLIENT_SECRET} ${INIT_ADMIN_EMAIL} ${INIT_ADMIN_PASSWORD}' < "${TEMPLATE_FILE}" | tr -d '\r' > "${TMP_OUTPUT}"
  if grep -Eq '\$\{[A-Za-z0-9_]+\}' "${TMP_OUTPUT}"; then
    echo "ERRO: Placeholders nao substituidos encontrados em ${OUTPUT_FILE}." >&2
    exit 1
  fi
  if command -v jq >/dev/null 2>&1; then
    jq empty "${TMP_OUTPUT}"
  fi
else
  # Fallback puro em Bash caso python, node e envsubst nao estejam instalados
  content="$(tr -d '\r' < "${TEMPLATE_FILE}")"
  content="${content//\$\{KC_BACKEND_CLIENT_SECRET\}/${KC_BACKEND_CLIENT_SECRET}}"
  content="${content//\$\{INIT_ADMIN_EMAIL\}/${INIT_ADMIN_EMAIL}}"
  content="${content//\$\{INIT_ADMIN_PASSWORD\}/${INIT_ADMIN_PASSWORD}}"
  printf '%s\n' "${content}" > "${TMP_OUTPUT}"
  if grep -Eq '\$\{[A-Za-z0-9_]+\}' "${TMP_OUTPUT}"; then
    echo "ERRO: Placeholders nao substituidos encontrados em ${OUTPUT_FILE}." >&2
    exit 1
  fi
fi

mv "${TMP_OUTPUT}" "${OUTPUT_FILE}"
chmod 600 "${OUTPUT_FILE}" 2>/dev/null || true

echo "OK: ${OUTPUT_FILE} gerado e validado com sucesso (sem placeholders pendentes)."
echo "Proximo passo: docker compose up -d"
