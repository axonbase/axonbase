#!/usr/bin/env bash
# Carga pequena do piloto experimental de shards, em 4 máquinas. Opt-in: nada disto roda na suíte.
#
# Máquinas: 3 com um nó do shard s0 (portas 8000 e 9000) e um do s1 (8001 e 9001) cada, e 1 com o gateway
# (porta 8080) e o gerador. Todas com Java 21. Abra as portas só na rede interna.
#
#   1. Na máquina com o código:  scripts/pilot-gates/run.sh bundle
#      Copie target/pilot-gates/axon-pilot-gates.tar.gz para as 4 máquinas e extraia em ~.
#   2. Em cada nó (NODE=n1, n2 ou n3; IP é o interno da própria máquina; PEERS são os IPs das outras duas):
#        SHARD=s0 NODE=n1 IP=<ip> PEERS=<ip2>,<ip3> AXON_SECRET=... AXON_ROOT_PASSWORD=... AXON_SHARD_SECRET=... \
#        axon-pilot-gates/run.sh node
#      e o mesmo comando com SHARD=s1. O processo fica em segundo plano, com o log e o pid em ~/piloto-dados.
#   3. Na quarta máquina, com AXON_GATEWAY_SHARDS e as credenciais:  axon-pilot-gates/run.sh gateway
#      e depois:  axon-pilot-gates/run.sh load run --gateway http://127.0.0.1:8080 --out out --user root --pass ...
#   4. Aos 20 e 40 minutos, derrube o líder de s0 e o de s1:  axon-pilot-gates/run.sh kill s0
#      (só age no nó que for líder; imprime "s0,<instante em ms>", que vai para out/quedas.csv).
#   Em cada nó, uma vez por minuto:  axon-pilot-gates/run.sh disk   (imprime "nó,<ms>,<KB>", para out/disco.csv).
#   5. axon-pilot-gates/run.sh load check --out out   (sai com 1 se reprovar; sem quedas ou disco, reprova)
#
# JAVA_OPTS (padrão -Xmx3g) vale para todos os processos.
set -euo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
JAVA_OPTS=${JAVA_OPTS:--Xmx3g}
STATE=${STATE:-$HOME/piloto-dados}

bundle() {
    local root out stage name module classes
    root=$(cd "$HERE/../.." && pwd)
    out="$root/target/pilot-gates"
    mkdir -p "$out"
    stage=$(mktemp -d "$out/stage.XXXXXX")
    mkdir -p "$stage/axon-pilot-gates/lib"
    (cd "$root" && mvn -B -q -pl axonbase-server -am test-compile \
        org.apache.maven.plugins:maven-dependency-plugin:3.8.1:build-classpath \
        -Dmdep.outputFile=target/classpath.txt >/dev/null)
    tr ':' '\n' < "$root/axonbase-server/target/classpath.txt" | grep '\.jar$' | grep -v '/com/axonbase/' \
        | while read -r dependency; do cp "$dependency" "$stage/axon-pilot-gates/lib/"; done
    for module in "$root"/axonbase-*/; do
        name=$(basename "$module")
        for classes in classes test-classes; do
            if [ -d "$module/target/$classes" ]; then
                jar --create --file "$stage/axon-pilot-gates/lib/$name-$classes.jar" -C "$module/target/$classes" .
            fi
        done
    done
    cp "$HERE/run.sh" "$stage/axon-pilot-gates/run.sh"
    tar -C "$stage" -czf "$out/axon-pilot-gates.tar.gz" axon-pilot-gates
    echo "pacote: $out/axon-pilot-gates.tar.gz"
}

java_cp() {
    [ -d "$HERE/lib" ] || { echo "rode de dentro do pacote extraído" >&2; exit 2; }
    # shellcheck disable=SC2086
    exec java $JAVA_OPTS -cp "$HERE/lib/*" "$@"
}

node() {
    : "${SHARD:?}" "${NODE:?}" "${IP:?}" "${PEERS:?}" "${AXON_SECRET:?}" "${AXON_ROOT_PASSWORD:?}"
    : "${AXON_SHARD_SECRET:?}"
    local http=8000 raft=9000 peers="" peer
    [ "$SHARD" = s1 ] && http=8001 raft=9001
    for peer in ${PEERS//,/ }; do peers="$peers${peers:+,}$peer:$raft"; done
    mkdir -p "$STATE"
    AXON_PATH="$STATE/$SHARD/db" AXON_PORT=$http AXON_BIND="$IP" AXON_REQUIRE_AUTH=true \
    AXON_CLUSTER_ID="$SHARD" AXON_NODE_ID="$NODE" AXON_RAFT_BIND="$IP:$raft" AXON_RAFT_PEERS="$peers" \
    AXON_ROOT_USER=root AXON_RATE_LIMIT=0 \
        nohup java $JAVA_OPTS -cp "$HERE/lib/*" com.axonbase.server.Main start >"$STATE/$SHARD.log" 2>&1 &
    echo $! >"$STATE/$SHARD.pid"
    echo "http://$IP:$http" >"$STATE/$SHARD.url"
}

# Derruba, sem aviso, o nó deste shard se ele for o líder. Só o processo que este roteiro subiu.
kill_leader() {
    local shard=$1
    if curl -fsS --max-time 2 "$(cat "$STATE/$shard.url")/ready" | grep -q '"LEADER"'; then
        echo "$shard,$(date +%s%3N)"
        kill -9 "$(cat "$STATE/$shard.pid")"
    else
        return 1
    fi
}

command=${1:-}
[ $# -gt 0 ] && shift
case "$command" in
    bundle) bundle ;;
    node) node ;;
    kill) kill_leader "$1" ;;
    disk) echo "$(hostname),$(date +%s%3N),$(du -sk "$STATE" | cut -f1)" ;;
    gateway)
        : "${AXON_SHARD_SECRET:?}" "${AXON_GATEWAY_SHARDS:?}"
        export AXON_GATEWAY_BIND="${AXON_GATEWAY_BIND:-0.0.0.0}" AXON_GATEWAY_EXPERIMENTAL=true
        java_cp com.axonbase.server.Main gateway
        ;;
    load) java_cp com.axonbase.server.PilotLoad "$@" ;;
    *)
        awk 'NR > 1 && /^#/ { sub(/^# ?/, ""); print; next } NR > 1 { exit }' "$0"
        exit 2
        ;;
esac
