#!/usr/bin/env bash
# Testes do motor em três níveis. Argumentos extras vão para o Maven (por exemplo -o).
#
# Uso: scripts/testar.sh {foco|rapido|completo} [argumentos do Maven]
#   foco      classes de teste tocadas e testes rápidos dos módulos alterados desde BASE
#   rapido    todos os testes sem a marca "lento"
#   completo  tudo, igual a "mvn test"
#
# BASE (só no foco): revisão de comparação; padrão é o ponto em que o branch saiu de main.
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.."
MVN=(mvn -B -ntp -Dgpg.skip=true -Dmaven.javadoc.skip=true -Dmaven.source.skip=true)

uso() { echo "uso: $0 {foco|rapido|completo} [argumentos do Maven]" >&2; exit 2; }

rapido() { "${MVN[@]}" test -Prapido "$@"; }

# arquivos alterados desde BASE, incluindo o que ainda não foi commitado
alterados() {
  local base=${BASE:-$(git merge-base HEAD main)}
  { git diff --name-only "$base"; git ls-files --others --exclude-standard; } | sort -u
}

junta() { sort -u | paste -sd, -; }

foco() {
  local arquivos modulos classes nome teste
  arquivos=$(alterados)
  [[ -n $arquivos ]] || { echo "foco: nada mudou"; return 0; }
  if grep -qx 'pom.xml' <<<"$arquivos"; then
    echo "foco: o pom.xml da raiz mudou, rodando o nível rapido"
    rapido "$@"; return
  fi
  # módulos com mudança fora das classes de teste: rodam os testes rápidos inteiros
  modulos=$(grep -E '^axonbase-[a-z-]+/(src/main/|src/test/resources/|pom\.xml)' <<<"$arquivos" | cut -d/ -f1 | junta || true)
  # classes de teste alteradas e as que têm o nome de uma classe alterada (rodam mesmo se forem lentas)
  classes=$(
    while IFS= read -r arquivo; do
      case $arquivo in
        axonbase-*/src/test/java/*Test.java) if [[ -f $arquivo ]]; then echo "$arquivo"; fi ;;
        axonbase-*/src/main/java/*.java) find axonbase-*/src/test/java -name "$(basename "$arquivo" .java)*Test.java" ;;
      esac
    done <<<"$arquivos" | sort -u
  )
  if [[ -z $modulos && -z $classes ]]; then
    echo "foco: nenhuma mudança em código Java do motor"
    return 0
  fi
  if [[ -n $modulos ]]; then
    echo "foco: testes rápidos de $modulos"
    "${MVN[@]}" test -Prapido -pl "$modulos" -am "$@"
  fi
  if [[ -n $classes ]]; then
    local lista donos
    lista=$(sed 's|.*/||; s|\.java$||' <<<"$classes" | junta)
    donos=$(cut -d/ -f1 <<<"$classes" | junta)
    echo "foco: classes $lista"
    "${MVN[@]}" test -pl "$donos" -am -Dtest="$lista" -Dsurefire.failIfNoSpecifiedTests=false "$@"
  fi
}

nivel=${1:-}
[[ $# -gt 0 ]] && shift
case $nivel in
  foco) foco "$@" ;;
  rapido) rapido "$@" ;;
  completo) "${MVN[@]}" test "$@" ;;
  *) uso ;;
esac
