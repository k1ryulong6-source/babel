"""新版课时（v: 2）校验：按 docs/REDESIGN.md 第 3 节课时结构和第 12 节评分表的必过条件检查。

格式说明见 docs/LESSON_V2.md。check_curriculum.py 遇到 "v": 2 的课时会调用这里的 check_lesson()。
也可以单独运行：python3 tools/lesson_v2.py curriculum/ja/2-1.json  → 逐课打印屏数、各段屏数、独立表达次数和问题。
"""
import json
import re
import sys

SECS = ["retrieve", "input", "notice", "practice", "mix", "output", "exit"]
SEC_RANGE = {"retrieve": (3, 4), "input": (3, 6), "notice": (4, 6), "practice": (7, 11),
             "mix": (4, 8), "output": (3, 5), "exit": (5, 5)}
ACTS = {"理解", "辨别", "回忆", "改写", "表达", "修订"}
LEVELS = {"认", "改", "用"}
TYPES = {"c", "f", "tr", "dict", "o", "rw", "free", "teach", "write", "revise"}
PRODUCE = {"f", "tr", "dict", "o", "rw", "free", "write", "revise"}


def _regex_ok(r, where, errs):
    try:
        re.compile(r)
    except re.error as e:
        errs.append(f"{where}: 正则写错 {r!r}（{e}）")


def check_item(s, where, errs):
    """单个题目（课内屏、出口题、跨日复习题共用）。"""
    t = s.get("t")
    if t not in TYPES:
        errs.append(f"{where}: 未知题型 {t}")
        return
    if t == "c":
        o = s.get("o")
        if not s.get("q") or not isinstance(o, list) or len(o) < 2 or not isinstance(s.get("a"), int) or not 0 <= s["a"] < len(o):
            errs.append(f"{where}: 选择题不完整")
        elif len(set(o)) != len(o):
            errs.append(f"{where}: 选项重复")
        elif not isinstance(s.get("why"), list) or len(s["why"]) != len(o):
            errs.append(f"{where}: 选择题要逐个选项写 why（{len(o)} 条）")
    elif t == "f":
        if "___" not in s.get("q", "") or not s.get("a"):
            errs.append(f"{where}: 填空题缺 ___ 或答案")
    elif t in ("tr", "rw"):
        if not s.get("a") or not (s.get("zh") or s.get("q")):
            errs.append(f"{where}: {t} 缺题干或可接受答案")
    elif t == "dict":
        if not s.get("a"):
            errs.append(f"{where}: 听写缺 a")
    elif t == "o":
        if not s.get("a") or "".join(s.get("p", [])).replace(" ", "") != str(s.get("a")).replace(" ", ""):
            errs.append(f"{where}: 连词成句片段与答案不一致")
    elif t == "free":
        if not s.get("q") or not s.get("need") or not s.get("model"):
            errs.append(f"{where}: 独立表达题要有 q（情境）、need（必达条件）、model（范例）")
    elif t == "write":
        if not s.get("prompt") or not s.get("need") or not s.get("model") or not isinstance(s.get("n"), int):
            errs.append(f"{where}: 写作要有 prompt、n（几条独立短讯）、need、model")
    elif t == "revise":
        if not s.get("of") or not s.get("check"):
            errs.append(f"{where}: 修订屏要有 of（对应写作屏 id）和 check（自查项）")
    elif t == "teach":
        if not s.get("title") or not s.get("body") or not s.get("ask"):
            errs.append(f"{where}: 讲解屏要有 title、body，并先问一题 ask（先答后讲）")
        else:
            check_item(s["ask"], where + " ask", errs)
        if any(len(x) != 2 for x in s.get("ex", [])):
            errs.append(f"{where}: 讲解例句应为 [原文, 中文]")
    for k in ("need", "errs"):
        for n in s.get(k, []):
            if not isinstance(n, dict) or "re" not in n or not (n.get("label") or n.get("hint")):
                errs.append(f"{where}: {k} 每条要有 re 和 label/hint")
            else:
                _regex_ok(n["re"], where, errs)
    # 范例和可接受答案必须满足 need、不能触发 errs
    refs = [s["model"]] if s.get("model") else []
    if t in ("tr", "rw", "f"):
        refs += s["a"] if isinstance(s.get("a"), list) else [s["a"]] if s.get("a") else []
    for r in refs:
        for n in s.get("need", []):
            if isinstance(n, dict) and "re" in n and t != "f" and not re.search(n["re"], r):
                errs.append(f"{where}: 范例/答案「{r}」不满足 need {n['re']!r}")
        for n in s.get("errs", []):
            if isinstance(n, dict) and "re" in n and re.search(n["re"], r):
                errs.append(f"{where}: 范例/答案「{r}」触发了 errs {n['re']!r}")
    if t in PRODUCE and t not in ("revise",) and not (s.get("e") or s.get("model")):
        errs.append(f"{where}: 产出题要写解析 e")


def n_expressions(s):
    """独立完整表达次数：free 记 1，write 记 n 条。"""
    if s.get("t") == "free":
        return 1
    if s.get("t") == "write":
        return s.get("n", 0)
    return 0


