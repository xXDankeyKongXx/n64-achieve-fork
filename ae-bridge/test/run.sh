#!/bin/sh
# Checks the achievement rules on this computer. Needs gcc, g++ and python3.
set -e
cd "$(dirname "$0")/../.."
OUT="$(mktemp -d)"; trap 'rm -rf "$OUT"' EXIT
RC=ndkLibs/rcheevos
for f in $RC/src/*.c $RC/src/rcheevos/*.c $RC/src/rhash/md5.c; do
    gcc -c -w -DRC_DISABLE_LUA -I$RC/include -I$RC/src "$f" -o "$OUT/$(basename "$f").o"
done
g++ -std=c++11 -Wall -Wextra -I$RC/include ae-bridge/test/achievements_test.cpp ae-bridge/src/achievements.cpp "$OUT"/*.o -lpthread -o "$OUT/test"
for v in 0 1 2; do
    python3 - $v > "$OUT/rules" <<'P'
import json,re,sys
g=json.load(open('app/src/main/assets/achievements/ocarina-of-time.json')); v=g['versions'][int(sys.argv[1])]
print(v['save'],v['play'])
for a in g['achievements']:
    if a['rule']=='all': continue # the app works this one out
    rule=a['rule'].replace('{playing}',g['playing'])
    print(a['id']+'\t'+re.sub(r'\{(\w+)\+(\w+)\}',lambda m:'%06x'%(int(v[m[1]],16)+int(m[2],16)),rule))
P
    "$OUT/test" < "$OUT/rules"
done
