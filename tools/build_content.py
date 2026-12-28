#!/usr/bin/env python3
"""把课程（curriculum_v3/）和词库编译成 app 随包的 content.db。

用法：
  python3 tools/build_content.py --out <目录>/content.db     编译（Gradle 的 buildContent 任务会自动跑）
  python3 tools/build_content.py --check                      只检查课程，不写文件；有错误时退出码为 1

表结构和课时 JSON 的字段见 docs/CONTENT_FORMAT.md。
"""
import argparse
import hashlib
import json
import os
import re
import sqlite3
import sys
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))
from content import lexicon, normalize  # noqa: E402

SCHEMA_VERSION = 2

SCHEMA = """
CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL) WITHOUT ROWID;
CREATE TABLE stage(id TEXT PRIMARY KEY, lang TEXT NOT NULL, ord INTEGER NOT NULL, title TEXT NOT NULL) WITHOUT ROWID;
CREATE TABLE unit(id TEXT PRIMARY KEY, lang TEXT NOT NULL, stage TEXT NOT NULL, ord INTEGER NOT NULL, title TEXT NOT NULL,
  goal TEXT NOT NULL, n INTEGER NOT NULL, ready INTEGER NOT NULL) WITHOUT ROWID;
CREATE TABLE lesson(id TEXT PRIMARY KEY, unit TEXT NOT NULL, ord INTEGER NOT NULL, title TEXT NOT NULL, goal TEXT NOT NULL,
  steps INTEGER NOT NULL, questions INTEGER NOT NULL, body BLOB NOT NULL, review BLOB NOT NULL);
CREATE TABLE lex(lang TEXT NOT NULL, word TEXT NOT NULL, ord INTEGER NOT NULL, reading TEXT NOT NULL, senses TEXT NOT NULL,
  ex TEXT NOT NULL, tag TEXT NOT NULL, col TEXT NOT NULL, note TEXT NOT NULL, PRIMARY KEY(lang, word)) WITHOUT ROWID;
CREATE TABLE book(lang TEXT NOT NULL, book TEXT NOT NULL, ord INTEGER NOT NULL, word TEXT NOT NULL, PRIMARY KEY(lang, book, ord)) WITHOUT ROWID;
CREATE TABLE dict(lang TEXT NOT NULL, word TEXT NOT NULL, reading TEXT NOT NULL, senses TEXT NOT NULL, base TEXT NOT NULL,
  PRIMARY KEY(lang, word)) WITHOUT ROWID;
CREATE TABLE form(lang TEXT NOT NULL, form TEXT NOT NULL, base TEXT NOT NULL, why TEXT NOT NULL, PRIMARY KEY(lang, form, base)) WITHOUT ROWID;
CREATE TABLE phrase(lang TEXT NOT NULL, head TEXT NOT NULL, pattern TEXT NOT NULL, base TEXT NOT NULL, zh TEXT NOT NULL,
  bends INTEGER NOT NULL, col INTEGER NOT NULL, PRIMARY KEY(lang, head, pattern)) WITHOUT ROWID;
CREATE TABLE kana(run TEXT PRIMARY KEY, readings TEXT NOT NULL) WITHOUT ROWID;
CREATE TABLE homograph(word TEXT PRIMARY KEY) WITHOUT ROWID;
CREATE TABLE migrate(old TEXT NOT NULL, ord INTEGER NOT NULL, new TEXT NOT NULL, PRIMARY KEY(old, ord)) WITHOUT ROWID;
CREATE TABLE blob(name TEXT NOT NULL, part INTEGER NOT NULL, data BLOB NOT NULL, PRIMARY KEY(name, part));
"""


def dumps(x):
    return json.dumps(x, ensure_ascii=False, separators=(",", ":"))


def pack(x):
    return zlib.compress(dumps(x).encode(), 9)


def load(path):
    return json.loads((ROOT / path).read_text(encoding="utf-8"))


def course_files():
    return sorted(p for l in lexicon.LANGS for p in (ROOT / "curriculum_v3" / l).glob("*.json") if re.fullmatch(r"\d+-\d+", p.stem))


def questions_in(lesson):
    for s in lesson["steps"]:
        if s["t"] == "lecture":
            yield from (b["pause"] for b in s["beats"] if "pause" in b)
            yield from s["check"]
        elif s["t"] != "revise":
            yield s


