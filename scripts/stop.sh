#!/usr/bin/env bash
# Stops the whole SCEA (INF-05): the applications in the reverse order of the start, gracefully (each one leaves the
# Eureka), then the databases and the infrastructure. "stop", not "down": the data stays in the volumes.
set -u
source "$(dirname "$0")/lib.sh"

stop_pid() {
  local name="$1" pid waited=0
  pid_alive "$name" || { rm -f "$LOGS/$name.pid"; return 0; }
  pid=$(cat "$LOGS/$name.pid")
  kill -TERM "$pid" 2>/dev/null
  while kill -0 "$pid" 2>/dev/null && [ "$waited" -lt 30 ]; do sleep 1; waited=$((waited + 1)); done
  if kill -0 "$pid" 2>/dev/null; then kill -KILL "$pid" 2>/dev/null; warn "$name não parou em 30s: encerrado à força"; else ok "$name parado"; fi
  rm -f "$LOGS/$name.pid"
}

info "Aplicações"
if [ -f "$LOGS/front.pid" ]; then
  # npx starts ng serve as a child: stop the child first (the [n] keeps pkill from matching this script itself).
  pkill -TERM -f '[n]g serve --port 4200' 2>/dev/null
  stop_pid front
fi
for (( i=${#APPS[@]}-1; i>=0; i-- )); do stop_pid "$(field "${APPS[$i]}" 1)"; done

info "Bancos e infraestrutura"
for entry in "${APPS[@]}"; do
  db=$(field "$entry" 4); dir=$(repo_dir "$(field "$entry" 2)")
  if [ "$db" != "-" ] && [ -f "$dir/compose.yaml" ]; then
    (cd "$dir" && docker compose stop >/dev/null 2>&1) && ok "banco de $(field "$entry" 1) parado"
  fi
done
(cd "$ORCHESTRATOR_DIR" && docker compose stop >/dev/null 2>&1) && ok "RabbitMQ e Mailpit parados"

leftover=()
for entry in "${APPS[@]}"; do port=$(field "$entry" 3); port_in_use "$port" && leftover+=("$port"); done
if [ ${#leftover[@]} -gt 0 ]; then
  warn "ainda há algo nas portas ${leftover[*]} (iniciado fora destes scripts?): ss -ltnp 'sport = :${leftover[0]}'"
else
  ok "nenhuma porta do SCEA em uso"
fi
