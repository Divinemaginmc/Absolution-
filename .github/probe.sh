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
curl -s -L -m 15 "https://upload.wikimedia.org/wikipedia/commons/thumb/3/3a/Cat03.jpg/480px-Cat03.jpg" -o /tmp/cat.jpg
python3 -c "
from PIL import Image
im=Image.open('/tmp/cat.jpg').convert('RGB'); im.thumbnail((384,384)); im.save('/tmp/cat_s.jpg',quality=60)"
CAT=$(base64 -w0 /tmp/cat_s.jpg)
probe2() { # name url model auth imgb64 [headers]
  local name="$1" url="$2" model="$3" auth="$4" img="$5"; shift 5
  printf '{"model":"%s","max_tokens":80,"messages":[{"role":"system","content":"You are a witty assistant."},{"role":"user","content":[{"type":"text","text":"What is in this image? One sentence."},{"type":"image_url","image_url":{"url":"data:image/jpeg;base64,%s"}}]}]}' "$model" "$img" > /tmp/body.json
  local out
  out=$(curl -s -m 30 -w ' __HTTP %{http_code} TTFB %{time_starttransfer}s' -X POST "$url" -H 'Content-Type: application/json' ${auth:+-H "Authorization: $auth"} "$@" --data @/tmp/body.json 2>&1)
  local short=$(echo "$out" | tr '\n' ' ' | grep -o '"content": *"[^"]\{0,160\}' | head -1)
  echo "$name|$model :: ${short:-$(echo "$out" | tr '\n' ' ' | head -c 200)} $(echo "$out" | grep -o '__HTTP.*')" >> /tmp/results.txt
}
N=https://integrate.api.nvidia.com/v1/chat/completions
K=https://api.kilo.ai/api/openrouter/chat/completions
H1='HTTP-Referer: https://kilocode.ai'; H2='X-Title: Kilo Code'
for m in nvidia/nemotron-3.5-super-vl-120b-a12b nvidia/nemotron-3-nano-omni-30b-a3b-reasoning mistralai/mistral-large-4-1t-a52b; do probe2 nv-cat $N $m "Bearer $NVKEY" "$CAT"; probe2 nv-meme $N $m "Bearer $NVKEY" "$SB64"; done
flush NV
for m in openrouter/free nvidia/nemotron-3.5-super-vl:free nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free particle-ai/particle-1:free; do probe2 kilo-cat $K $m "" "$CAT" -H "$H1" -H "$H2"; probe2 kilo-meme $K $m "" "$SB64" -H "$H1" -H "$H2"; done
flush K
L=https://api.llm7.io/v1/chat/completions
for m in default fast; do probe2 llm7-cat $L $m "Bearer unused" "$CAT"; done
for m in kilo-auto/free nvidia/nemotron-3.5-lightning:free baidu/ernie-5.5-flash-preview:free; do probe kilo-text $K $m "" 0 true -H "$H1" -H "$H2"; done
probe nv-fast-stream https://integrate.api.nvidia.com/v1/chat/completions z-ai/glm-5.3-flash "Bearer $NVKEY" 0 true
probe nv-fast-stream https://integrate.api.nvidia.com/v1/chat/completions minimaxai/minimax-m3.1-flash "Bearer $NVKEY" 0 true
flush L
