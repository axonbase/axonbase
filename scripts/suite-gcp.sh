#!/usr/bin/env bash
# Suíte completa em máquinas descartáveis do GCP (Google Cloud Platform): cria, envia o código versionado, roda uma
# parte das classes em cada máquina, baixa os relatórios e apaga tudo. Detalhes em docs/testes.md.
# Tudo o que este roteiro cria, altera ou apaga começa com "axon-bench".
#
# Uso: PROJECT=<projeto> scripts/suite-gcp.sh
# Precisa de uma imagem axon-bench-base (Java 21 e Maven) já criada, no próprio projeto ou em IMAGE_PROJECT.
# A rede é sempre a própria (axon-bench), com SSH aberto só para o IP de quem roda; nada usa a rede default.
set -euo pipefail

PROJECT=${PROJECT:?defina PROJECT com o id do projeto GCP}
ZONE=${ZONE:-us-central1-a}
MACHINE=${MACHINE:-}             # vazio: c2d-standard-8, ou c2d-standard-4 se a cota global não comportar
SHARDS=${SHARDS:-4}
MAX_RUN=${MAX_RUN:-60m}          # o GCP apaga a máquina nesse prazo, mesmo que este roteiro morra
LIMITE_TESTES=${LIMITE_TESTES:-45m}
PRECO_VCPU=0.0454                # US$ por hora e por vCPU de uma c2d-standard em us-central1, sob demanda
REF=${REF:-HEAD}
KEY=${KEY:-$HOME/.ssh/axon_bench}
NETWORK=axon-bench
IMAGE=${IMAGE:-axon-bench-base}
IMAGE_PROJECT=${IMAGE_PROJECT:-$PROJECT}
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
RUN=$(date +%m%d%H%M%S)
RESULTS=${RESULTS:-$ROOT/target/suite-gcp/$RUN}
KNOWN=$RESULTS/known_hosts

G() { gcloud --project="$PROJECT" --quiet "$@"; }
log() { printf '[suite %s] %s\n' "$(date +%H:%M:%S)" "$*"; }
exists() { G "$@" >/dev/null 2>&1; }
nome() { echo "axon-bench-suite-$RUN-$1"; }

SSH_OPTS=(-i "$KEY" -o UserKnownHostsFile="$KNOWN" -o StrictHostKeyChecking=accept-new -o ConnectTimeout=10
          -o ServerAliveInterval=30 -o LogLevel=ERROR)
remote() { local ip=$1; shift; ssh "${SSH_OPTS[@]}" "bench@$ip" "$@"; }

