"""把 curriculum_v3 的一课整理成 app 认的唯一格式。

写课的模型多，字段名并不统一：填空的可接受答案有 a / ans / acc / accept / alt，错误提示的正则有
re / m / p / pat / r / match，要点有 need / must / keys / rubric……这里统一收口，app 只认本文件的输出。
源文件不改；规格仍以 docs/LESSON_V3.md 为准，输出格式见 docs/CONTENT_FORMAT.md。
"""
import hashlib
import random
import re

ZH = re.compile(r"[\u4e00-\u9fff]")
KANA = re.compile(r"[\u3040-\u30ff]")
TYPED = ("f", "tr", "rw", "dict", "o")
OPEN = ("free", "write", "revise")
# 描述句（给人看的要点），不是正则
PROSE = re.compile(r"正确|准确|使用|用上|至少|自然|清晰|连贯|写出|写成|包含|改为|改成|补上|不要|避免|确认|核对|检查|句子|语气|表达|搭配")
# 解析里按位置指称选项时不能打乱顺序
POSITIONAL = re.compile(r"选项\s*[A-DＡ-Ｄ一二三四1-4]|[A-DＡ-Ｄ]\s*(选项|项)|第[一二三四1-4]\s*个?\s*(选项|项|句|个句子)|[上下]一?个?选项|(上|前)[两三]项")
ALL_ABOVE = re.compile(r"以上|都对|都不对|都可以|都正确|all of the above|none of the above|todas las anteriores", re.I)
BLANK = re.compile(r"_{2,}(?:[\s,，/／]*_{2,})*|（[\s\u3000_]*）|\([\s_]*\)|＿+")


class Report:
    """编译时遇到的问题：fixed 是自动修好的，bad 是要写课那边改的。"""

    def __init__(self):
        self.fixed, self.bad, self.missing = {}, [], []   # missing：查不到释义的核心词

    def fix(self, kind):
        self.fixed[kind] = self.fixed.get(kind, 0) + 1

    def error(self, where, msg):
        self.bad.append(f"{where}: {msg}")


def strs(v):
    """任意写法 → 非空字符串列表。"""
    if v is None:
        return []
    if isinstance(v, (str, int, float)):
        s = str(v).strip()
        return [s] if s else []
    if isinstance(v, dict):
        return []
    return [s for x in v for s in strs(x)]


def uniq(xs):
    return list(dict.fromkeys(xs))


def first(q, *keys):
    for k in keys:
        s = "\n".join(strs(q.get(k)))
        if s:
            return s
    return ""


def compiles(p):
    try:
        re.compile(p)
        return True
    except re.error:
        return False


def hits(p, text):
    """和 app 判题一致：先按原样，正则里没有刻意区分大小写时再忽略大小写试一次。"""
    if re.search(p, text):
        return True
    return not case_sensitive(p) and re.search(p, text, re.I) is not None


def case_sensitive(p):
    return re.search(r"[A-ZÁÉÍÓÚÑ]", re.sub(r"\\[A-Za-z]", "", p)) is not None and "(?i)" not in p


def label_of(p):
    """从正则猜一个能给人看的说法：(?i)\\bun\\s+vaso\\b → un vaso。猜不出返回空串。"""
    s = re.sub(r"\(\?[a-z:=!<]+\)?", "", p)
    s = re.sub(r"\\s[+*]?|\\W[+*]?", " ", s)
    s = re.sub(r"\\[bB]|[\^$]", "", s)
    s = re.sub(r"\[([^\]\\^-])[^\]]*\]\??", r"\1", s)
    s = re.sub(r"\\w[*+]?|\.[*+]\??|\.\{[^}]*\}", "…", s)
    s = re.sub(r"\\(.)", r"\1", s).replace("|", " / ")
    s = re.sub(r"[()?*+]", "", s)
    s = re.sub(r"\s+", " ", s).strip(" …/")
    return "" if not s or re.search(r"[\[\]{}\\]", s) else s


