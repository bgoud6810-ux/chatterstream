#!/usr/bin/env bash
# Chatter Stream: compile, test, then start the server.
# Usage:
#   ./run.sh              # port 8080
#   ./run.sh 9090         # custom port
#   PORT=9090 ./run.sh    # custom port via environment
set -euo pipefail
cd "$(dirname "$0")"

# Windows Git Bash / MSYS uses ';' as the Java classpath separator.
case "$(uname -s 2>/dev/null || echo unknown)" in
  MINGW*|MSYS*|CYGWIN*) SEP=";" ;;
  *) SEP=":" ;;
esac

echo "==> Compiling application"
rm -rf out test-out
mkdir -p out test-out
find src -name "*.java" > out/sources.txt
javac -encoding UTF-8 -d out @out/sources.txt

echo "==> Compiling tests"
find test -name "*.java" > out/test-sources.txt
javac -encoding UTF-8 -cp out -d test-out @out/test-sources.txt

echo "==> Running test suite"
java -cp "out${SEP}test-out" com.chatterstream.ChatterStreamTests

echo "==> Starting Chatter Stream"
exec java -cp out com.chatterstream.Main "$@"
