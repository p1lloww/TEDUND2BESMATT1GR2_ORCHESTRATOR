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
