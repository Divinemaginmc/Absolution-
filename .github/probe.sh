#!/usr/bin/env bash
NVKEY=$(grep -E '^NVIDIA_API_KEY=' .env.example | cut -d= -f2- | tr -d '"' | tr -d "'")
IMG_URL="https://i.imgflip.com/1ur9b0.jpg"
curl -s -L -m 15 "$IMG_URL" -o /tmp/img.jpg
python3 - <<'PY'
from PIL import Image
im=Image.open('/tmp/img.jpg').convert('RGB'); im.thumbnail((384,384)); im.save('/tmp/small.jpg',quality=55)
PY
B64=$(base64 -w0 /tmp/img.jpg); SB64=$(base64 -w0 /tmp/small.jpg); echo "big=${#B64} small=${#SB64}"
: > /tmp/results.txt
probe() { # name url model auth vision(0/1/url/small) stream
  local name="$1" url="$2" model="$3" auth="$4" vision="$5" stream="$6"; shift 6
  case "$vision" in
    1) CONTENT='[{"type":"text","text":"Describe this meme in one sentence."},{"type":"image_url","image_url":{"url":"data:image/jpeg;base64,'"$B64"'"}}]';;
    small) CONTENT='[{"type":"text","text":"Describe this meme in one sentence."},{"type":"image_url","image_url":{"url":"data:image/jpeg;base64,'"$SB64"'"}}]';;
    url) CONTENT='[{"type":"text","text":"Describe this meme in one sentence."},{"type":"image_url","image_url":{"url":"'"$IMG_URL"'"}}]';;
    *) CONTENT='"Say hi in 5 words."';;
  esac
  printf '{"model":"%s","stream":%s,"max_tokens":60,"messages":[{"role":"user","content":%s}]}' "$model" "$stream" "$CONTENT" > /tmp/body.json
  local out
  if [ -n "$auth" ]; then
    out=$(curl -s -m 30 -w ' __HTTP %{http_code} TTFB %{time_starttransfer}s TOTAL %{time_total}s' -X POST "$url" -H 'Content-Type: application/json' -H "Authorization: $auth" "$@" --data @/tmp/body.json 2>&1)
  else
    out=$(curl -s -m 30 -w ' __HTTP %{http_code} TTFB %{time_starttransfer}s TOTAL %{time_total}s' -X POST "$url" -H 'Content-Type: application/json' "$@" --data @/tmp/body.json 2>&1)
  fi
  local short=$(echo "$out" | tr '\n' ' ' | grep -o '"content": *"[^"]\{0,140\}' | head -3 | tr '\n' ' ')
  echo "$name|$model|v=$vision s=$stream :: ${short:-$(echo "$out" | tr '\n' ' ' | head -c 220)} $(echo "$out" | grep -o '__HTTP.*')" >> /tmp/results.txt
}
flush() {
  local i=0
  while mapfile -t -n 4 chunk && [ ${#chunk[@]} -gt 0 ]; do
    i=$((i+1)); msg=$(printf '%s%%0A' "${chunk[@]}" | sed 's/::/: :/g')
    echo "::notice title=$1-$i::$msg"
  done < /tmp/results.txt
  : > /tmp/results.txt
}
L=https://api.llm7.io/v1/chat/completions
probe llm7-fast-stream $L fast "Bearer unused" 0 true
probe llm7-fast-vis $L fast "Bearer unused" small false
probe llm7-fast-vis-url $L fast "Bearer unused" url false
probe llm7-def-vis $L default "Bearer unused" small false
probe llm7-def-vis-url $L default "Bearer unused" url false
probe llm7-pro $L pro "Bearer unused" 0 false
probe llm7-vision $L vision "Bearer unused" small false
K=https://api.kilo.ai/api/openrouter/chat/completions
H1='HTTP-Referer: https://kilocode.ai'; H2='X-Title: Kilo Code'
probe kilo-stream $K kilo-auto/free "" 0 true -H "$H1" -H "$H2"
probe kilo-vis $K kilo-auto/free "" small false -H "$H1" -H "$H2"
probe kilo-vis-url $K openrouter/free "" url false -H "$H1" -H "$H2"
flush A
N=https://integrate.api.nvidia.com/v1/chat/completions
for m in google/gemma-3-12b-it google/gemma-3-4b-it nvidia/nemotron-3.5-lightning-30b-a3b nvidia/nemotron-3.5-bolt-e4b moonshotai/kimi-k3.1-pro mistralai/mistral-large-4-1t-a52b nvidia/nemotron-3.5-super-vl-120b-a12b nvidia/nemotron-3-ultra-550b-a55b; do probe nv $N "$m" "Bearer $NVKEY" 0 true; done
for m in google/gemma-3-12b-it google/gemma-3-4b-it nvidia/nemotron-3.5-super-vl-120b-a12b nvidia/nemotron-3-nano-omni-30b-a3b-reasoning mistralai/mistral-large-4-1t-a52b moonshotai/kimi-k3.1-pro; do probe nv-vis $N "$m" "Bearer $NVKEY" small false; done
probe nv-vis-big $N google/gemma-3-12b-it "Bearer $NVKEY" 1 false
flush NV
sleep 46
P=https://text.pollinations.ai/openai/chat/completions
probe poll-fast-vis-url $P openai-fast "" url false
probe poll-fast2 $P openai-fast "" 0 false
probe poll-fast3 $P openai-fast "" 0 false
flush P
echo "::warning title=nv-all::$(curl -s -m 15 https://integrate.api.nvidia.com/v1/models -H "Authorization: Bearer $NVKEY" | python3 -c 'import sys,json;print(" ".join(m["id"] for m in json.load(sys.stdin)["data"]))' 2>&1 | head -c 4000)"
echo "::warning title=kilo-free::$(curl -s -m 15 https://api.kilo.ai/api/openrouter/models | python3 -c 'import sys,json;d=json.load(sys.stdin)["data"];print(" ".join(m["id"]+("[V]" if "image" in str(m.get("architecture",{}).get("input_modalities","")) else "") for m in d if ":free" in m["id"] or m["id"].endswith("/free")))' 2>&1 | head -c 3000)"
