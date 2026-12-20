#!/bin/bash
B=http://localhost:${PORT:-8099}; mkdir -p /tmp/t2; cd /tmp/t2
j(){ python3 -c "import sys,json;print(json.load(sys.stdin)$1)"; }
T=$(curl -s $B/api/register -d '{"username":"carol","password":"secret3"}'|j "['token']"); [ -z "$T" ] && T=$(curl -s $B/api/login -d '{"username":"carol","password":"secret3"}'|j "['token']")
H="Authorization: Bearer $T"
printf 'import os, sys\nimport requests, numpy as np\nfrom PIL import Image\nimport cv2\nfrom telegram.ext import Application\nimport helper\nprint("x")\n' > bot.py
ID=$(curl -s -H "$H" --data-binary @bot.py "$B/api/projects?name=auto&filename=bot.py"|j "['id']")
sleep 2; echo "--- auto-detected modules:"; cat ${DATA_DIR:-/tmp/mkdata}/projects/$ID/requirements.auto.txt
echo "--- node:"; printf 'const a=require("axios");const fs=require("fs");const x=require("./l");import("node:path");' > n.js
NID=$(curl -s -H "$H" --data-binary @n.js "$B/api/projects?name=n&filename=n.js"|j "['id']"); sleep 2; head -c 300 ${DATA_DIR:-/tmp/mkdata}/projects/$NID/install.log
echo "--- heal:"; printf 'import zzmissingmod\n' > m.py
MID=$(curl -s -H "$H" --data-binary @m.py "$B/api/projects?name=m&filename=m.py"|j "['id']") 2>/dev/null
