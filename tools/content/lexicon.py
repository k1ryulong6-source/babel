"""词库：背单词的词书（words.json）和查词用的完整词典，合并成 content.db 里的几张表。"""
import json
import re
import struct
import zlib

LANGS = ("ja", "es", "en")
LEX_FILES = {"ja": "ja/words.json", "es": "es/words.json", "en": "data/words.json"}
KANJI = re.compile(r"[\u4e00-\u9fff\u3400-\u4dbf々]")
KANJI_RUN = re.compile(r"([\u4e00-\u9fff\u3400-\u4dbf々〆ヶ]+)")
TENSES = {"pres": "现在时", "indef": "简单过去时", "imperf": "未完成过去时", "fut": "将来时", "cond": "条件式", "subj": "虚拟现在时"}
PERSONS = ("yo", "tú", "él", "nosotros", "vosotros", "ellos")
PARTICLES = {"up", "down", "out", "off", "over", "away", "back", "through", "around", "along", "into", "apart", "aside", "forward"}
FUNC_START = {"in", "on", "at", "by", "for", "with", "as", "of", "to", "from", "under", "out", "ahead", "instead", "according", "due", "so", "such", "even", "no", "all"}
GENDER = {"m": "阳性名词 m.", "f": "阴性名词 f.", "mf": "阴阳同形 m./f."}


def dumps(x):
    return json.dumps(x, ensure_ascii=False, separators=(",", ":"))


def fnv(s):
    h = 0x811C9DC5
    for b in s.encode():
        h = ((h ^ b) * 0x01000193) & 0xFFFFFFFF
    return h


def hiragana(s):
    return "".join(chr(ord(c) - 0x60) if "ァ" <= c <= "ヶ" else c for c in s)


def kanji_readings(word, reading):
    """(取り扱う, とりあつかう) → [(取, と), (扱, あつか)]；对不上就返回空。"""
    parts = KANJI_RUN.split(word)
    m = re.fullmatch("".join("(.+?)" if i % 2 else re.escape(hiragana(p)) for i, p in enumerate(parts)), hiragana(reading))
    return list(zip(parts[1::2], m.groups())) if m else []


def pairs(v):
    out = []
    for s in v or []:
        s = [s] if isinstance(s, str) else [str(x or "") for x in s]
        if s and any(s):
            out.append(["", s[0]] if len(s) == 1 else s[:2])
    return out


