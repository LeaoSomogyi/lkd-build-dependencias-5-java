#!/usr/bin/env bash
# Peça 8: compila duas vezes do zero e compara o SHA-256 do app.jar.
# O que torna isso possível é o <project.build.outputTimestamp> fixo no pom.xml: jar, build-info e SBOM param de
# gravar a hora do build. No .NET, Deterministic=true já é o padrão.
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
sha() { sha256sum "$1" | cut -d' ' -f1; }

for i in 1 2; do
  mvn -B -ntp -q -DskipTests -Dbuild.commit="${GITHUB_SHA:-unknown}" clean package
  cp api/target/app.jar "$work/app-$i.jar"
  echo "build $i: $(sha "$work/app-$i.jar")"
done

if cmp -s "$work/app-1.jar" "$work/app-2.jar"; then
  echo "Build reprodutível: os dois jars são idênticos byte a byte."
  exit 0
fi

# Mostra QUAL entrada do jar mudou (e, no jar do core, o que mudou dentro dele).
echo "Os jars DIFEREM. Entradas diferentes:"
compare() { # compare <jar 1> <jar 2> <rótulo>
  mkdir -p "$work/a" "$work/b"
  (cd "$work/a" && jar xf "$1")
  (cd "$work/b" && jar xf "$2")
  diff -rq "$work/a" "$work/b" | sed "s|$work/||g; s|^|[$3] |" || true
  rm -rf "$work/a" "$work/b"
  if [ "$(jar tf "$1")" = "$(jar tf "$2")" ]; then echo "[$3] mesma lista e mesma ordem de entradas"; else echo "[$3] lista ou ORDEM das entradas mudou"; fi
}
compare "$work/app-1.jar" "$work/app-2.jar" app.jar
exit 1
