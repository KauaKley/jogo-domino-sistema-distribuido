#!/usr/bin/env bash
set -euo pipefail
cd /app

processos=()
encerrar() {
    trap - EXIT TERM INT
    if ((${#processos[@]})); then
        kill "${processos[@]}" 2>/dev/null || true
        wait "${processos[@]}" 2>/dev/null || true
    fi
}
trap encerrar EXIT
trap 'exit 143' TERM
trap 'exit 130' INT

java -Xms16m -Xmx96m -XX:MaxDirectMemorySize=32m -XX:+UseSerialGC \
    -XX:ActiveProcessorCount=1 -cp 'backend/classes:backend/lib/*' \
    br.edu.domino.infraestrutura.Servidor reserva 50052 localhost:50051 &
processos+=("$!")
echo "Reserva iniciado. PID $!"

java -Xms16m -Xmx96m -XX:MaxDirectMemorySize=32m -XX:+UseSerialGC \
    -XX:ActiveProcessorCount=1 -cp 'backend/classes:backend/lib/*' \
    br.edu.domino.infraestrutura.Servidor principal 50051 localhost:50052 &
processos+=("$!")
echo "Principal iniciado. PID $!"

node frontend/server.js &
processos+=("$!")
wait "$!"