rede() {
  local meu_ip
  meu_ip=$(curl -fsS --max-time 10 https://checkip.amazonaws.com)
  exists compute networks describe "$NETWORK" || G compute networks create "$NETWORK" --subnet-mode=auto
  if exists compute firewall-rules describe "$NETWORK-ssh"; then
    G compute firewall-rules update "$NETWORK-ssh" --source-ranges="$meu_ip/32" >/dev/null
  else
    G compute firewall-rules create "$NETWORK-ssh" --network="$NETWORK" --allow=tcp:22 --source-ranges="$meu_ip/32"
  fi
}

# Escolhe o tamanho pela cota global de CPU (CPUS_ALL_REGIONS), que a cota da região não mostra.
escolher_maquina() {
  local livres cpus
  livres=$(G compute project-info describe --flatten='quotas[]' --format='value(quotas.metric,quotas.limit,quotas.usage)' |
    awk '$1=="CPUS_ALL_REGIONS" {print int($2-$3)}')
  if [[ -z $MACHINE ]]; then
    MACHINE=c2d-standard-8
    if [[ -n $livres ]] && (( livres < SHARDS * 8 )); then
      MACHINE=c2d-standard-4
      log "só há $livres vCPUs livres na cota global: usando $MACHINE"
    fi
  fi
  cpus=${MACHINE##*-}
  if [[ -n $livres ]] && (( livres < SHARDS * cpus )); then
    echo "cota global de CPU insuficiente: $SHARDS x $MACHINE pede $(( SHARDS * cpus )) e há $livres livres" >&2
    exit 2
  fi
  PRECO_HORA=${PRECO_HORA:-$(awk -v c="$cpus" -v p="$PRECO_VCPU" 'BEGIN {printf "%.4f", c*p}')}
}

# Insiste: uma queda de rede no meio não pode deixar máquina ligada.
apagar() {
  local t vivas
  for t in $(seq 1 20); do
    if vivas=$(G compute instances list --filter="name~^axon-bench-suite-$RUN-" --format='value(name)' 2>/dev/null); then
      [[ -z $vivas ]] && return 0
      log "apagando as máquinas"
      # shellcheck disable=SC2086
      G compute instances delete $vivas --zone="$ZONE" --delete-disks=all >/dev/null && return 0
    fi
    sleep 15
  done
  log "ATENÇÃO: não consegui apagar as máquinas axon-bench-suite-$RUN-* de $PROJECT. O GCP as apaga em $MAX_RUN."
  log "para apagar agora: gcloud --project=$PROJECT compute instances list --filter='name~^axon-bench-suite-$RUN-'"
}

parte() { # número da máquina
  local i=$1 dir=$RESULTS/maquina-$1 ip pronto=0 t
  mkdir -p "$dir"
  G compute instances create "$(nome "$i")" --zone="$ZONE" --machine-type="$MACHINE" --network="$NETWORK" \
    --image="$IMAGE" --image-project="$IMAGE_PROJECT" --boot-disk-size=30GB --boot-disk-type=pd-balanced \
    --max-run-duration="$MAX_RUN" --instance-termination-action=DELETE --no-service-account --no-scopes \
    --labels=finalidade=axon-bench \
    --metadata="block-project-ssh-keys=TRUE,ssh-keys=bench:$(cat "$KEY.pub")" >"$dir/criacao.log" 2>&1
  date +%s >"$dir/inicio"
  ip=$(G compute instances describe "$(nome "$i")" --zone="$ZONE" \
    --format='value(networkInterfaces[0].accessConfigs[0].natIP)')
  for t in $(seq 1 60); do
    if remote "$ip" true 2>/dev/null; then pronto=1; break; fi
    sleep 5
  done
  [[ $pronto == 1 ]] || { log "máquina $i: SSH não respondeu"; return 1; }
  git -C "$ROOT" archive --format=tar "$REF" | remote "$ip" 'rm -rf ~/axonbase && mkdir ~/axonbase && tar -x -C ~/axonbase'
  remote "$ip" 'cat > ~/parte.txt' <"$RESULTS/parte-$i.txt"
  log "máquina $i: compilando e testando $(wc -l <"$RESULTS/parte-$i.txt" | tr -d ' ') classes"
  local mvn="mvn -B -ntp -Dgpg.skip=true -Dmaven.javadoc.skip=true -Dmaven.source.skip=true" rc=
  # os testes rodam soltos na máquina: se o SSH cair, continuam, e o roteiro volta a perguntar
  remote "$ip" "cat > ~/rodar.sh" <<EOT
cd ~/axonbase
timeout 15m $mvn install -DskipTests > ~/build.log 2>&1 &&
  timeout $LIMITE_TESTES $mvn test -fae -Dsurefire.includesFile=\$HOME/parte.txt -Dmaven.test.failure.ignore=true > ~/test.log 2>&1
echo \$? > ~/rc
EOT
  remote "$ip" 'rm -f ~/rc; nohup bash ~/rodar.sh >/dev/null 2>&1 </dev/null &'
  for t in $(seq 1 240); do
    rc=$(remote "$ip" 'cat ~/rc 2>/dev/null || true' 2>/dev/null) || rc=
    [[ -n $rc ]] && break
    sleep 15
  done
  rc=${rc:-124}
  echo "$rc" >"$dir/rc"
  remote "$ip" 'cd ~ && tar -czf - build.log test.log axonbase/*/target/surefire-reports 2>/dev/null' | tar -xzf - -C "$dir" ||
    log "máquina $i: não foi possível baixar todos os resultados"
  date +%s >"$dir/fim"
  log "máquina $i: terminou (código $rc)"
  G compute instances delete "$(nome "$i")" --zone="$ZONE" --delete-disks=all >/dev/null
}

[[ -f $KEY ]] || ssh-keygen -q -t ed25519 -N '' -C axon-bench -f "$KEY"
[[ $IMAGE == axon-bench* ]] || { echo "a imagem precisa começar com axon-bench" >&2; exit 2; }
gcloud --project="$IMAGE_PROJECT" --quiet compute images describe "$IMAGE" >/dev/null ||
  { echo "não consegui ler a imagem $IMAGE em $IMAGE_PROJECT" >&2; exit 2; }
git -C "$ROOT" diff --quiet "$REF" -- || log "atenção: há mudanças não commitadas, que NÃO serão testadas"
mkdir -p "$RESULTS"
SHA=$(git -C "$ROOT" rev-parse --short "$REF")
# a divisão e a conferência usam a mesma versão que vai para as máquinas
CODIGO=$RESULTS/codigo
mkdir -p "$CODIGO"
git -C "$ROOT" archive --format=tar "$REF" | tar -x -C "$CODIGO"
python3 -I "$ROOT/scripts/suite-gcp.py" dividir "$CODIGO" "$SHARDS" "$RESULTS"

INICIO=$(date +%s)
trap apagar EXIT
trap 'exit 130' INT TERM
escolher_maquina
rede
log "commit $SHA em $SHARDS máquinas $MACHINE"
pids=()
for i in $(seq 1 "$SHARDS"); do
  parte "$i" &
  pids+=($!)
done
for p in "${pids[@]}"; do wait "$p" || true; done
apagar
trap - EXIT

rc=0
python3 -I "$ROOT/scripts/suite-gcp.py" resumir "$CODIGO" "$SHARDS" "$RESULTS" "$PRECO_HORA" \
  "$(( $(date +%s) - INICIO ))" "$SHA" | tee "$RESULTS/resumo.txt" || rc=$?
log "resultados em $RESULTS"
exit "$rc"