def compile_courses(lex, rep):
    """→ (stages, units, lessons)，单元顺序照 curriculum_v3/index.json。"""
    index, data = load("curriculum_v3/index.json"), {}
    for p in course_files():
        try:
            d = json.loads(p.read_text(encoding="utf-8"))
        except json.JSONDecodeError as e:
            rep.error(p.name, f"不是合法 JSON：{e}")
            continue
        data[d["id"]] = d
    stages, units, lessons, known = [], [], [], set()
    for lang, L in index["langs"].items():
        for si, st in enumerate(L["stages"]):
            stages.append((st["id"], lang, si, st["title"]))
            for u in st["units"]:
                known.add(u["id"])
                d = data.get(u["id"])
                ls = d["lessons"] if d else []
                units.append((u["id"], lang, st["id"], len(units), u["title"], (d or {}).get("goal") or "", len(ls) or u["n"], int(bool(ls))))
                for i, raw in enumerate(ls):
                    want = f"{u['id']}.{i + 1}"
                    if raw.get("id") != want:
                        rep.error(raw.get("id"), f"课 id 应为 {want}")
                    o = normalize.lesson(dict(raw, id=want), lang, rep)
                    o["core"] = lex.resolve(lang, o["core"] or o["gloss"], o["steps"], want, rep)
                    lessons.append((want, u["id"], i, o["title"], o["goal"], len(o["steps"]), sum(1 for _ in questions_in(o)),
                                    pack({k: v for k, v in o.items() if k != "review"}), pack(o["review"])))
    for uid in data.keys() - known:
        rep.error(uid, "index.json 里没有这个单元")
    return stages, units, lessons


def migrations(units):
    m, ids = load("curriculum_v3/migrate.json"), {u[0] for u in units}
    rows = [(old, i, new) for old, news in m.items() if isinstance(news, list) for i, new in enumerate(news)]
    missing = {new for _, _, new in rows} - ids
    if missing:
        sys.exit(f"migrate.json 指向不存在的单元：{sorted(missing)}")
    return rows


def write(out, lex, stages, units, lessons):
    out.parent.mkdir(parents=True, exist_ok=True)
    tmp = out.with_suffix(".tmp")
    tmp.unlink(missing_ok=True)
    db = sqlite3.connect(tmp)
    db.executescript("PRAGMA page_size=4096; PRAGMA journal_mode=OFF; PRAGMA synchronous=OFF;" + SCHEMA)

    def fill(table, rows):
        rows = list(rows)
        if rows:
            db.executemany(f"INSERT INTO {table} VALUES({','.join('?' * len(rows[0]))})", rows)

    fill("stage", stages)
    fill("unit", units)
    fill("lesson", lessons)
    fill("migrate", migrations(units))
    fill("lex", lex.lex_rows())
    fill("book", lex.book_rows())
    fill("dict", lex.dict_rows())
    fill("form", lex.form_rows())
    fill("phrase", lex.phrase_rows())
    fill("kana", lex.kana_rows())
    fill("homograph", lex.homograph_rows())
    data = lex.ja_index()
    # Android 的游标一行放不下 2MB，大块数据切开存
    fill("blob", (("ja.index", i, data[o:o + 500_000]) for i, o in enumerate(range(0, len(data), 500_000))))
    db.commit()
    # 版本号 = 内容的哈希：内容没变就不必在手机上重新解包
    h = hashlib.sha256()
    for t in ("stage", "unit", "lesson", "lex", "book", "dict", "form", "phrase", "kana", "homograph", "migrate", "blob"):
        for row in db.execute(f"SELECT * FROM {t}"):
            h.update(repr(row).encode())
    fill("meta", [("schema", str(SCHEMA_VERSION)), ("version", h.hexdigest()[:16])])
    db.commit()
    db.execute("VACUUM")
    db.close()
    os.replace(tmp, out)
    (out.parent / "content.version").write_text(h.hexdigest()[:16])


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--out", type=Path)
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--missing", action="store_true", help="列出查不到释义的核心词")
    a = ap.parse_args()
    rep = normalize.Report()
    lex = lexicon.Lexicon(ROOT)
    stages, units, lessons = compile_courses(lex, rep)
    for k, n in sorted(rep.fixed.items(), key=lambda x: -x[1]):
        print(f"  自动处理 {n:>5}  {k}")
    for e in rep.bad:
        print("  错误", e)
    if a.missing:
        print("\n".join(rep.missing))
    ready = {l: (sum(u[7] for u in units if u[1] == l), sum(1 for u in units if u[1] == l)) for l in lexicon.LANGS}
    print("单元：" + "，".join(f"{l} {r}/{n}" for l, (r, n) in ready.items()) + f"；课 {len(lessons)}；错误 {len(rep.bad)}")
    if a.out:
        write(a.out, lex, stages, units, lessons)
        print(f"写入 {a.out}（{a.out.stat().st_size / 1e6:.1f} MB）")
    sys.exit(1 if a.check and rep.bad else 0)


if __name__ == "__main__":
    main()
