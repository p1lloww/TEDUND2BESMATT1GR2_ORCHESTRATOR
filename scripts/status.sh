#!/usr/bin/env bash
# What of the SCEA is up (INF-05): each application (process, health, Eureka), the databases and the infrastructure.
set -u
source "$(dirname "$0")/lib.sh"

# A cell padded by its visible text, then colored: the color codes take bytes but no columns.
cell() { printf "%s%-*s%s " "$2" "$3" "$1" "$RESET"; }

# "APLICAÇÃO" has 2 two-byte letters, and printf pads by bytes: 20 for 18 columns.
printf "${BOLD}%-20s %-6s %-9s %-7s %-8s %s${RESET}\n" "APLICAÇÃO" "PORTA" "PROCESSO" "HEALTH" "EUREKA" "BANCO"
for entry in "${APPS[@]}"; do
  name=$(field "$entry" 1); repo=$(field "$entry" 2); port=$(field "$entry" 3); db=$(field "$entry" 4)
  printf "%-18s %-6s " "$name" "$port"
  if [ ! -d "$(repo_dir "$repo")" ]; then echo "${YELLOW}repositório não encontrado${RESET}"; continue; fi
  if pid_alive "$name"; then cell sim "$GREEN" 9; elif port_in_use "$port"; then cell outro "$YELLOW" 9; else cell não "$RED" 9; fi
  if health_up "$port"; then cell UP "$GREEN" 7; else cell — "$RED" 7; fi
  if [ "$name" = discovery ]; then cell - "" 8; else
    status=$(eureka_status "$name")
    if [ "$status" = UP ]; then cell UP "$GREEN" 8; else cell "${status:-—}" "$RED" 8; fi
  fi
  if [ "$db" = "-" ]; then echo "-"
  elif [ -n "$(scea_container_on "$db")" ]; then echo "${GREEN}:$db${RESET}"
  else echo "${RED}:$db parado${RESET}"; fi
done
infra=$(docker ps --filter name=scea-infra --format '{{.Names}}' 2>/dev/null | sed 's/scea-infra-//; s/-1$//' | tr '\n' ' ')
echo
echo "Infraestrutura: ${infra:-${RED}parada${RESET}}"
pid_alive front && echo "Front-end:      ${GREEN}http://localhost:4200${RESET}"
cat <<INFO

  Sistema (gateway):   http://localhost:8080      Painel do Eureka:  http://localhost:8761
  Painel do RabbitMQ:  http://localhost:15672     Caixa do Mailpit:  http://localhost:8025
  Logs:                $LOGS/<app>.log
INFO
