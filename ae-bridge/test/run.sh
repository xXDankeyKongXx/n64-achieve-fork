#!/bin/sh
# Runs the achievement tests on this computer, against the bundled rcheevos. Needs gcc and g++.
set -e
cd "$(dirname "$0")/../.."
OUT="${TMPDIR:-/tmp}/ae-ra-test.$$"; mkdir -p "$OUT"; trap 'rm -rf "$OUT"' EXIT
RC=ndkLibs/rcheevos
i=0
for f in $RC/src/rc_client.c $RC/src/rc_compat.c $RC/src/rc_util.c $RC/src/rc_version.c \
         $RC/src/rapi/*.c $RC/src/rcheevos/*.c $RC/src/rhash/*.c; do
    i=$((i+1)); gcc -c -w -DRC_DISABLE_LUA -DRC_CLIENT_SUPPORTS_HASH -I$RC/include -I$RC/src "$f" -o "$OUT/$i.o"
done
g++ -std=c++11 -Wall -DRC_CLIENT_SUPPORTS_HASH -I$RC/include -Iae-bridge/src ae-bridge/test/ae_ra_session_test.cpp \
    ae-bridge/src/ae_ra_session.cpp "$OUT"/*.o -lpthread -o "$OUT/test"
"$OUT/test"