def needs(q, targets, lang, where, rep):
    """返回 (可机判的要点, 只能自评的要点)。"""
    checks, prose = [], []

    def add(pattern, label):
        if not pattern or not compiles(pattern):
            rep.fix("要点正则写坏，转成自评") if pattern else None
            if label:
                prose.append(label)
            return
        if targets and not any(hits(pattern, t) for t in targets):
            rep.fix("要点正则连参考答案都不通过，转成自评")
            if label or label_of(pattern):
                prose.append(label or label_of(pattern))
            return
        checks.append({"re": pattern, "label": label or label_of(pattern) or f"要点 {len(checks) + 1}"})

    raw = q.get("need")
    for r in raw if isinstance(raw, list) else strs(raw):
        if isinstance(r, dict):
            add(r.get("re") or r.get("pat") or "", r.get("label") or r.get("msg") or r.get("k") or "")
        elif isinstance(r, str):
            is_prose = PROSE.search(r) if lang != "ja" else (PROSE.search(r) and len(r) > 8)
            prose.append(r) if is_prose or (lang != "ja" and ZH.search(r)) else add(r, "")
    for r in strs(q.get("must")):
        prose.append(r) if PROSE.search(r) and len(r) > 6 else add(r, "")
    for r in strs(q.get("keys")):
        add(re.escape(r).replace(r"\ ", r"\s+"), r)
    for k in ("rubric", "key"):
        prose += strs(q.get(k))
    return checks, uniq(prose)


def errors(q, right, where, rep):
    out = []
    for r in q.get("errs") or []:
        if isinstance(r, dict):
            p, hint = next((r[k] for k in ("re", "m", "match", "p", "pat", "r") if r.get(k)), ""), r.get("hint") or ""
        elif isinstance(r, list) and len(r) >= 2:
            p, hint = r[0], r[1]
        else:
            continue
        if not p or not hint or not compiles(p):
            rep.fix("错误提示写坏，丢弃")
        elif any(re.search(p, t) for t in right):
            rep.fix("错误提示会打中正确答案，丢弃")
        else:
            out.append({"re": p, "hint": hint})
    return out


def shuffled(items, seed):
    rnd = random.Random(int(hashlib.sha1(seed.encode()).hexdigest()[:12], 16))
    out = list(items)
    rnd.shuffle(out)
    return out


def lines(v):
    """课文行 → [原文, 译文, 说话人]；空行（分段）保留成 ["","",""]。"""
    out = []
    for r in v or []:
        r = r if isinstance(r, list) else [r]
        r = [str(x or "") for x in r]
        if len(r) >= 3:
            out.append([r[1], r[2], r[0]])
        else:
            out.append((r + ["", ""])[:2] + [""])
    while out and not out[-1][0]:
        out.pop()
    return out


def is_correction(q):
    """写成 revise 的改错题：改的是题面里给的句子，不是学生自己写的草稿。"""
    text = first(q, "q", "ins", "prompt")
    return (not q.get("of") and not q.get("draft") and bool(first(q, "a", "accept", "model", "sample"))
            and re.search(r"下面(这|那|的|有|同学|一)|帮下面", text) is not None
            and re.search(r"你(刚才|刚刚|上一题|在上)|草稿|下面.{0,3}[一二三四五六\d]\s*[项条点]", text) is None)


def checklist(text):
    """「先说要求：① … ② …」→ (要求, [各条])；拆不出两条以上就原样返回。"""
    parts = [p.strip(" ；;。\n") for p in re.split(r"[①②③④⑤⑥⑦⑧]|(?:(?<=\n)|(?<=[：:？?；;。\s]))\d\s*[.．）)、]\s*(?=\D)", text)]
    return (parts[0], [p for p in parts[1:] if p]) if len(parts) > 2 else (text, [])


