#!/usr/bin/env bash
# Peça 6: prova o comportamento do Maven diante de um conflito de versões, nos dois modos. Falha se algum dos dois
# não se comportar como descrito no pom.xml desta pasta.
set -euo pipefail
cd "$(dirname "$0")"
log=$(mktemp)
trap 'rm -f "$log"' EXIT
die() { echo "FALHOU: $1"; echo "--- saída do Maven ---"; tail -60 "$log"; exit 1; }

echo "== 1) Padrão do Maven: a mais próxima vence, em silêncio"
mvn -B -ntp org.apache.maven.plugins:maven-dependency-plugin:3.11.0:tree -Dverbose > "$log" 2>&1 \
  || die "o dependency:tree deveria passar"
grep 'org.mongodb' "$log" || true
grep -Eq 'org\.mongodb:bson:jar:5\.5\.0:compile' "$log" || die "esperava o bson 5.5.0 na árvore"
# Um nó 5.5.1 "de verdade" (fora dos parênteses de "omitted for conflict") significaria que a mais nova venceu.
if grep -Eq '^\[INFO\][ |+\\-]+org\.mongodb:bson:jar:5\.5\.1:compile' "$log"; then die "o bson 5.5.1 não deveria vencer"; fi
if grep -q '^\[WARNING\].*bson' "$log"; then die "esperava silêncio, mas houve aviso sobre o bson"; fi
echo "-> resolvido: bson 5.5.0, sem nenhum aviso (o driver 5.5.1 pediu a 5.5.1)"

echo
echo "== 2) Com -Pestrito (enforcer: requireUpperBoundDeps)"
if mvn -B -ntp -Pestrito validate > "$log" 2>&1; then die "o enforcer deveria quebrar o build"; fi
grep -q 'Require upper bound dependencies error for org.mongodb:bson:5.5.0' "$log" \
  || die "o build quebrou, mas não pelo requireUpperBoundDeps do bson"
grep -A 6 -m 1 'Require upper bound dependencies error' "$log"
echo "-> build quebrado, como deveria"
