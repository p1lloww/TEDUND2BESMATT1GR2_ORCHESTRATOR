#!/usr/bin/env bash
# Proves that the 4 sagas leave nothing half done when a service fails (QUA-02, D46, D55, D56): for each one, the
# failure is provoked, the compensation is read in the log of the orchestrator and the final state is checked in
# BOTH services of the saga.
#
#   1. registration  e-mail that is already the login of the admin ──▶ identity 409 ──▶ academic DELETE
#   2. edition       new name + e-mail of the admin                ──▶ identity 409 ──▶ academic PUT with the data before
#   3. deactivation  professor WITHOUT account, registered straight in the academic (the state a failed compensation
#                    of the registration leaves)                   ──▶ identity 404 ──▶ academic reactivate
#                    Not the identity-service stopped: the academic itself asks the identity for the account id of
#                    the professor in its answer (EST-04), so the step 1 is already refused with 503 and there is
#                    nothing to compensate.
#   4. installation  orchestrator restarted with the failure of the step 3 on (D58)
#                                                                  ──▶ requests 503 ──▶ spaces DELETE of the 2 softwares
#   cleanup: the test professors are deactivated; the test request is installed normally and its softwares removed
#
# With the whole system up (scripts/start.sh) and the example accounts (scripts/prepare-demo.sh). Needs curl, jq and
# docker. Whatever happens, the identity-service and the normal orchestrator are left running.
#   SCEA_GATEWAY_URL     address of the gateway (default http://localhost:8080)
#   SCEA_ADMIN_EMAIL     administrator (default: SCEA_ADMIN_EMAIL of the .env of the identity-service)
#   SCEA_ADMIN_PASSWORD  its password  (default: SCEA_ADMIN_PASSWORD of the .env of the identity-service)
#   DEMO_PASSWORD        password of the example accounts of the prepare-demo.sh (default Demo@2026)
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
ACADEMIC_URL=http://localhost:8081
ADMIN_EMAIL=${SCEA_ADMIN_EMAIL:-$(env_value "$IDENTITY_ENV" SCEA_ADMIN_EMAIL)}
ADMIN_PASSWORD=${SCEA_ADMIN_PASSWORD:-$(env_value "$IDENTITY_ENV" SCEA_ADMIN_PASSWORD)}
DEMO_PASSWORD=${DEMO_PASSWORD:-Demo@2026}
COLLABORATOR_EMAIL="ana.ribeiro@demo.scea.local"
USER_EMAIL="bruno.santos@demo.scea.local"
SAGA_LOG="$LOGS/orchestrator.log"
TMP=$(mktemp -d)

FAILURES=0
check() { if [ "$2" = "$3" ]; then ok "$1"; else fail "$1  [esperado: $2 | veio: $3]"; FAILURES=$((FAILURES + 1)); fi; }
stop_here() { fail "$1"; exit 1; }

