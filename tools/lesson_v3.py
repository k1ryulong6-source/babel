#!/usr/bin/env python3
"""v3 课时（老师讲课式）结构检查。用法: python3 tools/lesson_v3.py <文件>...
文件可以是单课对象，也可以是 {"lessons":[...]} 单元。规格见 docs/LESSON_V3.md。"""
import json, re, sys

SECS = ["retrieve", "input", "teach", "practice", "output", "exit"]
EMPTY_WHY = re.compile(r"^\s*(对|不对|错|正确|错误)[。.！!]?\s*$")
QTYPES = {"c", "f", "tr", "rw", "dict", "o", "free", "write", "revise"}


POSWARN = []
POSREF = re.compile(r"选项\s*[A-Da-d①-④1-4]|[A-D]\s*项|选\s*[A-D](?![a-z])|第\s*[一二三四1-4]\s*个选项")


def zh_len(s):
    return len(re.findall(r"[\u4e00-\u9fff]", s or ""))


def check_q(q, where, errs):
    t = q.get("t")
    if t not in QTYPES:
        errs.append(f"{where}: 未知题型 {t}")
        return
    if t == "c":
        if len(q.get("why", [])) != len(q.get("o", [])):
            errs.append(f"{where}: why 条数和选项数不同")
        for w in q.get("why", []):
            if isinstance(w, str) and POSREF.search(w):
                POSWARN.append(f"{where}: 解析里写了选项位置「{POSREF.search(w).group(0)}」——app 会打乱选项，直接引用选项内容")
            if EMPTY_WHY.match(w) or zh_len(w) < 6:
                errs.append(f"{where}: 空解析「{w}」——要说为什么")
    if t in ("f", "tr", "rw") and zh_len(q.get("e", "")) < 6:
        errs.append(f"{where}: e 太短，要说为什么")


