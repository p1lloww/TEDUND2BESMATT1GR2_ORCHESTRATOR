#!/usr/bin/env bash
# Prepares the presentation (QUA-04, D44): with the whole system up (scripts/start.sh), it registers through the
# API Gateway one example account of each profile, the spaces of the collaborator and requests waiting to be analysed
# live, as the scripts/prepare-demo.sh of the 1st unit did against the monolith. The script of the presentation:
# docs/ROTEIRO_APRESENTACAO.md.
#
#   scripts/start.sh --front
#   scripts/prepare-demo.sh
#
# Everything goes through the gateway (http://localhost:8080, the same paths of the monolith), so the sagas, the rules
# and the audit log apply as in a real use. The passwords are defined with the link of the invite, read in the
# Mailpit inbox, as a professor does (D25): the system never receives a password from the administrator.
# Idempotent: what already exists is reused, so it can run again; nothing is duplicated.
#
# Needs bash, curl and jq.
#   SCEA_GATEWAY_URL     address of the gateway (default http://localhost:8080)
#   SCEA_ADMIN_EMAIL     administrator (default: SCEA_ADMIN_EMAIL of the .env of the identity-service)
#   SCEA_ADMIN_PASSWORD  its password  (default: SCEA_ADMIN_PASSWORD of the .env of the identity-service; set it
#                        here when the password was changed after the first startup)
#   DEMO_PASSWORD        password of the example accounts (default below; 8 to 72 characters, D31)
#   DEMO_DATE            usage date of the example reservations, YYYY-MM-DD (default: tomorrow). Use the day of the
#                        presentation or a later one: it cannot be in the past (RN017).
set -u
export LC_ALL=C
source "$(dirname "$0")/lib.sh"

# Value of a key in an env file, or the default when the file or the key is missing.
env_value() {
  local value
  value=$(grep -E "^$2=" "$1" 2>/dev/null | tail -n 1 | cut -d= -f2-)
  echo "${value:-${3:-}}"
}
IDENTITY_ENV="$SCEA_HOME/TEDUND2BESMATT1GR2_IDENTITY/.env"
[ -f "$IDENTITY_ENV" ] || IDENTITY_ENV="$IDENTITY_ENV.example"

