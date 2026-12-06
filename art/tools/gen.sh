#!/bin/bash
# usage: art/tools/gen.sh NAME STARTVER [COUNT=1]
# Asks agy (Gemini + generate_image) for COUNT images of art/prompts/NAME.txt with both
# reference images, copies them from agy's brain dir to art/gen/NAME/vN.jpg, makes a
# pixel-snapped copy (grid only, no color reduction) in art/gen/NAME/snap/, commits and pushes.
set -u
# VARIANT=V1 VARFILE=art/prompts/X_variants.txt: replace [VARIANT] with that line, save as V1.jpg (COUNT 1)
# NOREF=1: attach no reference images, ask for different compositions
NAME=$1; START=$2; COUNT=${3:-1}
R=$(cd "$(dirname "$0")/../.." && pwd); cd "$R"
PY=~/.cache/codex-runtimes/codex-primary-runtime/dependencies/python/python.exe
TAG=${VARIANT:+_$VARIANT}; LOG=art/gen/.log; mkdir -p "$LOG"
git pull -q
node -e '
const fs=require("fs");const [name,count,out,noref]=process.argv.slice(1);
const style=fs.readFileSync("art/prompts/_style.txt","utf8").trim();
let body=fs.readFileSync(`art/prompts/${name}.txt`,"utf8").replace("[STYLE]",style);
const vf=process.env.VARFILE, vk=process.env.VARIANT;
if(vk){const line=fs.readFileSync(vf,"utf8").split(/\r?\n/).find(l=>l.startsWith(vk+":"));
  if(!line){console.error("variant not found: "+vk);process.exit(1);} body=body.replace("[VARIANT]",line);}
const n=+count, ids="abcdefgh".slice(0,n).split("").map(c=>name.toLowerCase()+"_"+c).join(", ");
const refs=noref==="1"?`Do NOT pass any reference image or input image: text-to-image only. Make each image a clearly different composition/camera framing of the same brief.`:`In EVERY call pass both reference images as image inputs, in this order: 1) E:/code/babel_art/art/ref/A1_workshop.png (pixel style, camera, level of detail), 2) E:/code/babel_art/art/ref/color_ref_old_workshop.webp (colors only).`;
const task=`Use your generate_image tool to create ${n} separate image(s) (${n} separate generate_image call(s), different takes) from the art brief below. ${refs} Name the image(s) ${ids}. Do NOT run shell commands, do NOT copy or save files anywhere, do NOT edit any file: just generate and then reply with one line per image describing it, or the exact error if generation fails.\n\n----- ART BRIEF -----\n${body}`;
fs.writeFileSync(out,task);' "$NAME" "$COUNT" "$LOG/$NAME$TAG.prompt.txt" "${NOREF:-0}"
agy --model gemini-4-neon-high --mode accept-edits --print-timeout 900s --output-format json \
  -p "$(cat "$LOG/$NAME$TAG.prompt.txt")" > "$LOG/$NAME$TAG.json" 2> "$LOG/$NAME$TAG.err"
echo "[$NAME] agy exit=$?"; head -c 1500 "$LOG/$NAME$TAG.json"; echo
CID=$(node -e 'try{console.log(JSON.parse(require("fs").readFileSync(process.argv[1],"utf8")).conversation_id)}catch(e){}' "$LOG/$NAME$TAG.json")
B=~/.gemini/antigravity-cli/brain/$CID
mkdir -p art/gen/$NAME/snap; v=$START; got=0
for f in $(ls -tr $B/*.jpg $B/*.png 2>/dev/null); do
  ext=${f##*.}; OUT=${VARIANT:-v$v}; cp "$f" art/gen/$NAME/$OUT.$ext
  "$PY" art/tools/pixelsnap.py art/gen/$NAME/$OUT.$ext art/gen/$NAME/snap/${OUT}_270.png 270 0 4 >/dev/null
  echo "saved art/gen/$NAME/$OUT.$ext"; v=$((v+1)); got=$((got+1))
done
if [ $got -gt 0 ]; then
  git add art/gen/$NAME && git commit -qm "Art: $NAME ${VARIANT:-v$START-v$((v-1))} (agy)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"
  for i in 1 2 3 4; do git push -q origin claude/project-thread-z5ueug && break; sleep $((i*5)); done
fi
grep -q "429\|ResourceExhausted\|quota" "$LOG/$NAME$TAG.json" && { echo "[$NAME] QUOTA"; exit 3; }
[ $got -gt 0 ] || exit 2