def check_lesson(L):
    errs, warns = [], []
    lid = L.get("id", "?")
    steps = L.get("steps", [])
    order = [s.get("sec") for s in steps]
    seen = []
    for s in order:
        if s not in SECS:
            errs.append(f"{lid}: 未知分段 {s}")
        elif not seen or seen[-1] != s:
            if s in seen:
                errs.append(f"{lid}: 分段 {s} 不连续")
            seen.append(s)
    if [s for s in SECS if s in seen] != seen:
        errs.append(f"{lid}: 分段顺序应为 {' → '.join(SECS)}")
    lectures = [s for s in steps if s.get("t") == "lecture"]
    if not lectures:
        errs.append(f"{lid}: 没有 lecture")
    for c in L.get("core", []):
        if isinstance(c, list) and c:
            c = c[0]
        elif isinstance(c, dict):
            c = c.get("w") or c.get("es") or c.get("en") or c.get("ja") or ""
        if not isinstance(c, str) or len(c.split()) > 4 or re.search(r"[.?!¿¡,，。：:；;（(]", c):
            warns.append(f"{lid}: core「{c}」不是单词或词组（core 只放词，整句和语法说明放讲解里）")
    qcount, express, lec_chars, ex_total = 0, 0, 0, 0
    for s in steps:
        w = f"{lid}/{s.get('id')}"
        if s.get("t") == "lecture":
            beats = s.get("beats", [])
            chars = sum(zh_len(b.get("say", "")) + zh_len(b.get("note", "")) for b in beats)
            exs = sum(len(b.get("ex", [])) for b in beats)
            bads = sum(len(b.get("bad", [])) for b in beats)
            pauses = sum(1 for b in beats if b.get("pause"))
            lec_chars += chars
            ex_total += exs
            contrast = s.get("kind") == "contrast"
            lo = 500 if contrast else 1200
            if chars < lo:
                errs.append(f"{w}: 讲解 {chars} 字，少于 {lo}")
            if chars > 2400:
                warns.append(f"{w}: 讲解 {chars} 字，偏长")
            if not contrast:
                if exs < 10:
                    errs.append(f"{w}: 例句 {exs} 个，少于 10")
                if bads < 3:
                    errs.append(f"{w}: 常见错误 {bads} 个，少于 3")
                if not any("你可能会问" in b.get("say", "") for b in beats):
                    errs.append(f"{w}: 缺「你可能会问」段")
            for b in beats:
                txt = b.get("say", "") + b.get("note", "")
                if "**" in txt:
                    errs.append(f"{w}: 有 ** 加粗标记")
                for wd in ("千万", "绝对", "超级", "百分之百"):
                    if wd in txt:
                        errs.append(f"{w}: 夸张词「{wd}」")
                if txt.count("！") > 1:
                    warns.append(f"{w}: 一段里感叹号多于 1 个")
                if not b.get("say"):
                    errs.append(f"{w}: 有一段没有 say")
                for bd in b.get("bad", []):
                    if len(bd) < 3 or zh_len(bd[2]) < 8:
                        errs.append(f"{w}: bad「{bd[0]}」的原因太短")
                if b.get("pause"):
                    check_q(b["pause"], w + "/pause", errs)
            if pauses < 1:
                errs.append(f"{w}: 至少要有 1 个 pause")
            chk = s.get("check", [])
            if not contrast and not (1 <= len(chk) <= 2):
                errs.append(f"{w}: check 要 1–2 道")
            for i, q in enumerate(chk):
                check_q(q, f"{w}/check{i}", errs)
                qcount += 1
        else:
            check_q(s, w, errs)
            qcount += 1
            if s.get("t") == "free":
                express += 1
            if s.get("t") == "write":
                n = s.get("n", 0)
                if not isinstance(n, int) or not 1 <= n <= 6:
                    errs.append(f"{w}: write 的 n 是写几条（1–6），现在是 {n}；词数要求写进 prompt")
                    n = 1 if not isinstance(n, int) or n < 1 else 6
                express += n
    if express < 4:
        errs.append(f"{lid}: 独立表达 {express} 次，少于 4")
    if not any(s.get("t") == "revise" for s in steps):
        errs.append(f"{lid}: 没有 revise")
    for k in ("d1", "w1"):
        if len(L.get("review", {}).get(k, [])) < 3:
            errs.append(f"{lid}: review.{k} 少于 3 题")
        for i, q in enumerate(L.get("review", {}).get(k, [])):
            check_q(q, f"{lid}/review.{k}[{i}]", errs)
    # 「回看「标题」第 N 段」引用的段号不能超过该讲的段数
    nbeats = {}
    for s_ in lectures:
        t = s_.get("title", "")
        nbeats[t] = len(s_.get("beats", []))
        nbeats[re.sub(r"（.*?）", "", t)] = len(s_.get("beats", []))
    blob = json.dumps(L, ensure_ascii=False)
    for m in re.finditer(r"「([^」]{1,40})」(?:的)?第\s*([0-9、，, ]+)\s*段", blob):
        title, nums = m.group(1), [int(x) for x in re.findall(r"\d+", m.group(2))]
        if title in nbeats and nums and max(nums) > nbeats[title]:
            errs.append(f"{lid}: 引用「{title}」第 {max(nums)} 段，但该讲只有 {nbeats[title]} 段")
    # 「第一讲／第二讲／第三讲第 N 段」按讲次核对；不带讲名的「回看第 N 段」按最长一讲核对
    CN = {"一": 1, "二": 2, "三": 3, "四": 4, "1": 1, "2": 2, "3": 3, "4": 4}
    lens = [len(s_.get("beats", [])) for s_ in lectures]
    for m in re.finditer(r"第\s*([一二三四1-4])\s*讲(?:的)?第\s*([0-9、，, ]+)\s*段", blob):
        k, nums = CN[m.group(1)], [int(x) for x in re.findall(r"\d+", m.group(2))]
        if k > len(lens):
            errs.append(f"{lid}: 引用第{m.group(1)}讲，但本课只有 {len(lens)} 讲")
        elif nums and max(nums) > lens[k - 1]:
            errs.append(f"{lid}: 引用第{m.group(1)}讲第 {max(nums)} 段，但该讲只有 {lens[k - 1]} 段")
    if lens:
        for m in re.finditer(r"回看第\s*([0-9、，, ]+)\s*段", blob):
            nums = [int(x) for x in re.findall(r"\d+", m.group(1))]
            if nums and max(nums) > max(lens):
                errs.append(f"{lid}: 引用第 {max(nums)} 段，但最长一讲只有 {max(lens)} 段")
    if lens and ex_total < 26:
        warns.append(f"{lid}: 全课例句 {ex_total} 句，少于 26")
    # 估时：中文 350 字/分，例句 8 秒，题 40 秒，产出 90 秒
    prod = sum(1 for s in steps if s.get("t") in ("free", "write", "revise", "tr", "rw"))
    inp = sum(zh_len("".join(x[1] for x in s.get("lines", []))) for s in steps)
    lec_min = lec_chars / 350 + ex_total * 8 / 60
    total = lec_min + (qcount - prod) * 40 / 60 + prod * 90 / 60 + inp / 350
    ratio = lec_min / total if total else 0
    print(f"{lid}: 讲解 {lec_chars} 字 / 例句 {ex_total} / 题 {qcount} / 表达 {express} / 估时 {total:.0f} 分（讲课 {ratio:.0%}）")
    if not 24 <= total <= 32:
        warns.append(f"{lid}: 估时 {total:.0f} 分，不在 24–32")
    if ratio < 0.4:
        errs.append(f"{lid}: 讲课只占 {ratio:.0%}，要 ≥40%")
    warns.extend(POSWARN)
    POSWARN.clear()
    return errs, warns


def main():
    bad = 0
    for p in sys.argv[1:]:
        d = json.load(open(p, encoding="utf-8"))
        for L in d.get("lessons", [d]):
            e, w = check_lesson(L)
            for x in w:
                print("  提醒:", x)
            for x in e:
                print("  错误:", x)
            bad += len(e)
    print("错误合计", bad)
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
