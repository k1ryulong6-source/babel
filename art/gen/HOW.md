# agy 出图方法（2026-12-06 实测可用）

- agy 本身没有单独的“图像模型”可选；用 Gemini 模型（`gemini-4-neon-high`）当 agent，它内置 `generate_image` 工具，可以把本地图片作为参考图传进去。
- 图片只会存进 agy 自己的对话目录，格式是 **.jpg**（约 768×1376）：
  `C:\Users\<用户>\.gemini\antigravity-cli\brain\<conversation_id>\<名字>_<时间戳>.jpg`
  agy 在 accept-edits 模式下不能跑 shell（Bash 被拒），所以别让它自己存文件，生成后由外部脚本按 conversation_id 把 jpg 拷到 `art/gen/<提示词名>/vN.jpg`。

## 命令

```bash
agy --model gemini-4-neon-high --mode accept-edits --print-timeout 900s \
    --output-format json -p "$(cat prompt.txt)" > out.json
# out.json 里的 conversation_id → 去 brain/<id>/ 下拿 *.jpg
```

prompt.txt 的写法：开头一段让它“用 generate_image 生成三张图（三次调用），每次都按顺序传两张参考图
E:\code\babel_art\art\ref\A1_workshop.png（画风）和 E:\code\babel_art\art\ref\color_ref_old_workshop.webp（颜色），
不要跑命令、不要存文件、不要改文件”，后面接提示词文件内容（[STYLE] 换成 _style.txt 全文）。
一次调用约 1.5–2 分钟出 3 张。

## 额度

- 图像生成有单独的额度：生成 5 张后返回 `HTTP 429 ResourceExhausted`，提示约 4.5 小时后重置（2026-12-06 13:21 左右触发）。
- `agy usage` 显示的 Gemini 文字额度（周 89% / 5 小时 57%）不包括出图额度。

## 已出的图

- A2_towertop v1–v3：旧提示词（颜色偏艳、无 ANTI-AI 规则），只附 A1_workshop.png。
- A1b_workshop_muted v1–v2：新提示词 + 两张参考图；v3 因额度用完没出。