API=${SCEA_GATEWAY_URL:-http://localhost:8080}
MAILPIT=http://127.0.0.1:$(env_value "$ORCHESTRATOR_DIR/.env" MAILPIT_UI_PORT 8025)
ADMIN_EMAIL=${SCEA_ADMIN_EMAIL:-$(env_value "$IDENTITY_ENV" SCEA_ADMIN_EMAIL)}
ADMIN_PASSWORD=${SCEA_ADMIN_PASSWORD:-$(env_value "$IDENTITY_ENV" SCEA_ADMIN_PASSWORD)}

DEMO_PASSWORD=${DEMO_PASSWORD:-Demo@2026}
day() { date -d "$1 day" +%F 2>/dev/null || date -v"$1"d +%F; }
DEMO_DATE=${DEMO_DATE:-$(day +1)}

# The IES and the CA of the example professors: the same ones of the scenario seed of the academic-service
# (DemoDataSeeder, profile "demo"). Registered here when the seed did not run, which is the case with start.sh.
UCSAL="UCSAL"
UCSAL_NAME="Universidade Católica do Salvador"
CCET="Escola de Engenharias e Ciências Tecnológicas (CCET)"

COLLABORATOR_NAME="Ana Paula Ribeiro"
COLLABORATOR_EMAIL="ana.ribeiro@demo.scea.local"
COLLABORATOR_REGISTRATION="UCS-2026-001"
USER_NAME="Bruno Carvalho Santos"
USER_EMAIL="bruno.santos@demo.scea.local"
USER_REGISTRATION="UCS-2026-002"

TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT

# Sends a request to the gateway and keeps the HTTP status in STATUS and the body in $TMP/body.
#   call <token> <method> <path> [json body]
call() {
  local token=$1 method=$2 path=$3 body=${4:-}
  local args=(-s -m 30 -o "$TMP/body" -w '%{http_code}' -X "$method")
  [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
  [ -n "$body" ] && args+=(-H 'Content-Type: application/json' -d "$body")
  : > "$TMP/body"
  STATUS=$(curl "${args[@]}" "$API$path")
}

# Field of the last JSON body, empty when it is not there.
value() { jq -r "($1) // empty" "$TMP/body" 2>/dev/null; }

json() { jq -nc "$@"; }

skip() { echo "  ${YELLOW}·${RESET} $1 (já existia)"; }

# Stops at the first step that fails: the next ones depend on it.
#   expect <description> <expected> <actual>
expect() {
  if [ "$2" = "$3" ]; then
    ok "$1"
  else
    fail "$1  [esperado: $2 | veio: $3]"
    [ -s "$TMP/body" ] && echo "      $(head -c 400 "$TMP/body")"
    echo
    echo "Nada foi desfeito. Corrija a causa e rode de novo: o que já existe é reaproveitado."
    exit 1
  fi
}

# Logs in and keeps the token in TOKEN, empty when the login is refused.
login() {
  call "" POST /auth/login "$(json --arg e "$1" --arg p "$2" '{email: $e, password: $p}')"
  TOKEN=$(value .token)
}

# Token of the newest invite e-mail sent to the address, in the Mailpit inbox (D25, D33).
invite_token() {
  local id attempt
  for attempt in $(seq 1 30); do
    id=$(curl -s -m 5 -G --data-urlencode "query=to:$1" "$MAILPIT/api/v1/search" | jq -r '.messages[0].ID // empty')
    if [ -n "$id" ]; then
      curl -s -m 5 "$MAILPIT/api/v1/message/$id" | jq -r '.Text + .HTML' \
        | grep -o 'token=[A-Za-z0-9._~-]*' | head -n 1 | cut -d= -f2
      return
    fi
    sleep 0.5
  done
}

# Registers the professor through the saga of the orchestrator (ORQ-02), or reuses the one with the same registration
# number, and leaves the account able to log in with DEMO_PASSWORD. Keeps the ids in PROFESSOR and ACCOUNT.
#   professor <registration> <name> <e-mail> <phone>
professor() {
  call "$admin" GET "/professors?registrationNumber=$1&size=100"
  PROFESSOR=$(value "[.content[] | select(.registrationNumber == \"$1\")][0].id")
  if [ -n "$PROFESSOR" ]; then
    call "$admin" GET "/professors/$PROFESSOR"
    ACCOUNT=$(value .accountId)
    skip "docente $2 ($1)"
    login "$3" "$DEMO_PASSWORD"
    expect "$2 entra com a senha de demonstração" 200 "$STATUS"
    return
  fi
  call "$admin" POST /professors "$(json --arg c "$center" --arg r "$1" --arg n "$2" --arg e "$3" --arg p "$4" \
    '{centerId: $c, registrationNumber: $r, fullName: $n, email: $e, phone: $p}')"
  expect "cadastra o docente $2 ($1) no CCET (saga: academic + identity)" 201 "$STATUS"
  PROFESSOR=$(value .professor.id)
  ACCOUNT=$(value .accountId)
  local token
  token=$(invite_token "$3")
  expect "o convite de $2 chegou ao Mailpit" yes "$([ -n "$token" ] && echo yes || echo no)"
  call "" POST /auth/password "$(json --arg t "$token" --arg p "$DEMO_PASSWORD" '{token: $t, newPassword: $p}')"
  expect "$2 define a senha pelo link do convite (D25)" 204 "$STATUS"
}

# Registers the space in the center of the collaborator, or reuses the one with the same acronym. Keeps the id in SPACE.
#   space <acronym> <name> <type> <capacity> <location> <description>
space() {
  call "$collaborator" GET "/spaces?size=100"
  SPACE=$(value "[.. | objects | select(.acronym? == \"$1\" and .status? != \"INACTIVE\")][0].id")
  if [ -n "$SPACE" ]; then
    skip "espaço $1"
    return
  fi
  call "$collaborator" POST /spaces "$(json --arg a "$1" --arg n "$2" --arg t "$3" --argjson c "$4" --arg l "$5" --arg d "$6" \
    '{acronym: $a, name: $n, type: $t, description: $d, capacity: $c, location: $l}')"
  expect "cadastra o espaço $1 ($2)" 201 "$STATUS"
  SPACE=$(value .id)
}

# Registers a software installed in the laboratory, unless one with the same name is there.
#   installed <name> <url> <license> <purpose> <subject>...
installed() {
  local name=$1 url=$2 license=$3 purpose=$4
  shift 4
  call "$collaborator" GET "/spaces/$lab/software"
  if [ -n "$(value "[.[] | select(.name == \"$name\")][0].id")" ]; then
    skip "software $name"
    return
  fi
  call "$collaborator" POST "/spaces/$lab/software" "$(json --arg n "$name" --arg u "$url" --arg l "$license" \
    --arg p "$purpose" '{name: $n, downloadUrl: $u, licenseType: $l, purpose: $p, subjects: $ARGS.positional}' --args "$@")"
  expect "registra o software $name no laboratório" 201 "$STATUS"
}

reservation() { json --arg s "$1" --arg d "$DEMO_DATE" --arg a "$2" --arg b "$3" '{spaceId: $s, usageDate: $d, startTime: $a, endTime: $b}'; }

echo "${BOLD}Dados da apresentação do SCEA (QUA-04)${RESET}  $(date '+%Y-%m-%d %H:%M %Z')"
echo "Gateway: $API   data de uso das reservas: $DEMO_DATE"

info "[0] O sistema está no ar"
expect "jq instalado" yes "$(command -v jq >/dev/null && echo yes || echo no)"
expect "a data de uso é hoje ou depois (RN017)" yes "$([[ ! "$DEMO_DATE" < "$(day +0)" ]] && echo yes || echo no)"
expect "a senha de demonstração tem de 8 a 72 caracteres (D31)" yes \
  "$([ "${#DEMO_PASSWORD}" -ge 8 ] && [ "${#DEMO_PASSWORD}" -le 72 ] && echo yes || echo no)"
expect "o gateway responde (scripts/start.sh)" 200 "$(curl -s -o /dev/null -m 10 -w '%{http_code}' "$API/actuator/health")"
expect "a caixa do Mailpit responde nesta máquina (D33)" 200 "$(curl -s -o /dev/null -m 10 -w '%{http_code}' "$MAILPIT/api/v1/info")"
login "$ADMIN_EMAIL" "$ADMIN_PASSWORD"
admin=$TOKEN
expect "login do administrador $ADMIN_EMAIL (senha trocada? defina SCEA_ADMIN_PASSWORD)" 200 "$STATUS"

info "[1] Administrador: a IES e o CA dos docentes de exemplo (RF001, RF007)"
call "$admin" GET "/institutions?acronym=$UCSAL&status=ACTIVE&size=100"
institution=$(value "[.content[] | select(.acronym == \"$UCSAL\")][0].id")
if [ -n "$institution" ]; then
  skip "IES $UCSAL"
else
  call "$admin" POST /institutions "$(json --arg a "$UCSAL" --arg n "$UCSAL_NAME" \
    '{acronym: $a, name: $n, centralEmail: "central@ucsal.demo.scea.local", centralPhone: "7130000001"}')"
  expect "cadastra a IES $UCSAL" 201 "$STATUS"
  institution=$(value .id)
fi
call "$admin" GET "/academic-centers?institutionId=$institution&status=ACTIVE&size=100"
center=$(value "[.content[] | select(.name == \"$CCET\")][0].id")
if [ -n "$center" ]; then
  skip "CA CCET"
else
  call "$admin" POST /academic-centers "$(json --arg i "$institution" --arg n "$CCET" \
    '{institutionId: $i, name: $n, centralEmail: "ccet@ucsal.demo.scea.local", centralPhone: "7130000012"}')"
  expect "cadastra o CA CCET na $UCSAL" 201 "$STATUS"
  center=$(value .id)
fi

info "[2] Administrador: os docentes de exemplo e o perfil Colaborador (RF015, RF019, D25)"
professor "$COLLABORATOR_REGISTRATION" "$COLLABORATOR_NAME" "$COLLABORATOR_EMAIL" 71999990001
collaborator_account=$ACCOUNT
professor "$USER_REGISTRATION" "$USER_NAME" "$USER_EMAIL" 71999990002
login "$COLLABORATOR_EMAIL" "$DEMO_PASSWORD"
if [ "$(value '.roles | index("COLLABORATOR") != null')" = true ]; then
  skip "perfil Colaborador de $COLLABORATOR_NAME"
else
  call "$admin" PUT "/accounts/$collaborator_account/roles/COLLABORATOR"
  expect "$COLLABORATOR_NAME recebe o perfil Colaborador" 200 "$STATUS"
fi

info "[3] Colaborador: os espaços do CCET (RF025 a RF027, RN012 a RN015)"
login "$COLLABORATOR_EMAIL" "$DEMO_PASSWORD"
collaborator=$TOKEN
expect "perfis de $COLLABORATOR_NAME" "COLLABORATOR USER" "$(value '.roles | sort | join(" ")')"

space LAB-INF1 "Laboratório de Informática 1" LABORATORY 30 "Bloco B, sala 201" \
  "Laboratório de programação com 30 computadores."
lab=$SPACE
call "$collaborator" GET /computer-types
computer_type=$(value '[.[] | select(.status == "ACTIVE" and .name == "Desktop")][0].id')
call "$collaborator" PUT "/spaces/$lab/computer-lab" "$(json --arg t "$computer_type" '{computerTypeId: $t}')"
expect "LAB-INF1 é laboratório de informática, com computadores Desktop (RN014)" 200 "$STATUS"
installed "Visual Studio Code" "https://code.visualstudio.com/download" FREE \
  "Editor de código para as aulas de programação." "Programação Orientada a Objetos" "Arquitetura de Software"
installed "IntelliJ IDEA Community Edition" "https://www.jetbrains.com/idea/download/" FREE \
  "IDE Java para os projetos com Spring." "Programação Orientada a Objetos" "Arquitetura de Software"
installed "MATLAB" "https://www.mathworks.com/downloads/" PROPRIETARY \
  "Cálculo numérico e simulação." "Cálculo Numérico"

space SALA-101 "Sala 101" ROOM 45 "Bloco A, 1º andar" "Sala de aula com projetor."
room=$SPACE
space AUD-CCET "Auditório do CCET" AUDITORIUM 200 "Bloco C, térreo" "Auditório para palestras e defesas."

info "[4] Usuário: solicitações para a análise ao vivo (RF039, RF044, RN017, RN019)"
login "$USER_EMAIL" "$DEMO_PASSWORD"
user=$TOKEN
expect "perfis de $USER_NAME" USER "$(value '.roles | join(" ")')"
call "$user" GET /my-requests
if [ "$(value 'length')" != 0 ]; then
  skip "solicitações de $USER_NAME"
else
  call "$user" POST /reservations "$(reservation "$lab" 08:00 10:00)"
  expect "pede o LAB-INF1 das 08:00 às 10:00" 201 "$STATUS"
  approved=$(value .id)
  call "$collaborator" PATCH "/reservations/$approved/approve"
  expect "$COLLABORATOR_NAME aprova: o período fica ocupado" "200 APPROVED" "$STATUS $(value .status)"

  call "$user" POST /reservations "$(reservation "$lab" 09:00 11:00)"
  expect "pede o LAB-INF1 das 09:00 às 11:00, sobreposta: fica pendente (RN019 ao vivo)" "201 PENDING" "$STATUS $(value .status)"
  call "$user" POST /reservations "$(reservation "$room" 19:00 21:00)"
  expect "pede a SALA-101 das 19:00 às 21:00: fica pendente (aprovação ao vivo)" "201 PENDING" "$STATUS $(value .status)"

  call "$user" POST /software-requests "$(json --arg l "$lab" '{computerLabId: $l, items: [{softwareName: "PostgreSQL",
    downloadUrl: "https://www.postgresql.org/download/", licenseType: "FREE",
    purpose: "Banco de dados da disciplina de Arquitetura de Software."}]}')"
  expect "pede o PostgreSQL no LAB-INF1: fica pendente (aprovação e instalação ao vivo, saga ORQ-05)" 201 "$STATUS"
fi

cat <<EOF

${BOLD}Pronto para a apresentação.${RESET}

  Perfil                 Login                          Senha
  Administrador          $ADMIN_EMAIL$(printf '%*s' $((31 - ${#ADMIN_EMAIL})) '')(SCEA_ADMIN_PASSWORD)
  Colaborador + Usuário  $COLLABORATOR_EMAIL    $DEMO_PASSWORD
  Usuário                $USER_EMAIL   $DEMO_PASSWORD

  Front: http://localhost:4200   Mailpit: $MAILPIT
  Reservas em $DEMO_DATE: LAB-INF1 08:00-10:00 aprovada; LAB-INF1 09:00-11:00 e SALA-101 19:00-21:00 pendentes;
  PostgreSQL para o LAB-INF1 pendente. Roteiro: docs/ROTEIRO_APRESENTACAO.md.
EOF