def check_lesson(l, lid, lex=None):
    """返回 (errs, warns, info)。"""
    errs, warns = [], []
    for k in ("goal", "pre", "scope", "ev", "core", "steps", "review"):
        if not l.get(k):
            errs.append(f"{lid}: 缺 {k}")
    if errs:
        return errs, warns, {}
    evs = [e.get("id") for e in l["ev"]]
    if not 2 <= len(evs) <= 3:
        warns.append(f"{lid}: 证据项一般 2–3 个，现在 {len(evs)} 个")
    if lex is not None:
        for w in l["core"] + l.get("gloss", []):
            if w.lower() not in lex:
                errs.append(f"{lid}: 词库里没有「{w}」")
    steps = l["steps"]
    ids, secs, n_expr, ctx = set(), [], 0, set()
    for k, s in enumerate(steps, 1):
        where = f"{lid} 第{k}屏({s.get('id')})"
        if not s.get("id") or s["id"] in ids:
            errs.append(f"{where}: id 缺失或重复")
        ids.add(s.get("id"))
        if s.get("sec") not in SECS:
            errs.append(f"{where}: sec 应为 {SECS}")
        secs.append(s.get("sec"))
        if s.get("act") not in ACTS:
            errs.append(f"{where}: act 应为 {sorted(ACTS)} 之一（每屏一个认知动作）")
        if s.get("sec") in ("practice", "mix", "exit") and s.get("lv") not in LEVELS:
            errs.append(f"{where}: 练习屏要标 lv（认 / 改 / 用）")
        check_item(s, where, errs)
        if s.get("t") == "revise" and s.get("of") not in ids:
            errs.append(f"{where}: of 指向的写作屏不在前面")
        n = n_expressions(s)
        if n:
            n_expr += n
            ctx.add(s.get("ctx", s.get("id")))
    # 段落顺序与屏数
    order = [x for i, x in enumerate(secs) if i == 0 or secs[i - 1] != x]
    if order != [x for x in SECS if x in secs] or len(order) != len(set(order)):
        errs.append(f"{lid}: 段落顺序应为 {' → '.join(SECS)}，且每段连续")
    count = {x: secs.count(x) for x in SECS}
    for x, (lo, hi) in SEC_RANGE.items():
        if not lo <= count[x] <= hi:
            warns.append(f"{lid}: {x} 段 {count[x]} 屏（参考 {lo}–{hi}）")
    if not 30 <= len(steps) <= 40:
        errs.append(f"{lid}: 必答屏 {len(steps)} 个，应为 30–40")
    if n_expr < 6:
        errs.append(f"{lid}: 独立完整表达只有 {n_expr} 次，至少 6 次")
    if len(ctx) < 2:
        errs.append(f"{lid}: 独立表达要覆盖至少两种语境")
    if not any(s.get("t") == "revise" for s in steps):
        errs.append(f"{lid}: 缺“表达 → 反馈 → 修订”路径（revise 屏）")
    if not any(s.get("t") in ("free", "write") and s.get("errs") for s in steps):
        errs.append(f"{lid}: 至少一道完整表达题要写具体错误与提示（errs）")
    if not any(s.get("t") == "c" and s.get("sec") == "input" for s in steps):
        errs.append(f"{lid}: 输入段要有意义题")
    # 出口题
    ex = [s for s in steps if s.get("sec") == "exit"]
    for s in ex:
        if s.get("ev") not in evs:
            errs.append(f"{lid} 出口题 {s.get('id')}: 要标 ev（{evs}）")
    if set(evs) - {s.get("ev") for s in ex}:
        errs.append(f"{lid}: 出口题没覆盖证据项 {sorted(set(evs) - {s.get('ev') for s in ex})}")
    if sum(1 for s in ex if s.get("t") in PRODUCE) < 3:
        errs.append(f"{lid}: 出口题至少 3 道单句产出")
    # 跨日复习
    rv = l["review"]
    for win in ("d1", "w1"):
        items = rv.get(win, [])
        if len(items) < 3:
            errs.append(f"{lid}: review.{win} 至少 3 道新语境题")
        for j, s in enumerate(items, 1):
            check_item(s, f"{lid} review.{win}[{j}]", errs)
            if s.get("ev") not in evs:
                errs.append(f"{lid} review.{win}[{j}]: 要标 ev")
            if not s.get("ctx"):
                errs.append(f"{lid} review.{win}[{j}]: 要写 ctx（与原题的语境关系）")
        if set(evs) - {s.get("ev") for s in items}:
            errs.append(f"{lid}: review.{win} 没覆盖证据项 {sorted(set(evs) - {s.get('ev') for s in items})}")
    info = {"screens": len(steps), "secs": count, "expr": n_expr,
            "levels": {v: sum(1 for s in steps if s.get("lv") == v) for v in LEVELS}}
    return errs, warns, info


def main(paths):
    bad = 0
    for p in paths:
        d = json.load(open(p, encoding="utf-8"))
        for l in d.get("lessons", []):
            if l.get("v") != 2:
                continue
            e, w, info = check_lesson(l, l["id"])
            print(l["id"], info)
            for x in w:
                print("  提醒:", x)
            for x in e:
                print("  错误:", x)
            bad += len(e)
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main(sys.argv[1:])