class Lexicon:
    def __init__(self, root):
        self.root = root
        self.raw = {l: self.json(f) for l, f in LEX_FILES.items()}
        self.lex = {l: {w: self.entry(l, v) for w, v in d["e"].items()} for l, d in self.raw.items()}
        self.forms = {}
        for _, f, v, _ in self.form_rows():
            self.forms.setdefault(f, []).append(v)
        self.dicts = {"ja": self.ja_dict(), "es": self.es_dict(), "en": self.en_dict()}

    def json(self, path):
        return json.loads((self.root / path).read_text(encoding="utf-8"))

    @staticmethod
    def entry(lang, v):
        v = list(v) + [""] * (6 - len(v))
        reading = str(v[0] or "")
        note = [x for x in v[3:] if isinstance(x, str) and len(x) > 2]
        return {"reading": GENDER.get(reading.strip(), reading) if lang == "es" else reading, "senses": pairs(v[1]),
                "ex": [[e[0], e[1] if len(e) > 1 else ""] for e in v[2] or [] if e and e[0]],
                "tag": v[3] if isinstance(v[3], str) else "", "col": v[4] if isinstance(v[4], str) else "", "note": " · ".join(note)}

    # ---------------------------------------------------------------- 查词词典

    def ja_dict(self):
        d, z = {}, {}
        self.jmdict = d
        for i in range(64):
            d.update(self.json(f"ja/d/{i}.json"))
            p = self.root / f"ja/z/{i}.json"
            if p.exists():
                z.update(json.loads(p.read_text(encoding="utf-8")))
        out = {}
        for word, v in d.items():
            found = []
            for k, x in enumerate(v):
                if isinstance(x, str):      # 异体写法，指向主词条
                    found += [(x, j, e) for j, e in enumerate(d.get(x, [])) if isinstance(e, list) and (word in e[0] or word in e[1])]
                else:
                    found.append((word, k, x))
            senses, reading = [], ""
            for key, idx, e in found[:2]:
                reading = reading or (e[1][0] if e[1] else "")
                senses += pairs(z.get(key, {}).get(str(idx)) or [s for s in e[2] if isinstance(s, list) and len(s) >= 2])
            if senses:
                out[word] = ("" if reading == word else reading, senses[:5], "")
        return out

    def es_dict(self):
        out = {}
        for p in sorted((self.root / "es/dict").glob("*.json")):
            for w, v in json.loads(p.read_text(encoding="utf-8")).items():
                if isinstance(v, list):
                    out[w] = (GENDER.get(str(v[0] or "").strip(), str(v[0] or "")), pairs(v[1]), "")
        return out

    def en_dict(self):
        out = {}
        for p in sorted((self.root / "dict").glob("*.json")):
            for w, v in json.loads(p.read_text(encoding="utf-8")).items():
                if isinstance(v, str):
                    out[w] = ("", [], v)
                    continue
                senses = []
                for line in [x.strip() for x in str(v[1] or "").replace("\\r", "").replace("\r", "").split("\n") if x.strip()][:4]:
                    m = re.match(r"([a-z]+\.)\s*(.*)$", line)
                    pos = {"a.": "adj.", "vt.": "v.", "vi.": "v."}.get(m[1], m[1]) if m else ""
                    senses.append([pos, (m[2] if m else line).replace(", ", "；")])
                base = str(v[2] or "") if len(v) > 2 else ""
                out[w] = (f"/{v[0]}/" if v[0] else "", senses, "" if base == w else base)
        return out

    # ---------------------------------------------------------------- 表

    def lex_rows(self):
        for l, d in self.lex.items():
            for i, (w, e) in enumerate(d.items()):
                yield l, w, i, e["reading"], dumps(e["senses"]), dumps(e["ex"]), e["tag"], e["col"], e["note"]

    def book_rows(self):
        for l, d in self.raw.items():
            for b, ws in d["books"].items():
                yield from ((l, b, i, w) for i, w in enumerate(dict.fromkeys(ws)) if w in self.lex[l])

    def dict_rows(self):
        for l, d in self.dicts.items():
            yield from ((l, w, r, dumps(s), b) for w, (r, s, b) in d.items())

    def form_rows(self):
        rows = {}
        for verb, o in self.json("es/conj.json").items():
            for t, zh in TENSES.items():
                for p, f in enumerate(o.get(t) or []):
                    f = re.sub(r"^((me|te|se|nos|os|he|has|ha|hemos|habéis|han) )+", "", f.lower())
                    if f:
                        rows.setdefault(("es", f, verb), []).append(f"{zh}（{PERSONS[p]}）")
            for k, zh in (("part", "过去分词"), ("ger", "副动词")):
                if o.get(k):
                    rows.setdefault(("es", o[k].lower(), verb), []).append(zh)
        return [(l, f, v, f"{v} 的" + "、".join(dict.fromkeys(w))) for (l, f, v), w in rows.items()]

    def phrase_rows(self):
        rows = {}
        for w, e in self.lex["ja"].items():
            idiom = "慣用句" in e["tag"] or "諺" in e["tag"]
            zh = e["senses"][0][1] if e["senses"] else ""
            if idiom:
                self.ja_phrase(rows, w, w, zh, 0)
            elif not re.search("四字熟語|オノマトペ", e["tag"]):
                for c in re.split("[、,]", e["col"]):
                    self.ja_phrase(rows, c.strip(), c.strip().lstrip("〜～"), f"{w}：{zh}", 1)
        phrases = [("es", k) for k in self.lex["es"]] + [("en", k) for k in self.lex["en"]]
        phrases += [("en", ln.strip()) for ln in (self.root / "data/en_phrases.txt").read_text(encoding="utf-8").splitlines()]
        for l, k in dict.fromkeys(phrases):
            parts = [x for x in (p.strip("¿?¡!.,") for p in k.lower().split()) if x]
            if len(parts) < 2 or len(k) > 40 or "(" in k:
                continue
            e = self.lex[l].get(k)
            senses = e["senses"] if e else self.dicts[l].get(k, ("", [], ""))[1]
            zh = re.sub(r"^([a-z]+\.\s*)+", "", senses[0][1]) if senses else ""
            verb = self.is_verb(l, parts[0])
            rest = parts[1:] if parts[0] == "be" else parts
            col = l == "en" and not (rest[0] in FUNC_START or (verb and len(rest) > 1 and rest[1] in PARTICLES))
            rows[(l, parts[0], " ".join(parts))] = (k, zh, int(verb), int(col))
        return [(*k, *v) for k, v in rows.items()]

    @staticmethod
    def ja_phrase(rows, written, base, zh, col):
        w = re.sub(r"^[〜～][をがにでとはもの]?", "", written)
        if len(w) < 3 or not KANJI.search(w) or re.search(r"[〜～（(／/]", w):
            return
        rows.setdefault(("ja", w[:2], w), (base, zh, int(w[-1] in "うくぐすつぬぶむるい"), col))

    def is_verb(self, lang, w):
        if lang == "es":
            return re.search(r"(ar|er|ir|ír|arse|erse|irse)$", w) is not None
        e, d = self.lex["en"].get(w), self.dicts["en"].get(w)
        return w == "be" or any(s[0].startswith("v") for s in (e["senses"] if e else [])) or any(s[0] == "v." for s in (d[1] if d else []))

    def common_ja(self):
        """常用词的（写法, 读音）：JMdict 里标了常用的词条，加上 yomi.txt 的常用词。"""
        for v in self.jmdict.values():
            for e in v:
                if isinstance(e, list) and e[3]:
                    yield from ((w, r) for w in e[0] for r in e[1])
        for line in (self.root / "ja/yomi.txt").read_text(encoding="utf-8").splitlines():
            p = line.split("\t")
            if len(p) > 3 and p[3]:
                yield p[0], p[1]

    def kana_rows(self):
        """汉字段 → 它的读音（空格隔开，常见的在前）。判题时认得「わたし」就是「私」。"""
        seen = {}
        for w, r in self.common_ja():
            for run, kana in kanji_readings(w, r):
                n = seen.setdefault(run, {})
                n[kana] = n.get(kana, 0) + 1
        return [(run, " ".join(sorted(n, key=lambda k: -n[k]))) for run, n in seen.items()]

    def homograph_rows(self):
        """一个写法有几个常用读音的词（辛い：からい、つらい）：朗读单词时要念给定的读音，不能让语音引擎猜。"""
        first = {}
        for v in self.jmdict.values():
            for e in v:
                if isinstance(e, list) and e[3] and e[1]:
                    for w in e[0]:
                        first.setdefault(w, set()).add(e[1][0])
        return [(w,) for w, r in first.items() if len(r) > 1]

    def ja_index(self):
        """日语分词用的全部词形，按 UTF-16 排序，app 里二分查找（见 core 的 WordIndex）。

        大端：词数 n、词类组合数 c；c 个（长度 u16 + UTF-8）；n 个词类编号 u8；n+1 个偏移 i32；全部词的 UTF-16 文本。
        """
        words = {}
        for line in (self.root / "ja/yomi.txt").read_text(encoding="utf-8").splitlines():
            p = line.split("\t")
            if p[0]:
                words[p[0]] = p[2] if len(p) > 2 else ""
        for w in self.lex["ja"]:
            if " " not in w:
                words.setdefault(w, "")
        items = sorted((w.encode("utf-16-be"), c) for w, c in words.items())
        classes = sorted({c for _, c in items})
        assert len(classes) < 256
        out = [struct.pack(">ii", len(items), len(classes))]
        for c in classes:
            out += [struct.pack(">H", len(c.encode())), c.encode()]
        out.append(bytes(classes.index(c) for _, c in items))
        off, offs = 0, []
        for w, _ in items:
            offs.append(off)
            off += len(w) // 2
        offs.append(off)
        out += [struct.pack(f">{len(offs)}i", *offs)] + [w for w, _ in items]
        return zlib.compress(b"".join(out), 9)

    # ---------------------------------------------------------------- 课程核心词

    def lookups(self, lang, key):
        """一个词依次用哪些写法去查：原样、小写、去冠词、斜杠前的第一个、变位的原形、短语的中心词组。"""
        out = [key, key.lower()]
        if lang == "es":
            out.append(re.sub(r"^(el|la|los|las|un|una)(/(la|a))? ", "", key))
        one = re.split(r"\s*/\s*", out[-1])[0]
        out += [one, one.lower()]
        if lang == "es":
            low = re.sub(r"(?<=[aeií]r)se$", "", one.lower())
            out += [low] + self.forms.get(low, []) + [low[:-1] + "o"] * low.endswith("a") + [low[:-1]] * low.endswith("s") + [re.sub(r" (de|que|en|a|con)$", "", low)]
        if lang == "en":
            d = self.dicts["en"].get(one.lower())
            out += [d[2]] if d and d[2] else []
        return dict.fromkeys(out)

    def resolve(self, lang, words, steps, where, rep):
        """给课程核心词配上释义和例句：释义先用词库，例句先用这一课里讲过的。"""
        said = [e for s in steps if s["t"] == "lecture" for b in s["beats"] for e in b.get("ex", [])]
        out = []
        for w in words:
            text, _, gloss = w["w"].partition(" — ")
            zh = w["zh"] or gloss.strip()
            key = re.sub(r"[（(].*?[）)]", "", text).strip()
            kana = re.search(r"[（(]([ぁ-ゖァ-ヺー]+)[）)]", text) if lang == "ja" else None
            if lang != "ja" and (len(key.split()) > 5 or len(key) > 40 or re.search(r"[\u4e00-\u9fff＋+→]", key)):
                rep.fix("core 里写的是整句或语法说明，不当生词")
                continue
            e, d = None, None
            for k in self.lookups(lang, key):
                e, d = self.lex[lang].get(k), self.dicts[lang].get(k)
                if e or (d and d[1]):
                    break
            zh = zh or ("；".join(s[1] for s in e["senses"]) if e else "") or ("；".join(s[1] for s in d[1][:2]) if d else "")
            if not zh:
                rep.fix("核心词查不到释义，不进复习")
                rep.missing.append(f"{where} {key}")
                continue
            stem = key[:-1] if lang == "ja" and len(key) > 1 and key[-1] in "うくぐすつぬぶむるい" else key
            ex = next(([x[0], x[1] if len(x) > 1 else ""] for x in said if stem.lower() in x[0].lower()), None) or (e["ex"][0] if e and e["ex"] else ["", ""])
            out.append({"w": key, "r": w["r"] or (kana[1] if kana else "") or (e["reading"] if e else "") or (d[0] if d else ""), "zh": zh, "ex": ex[0], "exZh": ex[1]})
        return list({x["w"]: x for x in out}.values())
