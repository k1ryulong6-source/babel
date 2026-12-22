# 任务：按 v3 规格写一节「老师讲课式」样课（日语 ja.7.1.1）

你是一位有经验的日语老师，学生是中文母语者，正在学 N3。用户说旧课「是题库不是教材，我要的是一个老师」。这节课要让他读完讲解就真正懂了。

## 先读（仓库 babel，分支 claude/project-thread-pbaegt）

1. `docs/LESSON_V3.md` —— 新规格，**全部照做**，尤其 §2.2 的 9 项和 §3 的题目要求。
2. `curriculum/ja/7-1.json` 第 1 课 `ja.7.1.1`「雨に降られた日」—— 旧版，保留它的主题、两个语法点（迷惑の受身、使役）、核心词思路和 pre；旧讲解只有三行，要完全重写。旧版有不准确的地方（例如「人を〜させる多用于自动词」讲得太粗），自己判断并讲对。
3. `curriculum/ja/7-1.json` 第 2 课的 goal —— 下一课要讲使役受身和「させてもらう」，本课不要提前讲，但可以一句话预告。
4. `docs/LESSON_V2.md` —— 题型字段（c/f/tr/rw/free/write/revise、need/errs 正则）照旧。

## 交付

写一个文件 `curriculum_v3/ja/7-1-1.json`，是一个课时对象：`{"v":3,"id":"ja.7.1.1","title","goal","pre","scope","ev","core","gloss","points","steps":[...],"review":{"d1":[...],"w1":[...]}}`。
- steps 分段：retrieve → input → teach → practice → output → exit。
- teach 段：`t1` 迷惑の受身 lecture（+check）→ `t2` 使役 lecture（+check）→ `t3` 对比辨析 lecture（`"kind":"contrast"`），讲「被动 vs 使役 vs 普通主动句：谁做、谁受影响、说话人的感受」，以及日语迷惑被动和中文「被」的对应差异。
- 讲解要求：像老师当面讲，口语、具体、讲为什么。每个点 1,200–2,000 汉字、≥8 例句、≥3 个带完整原因的错误、≥1 个 pause、有「你可能会问：…」段、有变形表（使役：五段/一段/する/来る，含「行かせる」「読ませる」「来させる」，以及口语短形「行かす」只提一句）。迷惑被动要讲清：自动词也能变被动、受害者做主语、施动者用に、身体部位/所有物用を（足を踏まれる・財布を盗まれる）、为什么中文直译「雨被下了」不成立、什么时候用了反而显得在抱怨。使役要讲清：に使役和を使役的差别（自动词时多用を；他动词已有を时用に；を表示更强制、に表示更尊重对方意愿）、「させてください」的礼貌用法、对上级不能直接用使役。
- 所有选择题 `why` 每一项都要写原因（禁止「对。」「不对。」），并指回讲课的哪一段。
- need 正则接受所有正确写法，errs 不误伤正确句子（用 model 和 a 跑一遍）。

## 校验并提交

```
python3 tools/lesson_v3.py curriculum_v3/ja/7-1-1.json
```
必须「错误合计 0」。然后只提交这一个文件，提交信息「ja.7.1.1 v3 样课（老师讲课式）」，不要写模型名，推送到 `claude/project-thread-pbaegt`；被拒就 `git fetch origin claude/project-thread-pbaegt && git merge --no-edit FETCH_HEAD` 再推。
