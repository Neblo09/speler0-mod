#!/bin/bash
# wacht tot de run van HEAD klaar is
cd /home/claude/speler0-mod; sha=$(git rev-parse HEAD)
for i in $(seq 1 ${1:-38}); do
 r=$(curl -s -m 20 "https://api.github.com/repos/Neblo09/speler0-mod/actions/runs?head_sha=$sha" | python3 -c "import json,sys
try: print(' '.join(r['status']+':'+str(r['conclusion']) for r in json.load(sys.stdin)['workflow_runs']))
except Exception as e: print('?')")
 case "$r" in *in_progress*|*queued*|"") ;; *) echo "$r"; exit;; esac; n=$(git ls-remote origin build-huizeneter | cut -c1-8); [ -n "$V" ] && [ "$n" != "$V" ] && { echo "server-deel klaar"; exit; }; sleep 15
done; echo "nog bezig $r"
