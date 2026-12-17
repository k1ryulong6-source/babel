# 英语 v3 课：Claude（Duet）初稿说明

用户 2026-12-17 定：英语按新课纲 `docs/EN_COURSE.md` 重写成完整体系，由 Duet 的 Claude 照课纲写全部初稿；写完后课纲和课一起交 GPT 和 Gemini 校对润色，再过校验器和检阅。

## 先读
1. `docs/EN_COURSE.md`：学期、单元、每课要点（每格 1–2 个点就是一课要讲的内容）、§5 英语课的写法。
2. `docs/LESSON_V3.md`：课时结构、lecture 格式、§2.2 九项、§2.3 语气、§3 题目、§4 评分表。
3. 范本：`curriculum_v3/ja/7-1-1.final.json`（用户认可的定稿）。英语没有定稿样课，照日语定稿的讲法写，讲解用中文、例句用英语。
4. `docs/v3/SAMPLE_ES_EN_PROMPT.md` 里「英语」那段，是英语课要讲透的方向（以托业 Part 2 为例）。
5. 素材：旧课 `curriculum/en/*.json`、题库 `bank_drafts/en*`、词库 `data/words.json`。对应关系见 `docs/EN_COURSE.md` §3。旧讲解不用，课文、例句、题只当素材。

## 文件和编号
- 每个单元一个文件 `curriculum_v3/en/<学期>-<单元>.json`，格式同 `curriculum_v3/ja/0-1.json`（`id`、`title`、`goal`、`lessons` 六课）。
- 课 id `en.<学期>.<单元>.<课>`，用新课纲的编号（如 `en.0.4.1`），不用旧编号。
- 每课 `"v":3`；第 6 课是单元阅读课（精读讲解）。
- 每个文件跑 `python3 tools/lesson_v3.py <文件>`，到「错误合计 0」再提交。

## 英语课的硬要求（在 v3 之上）
- 例句难度符合本学期等级：A 级只用已学过的结构和高频词；例句自然，母语者会这么说。
- `bad` 优先写中国学习者的真实错误（漏三单、时态不变、冠词、可数不可数、中式搭配、照中文语序）。
- en.0 发音课：讲口型和舌位，给最小对立词（ship/sheep, light/right）；音标用 IPA，美式为主。
- en.9 只引公版原文，逐字核对（Project Gutenberg 等）；有版权的现代作品不引。
- 不用 `**`、夸张词，感叹号每段最多一个。
- 每个单元末尾在 `CLAUDE_DRAFT_EN.md` 的进度表里记一行；课里用到但 `data/words.json` 里没有的核心词，记进 `lexicon_drafts/en_missing.txt`（一行一词，后面写单元 id）。

## 课纲 v0.3 变动（2026-12-17 定为正式版，已按 v0.2 写的课要对照改）

v0.3 改动很多（等级调整、补缺、去重，详见 `docs/EN_COURSE.md` 末尾「改表记录」）。以 v0.3 为准。en.0 里实际改了内容的课：

| 课 | v0.2 | v0.3 |
|---|---|---|
| en.0.1.4 | ee, ea, ai, ay／oa, ow, oo | ee, ea, ai, ay／oa, oo, igh（igh 提前到这里，ow 挪走） |
| en.0.1.5 | igh, ie, ou, ow, oi, oy／弱读 -er, -or | 双元音 ou/ow、oi/oy／弱读 -er, -or（减量） |
| en.0.2.1 | 清浊辅音对 p/b, t/d, k/g, f/v, s/z／词尾清浊 | 只讲爆破音 p/b, t/d, k/g／词尾清浊与送气 |
| en.0.2.4 | 不发音字母 kn, wr, mb | 加 gh |
| en.0.2.5 | l 和 r、暗 l／v 和 w | l 和 r（含暗 l）／v、w、f 与 s/z（从 0.2.1 挪来 f/v、s/z） |
| en.0.5.2 | this/that/these/those | 加名词性物主代词 mine, yours, hers, ours, theirs |
| en.0.8.3 | wh 问句总复习 | 新学 when/why/how 问句／wh 问句语序归纳（be vs do/does） |

en.0.2.3 只删了括号里的例子，内容不变。en.1 起大量调整，写到时直接照 v0.3 表格。

## 写作顺序（建议）
从 en.0.1 往上写（低级单元最先给 app 用）；每写完一个单元提交推送一次。en.T 托业专项不写。

## 分支
推到 `claude-draft/en`（从本分支 `claude/project-thread-2mlmj2` 开出），不碰 main。

## 进度

| 单元 | 状态 |
|---|---|
| en.0.1 | 初稿完成（v0.3），校验 0 错误 |
| en.0.2 | 初稿完成（v0.3），校验 0 错误 |
| en.0.3 | 初稿完成（v0.3），校验 0 错误 |
| en.0.4 | 初稿完成（v0.3），校验 0 错误 |
| en.0.5 | 初稿完成（v0.3），校验 0 错误 |
| en.0.6 | 初稿完成（v0.3），校验 0 错误 |
| en.0.7 | 初稿完成（v0.3），校验 0 错误 |
| en.0.8 | 初稿完成（v0.3），校验 0 错误 |
