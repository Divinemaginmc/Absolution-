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
for m in Qwen3.8-Flash XiaomiMiMo/MiMo-V2.6-Flash Inkling-Small default fast; do probe llm7 $L "$m" "Bearer unused" 0 false; done
probe llm7-noauth $L Qwen3.8-Flash "" 0 false
probe llm7-stream $L Qwen3.8-Flash "Bearer unused" 0 true
probe llm7-vis $L Qwen3.8-Flash "Bearer unused" small false
probe llm7-vis-url $L Qwen3.8-Flash "Bearer unused" url false
K=https://api.kilo.ai/api/openrouter/chat/completions
probe kilo-noauth $K kilo-auto/free "" 0 false -H 'HTTP-Referer: https://kilocode.ai' -H 'X-Title: Kilo Code'
probe kilo-noauth2 $K openrouter/free "" 0 false -H 'HTTP-Referer: https://kilocode.ai' -H 'X-Title: Kilo Code'
P=https://text.pollinations.ai/openai/chat/completions
probe poll $P openai-fast "" 0 true
probe poll-vis-url $P openai "" url false
probe poll-vis-small $P openai "" small false
probe poll-fast-vis-url $P openai-fast "" url false
probe poll-again $P openai-fast "" 0 false
probe poll-again2 $P openai "" 0 false
flush A
N=https://integrate.api.nvidia.com/v1/chat/completions
for m in meta/llama-3.1-8b-instruct meta/llama-3.3-70b-instruct meta/llama-4-maverick-17b-128e-instruct meta/llama-4-scout-17b-16e-instruct moonshotai/kimi-k2-instruct deepseek-ai/deepseek-v3.1 google/gemma-3-27b-it mistralai/mistral-small-3.1-24b-instruct-2503; do probe nv $N "$m" "Bearer $NVKEY" 0 false; done
probe nv-stream $N meta/llama-3.1-8b-instruct "Bearer $NVKEY" 0 true
for m in meta/llama-4-maverick-17b-128e-instruct meta/llama-4-scout-17b-16e-instruct google/gemma-3-27b-it meta/llama-3.2-11b-vision-instruct microsoft/phi-4-multimodal-instruct mistralai/mistral-small-3.1-24b-instruct-2503 nvidia/llama-3.1-nemotron-nano-vl-8b-v1; do probe nv-vis $N "$m" "Bearer $NVKEY" small false; done
probe nv-vis-big $N meta/llama-4-maverick-17b-128e-instruct "Bearer $NVKEY" 1 false
probe nv-vis-url $N meta/llama-4-maverick-17b-128e-instruct "Bearer $NVKEY" url false
flush NV
probe deepinfra https://api.deepinfra.com/v1/openai/chat/completions meta-llama/Meta-Llama-3.1-8B-Instruct "" 0 false
probe hackclub https://ai.hackclub.com/chat/completions "" "" 0 false
probe hackclub2 https://ai.hackclub.com/proxy/v1/chat/completions qwen/qwen3-32b "" 0 false
probe g4fdev https://g4f.dev/api/groq/chat/completions llama-3.1-8b-instant "" 0 false
probe g4fdev-auto https://g4f.dev/api/auto/chat/completions "" "" 0 false
probe airforce https://api.airforce/v1/chat/completions llama-3.1-8b "" 0 false
probe duck-openai https://api.duckduckgo.com/chat "" "" 0 false
flush X
echo "::warning title=llm7-models::$(curl -s -m 15 https://api.llm7.io/v1/models | python3 -c 'import sys,json;d=json.load(sys.stdin);d=d.get("data",d);print(" ".join(sorted((m.get("id","")+("[V]" if "image" in json.dumps(m).lower() or "vision" in json.dumps(m).lower() else "")) for m in d)))' 2>&1 | head -c 3500)"
echo "::warning title=poll-models::$(curl -s -m 15 https://text.pollinations.ai/models | python3 -c 'import sys,json;d=json.load(sys.stdin);print(" ".join((m.get("name","")+("[V]" if m.get("vision") or "image" in str(m.get("input_modalities","")) else "")+("[anon]" if m.get("tier","")=="anonymous" else "")) for m in d))' 2>&1 | head -c 3000)"
echo "::warning title=nv-models::$(curl -s -m 15 https://integrate.api.nvidia.com/v1/models -H "Authorization: Bearer $NVKEY" | python3 -c 'import sys,json;print(" ".join(m["id"] for m in json.load(sys.stdin)["data"] if any(k in m["id"] for k in ["llama-4","llama-3.3","llama-3.1-8b","kimi","deepseek","gemma","qwen","mistral","vl","vision","multimodal","phi-4","nemotron"])))' 2>&1 | head -c 3500)"
