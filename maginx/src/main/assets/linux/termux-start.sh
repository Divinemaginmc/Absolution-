# MAGIN X: (re)starts the Linux bridge inside Termux. Runs as a Termux background task that lives as long as the bridge.
MX="$HOME/.maginx"
[ -f "$MX/mx-bridge.js" ] || { echo "MX_FAIL not-set-up"; exit 1; }
pkill -f "^node .*mx-bridge[.]js" >/dev/null 2>&1 && sleep 1
command -v termux-wake-lock >/dev/null 2>&1 && termux-wake-lock >/dev/null 2>&1
[ -f "$MX/bridge.log" ] && [ "$(wc -c < "$MX/bridge.log")" -gt 1000000 ] && mv -f "$MX/bridge.log" "$MX/bridge.log.1"
exec node "$MX/mx-bridge.js" >> "$MX/bridge.log" 2>&1
