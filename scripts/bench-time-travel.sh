#!/usr/bin/env bash
# Custo de ligar o Time Travel: vazão de escrita com o histórico desligado (records) e ligado (history).
# Só em máquina dedicada (no GCP), nunca no notebook. Uso:
#   scripts/bench-time-travel.sh <classpath-do-teste> [segundos] [repeticoes]
# O classpath vem de: mvn -o -q dependency:build-classpath -pl axonbase-core -Dmdep.outputFile=cp.txt
#   com axonbase-core/target/classes e axonbase-core/target/test-classes na frente.
set -euo pipefail

classpath=${1:?uso: $0 <classpath> [segundos] [repeticoes]}
seconds=${2:-20}
rounds=${3:-3}
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

for mode in kv sql; do
  for threads in 8 64; do
    for variant in records history; do
      for round in $(seq 1 "$rounds"); do
        dir="$work/$variant-$mode-$threads-$round"
        mkdir -p "$dir"
        result=$(java -cp "$classpath" com.axonbase.core.journal.WriteCostBench "$variant" "$mode" "$dir" "$seconds" "$threads" | grep '^RESULT' | sed 's/RESULT ops=//')
        echo "$mode threads=$threads $variant round=$round ops/s=$result"
        rm -rf "$dir"
      done
    done
  done
done
