#!/usr/bin/env bash
# Peça 7, À MÃO: procura vulnerabilidades conhecidas nas dependências que vão para runtime.
# No .NET isto já vem no restore (NuGetAudit, avisos NU1901 a NU1904). O Maven não tem nada embutido.
#
# Como funciona: lê os purl do SBOM que o build gerou e pergunta à API pública do OSV.dev (um POST só).
# Uso: ./scripts/audit.sh [--strict] [caminho do SBOM]
#   --strict   sai com 1 se achar alguma vulnerabilidade (padrão: só informa)
# Precisa de: curl, jq e um "mvn verify" (ou package) antes.
set -euo pipefail
cd "$(dirname "$0")/.."

strict=false
sbom=api/target/classes/META-INF/sbom/application.cdx.json
for arg in "$@"; do
  case "$arg" in
    --strict) strict=true ;;
    *) sbom="$arg" ;;
  esac
done
OSV_URL="${OSV_URL:-https://api.osv.dev/v1/querybatch}"
[ -f "$sbom" ] || { echo "SBOM não encontrado em $sbom: rode mvn verify antes"; exit 2; }

request=$(mktemp); response=$(mktemp)
trap 'rm -f "$request" "$response"' EXIT

# Só pacotes de terceiros: os nossos módulos (mesmo group do app) não saem daqui.
# O "?type=jar" do purl do Maven é removido: o OSV identifica o pacote por grupo, nome e versão.
jq '.metadata.component.group as $own
    | { queries: [ .components[] | select(.group != $own) | { package: { purl: (.purl | sub("[?].*$"; "")) } } ] }' \
  "$sbom" > "$request"
total=$(jq '.queries | length' "$request")
echo "Consultando $total pacotes em $OSV_URL ..."
curl -fsS --retry 3 --max-time 60 -H 'Content-Type: application/json' --data-binary "@$request" "$OSV_URL" > "$response"

# results[] volta na mesma ordem de queries[]; {} = nada encontrado.
findings=$(jq -r --slurpfile q "$request" '
  [ .results | to_entries[] | select((.value.vulns // []) | length > 0)
    | "\($q[0].queries[.key].package.purl): \([.value.vulns[].id] | join(", "))" ] | .[]' "$response")

if [ -z "$findings" ]; then
  echo "Nenhuma vulnerabilidade conhecida em $total pacotes."
  exit 0
fi
echo "$findings"
echo "$(printf '%s\n' "$findings" | wc -l | tr -d ' ') de $total pacotes com vulnerabilidade conhecida (detalhes: https://osv.dev/<id>)."
if [ "$strict" = true ]; then exit 1; fi
