#!/bin/sh
# Checks every game's achievement rules on this computer. Needs gcc, g++ and python3.
set -e
cd "$(dirname "$0")/../.."
OUT="$(mktemp -d)"; trap 'rm -rf "$OUT"' EXIT
RC=ndkLibs/rcheevos
for f in $RC/src/*.c $RC/src/rcheevos/*.c $RC/src/rhash/md5.c; do
    gcc -c -w -DRC_DISABLE_LUA -I$RC/include -I$RC/src "$f" -o "$OUT/$(basename "$f").o"
done
for game in app/src/main/assets/achievements/*.json; do
    name="$(basename "$game" .json)"
    g++ -std=c++11 -Wall -Wextra -I$RC/include "ae-bridge/test/$name.cpp" ae-bridge/src/achievements.cpp "$OUT"/*.o -lpthread -o "$OUT/test"
    # One file for each version: its addresses, then its rules
    python3 - "$game" "$OUT" <<'P'
import json,re,sys
g=json.load(open(sys.argv[1]))
for number,v in enumerate(g['versions']):
    with open(sys.argv[2]+'/rules%d' % number,'w') as out:
        print(*[k+' '+a for k,a in v.items() if k not in ('name','md5')],file=out)
        for a in g['achievements']:
            if a['rule']=='all': continue # the app works this one out
            rule=a['rule']
            for name,part in g['shared'].items(): rule=rule.replace('{'+name+'}',part)
            print(a['id']+'\t'+re.sub(r'\{(\w+)(?:\+([0-9A-F]+))?\}',lambda m:'%06x'%(int(v[m[1]],16)+int(m[2] or '0',16)),rule),file=out)
P
    for rules in "$OUT"/rules*; do echo "$name: $("$OUT/test" < "$rules")"; done
    rm "$OUT"/rules*
done
