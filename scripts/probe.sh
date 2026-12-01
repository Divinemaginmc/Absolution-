#!/bin/bash
note(){ echo "::notice title=$1::$(echo "$2" | tr '\n' ' ' | cut -c1-3800)"; }
out=""
for r in litert-community/Qwen2.5-1.5B-Instruct litert-community/Qwen2.5-0.5B-Instruct litert-community/Qwen2.5-3B-Instruct litert-community/Qwen3-0.6B litert-community/Qwen3-1.7B litert-community/Gemma3-1B-IT litert-community/DeepSeek-R1-Distill-Qwen-1.5B litert-community/Phi-4-mini-instruct litert-community/Llama-3.2-1B-Instruct litert-community/Llama-3.2-3B-Instruct litert-community/SmolLM2-1.7B-Instruct litert-community/gemma-3-270m-it; do
  j=$(curl -s -m 20 "https://huggingface.co/api/models/$r")
  g=$(echo "$j" | python3 -c "import sys,json
try:
 d=json.load(sys.stdin); print('gated=%s'%d.get('gated'), ' '.join(s['rfilename'] for s in d.get('siblings',[]) if s['rfilename'].endswith(('.task','.litertlm','.bin'))))
except Exception as e: print('ERR',str(e)[:60])")
  out="$out | $r: $g"
done
note models1 "${out:0:3800}"
note models2 "${out:3800:3800}"
note models3 "${out:7600:3800}"
# sizes + anonymous download check
sz=""
for u in \
 "litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task" \
 "litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task" \
 "litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task" ; do
  h=$(curl -sIL -m 20 "https://huggingface.co/$u" | grep -iE "^(HTTP|content-length|x-linked-size)" | tr -d '\r' | tr '\n' ' ')
  sz="$sz | $u => $h"
done
note sizes "$sz"
for a in com/google/mediapipe/tasks-genai com/google/ai/edge/litertlm/litertlm-android com/google/ai/edge/litertlm/litertlm com/google/mlkit/text-recognition com/google/mlkit/language-id com/google/mlkit/translate; do
  v=$(curl -s -m 20 "https://dl.google.com/android/maven2/$a/maven-metadata.xml" | grep -oE "<(latest|release)>[^<]+" | tr '\n' ' ')
  [ -z "$v" ] && v=$(curl -s -m 20 "https://repo1.maven.org/maven2/$a/maven-metadata.xml" | grep -oE "<(latest|release)>[^<]+" | tr '\n' ' ')
  mv="$mv | $a: $v"
done
note maven "$mv"
