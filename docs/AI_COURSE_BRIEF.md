# 写课说明（交给外部模型起草 v2 课时）

> **2026-12-17：v2 写法已停用。** v2 把讲解压成每课约 3 张三行要点，评分表也不查「教会没有」，课程写成了题库。新课和重写一律按 `docs/LESSON_V3.md`（老师讲课式）和其中 §4 的 v3 评分表；本文只保留判分规则（need/errs/a）和提交流程作参考。

本仓库的课程由外部模型起草、Claude 审稿合并。这份说明是起草时必须遵守的规则。格式定义见 `docs/LESSON_V2.md`；照着已有的课写，最好的范本是 `curriculum/es/3-3.json`（西语）和 `curriculum/ja/7-1.json`（日语）。

## 1. 交付什么

每个单元一个文件 `curriculum/<语言>/<学期>-<单元>.json`，内容 `{"id","title","goal","lessons":[6 课]}`。同时改 `curriculum/index.json` 里对应单元：去掉 `todo`，写上 `"file"`、`"n": 6`、一句 `goal`（和单元文件的 goal 相同）。

课纲在 `docs/<语言><学期>_PLAN.md`（例如 `docs/ES4_PLAN.md`）：每课两个句型 B、C。动笔前先读前面各学期已教的内容（v2 课看 `points`，旧格式课看课文和词卡）；课纲里的句型如果前面已经当新句型教过，换成本级别还没教过的句型，并在课纲表里改掉、在文末写一句说明。

## 2. 每课的结构（硬性）

- 正好 36 屏，分段与屏数：retrieve 3 → input 4 → notice 5（2 道 c 辨别 + 3 道 teach）→ practice 9 → mix 6 → output 4（c、write n=3、revise of="o2"、free）→ exit 5。
- practice、mix、exit 屏标 `lv`：全课合计 认 6 / 用 7 / 改 7。
- `ev` 三项：A＝用对 6 个核心词，B＝句型 B，C＝句型 C。exit 5 题都标 `ev`，覆盖 A、B、C，至少 3 道产出题。
- `review.d1`、`review.w1` 各 3–4 题，都写 `ctx` 和 `ev`，每个窗口都要覆盖 A、B、C。
- 第 6 课是单元阅读课：核心词 3 个，带 `read: {title, lines: [[原文, 中文], ...]}`，段落之间用 `["", ""]` 分隔；输入段题目的 `lines` 取自 read。
- `core` 6 个、`gloss` 3 个，都必须已在词库（`es/words.json`、`ja/words.json`、`data/words.json`）里；缺的先用 `tools/lexicon_merge.py` 的补丁格式补进词库（见 `docs/LEXICON.md`）。核心词不能和任何已有课的核心词重复（`check_curriculum.py` 会打印"提醒"，必须清零）。
- teach 屏的 `ask` 是先答后讲的小题（c 或 f），`body` 是 2–4 条讲解，`ex` 给 2 个例句。
- 讲解、题干、选项解析用简体中文；课文、例句用目标语言，难度符合本学期级别。

## 3. 判分规则（最容易出错的地方）

- `free` / `write` 的 `need` 是正则，必须接受**所有**正确写法：动词各人称、过去时、重音有无（西语）、活用形（日语用词干，如 `にすぎな` 而不是 `にすぎない`）、语序变化。
- `errs` 只抓明确的错误，绝不能命中正确句子。写完后要用 model 和所有 `a` 答案逐条跑一遍 need 和 errs，确认 need 全部命中、errs 一个都不命中。
- `f`、`tr`、`rw` 的 `a` 列出所有常见正确答案（有无主语、缩写、不同词序）。

## 4. 校验与提交

```bash
python3 tools/lesson_v2.py curriculum/es/4-1.json      # 每课 36 屏、分段、等级
python3 tools/check_curriculum.py | grep -E "错误|提醒: es|^es"   # 必须 0 错误、无新的提醒
```

两条都干净才提交。只提交 `curriculum/` 下的单元文件、`curriculum/index.json`、需要时的 `es/words.json`（或对应词库）和课纲文档。不要提交 `files.json`、`index.html`、`sw.js`，提交信息里不要写模型名。推送到 `claude/project-thread-legrpg`；被拒就 `git fetch origin claude/project-thread-legrpg && git merge --no-edit FETCH_HEAD` 再推。

一个单元一个提交，写完一个就推一个，方便审稿。
