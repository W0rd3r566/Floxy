#!/usr/bin/env bash
set -euo pipefail

work=$(mktemp -d)
server=
http=
trap 'if [[ -n "$server" ]]; then kill "$server" 2>/dev/null || true; fi
      if [[ -n "$http" ]]; then kill "$http" 2>/dev/null || true; fi
      rm -rf "$work"' EXIT

curl --fail --location --silent --show-error \
    https://github.com/XTLS/Xray-core/releases/download/v26.11.9/Xray-linux-64.zip \
    -o "$work/xray.zip"
printf '%s  %s\n' b651f7e1d9966ee2c1b1ee1bf8b52c72771824d3065dce96bbc8bcc19ed95f82 "$work/xray.zip" | sha256sum -c
unzip -q "$work/xray.zip" xray -d "$work"
chmod +x "$work/xray"
cat > "$work/server.json" <<'CONFIG'
{
  "log": {"access":"none", "error":"none", "loglevel":"none"},
  "inbounds": [{
    "listen":"127.0.0.1", "port":18888, "protocol":"vless",
    "settings":{"clients":[{"id":"3c49675a-9bd0-4f09-8884-67bdde23af35"}], "decryption":"none"}
  }],
  "outbounds": [
    {"protocol":"blackhole","tag":"drop"},
    {"protocol":"freedom","tag":"fixture","settings":{
      "redirect":"127.0.0.1:28888",
      "finalRules":[
        {"action":"allow","network":"tcp","ip":["127.0.0.1/32"],"port":"28888"},
        {"action":"block"}
      ]
    }}
  ],
  "routing":{"rules":[{
    "type":"field", "network":"tcp", "ip":["198.51.100.77/32"], "port":"28888", "outboundTag":"fixture"
  }]}
}
CONFIG
printf 'Floxy VLESS test passed\n' > "$work/floxy"
python3 -m http.server 28888 --bind 127.0.0.1 --directory "$work" > "$work/http.log" 2>&1 &
http=$!
"$work/xray" run -c "$work/server.json" > "$work/xray.log" 2>&1 &
server=$!
sleep 1
if ! kill -0 "$server" "$http" 2>/dev/null; then
    cat "$work/xray.log" "$work/http.log"
    exit 1
fi
adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -c
adb shell am instrument -w -e class dev.floxy.vpn.TunnelSmokeTest \
    dev.floxy.android.debug.test/androidx.test.runner.AndroidJUnitRunner | tee "$work/runner.log"
if ! grep -Fq 'OK (2 tests)' "$work/runner.log"; then
    adb logcat -d -s 'AndroidRuntime:E' 'TestRunner:I' 'FloxySmoke:I'
    cat "$work/http.log" "$work/xray.log"
    exit 1
fi
