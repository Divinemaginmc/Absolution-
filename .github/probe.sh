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
probe3() { # name url model auth imageurl [headers]
  local name="$1" url="$2" model="$3" auth="$4" img="$5"; shift 5
  printf '{"model":"%s","max_tokens":120,"messages":[{"role":"user","content":[{"type":"text","text":"What is in this image? One sentence."},{"type":"image_url","image_url":{"url":"%s"}}]}]}' "$model" "$img" > /tmp/body.json
  local out
  out=$(curl -s -m 30 -w ' __HTTP %{http_code} TTFB %{time_starttransfer}s' -X POST "$url" -H 'Content-Type: application/json' ${auth:+-H "Authorization: $auth"} "$@" --data @/tmp/body.json 2>&1)
  local short=$(echo "$out" | tr '\n' ' ' | grep -o '"content": *"[^"]\{0,200\}' | head -1)
  echo "$name|$model|${img:0:40}|len=${#img} :: ${short:-$(echo "$out" | tr '\n' ' ' | head -c 200)} $(echo "$out" | grep -o '__HTTP.*')" >> /tmp/results.txt
}
probe4() { # name url model auth imageurl extraJson stream [headers]
  local name="$1" url="$2" model="$3" auth="$4" img="$5" extra="$6" stream="$7"; shift 7
  printf '{"model":"%s","max_tokens":200,"stream":%s%s,"messages":[{"role":"system","content":"%s"},{"role":"user","content":[{"type":"text","text":"Roast this meme in one sentence."},{"type":"image_url","image_url":{"url":"%s"}}]}]}' "$model" "$stream" "$extra" "${SYS:-You are MAGIN-X, a witty AI.}" "$img" > /tmp/body.json
  local out
  out=$(curl -s -m 30 -w ' __HTTP %{http_code} TTFB %{time_starttransfer}s TOTAL %{time_total}s' -X POST "$url" -H 'Content-Type: application/json' ${auth:+-H "Authorization: $auth"} "$@" --data @/tmp/body.json 2>&1)
  local first=$(echo "$out" | grep -n '"content":"[^"]' | head -1 | cut -c1-12)
  local short=$(echo "$out" | tr '\n' ' ' | grep -o '"content": *"[^"]\{1,160\}' | head -4 | tr '\n' ' ')
  local nrs=$(echo "$out" | grep -c reasoning)
  echo "$name|$model|$extra|s=$stream reasoningLines=$nrs firstContentLine=$first :: ${short:-$(echo "$out" | tr '\n' ' ' | head -c 300)} $(echo "$out" | grep -o '__HTTP.*')" >> /tmp/results.txt
}
JB="data:image/jpeg;base64,$B64"
N=https://integrate.api.nvidia.com/v1/chat/completions
K=https://api.kilo.ai/api/openrouter/chat/completions
H1='HTTP-Referer: https://kilocode.ai'; H2='X-Title: Kilo Code'
NT=',"chat_template_kwargs":{"enable_thinking":false}'
for m in nvidia/nemotron-3.5-super-vl-120b-a12b nvidia/nemotron-3-nano-omni-30b-a3b-reasoning; do
  probe4 nv $N $m "Bearer $NVKEY" "$JB" "$NT" false
  probe4 nv $N $m "Bearer $NVKEY" "$JB" "$NT" true
  probe4 nv $N $m "Bearer $NVKEY" "$JB" ',"reasoning_effort":"none"' false
  SYS="/no_think You are MAGIN-X, a witty AI." probe4 nv-nothink $N $m "Bearer $NVKEY" "$JB" "" false
done
flush NV
probe4 kilo $K openrouter/free "" "$JB" "" false -H "$H1" -H "$H2"
probe4 kilo $K openrouter/free "" "$JB" "" true -H "$H1" -H "$H2"
probe4 kilo $K nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free "" "$JB" ',"reasoning":{"enabled":false}' false -H "$H1" -H "$H2"
probe4 kilo $K nvidia/nemotron-3.5-super-vl:free "" "$JB" ',"reasoning":{"enabled":false}' false -H "$H1" -H "$H2"
flush K
probe nvtext $N nvidia/nemotron-3.5-lightning-30b-a3b "Bearer $NVKEY" 0 true
printf '{"model":"nvidia/nemotron-3.5-lightning-30b-a3b","max_tokens":60,"stream":false,"chat_template_kwargs":{"enable_thinking":false},"messages":[{"role":"user","content":"Say hi in 5 words."}]}' > /tmp/body.json
echo "lightning-nothink :: $(curl -s -m 30 -w ' __HTTP %{http_code} TTFB %{time_starttransfer}s' $N -H 'Content-Type: application/json' -H "Authorization: Bearer $NVKEY" --data @/tmp/body.json | tr '\n' ' ' | grep -o '"content":"[^"]*\|__HTTP.*' | tr '\n' ' ')" >> /tmp/results.txt
printf '{"model":"nvidia/nemotron-3.5-bolt-e4b","max_tokens":200,"stream":false,"messages":[{"role":"system","content":"You are MAGIN-X, savage witty AI."},{"role":"user","content":"bro what is 17*23 and roast me"}]}' > /tmp/body.json
echo "bolt :: $(curl -s -m 30 -w ' __HTTP %{http_code} TTFB %{time_starttransfer}s' $N -H 'Content-Type: application/json' -H "Authorization: Bearer $NVKEY" --data @/tmp/body.json | tr '\n' ' ' | grep -o '"content":"[^"]*\|__HTTP.*' | tr '\n' ' ')" >> /tmp/results.txt
sed -i 's/nemotron-3.5-bolt-e4b/nemotron-3-ultra-550b-a55b/' /tmp/body.json
echo "ultra :: $(curl -s -m 30 -w ' __HTTP %{http_code} TTFB %{time_starttransfer}s' $N -H 'Content-Type: application/json' -H "Authorization: Bearer $NVKEY" --data @/tmp/body.json | tr '\n' ' ' | grep -o '"content":"[^"]*\|__HTTP.*' | tr '\n' ' ')" >> /tmp/results.txt
flush T