def question(q, lang, where, rep, seed):
    t = q.get("t")
    if t == "revise" and is_correction(q):
        t = "rw"
        rep.fix("revise 其实是改错题，按改写题判")
    out = {"t": t}
    for k in ("id", "sec", "act", "ev"):
        if q.get(k):
            out[k] = str(q[k])
    text = first(q, "q", "prompt")
    if t == "tr":
        text = text or first(q, "zh")
    if t == "revise":
        text = first(q, "ins", "q", "prompt")
    src = first(q, "orig", "src")
    if src and src not in text:
        text += f"\n原句：{src}"
        rep.fix("改写题的原句并进题面")
    ctx = first(q, "ctx", "scene", "intro", "note", "title")
    if not text and t not in ("dict", "revise"):
        text, ctx = first(q, "ins") or ctx, ctx if first(q, "ins") else ""
        rep.fix("题面写在 ins / ctx 里，挪到 q")
    out["q"] = text
    if ctx:
        out["ctx"] = ctx
    if t in ("tr", "rw") and first(q, "ins") and first(q, "ins") not in text:
        out["ins"] = first(q, "ins")
    if q.get("lines"):
        out["lines"] = lines(q["lines"])
    for k in ("say", "voice"):
        if first(q, k):
            out[k] = first(q, k)
    hint = "\n".join(uniq(x for k in ("hint", "hints", "tip", "guide") for x in strs(q.get(k))))
    if hint:
        out["hint"] = hint
    expl = first(q, "e", "explain")
    back = first(q, "back")
    if back and back not in expl:
        expl = f"{expl} {back}".strip()
    if expl:
        out["e"] = expl

    if t == "c":
        return choice(q, out, where, rep, seed)

    accepted = uniq(x for k in ("a", "ans", "acc", "accept", "alt") for x in strs(q.get(k)))
    model = first(q, "model", "sample", "models", "ref")
    if t in OPEN:
        model = model or "\n".join(accepted)
        targets = [model] if model else []
        accepted = []
    else:
        if t == "dict":
            out["say"] = out.get("say") or first(q, "s") or (accepted[0] if accepted else "")
            accepted = uniq(accepted + [out["say"]])
            zh = first(q, "zh", "tr")
            if zh:
                out["zh"] = zh
        if not accepted and model:
            accepted = [model]
            rep.fix("没写 a，用 sample 当参考答案")
        if not accepted:
            rep.error(where, f"{t} 题没有答案")
            return None
        model = model or accepted[0]
        targets = uniq(accepted + [model])
        out["a"] = accepted
    checks, prose = needs(q, targets, lang, where, rep)
    if checks:
        out["need"] = checks
    if prose:
        out["rubric"] = prose
    errs = errors(q, targets, where, rep)
    if errs:
        out["errs"] = errs
    if model:
        out["model"] = model
    if t == "write":
        out["n"] = q["n"] if isinstance(q.get("n"), int) and 1 <= q["n"] <= 6 else 1
    if t == "f":
        n = len(BLANK.findall(text))
        parts = {len(split_blanks(a)) for a in accepted}
        # 只有每个答案都能切成同样多段时才分成几个输入框
        if n > 1 and parts == {n}:
            out["blanks"] = n
    if t == "o":
        pieces = strs(q.get("p"))
        if squash("".join(pieces)) not in {squash(a) for a in accepted} and sorted(squash("".join(pieces))) != sorted(squash(accepted[0])):
            rep.error(where, "排序题的词块拼不出答案")
            return None
        mixed = pieces
        for k in range(8):
            mixed = shuffled(pieces, f"{seed}/{k}")
            if squash("".join(mixed)) != squash(accepted[0]):
                break
        out["p"] = mixed
    if t == "revise":
        items = strs(q.get("check")) or strs(q.get("checklist")) or prose or [c["label"] for c in checks]
        if not items:
            out["q"], items = checklist(text)
        out["check"] = items or ["大声读一遍，把别扭的地方改顺"]
        if first(q, "draft"):
            out["draft"] = first(q, "draft")
        elif q.get("of"):
            out["of"] = str(q["of"])
    return out


def split_blanks(a):
    return [x for x in re.split(r"\s*[,，、/／;；|]\s*", a.strip()) if x]


def squash(s):
    return "".join(c for c in s.lower() if c.isalnum())


def choice(q, out, where, rep, seed):
    opts, why = strs(q.get("o")), [re.sub(r"^\s*[✓✔✗✘×]\s*", "", str(w)) for w in q.get("why") or []]
    a = q.get("a")
    if not isinstance(a, int) or not 0 <= a < len(opts):
        rep.error(where, "选择题没有正确的 a")
        return None
    if len(set(opts)) != len(opts):
        rep.error(where, "选择题有重复选项")
        return None
    why = (why + [""] * len(opts))[: len(opts)]
    order = list(range(len(opts)))
    pinned = [i for i in order if ALL_ABOVE.search(opts[i]) and len(opts[i]) < 24]
    if not POSITIONAL.search(" ".join(why) + out["q"] + out.get("e", "")):
        order = shuffled([i for i in order if i not in pinned], seed) + pinned
    out["o"], out["why"], out["a"] = [opts[i] for i in order], [why[i] for i in order], order.index(a)
    return out


