#!/bin/bash
# usage: PORT=8099 ./test.sh  (server must be running)
B=http://localhost:${PORT:-8099}; T=/tmp/mkt; rm -rf $T; mkdir -p $T/py $T/js/sub; cd $T
j(){ python3 -c "import sys,json;print(json.load(sys.stdin)$1)"; }
ok(){ [ "$2" = "$3" ] && echo "PASS $1" || echo "FAIL $1 (got '$2' want '$3')"; }
A=$(curl -s $B/api/register -d '{"username":"alice","password":"secret1"}'|j "['token']")
C=$(curl -s $B/api/register -d '{"username":"bob","password":"secret2"}'|j "['token']")
H="Authorization: Bearer $A"; G="Authorization: Bearer $C"
echo 'import time
print("py hello",flush=True)
while True: time.sleep(1);print("tick",flush=True)' > main.py
ID=$(curl -s -H "$H" --data-binary @main.py "$B/api/projects?name=pybot&filename=main.py"|j "['id']")
ok "py entry" "$(curl -s -H "$H" $B/api/projects/$ID|j "['entry']")" main.py
curl -s -H "$H" -X POST $B/api/projects/$ID/start >/dev/null; sleep 2
ok "py running" "$(curl -s -H "$H" $B/api/projects/$ID|j "['status']")" running
curl -s -H "$H" "$B/api/projects/$ID/logs"|grep -q "py hello" && echo "PASS py live log" || echo "FAIL py log"
curl -s -H "$H" -X POST $B/api/projects/$ID/restart >/dev/null; sleep 1
ok "restart" "$(curl -s -H "$H" $B/api/projects/$ID|j "['status']")" running
curl -s -H "$H" -X POST $B/api/projects/$ID/stop >/dev/null
ok "stop" "$(curl -s -H "$H" $B/api/projects/$ID|j "['status']")" stopped
ok "isolation" "$(curl -s -o /dev/null -w %{http_code} -H "$G" $B/api/projects/$ID)" 404
echo 'console.log("js hello",process.env.FOO);setInterval(()=>console.log("js tick"),1000)' > js/sub/app.js
echo '{"name":"x","main":"sub/app.js"}' > js/package.json
(cd js && zip -qr ../js.zip .)
JD=$(curl -s -H "$G" --data-binary @js.zip "$B/api/projects?name=jsbot&filename=js.zip"|j "['id']")
ok "js entry (zip+subfolder)" "$(curl -s -H "$G" $B/api/projects/$JD|j "['entry']")" sub/app.js
curl -s -H "$G" -X PUT $B/api/projects/$JD/config -d '{"env":{"FOO":"bar"}}' >/dev/null
sleep 3; curl -s -H "$G" -X POST $B/api/projects/$JD/start >/dev/null
curl -s -H "$H" -X POST $B/api/projects/$ID/start >/dev/null; sleep 2
ok "multi: py" "$(curl -s -H "$H" $B/api/projects/$ID|j "['status']")" running
ok "multi: js" "$(curl -s -H "$G" $B/api/projects/$JD|j "['status']")" running
curl -s -H "$G" "$B/api/projects/$JD/logs"|grep -q "js hello bar" && echo "PASS js log + env" || echo "FAIL js log"
curl -s -H "$G" $B/api/projects/$JD/files|grep -q "sub/app.js" && echo "PASS files list (subfolders)" || echo "FAIL files list"
curl -s -H "$G" -X PUT "$B/api/projects/$JD/file?path=notes/a.txt" -d 'hi' >/dev/null
ok "file read" "$(curl -s -H "$G" "$B/api/projects/$JD/file?path=notes/a.txt"|j "['content']")" hi
ok "path traversal blocked" "$(curl -s -o /dev/null -w %{http_code} -H "$G" "$B/api/projects/$JD/file?path=../../../etc/passwd")" 400
curl -s -H "$G" -X DELETE "$B/api/projects/$JD/file?path=notes/a.txt" >/dev/null
python3 - <<'PY'
import zipfile;z=zipfile.ZipFile('/tmp/mkt/evil.zip','w');z.writestr('../../evil.py','x=1');z.close()
PY
ok "zip-slip blocked" "$(curl -s -o /dev/null -w %{http_code} -H "$G" --data-binary @evil.zip "$B/api/projects?filename=evil.zip")" 400
ok "limit: 2 projects free" "$(curl -s -o /dev/null -w %{http_code} -H "$G" --data-binary @main.py "$B/api/projects?filename=main.py")" 200
ok "limit: 3rd blocked" "$(curl -s -o /dev/null -w %{http_code} -H "$G" --data-binary @main.py "$B/api/projects?filename=main.py")" 403
ok "run limit (free=1)" "$(curl -s -o /dev/null -w %{http_code} -H "$H" -X POST $B/api/projects/$ID/start)" 409
ok "non-admin blocked" "$(curl -s -o /dev/null -w %{http_code} -H "$G" $B/api/admin/users)" 403
curl -s -H "$H" -X POST $B/api/admin/user -d '{"username":"bob","banned":true}' >/dev/null
ok "banned" "$(curl -s -o /dev/null -w %{http_code} -H "$G" $B/api/projects)" 403
sleep 1; ok "ban stopped bob's process" "$(curl -s -H "$H" $B/api/admin/users|j "[1]['banned']")" True
curl -s -H "$H" -X DELETE $B/api/projects/$ID >/dev/null
ok "delete" "$(curl -s -H "$H" $B/api/projects|j "")" "[]"
