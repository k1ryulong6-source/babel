# babel
BABEL Language learing app

## 文档

- [`docs/HANDOFF.md`](docs/HANDOFF.md)：课程编写的工作流程、进度和质量标准（写新单元前先读）。
- [`curriculum/README.md`](curriculum/README.md)：课纲和单元文件的数据格式。
- [`docs/CONTENT_FORMAT.md`](docs/CONTENT_FORMAT.md)：安卓 app 用的课程数据库 content.db 怎么编译、长什么样。
- [`docs/LEXICON.md`](docs/LEXICON.md)：词库扩充（补例句、加新词）的任务说明，可交给 DeepSeek 等做；配套脚本 `tools/deepseek_lexicon.py`、`tools/lexicon_merge.py`。
- [`docs/QUESTION_BANK.md`](docs/QUESTION_BANK.md)：单元题库（每单元追加练习题）的出题说明，可交给 WorkBuddy / DeepSeek 做；配套脚本 `tools/bank_brief.py`、`tools/bank_merge.py`。
- [`docs/INTERMISSION_IMPORT.md`](docs/INTERMISSION_IMPORT.md)：幕间休息新闻导入的联动协议。

## 安卓 app

`android/` 里有两个模块：`core` 是纯 Kotlin 的学习算法（课程格式、判题、FSRS 记忆调度、课时流程、日语和西英语词形还原），不依赖安卓，可以在电脑上直接测；`app` 是界面和数据存储。
打包：`cd android && gradle :app:assembleDebug`，需要 Python 3 和 Android SDK 35。学习记录存在手机的 `babel.db`，课程和词库在只读的 `content.db`。

## 监工学习计划

- 首页左上角「今日任务」：三门语言统一排课的当天清单（复习 + 欠债 + 主课课时 / 单元测验 / 回炉）。
- 课纲在 `curriculum/`：`index.json` 是阶段→单元目录，每个单元一个 JSON 文件，格式见 `curriculum/README.md`。待生成的单元标了 `todo`。
- 计划数据存在存档的 `plan/` 下（`plan/settings`、`plan/state`、`plan/d_YYYY-MM`），随「导出存档」一起导出。

## 工具

- `python3 tools/check_curriculum.py`：检查课纲（课时 id、词条与语法课引用、题目格式）。
- `python3 tools/build_content.py --check`：检查 `curriculum_v3/` 能不能编译进安卓 app（格式见 `docs/CONTENT_FORMAT.md`）。
- `python3 tools/update_manifest.py`：改了数据文件或 index.html 后运行，重算 `files.json` / `sw.js` 的文件哈希和 BUILD 号，App 版才会更新缓存。

## 日语词典：导入日中词典

自带的 JMdict 只有英文释义（词书里的约 3000 词有中文）。要看中文释义，可以导入 Yomitan / Yomichan 格式的日中词典：

1. 下载词典 zip（里面有 `index.json` 和 `term_bank_1.json` 等文件），例如 GitHub 上 MarvNC/yomitan-dictionaries 收录的日中 / 日汉双解词典。
2. 打开「词典」页，点右侧「日中词典 · 导入」，选中 zip（不用解压）。
3. 词典只存在这台设备的 IndexedDB 里（库名 `babel_zhdict`），不上传、不进存档，也不放进仓库；换设备需要重新导入。

查词时会自动处理：活用形还原、片假名 / 半角输入、ヶ / か / カ / 箇 写法、长音「ー」；整个词查不到时显示开头能查到的最长部分。

## 日语音调数据

`ja/accent.txt` 来自 [kanjium](https://github.com/mifunetoshiro/kanjium)（Uros O. 整理，基于 EDRDG 的 EDICT 等数据），许可证 **CC BY-SA 4.0**。格式：`词\t读音（与词相同时留空）\t降调位置`（0 平板型；1 头高型；n 表示第 n 拍后降调，多个用逗号分隔）。本文件按同一许可证（CC BY-SA 4.0）提供。


## 幕间休息新闻阅读联动

从[幕间休息](https://mujianrest.work/)文章页点击「巴别塔阅读」，自动导入保存的原文、语种、出处、配图与公开部分身份。有效中文稿另作可折叠参考；不把中文翻译当作外语原文，不自动调用模型。相同原文版本打开已有副本，保留生词/笔记；原文变化保存新版本。刷新优先本机副本，不需要重新抓新闻。

英/日/西语沿用原有词典和复习系统。法/葡/中文仅原文阅读，暂无本地词典/复习；可用已配置的巴别塔AI主动查词。存档仍保存在原有IndexedDB/可选云端，导出存档包含导入文章。

跨项目接口与开发约定见[联动协议](docs/INTERMISSION_IMPORT.md)。验证：`node --test tests/intermission.test.js`，改脚本后继续运行`python tools/update_manifest.py`更新PWA缓存。

## 西语查词词典

`es/dict/` 是西语查词词典（3 万词目标，中文释义），说明见 [docs/DICTIONARY.md](docs/DICTIONARY.md)。词表和英文参考释义来自 [Wiktionary](https://en.wiktionary.org/)（经 [kaikki.org](https://kaikki.org/) 抽取），词频来自 [wordfreq](https://github.com/rspeer/wordfreq)，两者许可证都是 **CC BY-SA 4.0**；中文释义由 AI 起草、人工抽查。本目录按 CC BY-SA 4.0 提供。
