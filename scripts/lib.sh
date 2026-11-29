#!/usr/bin/env bash
# Common part of start.sh, stop.sh and status.sh (INF-05). Not run by itself.
#
# The repositories are expected side by side, as in the README:
#   <SCEA_HOME>/TEDUND2BESMATT1GR2_ORCHESTRATOR   (this one: infrastructure compose, scripts, logs/)
#   <SCEA_HOME>/TEDUND2BESMATT1GR2_DISCOVERY, _GATEWAY, _ACADEMIC, _IDENTITY, _AUDIT, _SPACES, _REQUESTS
#   <SCEA_HOME>/TEDUND1BESMATT1GR2_FRONT          (only for --front)

ORCHESTRATOR_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SCEA_HOME="${SCEA_HOME:-$(cd "$ORCHESTRATOR_DIR/.." && pwd)}"
LOGS="$ORCHESTRATOR_DIR/logs"
WAIT_SECONDS="${WAIT_SECONDS:-150}"
FRONT_DIR="${FRONT_DIR:-$SCEA_HOME/TEDUND1BESMATT1GR2_FRONT}"

# Start order (stop is the reverse): name | repository suffix | port | own database (port, or -)
# The audit-service comes first among the services: it declares the queue of the audit events, so the outboxes of
# the others never publish to nowhere. The gateway comes last: when it answers, everything behind it is up.
APPS=(
  "discovery|DISCOVERY|8761|-"
  "audit-service|AUDIT|8085|5437"
  "academic-service|ACADEMIC|8081|5433"
  "identity-service|IDENTITY|8082|5434"
  "spaces-service|SPACES|8083|5435"
  "requests-service|REQUESTS|8084|5436"
  "orchestrator|ORCHESTRATOR|8090|-"
  "gateway|GATEWAY|8080|-"
)
INFRA_PORTS=(5672 15672 1025 8025)

if [ -t 1 ]; then
  GREEN=$'\e[32m'; RED=$'\e[31m'; YELLOW=$'\e[33m'; BOLD=$'\e[1m'; RESET=$'\e[0m'
else
  GREEN=""; RED=""; YELLOW=""; BOLD=""; RESET=""
fi

info() { echo "${BOLD}==>${RESET} $*"; }
ok() { echo "  ${GREEN}✔${RESET} $*"; }
warn() { echo "  ${YELLOW}!${RESET} $*"; }
fail() { echo "  ${RED}✘${RESET} $*"; }

repo_dir() { echo "$SCEA_HOME/TEDUND2BESMATT1GR2_$1"; }

# Fields of an entry of APPS.
field() { echo "$1" | cut -d'|' -f"$2"; }

port_in_use() { ss -ltnH "sport = :$1" 2>/dev/null | grep -q .; }

# The SCEA container that publishes the port, if any (a port of our own database is not a conflict).
scea_container_on() { docker ps --filter "publish=$1" --format '{{.Names}}' 2>/dev/null | grep '^scea-' | head -1; }

pid_alive() { [ -f "$LOGS/$1.pid" ] && kill -0 "$(cat "$LOGS/$1.pid")" 2>/dev/null; }

health_up() { curl -sf -m 3 "http://localhost:$1/actuator/health" 2>/dev/null | grep -q '"status":"UP"'; }

# Status of the application in the Eureka (UP, DOWN, …) or nothing when it is not registered.
eureka_status() {
  curl -sf -m 3 -H 'Accept: application/json' "http://localhost:8761/eureka/apps/${1^^}" 2>/dev/null \
    | grep -o '"status":"[A-Z_]*"' | head -1 | cut -d'"' -f4
}

# Starts one application (an entry of APPS) and waits for its health and its registration in the Eureka (start.sh).
# Extra arguments go to the java command (verify-sagas.sh: --scea.demo.fail-step=...). BUILD=true packages it again.
start_app() {
  local entry="$1" name repo port db dir jar
  name=$(field "$entry" 1); repo=$(field "$entry" 2); port=$(field "$entry" 3); db=$(field "$entry" 4)
  dir=$(repo_dir "$repo")
  if [ ! -d "$dir" ]; then warn "$name: repositório $(basename "$dir") não encontrado, pulando"; return 0; fi
  if pid_alive "$name" && health_up "$port"; then ok "$name já estava no ar (:$port)"; return 0; fi

  if [ ! -f "$dir/.env" ] && [ -f "$dir/.env.example" ]; then
    cp "$dir/.env.example" "$dir/.env"; warn "$name: .env criado a partir do .env.example"
  fi
  jar=$(ls "$dir"/target/*-SNAPSHOT.jar 2>/dev/null | head -1)
  if [ "${BUILD:-false}" = true ] || [ -z "$jar" ]; then
    echo "  … empacotando $name"
    # "sh ./mvnw": works even when the wrapper came from Git without the execute permission.
    (cd "$dir" && sh ./mvnw -q -DskipTests package >"$LOGS/$name.build.log" 2>&1) \
      || { fail "$name não compilou (logs/$name.build.log)"; return 1; }
    jar=$(ls "$dir"/target/*-SNAPSHOT.jar | head -1)
  fi
  # Its own PostgreSQL: the .jar does not carry spring-boot-docker-compose, so the script starts it (D50).
  if [ "$db" != "-" ]; then
    (cd "$dir" && docker compose up -d --wait --quiet-pull >>"$LOGS/$name.log" 2>&1) \
      || { fail "$name: o banco (porta $db) não subiu (logs/$name.log)"; return 1; }
  fi
  # From its own directory, so it reads its .env (spring.config.import). The "&" applies only to the java command,
  # so the pid saved is the one of the JVM, which stop.sh stops gracefully.
  (cd "$dir" || exit 1; nohup java -jar "$jar" "${@:2}" >>"$LOGS/$name.log" 2>&1 & echo $! >"$LOGS/$name.pid")
  local waited=0
  until health_up "$port" && { [ "$name" = discovery ] || [ "$(eureka_status "$name")" = UP ]; }; do
    if ! pid_alive "$name"; then fail "$name parou ao subir. Últimas linhas de logs/$name.log:"; tail -15 "$LOGS/$name.log"; return 1; fi
    if [ "$waited" -ge "$WAIT_SECONDS" ]; then fail "$name não ficou pronto em ${WAIT_SECONDS}s (logs/$name.log)"; return 1; fi
    sleep 2; waited=$((waited + 2))
  done
  ok "$name no ar (:$port$([ "$db" != "-" ] && echo ", banco :$db")) em ${waited}s"
}

# Stops one application gracefully (it leaves the Eureka); forced after 30 s (stop.sh).
stop_pid() {
  local name="$1" pid waited=0
  pid_alive "$name" || { rm -f "$LOGS/$name.pid"; return 0; }
  pid=$(cat "$LOGS/$name.pid")
  kill -TERM "$pid" 2>/dev/null
  while kill -0 "$pid" 2>/dev/null && [ "$waited" -lt 30 ]; do sleep 1; waited=$((waited + 1)); done
  if kill -0 "$pid" 2>/dev/null; then kill -KILL "$pid" 2>/dev/null; warn "$name não parou em 30s: encerrado à força"; else ok "$name parado"; fi
  rm -f "$LOGS/$name.pid"
}
