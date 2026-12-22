"""内容编译器的测试：python3 -m unittest tests/test_content.py"""
import random
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "tools"))
from content import normalize as n  # noqa: E402
from content.lexicon import Lexicon  # noqa: E402


class QuestionTest(unittest.TestCase):
    def q(self, data, lang="es"):
        self.rep = n.Report()
        return n.question(data, lang, "x", self.rep, "seed")

    def test_options_move_with_their_reasons(self):
        q = {"t": "c", "q": "?", "o": ["对", "错1", "错2", "错3"], "a": 0, "why": ["✓ 因为对", "因为错1", "因为错2", "因为错3"]}
        at = []
        for i in range(400):
            out = n.question(q, "es", "x", n.Report(), f"s{i}")
            self.assertEqual(out["o"][out["a"]], "对")
            self.assertEqual(out["why"][out["a"]], "因为对")
            for o, w in zip(out["o"], out["why"]):
                self.assertEqual("因为" + o, w)
            at.append(out["a"])
        for k in range(4):
            self.assertGreater(at.count(k), 60)

    def test_same_seed_same_order(self):
        q = {"t": "c", "q": "?", "o": list("abcd"), "a": 2}
        self.assertEqual(self.q(q), self.q(q))

    def test_options_named_by_position_stay(self):
        out = self.q({"t": "c", "q": "?", "o": ["x", "y"], "a": 0, "why": ["", "选项 A 才对"]})
        self.assertEqual((out["o"], out["a"]), (["x", "y"], 0))

    def test_all_of_the_above_stays_last(self):
        for i in range(20):
            out = n.question({"t": "c", "q": "?", "o": ["x", "y", "以上都对"], "a": 2}, "es", "x", n.Report(), str(i))
            self.assertEqual((out["o"][2], out["a"]), ("以上都对", 2))

    def test_answers_under_any_name(self):
        for k in ("a", "ans", "acc", "accept", "alt"):
            self.assertEqual(self.q({"t": "f", "q": "Yo ___.", k: ["voy"]})["a"], ["voy"])
        self.assertEqual(self.q({"t": "f", "q": "Yo ___.", "a": "voy", "acc": ["voy", "me voy"]})["a"], ["voy", "me voy"])

    def test_blanks_only_when_every_answer_splits(self):
        self.assertEqual(self.q({"t": "f", "q": "___ y ___", "a": ["uno / dos"]})["blanks"], 2)
        self.assertNotIn("blanks", self.q({"t": "f", "q": "___ y ___", "a": ["uno y dos"]}))

    def test_a_mistake_pattern_that_hits_the_right_answer_is_dropped(self):
        out = self.q({"t": "tr", "q": "我走了", "a": ["Me voy."], "errs": [{"re": "voy", "hint": "x"}, {"re": "vamos", "hint": "是我不是我们"}]})
        self.assertEqual([e["hint"] for e in out["errs"]], ["是我不是我们"])

    def test_order_pieces_are_mixed(self):
        out = self.q({"t": "o", "q": "排", "p": ["Me", "voy", "a", "casa"], "a": "Me voy a casa."})
        self.assertNotEqual(out["p"], ["Me", "voy", "a", "casa"])
        self.assertEqual(sorted(out["p"]), ["Me", "a", "casa", "voy"])

    def test_broken_questions_are_reported(self):
        for q in ({"t": "c", "q": "?", "o": ["a", "b"], "a": 5}, {"t": "c", "q": "?", "o": ["a", "a"], "a": 0}, {"t": "f", "q": "_"}, {"t": "o", "q": "", "p": ["x"], "a": "y z"}):
            self.assertIsNone(self.q(q))
            self.assertEqual(len(self.rep.bad), 1)


class LexiconTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.lex = Lexicon(Path(__file__).resolve().parent.parent)

    def test_forms_point_to_their_verb(self):
        self.assertIn("tener", self.lex.forms["tuvieron"])
        self.assertIn("ir", self.lex.forms["fue"])

    def test_no_stray_line_ends(self):
        for w in random.Random(1).sample(sorted(self.lex.dicts["en"]), 5000):
            self.assertFalse(any("\\r" in g or "\r" in g for _, g in self.lex.dicts["en"][w][1]), w)


if __name__ == "__main__":
    unittest.main()
