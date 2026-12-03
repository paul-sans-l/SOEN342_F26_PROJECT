#!/usr/bin/env bash
# macOS/Linux launcher: same behaviour as run-poc.ps1.
# Usage: ./run.sh [availability.csv] | --demo | --check | --rules | --export | --consultation
set -euo pipefail
cd "$(dirname "$0")"

if ! javac -version >/dev/null 2>&1; then
    echo "Install JDK 17 or newer and make java and javac available on PATH." >&2
    echo "With Homebrew: brew install openjdk, then add /opt/homebrew/opt/openjdk/bin to PATH." >&2
    exit 1
fi

entry=soen342.Main
extra=()
args=()
case "${1:-}" in
    --demo)         entry=soen342.PocDemo;           extra=(tests/soen342/PocDemo.java) ;;
    --check)        entry=soen342.PersistenceCheck;   extra=(tests/soen342/PersistenceCheck.java) ;;
    --rules)        entry=soen342.BusinessRulesCheck; extra=(tests/soen342/BusinessRulesCheck.java) ;;
    --export)       entry=soen342.ExportCheck;        extra=(tests/soen342/ExportCheck.java) ;;
    --consultation) entry=soen342.ConsultationCheck;  extra=(tests/soen342/ConsultationCheck.java) ;;
    "")             ;;
    -*)             echo "Unknown option: $1" >&2; exit 2 ;;
    *)              args=("$1") ;;
esac

classpath=""
for jar in lib/*.jar; do
    [ -e "$jar" ] && classpath="$classpath:$jar"
done

classes="$(mktemp -d "${TMPDIR:-/tmp}/soen342-XXXXXX")"
trap 'rm -rf "$classes"' EXIT

javac --release 17 -encoding UTF-8 -cp "$classes$classpath" -d "$classes" \
    $(find src -name '*.java') ${extra[@]+"${extra[@]}"}

native=()
java --enable-native-access=ALL-UNNAMED -version >/dev/null 2>&1 && native=(--enable-native-access=ALL-UNNAMED)
java ${native[@]+"${native[@]}"} -cp "$classes$classpath" "$entry" ${args[@]+"${args[@]}"}
