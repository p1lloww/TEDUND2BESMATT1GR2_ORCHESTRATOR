#!/usr/bin/env bash
# Proves that the audit outbox keeps the guarantee of the D08 with the RabbitMQ off the air (QUA-03, D48):
#
#   docker compose stop rabbitmq
#   1. POST /institutions through the gateway ──▶ 201: the operation is not held by the RabbitMQ
#   2. the event waits in the outbox of the academic-service (sent_at empty) and is not in the audit-service
#   docker compose start rabbitmq
#   3. the publisher sends it (sent_at filled) and the audit-service writes it: exactly ONE log of that operation
#   4. some seconds later it is still one: the outbox does not send it twice
#   cleanup: the test institution is deactivated (one more log, through the normal path)
#
# With the whole system up (scripts/start.sh). Needs curl, jq and docker. The RabbitMQ is started again on any exit.
#   SCEA_GATEWAY_URL     address of the gateway (default http://localhost:8080)
#   SCEA_ADMIN_EMAIL     administrator (default: SCEA_ADMIN_EMAIL of the .env of the identity-service)
#   SCEA_ADMIN_PASSWORD  its password  (default: SCEA_ADMIN_PASSWORD of the .env of the identity-service)
set -u
source "$(dirname "$0")/lib.sh"

env_value() {
  local value
  value=$(grep -E "^$2=" "$1" 2>/dev/null | tail -n 1 | cut -d= -f2-)
  echo "${value:-${3:-}}"
}
IDENTITY_ENV="$SCEA_HOME/TEDUND2BESMATT1GR2_IDENTITY/.env"
[ -f "$IDENTITY_ENV" ] || IDENTITY_ENV="$IDENTITY_ENV.example"
API=${SCEA_GATEWAY_URL:-http://localhost:8080}
ADMIN_EMAIL=${SCEA_ADMIN_EMAIL:-$(env_value "$IDENTITY_ENV" SCEA_ADMIN_EMAIL)}
ADMIN_PASSWORD=${SCEA_ADMIN_PASSWORD:-$(env_value "$IDENTITY_ENV" SCEA_ADMIN_PASSWORD)}

FAILURES=0
check() { if [ "$2" = "$3" ]; then ok "$1"; else fail "$1  [esperado: $2 | veio: $3]"; FAILURES=$((FAILURES + 1)); fi; }
stop_here() { fail "$1"; exit 1; }

# psql in the PostgreSQL container of a compose project (scea-academic, scea-audit), one value per line.
sql() {
  local container
  container=$(docker ps -q --filter "label=com.docker.compose.project=$1" --filter "label=com.docker.compose.service=postgres")
  [ -n "$container" ] || { echo "sem-container"; return; }
  docker exec "$container" sh -c "psql -U \"\$POSTGRES_USER\" -d \"\$POSTGRES_DB\" -Atc \"$2\""
}
rabbitmq() { (cd "$ORCHESTRATOR_DIR" && docker compose "$@" rabbitmq >/dev/null 2>&1); }
# Management API of the RabbitMQ, with the user of the .env of the ORCHESTRATOR.
rabbit_api() { curl -s -m 5 -u "$(env_value "$ORCHESTRATOR_DIR/.env" RABBITMQ_USER scea):$(env_value "$ORCHESTRATOR_DIR/.env" RABBITMQ_PASSWORD)" \
  "http://localhost:$(env_value "$ORCHESTRATOR_DIR/.env" RABBITMQ_UI_PORT 15672)/api/$1" "${@:2}"; }
rabbitmq_up() { rabbit_api overview -o /dev/null -w '%{http_code}'; }
dead_letters() { rabbit_api queues/%2F/audit.events.dlq | jq -r '.messages // 0'; }

# Whatever happens, the RabbitMQ is left running.
trap 'rabbitmq start' EXIT

echo "${BOLD}Outbox da auditoria com o RabbitMQ fora do ar (QUA-03)${RESET}  $(date '+%Y-%m-%d %H:%M:%S %Z')"

info "Preparo"
[ "$(curl -s -o /dev/null -m 10 -w '%{http_code}' "$API/actuator/health")" = 200 ] || stop_here "o gateway não responde: rode scripts/start.sh"
token=$(curl -s -m 10 -X POST "$API/auth/login" -H 'Content-Type: application/json' \
  -d "$(jq -nc --arg e "$ADMIN_EMAIL" --arg p "$ADMIN_PASSWORD" '{email: $e, password: $p}')" | jq -r '.token // empty')
[ -n "$token" ] || stop_here "login do administrador $ADMIN_EMAIL recusado (senha trocada? defina SCEA_ADMIN_PASSWORD)"
ok "sistema no ar e administrador autenticado"
dead_before=$(dead_letters)
ok "mensagens já na fila de mensagens mortas antes do teste: $dead_before"

info "1. RabbitMQ parado: a operação conclui normalmente"
rabbitmq stop
check "RabbitMQ parado" 000 "$(rabbitmq_up)"
tag=$(date +%s | tail -c 6)
started=$(date +%s%N)
status=$(curl -s -m 15 -o /tmp/qua03-body.$$ -w '%{http_code}' -X POST "$API/institutions" -H "Authorization: Bearer $token" \
  -H 'Content-Type: application/json' -d "$(jq -nc --arg t "$tag" \
  '{acronym: ("OB" + $t), name: ("IES do teste da outbox " + $t), centralEmail: ("outbox" + $t + "@demo.scea.local"), centralPhone: ("71330" + $t)}')")
elapsed=$(( ($(date +%s%N) - started) / 1000000 ))
institution=$(jq -r '.id // empty' /tmp/qua03-body.$$ 2>/dev/null); rm -f /tmp/qua03-body.$$
check "POST /institutions com o RabbitMQ parado responde 201 (em ${elapsed} ms)" 201 "$status"
[ -n "$institution" ] || stop_here "a instituição não foi criada; nada mais a conferir"

info "2. O evento espera na outbox do academic e ainda não está no audit"
sleep 5   # more than two rounds of the publisher (every 2 s): it tried and could not send
check "1 evento da instituição na outbox, sem sent_at" "1 0" \
  "$(sql scea-academic "select count(*) || ' ' || count(sent_at) from scea.audit_outbox where payload->>'entityId' = '$institution'")"
check "nenhum log da instituição no audit-service" 0 "$(sql scea-audit "select count(*) from scea.audit_log where entity_id = '$institution'")"

info "3. RabbitMQ de volta: o log chega ao audit-service"
rabbitmq start
waited=0
until [ "$(rabbitmq_up)" = 200 ] || [ "$waited" -ge 60 ]; do sleep 1; waited=$((waited + 1)); done
check "RabbitMQ no ar de novo (${waited} s)" 200 "$(rabbitmq_up)"
waited=0
until [ "$(sql scea-audit "select count(*) from scea.audit_log where entity_id = '$institution'")" = 1 ] || [ "$waited" -ge 90 ]; do
  sleep 1; waited=$((waited + 1))
done
check "o log da criação chegou ao audit-service (${waited} s depois do RabbitMQ)" 1 \
  "$(sql scea-audit "select count(*) from scea.audit_log where entity_id = '$institution' and operation_type = 'CREATE'")"
check "o evento foi marcado como enviado na outbox" 1 \
  "$(sql scea-academic "select count(sent_at) from scea.audit_outbox where payload->>'entityId' = '$institution'")"

info "4. Sem duplicar"
sleep 8
check "ainda 1 log da instituição no audit-service" 1 "$(sql scea-audit "select count(*) from scea.audit_log where entity_id = '$institution'")"
check "o administrador vê 1 log pela API (GET /audit-logs?entityId=...)" 1 \
  "$(curl -s -m 10 "$API/audit-logs?entityId=$institution" -H "Authorization: Bearer $token" | jq -r '.totalElements')"
check "nenhum evento novo na fila de mensagens mortas (audit.events.dlq)" "$dead_before" "$(dead_letters)"

info "Limpeza"
curl -s -o /dev/null -m 10 -X PATCH "$API/institutions/$institution/deactivate" -H "Authorization: Bearer $token"
ok "instituição de teste OB$tag inativada"

echo
if [ "$FAILURES" -eq 0 ]; then
  echo "${GREEN}${BOLD}Todas as conferências passaram:${RESET} a operação não dependeu do RabbitMQ e o log chegou uma única vez."
else
  echo "${RED}${BOLD}$FAILURES conferência(s) falharam.${RESET}"
fi
exit "$FAILURES"
