#!/usr/bin/env sh
# =====================================================================
# run-real.sh — starts the sandbox against a real provider (macOS, Linux).
#
# WHAT IT DOES
#   1. reads sandbox-ai/.env line by line into the environment: a blank
#      line and a line that starts with # are skipped, and everything
#      else is NAME=VALUE;
#   2. forces SKILLBRIDGE_AI_PROVIDER=real, whatever the .env says;
#   3. refuses to start when SKILLBRIDGE_AI_API_KEY is empty. A
#      misconfiguration NEVER falls back to the mock provider;
#   4. starts the application with the profile "sandbox".
#
# WHAT IT NEVER DOES
#   It never prints the value of a key.
#
# USAGE
#   sh ./run-real.sh
# =====================================================================
set -e

here=$(cd "$(dirname "$0")" && pwd)
env_file=$(cd "$here/.." && pwd)/.env

if [ -f "$env_file" ]; then
    while IFS= read -r raw || [ -n "$raw" ]; do
        line=$(printf '%s' "$raw" | sed -e 's/^[[:space:]]*//' -e 's/[[:space:]]*$//')
        case "$line" in
            ''|'#'*) continue ;;
        esac
        name=${line%%=*}
        value=${line#*=}
        if [ "$name" = "$line" ]; then
            continue
        fi
        export "$name=$value"
    done < "$env_file"
fi

# The real provider, whatever the .env says.
SKILLBRIDGE_AI_PROVIDER=real
export SKILLBRIDGE_AI_PROVIDER

# The assistant is on in the sandbox. Without this, every call would
# answer AI006 ("the assistant is not available in this deployment").
SKILLBRIDGE_AI_ENABLED=true
export SKILLBRIDGE_AI_ENABLED

if [ -z "${SKILLBRIDGE_AI_API_KEY:-}" ]; then
    cat >&2 <<'EOF'
SKILLBRIDGE_AI_API_KEY is empty.

The real provider cannot be reached without a key, and this script does NOT
fall back to the mock provider: a broken deployment must not look like a
working one.

Put your key in sandbox-ai/.env (the file sandbox-ai/.env.example is the
template) and run this script again.
EOF
    exit 1
fi

cd "$here"
exec mvn -q spring-boot:run -Dspring-boot.run.profiles=sandbox
