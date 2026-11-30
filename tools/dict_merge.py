#!/usr/bin/env python3
"""查词词典：校验并合并中文释义批次。说明见 docs/DICTIONARY.md。

  python3 tools/dict_merge.py dict_drafts/es/out/001.json ...           只校验
  python3 tools/dict_merge.py --apply dict_drafts/es/out/*.json         校验通过的条目合并进 es/dict/

批次文件格式：{"lang": "es", "dict": {"词": ["性别", [["词性", "中文释义"], ...]]}, "skip": ["不收的词", ...]}
  skip：输入里极罕用、只是变位形或拼写变体、或根本不是常用西语的词，列在这里不收
  性别：名词 m / f / mf（两性同形）/ pl（只用复数）；其他词性写空字符串
  词性：名 动 形 副 代 数 介 连 冠 叹 限定 短语 缩合
  每词 1–4 个义项；每个义项的中文释义不超过 40 字，多个近义用"；"隔开
日语批次：{"lang": "ja", "dict": {"分片|词头|序号": [["词性", "中文释义"], ...]}, "skip": [...]}
  键照抄输入里的 w；词性：名 动 形 形动 副 连体 连 叹 代 数 助 助动 接头 接尾 惯用 表达
  合并进 ja/z/<分片>.json，格式 {词头: {序号: 义项}}，和 ja/d/<分片>.json 的 JMdict 词条一一对应
同名的 in/ 批次（dict_drafts/es/in/NNN.json）存在时，会检查有没有漏词、多出来的词。"""
import json, os, re, sys, unicodedata

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = {"es": "es/dict", "ja": "ja/z"}
POS_JA = {"名", "动", "形", "形动", "副", "连体", "连", "叹", "代", "数", "助", "助动", "接头", "接尾", "惯用", "表达"}
POS = {"名", "动", "形", "副", "代", "数", "介", "连", "冠", "叹", "限定", "短语", "缩合"}
GENDER = {"", "m", "f", "mf", "pl"}
CJK = re.compile(r"[一-鿿]")
BAD = ("…", "...", "<", ">", "\n", "TODO", "?")


def shard(w):
    c = unicodedata.normalize("NFD", w.lower())[0]
    return c if "a" <= c <= "z" else "_"


def check_ja(w, ss):
    if len(w.split("|")) != 3:
        return ["键应为 分片|词头|序号，照抄输入的 w"]
    if not isinstance(ss, list) or not 1 <= len(ss) <= 4:
        return ["词条应为 [[词性, 中文释义], ...]，1–4 个义项"]
    errs = []
    for s in ss:
        if not (isinstance(s, list) and len(s) == 2 and all(isinstance(x, str) for x in s)):
            errs.append("义项应为 [词性, 中文释义]")
            continue
        if s[0] not in POS_JA:
            errs.append(f"词性「{s[0]}」不在列表里")
        if not CJK.search(s[1]) or re.search(r"[ぁ-ゟァ-ヿ]", s[1]):
            errs.append("释义要用中文，不夹假名")
        if len(s[1]) > 40:
            errs.append("释义超过 40 字")
        if any(b in s[1] for b in BAD):
            errs.append("释义里有省略号、问号或尖括号")
    return errs


def check(w, e, lang="es"):
    if lang == "ja":
        return check_ja(w, e)
    if not (isinstance(e, list) and len(e) == 2 and isinstance(e[1], list)):
        return ["词条应为 [性别, [[词性, 中文释义], ...]]"]
    g, ss = e
    errs = []
    if g not in GENDER:
        errs.append("性别只能是 m / f / mf / pl / 空")
    if not 1 <= len(ss) <= 4:
        errs.append("义项应有 1–4 个")
    for s in ss:
        if not (isinstance(s, list) and len(s) == 2 and all(isinstance(x, str) for x in s)):
            errs.append("义项应为 [词性, 中文释义]")
            continue
        if s[0] not in POS:
            errs.append(f"词性「{s[0]}」不在列表里")
        if not CJK.search(s[1]):
            errs.append("释义要用中文")
        if len(s[1]) > 40:
            errs.append("释义超过 40 字")
        if any(b in s[1] for b in BAD):
            errs.append("释义里有省略号、问号或尖括号")
    if ss and any(isinstance(s, list) and s and s[0] == "名" for s in ss) and not g:
        errs.append("名词要写性别")
    return errs


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    apply = "--apply" in sys.argv
    if not args:
        sys.exit(__doc__)
    ok, bad, merged = 0, 0, {}
    for f in args:
        try:
            p = json.load(open(f, encoding="utf-8"))
        except Exception as ex:
            print(f"✗ {f}: 不是合法的 JSON（{ex}）")
            continue
        lang = p.get("lang")
        if lang not in OUT:
            print(f"✗ {f}: lang 应为 {' / '.join(OUT)}")
            continue
        d = p.get("dict") or {}
        print(f"— {f}：{len(d)} 条，跳过 {len(p.get('skip') or [])} 个")
        src = f.replace("/out/", "/in/")
        if src != f and os.path.exists(src):
            want = [x["w"] for x in json.load(open(src, encoding="utf-8"))]
            skip = set(p.get("skip") or [])
            miss = [w for w in want if w not in d and w not in skip]
            extra = [w for w in d if w not in set(want)]
            if miss:
                print(f"  ! 漏了 {len(miss)} 个：{'、'.join(miss[:20])}{' …' if len(miss) > 20 else ''}")
            if extra:
                print(f"  ! 多出 {len(extra)} 个（不在输入里，照样校验）：{'、'.join(extra[:10])}")
        for w, e in d.items():
            errs = check(w, e, lang)
            if errs:
                bad += 1
                print(f"  ✗ {w}: {'；'.join(dict.fromkeys(errs))}")
            else:
                ok += 1
                merged.setdefault(lang, {})[w] = e
    print(f"通过 {ok} 条，有错 {bad} 条")
    if apply:
        for lang, d in merged.items():
            base = os.path.join(ROOT, OUT[lang])
            os.makedirs(base, exist_ok=True)
            by = {}
            for w, e in d.items():
                if lang == "ja":
                    sh, k, j = w.split("|")
                    by.setdefault(sh, {}).setdefault(k, {})[j] = e
                else:
                    by.setdefault(shard(w), {})[w] = e
            for s, part in by.items():
                path = os.path.join(base, f"{s}.json")
                cur = json.load(open(path, encoding="utf-8")) if os.path.exists(path) else {}
                if lang == "ja":
                    for k, v in part.items():
                        cur.setdefault(k, {}).update(v)
                else:
                    cur.update(part)
                with open(path, "w", encoding="utf-8") as fh:
                    json.dump(dict(sorted(cur.items())), fh, ensure_ascii=False, separators=(",", ":"))
            print(f"已合并 {len(d)} 条到 {OUT[lang]}/")


if __name__ == "__main__":
    main()