def table(v):
    if isinstance(v, dict):
        head = v.get("h") or v.get("head") or []
        body = v.get("r") or v.get("rows") or []
        v = ([head] if head else []) + body
    return [[str(c) for c in row] for row in v or []]


def lecture(s, lang, where, rep, seed):
    out = {"t": "lecture", "sec": s.get("sec", "teach"), "title": s.get("title", ""), "board": s.get("board") or "", "beats": []}
    for k in ("id", "act"):
        if s.get(k):
            out[k] = str(s[k])
    if s.get("kind") == "contrast":
        out["kind"] = "contrast"
    for i, b in enumerate(s.get("beats") or []):
        beat = {"say": b.get("say") or ""}
        ex = [[str(c) for c in e][:3] for e in b.get("ex") or [] if e and e[0]]
        if ex:
            beat["ex"] = ex
        if b.get("table"):
            beat["table"] = table(b["table"])
        if b.get("bad"):
            beat["bad"] = [[str(c) for c in e][:3] for e in b["bad"]]
        for k in ("note", "voice"):
            if b.get(k):
                beat[k] = b[k]
        if b.get("pause"):
            p = question(b["pause"], lang, f"{where}/beat{i}", rep, f"{seed}/p{i}")
            if p:
                beat["pause"] = p
        out["beats"].append(beat)
    chk = s.get("check") or []
    out["check"] = [c for c in (question(q, lang, f"{where}/check{i}", rep, f"{seed}/c{i}") for i, q in enumerate(chk if isinstance(chk, list) else [chk])) if c]
    return out


def words(v):
    """core / gloss 的五种写法 → [{w, r, zh}]。"""
    out = []
    if isinstance(v, dict):
        v = [dict(x, w=w) if isinstance(x, dict) else {"w": w, "zh": str(x)} for w, x in v.items()]
    for x in v or []:
        if isinstance(x, str):
            x = {"w": x}
        elif isinstance(x, list):
            x = {"w": x[0], "r": x[1], "zh": x[2]} if len(x) >= 3 else dict(zip(("w", "zh"), x))
        w = str(x.get("w") or x.get("word") or "").strip()
        if w:
            out.append({"w": w, "r": str(x.get("r") or x.get("ipa") or x.get("kana") or ""), "zh": str(x.get("zh") or "")})
    return out


def lesson(L, lang, rep):
    lid = L["id"]
    steps, ids, last_write = [], set(), None
    for i, s in enumerate(L.get("steps") or []):
        sid = str(s.get("id") or f"s{i + 1}")
        while sid in ids:
            sid += "x"
        ids.add(sid)
        where, seed = f"{lid}/{sid}", f"{lid}/{sid}"
        n = lecture(s, lang, where, rep, seed) if s.get("t") == "lecture" else question(s, lang, where, rep, seed)
        if n is None:
            continue
        n["id"] = sid
        if n["t"] == "write":
            last_write = sid
        if n["t"] == "revise" and "draft" not in n and n.get("of") not in ids:
            if last_write:
                n["of"] = last_write
            else:
                n.pop("of", None)
        steps.append(n)
    out = {"id": lid, "title": L.get("title", ""), "goal": L.get("goal") or L.get("summary") or L.get("can") or "",
           "core": words(L.get("core")), "gloss": words(L.get("gloss")), "steps": steps, "review": {}}
    for k in ("d1", "w1"):
        qs = []
        for i, q in enumerate((L.get("review") or {}).get(k) or []):
            n = question(q, lang, f"{lid}/{k}[{i}]", rep, f"{lid}/{k}{i}")
            if n:
                n["id"] = f"{k}{i + 1}"
                qs.append(n)
        out["review"][k] = qs
    r = L.get("read")
    if isinstance(r, dict) and r.get("lines"):
        out["read"] = {"title": r.get("title") or "", "lines": lines(r["lines"])}
    if not steps:
        rep.error(lid, "没有任何步骤")
    return out
