# content.db：app 用的课程和词库

`curriculum_v3/` 和词库是源文件，给写课的人和模型改。app 不直接读它们，只读 `tools/build_content.py` 编译出来的一个 SQLite 文件。
这样格式不统一、体积、加载速度都在编译时解决，app 里只有一种格式。

- 构建 app 时 Gradle 的 `:app:buildContent` 会自动编译，产物不进 git。
- 写完课可以单独检查：`python3 tools/build_content.py --check`。有错误时退出码为 1，并列出课号和原因。
- `python3 tools/build_content.py --out x/content.db --missing` 会列出查不到释义的核心词。
- 同目录的 `content.version` 是内容哈希。app 发现它变了才重新解包。

写课的规格仍是 [LESSON_V3.md](LESSON_V3.md)，由 `tools/lesson_v3.py` 校验。这里只说编译后的样子。

## 新增课程

1. 单元文件放在 `curriculum_v3/<语言>/<学期>-<单元>.json`。
2. 单元的标题、目标和顺序在 `curriculum_v3/index.json`。文件不存在的单元会显示为「未上线」，文件一到就自动变成可学。
3. `curriculum_v3/migrate.json` 记着 v2 单元对应哪些 v3 单元，只用来搬旧进度，平时不用动。

## 编译时做的整理

| 做什么 | 为什么 |
|---|---|
| 打乱选项，解析跟着走；同一题每次编译结果相同 | 源文件里 94% 的正确答案是 A |
| 解析按位置指选项（「选项 A」）的不打乱；「以上都对」固定在最后 | 打乱后解析会指错 |
| `a / ans / acc / accept / alt` 合并成 `a` | 写课模型字段名不统一，漏读会误判 |
| `re / m / p / pat / r / match` 合并成 `re`；编译不过、或连参考答案都不符合的正则转成自评要点 | 避免把对的判错 |
| 会打中参考答案的错误提示丢弃 | 同上 |
| 排序题的词块打乱 | 源文件里多数已经排好 |
| 核心词补上读音、释义、例句；整句和语法说明不进单词复习 | 复习卡要有释义 |

## 表

见 `tools/build_content.py` 开头的 `SCHEMA`。`lesson.body` 和 `lesson.review` 是 zlib 压缩的 JSON：

```
课时    {id, title, goal, core:[{w,r,zh,ex,exZh}], steps:[…], read:{title, lines}}
复习    {d1:[题…], w1:[题…]}                     隔天、一周后再问的题
讲课    {t:"lecture", id, sec, act, title, board, kind?, beats:[…], check:[题…]}
一段    {say, ex:[[句,译,看点]], table:[[…]], bad:[[错,对,原因]], note, voice, pause:题}
修改    {t:"revise", id, sec, q, check:[…], of:"o1" 或 draft:"…", errs, model}
题      {t, id, sec, act, ev, ctx, q, ins, zh, hint, lines:[[句,译,谁]], say, voice, e}
  c        o:[选项], a:序号, why:[每项的理由]
  f tr rw dict o   a:[全部可接受的答案], blanks:空数, p:[词块]
  free write       need:[{re,label}], errs:[{re,hint}], rubric:[自评要点], model, n:句数
```

读取代码在 `android/core/src/main/kotlin/com/babel/core/Course.kt`。改字段时三处一起改：`tools/content/normalize.py`、`Course.kt` 和本文件；
表结构不兼容时把 `SCHEMA_VERSION` 加一。

## 测试

- `python3 -m unittest tests/test_content.py`：整理规则。
- `cd android && gradle :core:test`：把编译出的每一课从头到尾做一遍，要求判题认可每道题自己的参考答案。