# Sends a request and keeps the HTTP status in STATUS and the body in $TMP/body.
#   call <base url> <token> <method> <path> [json body]
call() {
  local base=$1 token=$2 method=$3 path=$4 body=${5:-}
  local args=(-s -m 30 -o "$TMP/body" -w '%{http_code}' -X "$method")
  [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
  [ -n "$body" ] && args+=(-H 'Content-Type: application/json' -d "$body")
  : > "$TMP/body"
  STATUS=$(curl "${args[@]}" "$base$path")
}
value() { jq -r "($1) // empty" "$TMP/body" 2>/dev/null; }
json() { jq -nc "$@"; }
login() { call "$API" "" POST /auth/login "$(json --arg e "$1" --arg p "$2" '{email: $e, password: $p}')"; value .token; }

# psql in the PostgreSQL container of a compose project (scea-academic, scea-identity, …), one value per line.
sql() {
  local container
  container=$(docker ps -q --filter "label=com.docker.compose.project=$1" --filter "label=com.docker.compose.service=postgres")
  [ -n "$container" ] || { echo "sem-container"; return; }
  docker exec "$container" sh -c "psql -U \"\$POSTGRES_USER\" -d \"\$POSTGRES_DB\" -Atc \"$2\""
}

# The lines of the saga written to the log of the orchestrator since the mark: what the audience sees.
log_mark() { wc -l < "$SAGA_LOG"; }
saga_lines() { tail -n +"$(( $1 + 1 ))" "$SAGA_LOG" | grep -o '\[saga [a-zçãõ]*\].*\|\[falha provocada\].*'; }
show_log() { saga_lines "$1" | sed 's/^/      │ /'; }
logged() { saga_lines "$1" | grep -q -- "$2" && echo sim || echo não; }

# Operation types the audit-service received for an entity, oldest first (D08, D55), after the outbox delivered them.
audit_operations() {
  local waited=0 ops
  while :; do
    ops=$(sql scea-audit "select string_agg(operation_type, ' ' order by occurred_at, id) from scea.audit_log where entity_id = '$1'")
    [ "$(echo "$ops" | wc -w)" -ge "$2" ] || [ "$waited" -ge 20 ] && break
    sleep 1; waited=$((waited + 1))
  done
  echo "$ops"
}

app_entry() { for entry in "${APPS[@]}"; do [ "$(field "$entry" 1)" = "$1" ] && echo "$entry"; done; }
IDENTITY_ENTRY=$(app_entry identity-service)
ORCHESTRATOR_ENTRY=$(app_entry orchestrator)
FAILURE_ON=false

# The gateway sees a restarted orchestrator only after its next look at the Eureka (5 s): waits for an answer of the
# orchestrator itself (404 of a request that does not exist) instead of the 503 of "no instance".
wait_gateway_to_orchestrator() {
  local waited=0
  until [ "$waited" -ge 60 ]; do
    call "$API" "$collaborator" PATCH "/software-requests/00000000-0000-0000-0000-000000000000/install"
    [ "$STATUS" = 404 ] && return 0
    sleep 1; waited=$((waited + 1))
  done
  return 1
}

restore() {
  if ! pid_alive identity-service; then echo; info "Religando o identity-service"; start_app "$IDENTITY_ENTRY"; fi
  if [ "$FAILURE_ON" = true ]; then
    echo; info "Reiniciando o orquestrador sem a falha provocada"
    stop_pid orchestrator; start_app "$ORCHESTRATOR_ENTRY"; FAILURE_ON=false
  fi
  rm -rf "$TMP"
}
trap restore EXIT

echo "${BOLD}Compensações das 4 sagas (QUA-02)${RESET}  $(date '+%Y-%m-%d %H:%M:%S %Z')"

info "Preparo"
[ "$(curl -s -o /dev/null -m 10 -w '%{http_code}' "$API/actuator/health")" = 200 ] || stop_here "o gateway não responde: rode scripts/start.sh"
[ -f "$SAGA_LOG" ] || stop_here "sem $SAGA_LOG: o orquestrador precisa ter subido pelo scripts/start.sh"
admin=$(login "$ADMIN_EMAIL" "$ADMIN_PASSWORD")
[ -n "$admin" ] || stop_here "login do administrador $ADMIN_EMAIL recusado (senha trocada? defina SCEA_ADMIN_PASSWORD)"
collaborator=$(login "$COLLABORATOR_EMAIL" "$DEMO_PASSWORD")
user=$(login "$USER_EMAIL" "$DEMO_PASSWORD")
[ -n "$collaborator" ] && [ -n "$user" ] || stop_here "contas de exemplo sem login: rode scripts/prepare-demo.sh"
call "$API" "$collaborator" GET "/spaces?size=100"
lab=$(value '[.. | objects | select(.acronym? == "LAB-INF1" and .status? != "INACTIVE")][0].id')
[ -n "$lab" ] || stop_here "LAB-INF1 não encontrado: rode scripts/prepare-demo.sh"
call "$API" "$admin" GET "/professors?registrationNumber=UCS-2026-001&size=100"
center=$(value '[.content[] | select(.registrationNumber == "UCS-2026-001")][0].centerId')
[ -n "$center" ] || stop_here "CCET não encontrado: rode scripts/prepare-demo.sh"
ok "sistema no ar; administrador, Ana (colaboradora) e Bruno (usuário) autenticados; CCET e LAB-INF1 encontrados"
tag=$(date +%s | tail -c 6)
accounts_before=$(sql scea-identity "select count(*) from scea.identity_user_account")

# ---------------------------------------------------------------------------------------------- 1. registration
info "1. Cadastro de docente (ORQ-02): o e-mail já é o login do administrador"
mark=$(log_mark)
call "$API" "$admin" POST /professors "$(json --arg c "$center" --arg r "QUA02-C$tag" --arg e "$ADMIN_EMAIL" \
  '{centerId: $c, registrationNumber: $r, fullName: "Docente Que Nao Deve Ficar", email: $e, phone: "71999990201"}')"
check "o front recebe 409 do identity" 409 "$STATUS"
check "com a mensagem do identity" "Este e-mail já é o login de outra conta." "$(value .message)"
show_log "$mark"
check "log: o passo 2 falhou e a compensação removeu o docente" "sim sim" \
  "$(logged "$mark" "2/2 identity falhou") $(logged "$mark" "compensação: docente .* removido")"
removed=$(saga_lines "$mark" | grep -o 'docente [0-9a-f-]\{36\} cadastrado' | head -1 | cut -d' ' -f2)
check "academic: nenhum docente com a matrícula QUA02-C$tag" 0 \
  "$(sql scea-academic "select count(*) from scea.academic_professor where registration_number = 'QUA02-C$tag'")"
check "identity: nenhuma conta nova" "$accounts_before" "$(sql scea-identity "select count(*) from scea.identity_user_account")"
check "audit: o cadastro e a compensação ficam registrados (D55)" "CREATE UPDATE" "$(audit_operations "$removed" 2)"

# ---------------------------------------------------------------------------------------------- 2. edition
info "2. Edição de docente (ORQ-03): nome novo e o e-mail do administrador"
email="qua02.$tag@demo.scea.local"
call "$API" "$admin" POST /professors "$(json --arg c "$center" --arg r "QUA02-$tag" --arg e "$email" \
  '{centerId: $c, registrationNumber: $r, fullName: "Docente da Demonstracao", email: $e, phone: "71999990202"}')"
[ "$STATUS" = 201 ] || stop_here "o docente de teste não foi cadastrado ($STATUS): $(head -c 300 "$TMP/body")"
professor=$(value .professor.id)
ok "docente de teste QUA02-$tag cadastrado pelo caminho feliz ($email)"
mark=$(log_mark)
call "$API" "$admin" PUT "/professors/$professor" "$(json --arg r "QUA02-$tag" --arg e "$ADMIN_EMAIL" \
  '{registrationNumber: $r, fullName: "Nome Que Nao Deve Ficar", email: $e, phone: "71999990202"}')"
check "o front recebe 409 do identity" 409 "$STATUS"
show_log "$mark"
check "log: o passo 2 falhou e o docente voltou aos dados de antes" "sim sim" \
  "$(logged "$mark" "2/2 identity falhou") $(logged "$mark" "voltou aos dados de antes")"
check "academic: nome e e-mail de antes" "Docente da Demonstracao|$email" \
  "$(sql scea-academic "select full_name || '|' || email from scea.academic_professor where id = '$professor'")"
check "identity: o login da conta continua o e-mail de antes" "$email" \
  "$(sql scea-identity "select login from scea.identity_user_account where professor_id = '$professor'")"
check "audit: cadastro, edição e compensação (D55)" "CREATE UPDATE UPDATE" "$(audit_operations "$professor" 3)"

# ---------------------------------------------------------------------------------------------- 3. deactivation
info "3. Inativação de docente (ORQ-04): docente sem conta de acesso"
# Straight to the academic (127.0.0.1:8081, D54): the step 1 of the registration without the step 2, as a failed
# compensation of the ORQ-02 would leave it.
call "$ACADEMIC_URL" "$admin" POST /internal/professors "$(json --arg c "$center" --arg r "QUA02-S$tag" \
  --arg e "qua02.s$tag@demo.scea.local" \
  '{centerId: $c, registrationNumber: $r, fullName: "Docente Sem Conta", email: $e, phone: "71999990203"}')"
[ "$STATUS" = 201 ] || stop_here "o docente sem conta não foi cadastrado no academic ($STATUS): $(head -c 300 "$TMP/body")"
orphan=$(value .id)
ok "docente QUA02-S$tag cadastrado só no academic, sem conta no identity"
mark=$(log_mark)
call "$API" "$admin" PATCH "/professors/$orphan/deactivate" '{"reason": "Demonstração da compensação"}'
check "o front recebe 404 do identity" 404 "$STATUS"
check "com a mensagem do identity" "Conta de acesso do docente não encontrada." "$(value .message)"
show_log "$mark"
check "log: o passo 2 falhou e o docente foi reativado" "sim sim sim" \
  "$(logged "$mark" "1/2 academic: docente .* inativado") $(logged "$mark" "2/2 identity falhou") \
$(logged "$mark" "compensação: docente .* reativado")"
check "academic: o docente continua ACTIVE" ACTIVE \
  "$(sql scea-academic "select status from scea.academic_professor where id = '$orphan'")"
check "academic: o histórico ganhou a inativação e o desfazer (D55)" "INACTIVE ACTIVE" \
  "$(sql scea-academic "select string_agg(status, ' ' order by changed_at) from (select status, changed_at from scea.academic_professor_status_history where professor_id = '$orphan' order by changed_at desc limit 2) last_two")"
check "identity: continua sem conta para o docente" 0 \
  "$(sql scea-identity "select count(*) from scea.identity_user_account where professor_id = '$orphan'")"
check "audit: cadastro, inativação e compensação (D55)" "CREATE DEACTIVATE UPDATE" "$(audit_operations "$orphan" 3)"
call "$API" "$admin" GET "/professors/$orphan"
check "pelo gateway, o administrador vê o docente ACTIVE com \"Inativação desfeita…\"" "ACTIVE sim" \
  "$(value .status) $(value '.statusHistory[].reason' | grep -q '^Inativação desfeita' && echo sim || echo não)"

# ---------------------------------------------------------------------------------------------- 4. installation
info "4. Instalação de software (ORQ-05): o passo 3 falha depois dos 2 softwares registrados (D58)"
call "$API" "$user" POST /software-requests "$(json --arg l "$lab" --arg t "$tag" '{computerLabId: $l, items: [
  {softwareName: ("QUA02 Eclipse " + $t), downloadUrl: "https://eclipse.org", licenseType: "FREE", purpose: "Demonstração da compensação"},
  {softwareName: ("QUA02 Git " + $t), downloadUrl: "https://git-scm.com", licenseType: "FREE", purpose: "Demonstração da compensação"}]}')"
