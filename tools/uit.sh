#!/bin/bash
cd /home/claude/speler0-mod; git fetch -q origin +build-huizeneter:refs/remotes/origin/bh 2>/dev/null; git fetch -q origin +build-huizeneter-foto:refs/remotes/origin/bhf 2>/dev/null
git log -1 --format='bh %s' origin/bh; git log -1 --format='bhf %s' origin/bhf 2>/dev/null; git rev-parse HEAD
git show origin/bh:build.log | grep -A2 'error:' | head -${1:-120}; git show origin/bh:build.log | tail -3
