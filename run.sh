#!/usr/bin/env bash
# macOS/Linux launcher: same behaviour as run-poc.ps1.
# Usage: ./run.sh [availability.csv] | --demo | --check | --rules | --export | --consultation | --verify | --states | --all
set -euo pipefail
cd "$(dirname "$0")"

# If javac is not usable (on macOS /usr/bin/javac is only a placeholder), look for an installed JDK.
if ! javac -version >/dev/null 2>&1; then
    for home in "${JAVA_HOME:-}" "$(/usr/libexec/java_home 2>/dev/null || true)" \
                /opt/homebrew/opt/openjdk /usr/local/opt/openjdk; do
        if [ -n "$home" ] && "$home/bin/javac" -version >/dev/null 2>&1; then
            export PATH="$home/bin:$PATH"
            break
        fi
    done
fi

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
    --verify)       entry=soen342.IterationIIIVerification; extra=(tests/soen342/IterationIIIVerification.java) ;;
    --states)       entry=soen342.StateMachineCheck;  extra=(tests/soen342/StateMachineCheck.java) ;;
    --all)          entry=ALL
                    extra=(tests/soen342/PocDemo.java tests/soen342/PersistenceCheck.java
                           tests/soen342/BusinessRulesCheck.java tests/soen342/ExportCheck.java
                           tests/soen342/ConsultationCheck.java tests/soen342/IterationIIIVerification.java
                           tests/soen342/StateMachineCheck.java) ;;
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
if [ "$entry" = ALL ]; then
    # Each program runs in its own java process; keep going after a failure and report at the end.
    overall=0
    summary=()
    for program in PocDemo PersistenceCheck BusinessRulesCheck ExportCheck ConsultationCheck IterationIIIVerification StateMachineCheck; do
        echo "=================== $program ==================="
        if java ${native[@]+"${native[@]}"} -cp "$classes$classpath" "soen342.$program"; then
            summary+=("PASS  $program")
        else
            summary+=("FAIL  $program")
            overall=1
        fi
    done
    echo "=================== SUMMARY ==================="
    printf '%s\n' "${summary[@]}"
    if [ "$overall" -eq 0 ]; then echo "OVERALL: PASS"; else echo "OVERALL: FAIL"; fi
    exit "$overall"
fi
java ${native[@]+"${native[@]}"} -cp "$classes$classpath" "$entry" ${args[@]+"${args[@]}"}