[ "$STATUS" = 201 ] || stop_here "Bruno não conseguiu pedir os softwares ($STATUS): $(head -c 300 "$TMP/body")"
request=$(value .id)
collaborator=$(login "$COLLABORATOR_EMAIL" "$DEMO_PASSWORD")
call "$API" "$collaborator" PATCH "/software-requests/$request/approve"
[ "$STATUS" = 200 ] || stop_here "Ana não conseguiu aprovar ($STATUS): $(head -c 300 "$TMP/body")"
ok "Bruno pediu 2 softwares para o LAB-INF1 e Ana aprovou"
stop_pid orchestrator
FAILURE_ON=true
start_app "$ORCHESTRATOR_ENTRY" --scea.demo.fail-step=installation.mark-installed || stop_here "o orquestrador não subiu com a falha"
wait_gateway_to_orchestrator || stop_here "o gateway não voltou a enxergar o orquestrador"
ok "orquestrador reiniciado com scea.demo.fail-step=installation.mark-installed"
mark=$(log_mark)
call "$API" "$collaborator" PATCH "/software-requests/$request/install"
check "o front recebe 503 (requests indisponível no passo 3)" 503 "$STATUS"
show_log "$mark"
check "log: 2 registrados, o passo 3 falhou e os 2 foram removidos" "sim sim sim" \
  "$(logged "$mark" "2/3 spaces: 2 software") $(logged "$mark" "compensando 2 software") $(logged "$mark" "2 software(s) removido(s)")"
