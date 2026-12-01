#!/usr/bin/env bash
IMG_URL="https://i.imgflip.com/1ur9b0.jpg"
curl -s -L -m 15 "$IMG_URL" -o /tmp/img.jpg; ls -la /tmp/img.jpg
B64=$(base64 -w0 /tmp/img.jpg)
probe() { # name url model extraHeaders vision stream
  local name="$1" url="$2" model="$3" hdr="$4" vision="$5" stream="$6"
  if [ "$vision" = 1 ]; then
    CONTENT='[{"type":"text","text":"Describe this meme in one sentence."},{"type":"image_url","image_url":{"url":"data:image/jpeg;base64,'"$B64"'"}}]'
  else
    CONTENT='"Say hi in 5 words."'
  fi
  printf '{"model":"%s","stream":%s,"max_tokens":60,"messages":[{"role":"user","content":%s}]}' "$model" "$stream" "$CONTENT" > /tmp/body.json
  local start=$(date +%s%3N)
  local out
  out=$(curl -s -m 30 -w '\n__HTTP %{http_code} TTFB %{time_starttransfer}s TOTAL %{time_total}s' -X POST "$url" -H 'Content-Type: application/json' -H 'Authorization: Bearer sk-free' $hdr --data @/tmp/body.json 2>&1)
  local line="$name|$model|v=$vision s=$stream :: $(echo "$out" | tr '\n' ' ' | tail -c 330)"
  echo "$line" >> /tmp/results.txt
}
flush() { # emit results as annotations (readable through the checks API)
  local i=0
  while mapfile -t -n 4 chunk && [ ${#chunk[@]} -gt 0 ]; do
    i=$((i+1)); msg=$(printf '%s%%0A' "${chunk[@]}" | sed 's/::/: :/g')
    echo "::notice title=probe$i::$msg"
  done < /tmp/results.txt
  : > /tmp/results.txt
}
G=https://g4f.space/api
for m in llama-3.1-8b-instant llama-3.3-70b-versatile meta-llama/llama-4-scout-17b-16e-instruct moonshotai/kimi-k2-instruct openai/gpt-oss-120b; do probe groq "$G/groq/chat/completions" "$m" "" 0 false; done
probe groq-stream "$G/groq/chat/completions" llama-3.1-8b-instant "" 0 true
probe groq-vision "$G/groq/chat/completions" meta-llama/llama-4-scout-17b-16e-instruct "" 1 false
probe groq-vision2 "$G/groq/chat/completions" meta-llama/llama-4-maverick-17b-128e-instruct "" 1 false
for m in gpt-4o-mini gemini-3.1-flash-lite gpt-4.1-nano mistral-small-3.1-24b-instruct; do probe llm7 https://api.llm7.io/v1/chat/completions "$m" "" 0 false; done
probe llm7-stream https://api.llm7.io/v1/chat/completions gemini-3.1-flash-lite "" 0 true
probe llm7-vision https://api.llm7.io/v1/chat/completions gpt-4o-mini "" 1 false
probe llm7-vision2 https://api.llm7.io/v1/chat/completions gemini-3.1-flash-lite "" 1 false
probe kilo https://api.kilo.ai/api/openrouter/chat/completions kilo-auto/free "-H HTTP-Referer:https://kilocode.ai -H X-Title:Kilo" 0 false
probe g4f-poll "$G/pollinations/chat/completions" openai-fast "" 0 false
probe g4f-poll-vision "$G/pollinations/chat/completions" openai "" 1 false
probe pollinations https://text.pollinations.ai/openai/chat/completions openai-fast "" 0 false
probe pollinations-vision https://text.pollinations.ai/openai/chat/completions openai "" 1 false
probe g4f-gemini "$G/gemini/chat/completions" gemini-2.5-flash "" 0 false
probe g4f-gemini-vision "$G/gemini/chat/completions" gemini-2.5-flash "" 1 false
probe g4f-auto "$G/auto/chat/completions" "" "" 0 false
probe g4f-ollama "$G/ollama/chat/completions" gemma3:27b "" 0 false
probe g4f-ollama-vision "$G/ollama/chat/completions" gemma3:27b "" 1 false
flush
echo "=== model lists"
for p in groq gemini ollama pollinations; do echo "::warning title=models-$p::$(curl -s -m 15 "$G/$p/models" | grep -o '"id": *"[^"]*"' | head -60 | tr '\n' ' ' | head -c 1800)"; done
echo "::warning title=models-llm7::$(curl -s -m 15 https://api.llm7.io/v1/models | grep -o '"id": *"[^"]*"' | head -60 | tr '\n' ' ' | head -c 1800)"
