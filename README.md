# MK VIP HOSTING
## 1. Backend (needs a real VM/VPS - NOT Cloudflare Workers, NOT Android)
Any always-on Linux server (Oracle Cloud free ARM VM, Hetzner/DigitalOcean VPS, Railway/Fly with a persistent volume).
    cd backend && docker compose up -d --build      # port 8080; put HTTPS (Caddy/nginx/Cloudflare Tunnel) in front
Without Docker: install node 18+, python3, python3-venv, pip, unzip; then `node server.js` (env: PORT, DATA_DIR, SECRET).
First registered user = ADMIN. Projects keep running when the phone is off (they are processes on the server).
## 2. Firebase (update popup)
Realtime Database -> rules: `{"rules":{".read":false,"update":{".read":true},".write":false}}`. Edit data in the console:
    update: {enabled:true, title:"New version", message:"Please update", url:"https://...apk", mandatory:false}
Paste the DB URL (https://xxx.firebaseio.com) in app Account -> Settings. No private keys are in the APK.
## 3. Build APK from phone
Create a GitHub repo, upload this folder (web upload / GitHub mobile), Actions -> "Build APK" -> Run. Download artifact MKVIPHOSTING-debug.
Signed release: add secrets KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD.
## 4. Security notes / limitations
- Isolation here = separate dir, scrubbed env, ulimit, process group, safe zip. Processes still share the server's OS user: for hostile multi-tenant use, run the backend in the provided Docker container on a dedicated VM (limits: mem/cpu/pids) or add per-user containers/gVisor.
- Per-process RAM/CPU caps are container-level only. Use HTTPS (app allows http for testing).
- Tested: backend only (backend/test.sh, 21 checks). Android app + GitHub Actions NOT compiled here (no network/SDK in my sandbox) - first CI run may need small fixes. pip/npm install paths untested offline.
## 5. No login screen
The app creates a private account silently on first open (device-bound). Set your server address once: edit DEFAULT_BASE at the top of Api in MainActivity.kt before building (or type it in the red "Server URL" box that appears if the server is unreachable). The FIRST device that connects to a fresh server becomes ADMIN.
## 6. Auto modules
On upload every import in your .py/.js files is detected and installed (pip in a per-project venv / npm). If a run still crashes with "No module named X" / "Cannot find module X", the server installs X and restarts automatically (max 5 tries).
## 7. Built-in engine (no Termux)
First launch downloads proot (~1MB) + Alpine Linux (~3MB) and apk-installs node/python (~150-250MB total, internet needed once). Then the server runs inside the app as a foreground service on 127.0.0.1:8080 and keeps running when the app is closed. Stops if the phone is switched off or the system kills the app: set Battery -> Unrestricted. Runtime URLs are in Engine.kt (PROOT list) if a download fails. targetSdk is 28 on purpose (needed to execute downloaded binaries on Android 10+); install the APK directly, not via Play Store.