check "requests: a solicitação continua APPROVED" APPROVED \
  "$(sql scea-requests "select status from scea.requests_software_request where id = '$request'")"
call "$API" "$collaborator" GET "/spaces/$lab/software"
check "spaces: o LAB-INF1 não tem os softwares do teste" 0 "$(value "[.[] | select(.name | endswith(\"$tag\"))] | length")"

# ---------------------------------------------------------------------------------------------- cleanup
info "Limpeza"
stop_pid orchestrator; start_app "$ORCHESTRATOR_ENTRY"; FAILURE_ON=false
wait_gateway_to_orchestrator || stop_here "o gateway não voltou a enxergar o orquestrador"
call "$API" "$collaborator" PATCH "/software-requests/$request/install"
check "sem a falha, a mesma instalação conclui: 200 INSTALLED" "200 INSTALLED" "$STATUS $(value .status)"
call "$API" "$collaborator" GET "/spaces/$lab/software"
for software in $(value "[.[] | select(.name | endswith(\"$tag\")) | .id] | join(\" \")"); do
  call "$API" "$collaborator" DELETE "/spaces/$lab/software/$software"
done
ok "softwares do teste removidos do LAB-INF1"
call "$API" "$admin" PATCH "/professors/$professor/deactivate" '{"reason": "Fim da demonstração das compensações"}'
check "docente de teste QUA02-$tag inativado pelo caminho feliz" 200 "$STATUS"
# Without an account the saga always compensates, so the professor of the scenario 3 is deactivated in the academic.
call "$ACADEMIC_URL" "$admin" PATCH "/internal/professors/$orphan/deactivate" '{"reason": "Fim da demonstração das compensações"}'
check "docente sem conta QUA02-S$tag inativado no academic" 200 "$STATUS"

echo
if [ "$FAILURES" -eq 0 ]; then
  echo "${GREEN}${BOLD}Todas as conferências passaram:${RESET} em cada saga a falha foi compensada e nada ficou pela metade."
else
  echo "${RED}${BOLD}$FAILURES conferência(s) falharam.${RESET}"
fi
exit "$FAILURES"
