import datetime as dt
from pathlib import Path
import re
import sys
import unittest

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts/demo"))

import check_demo_seed as checker  # noqa: E402
import generate_demo_seed as generator  # noqa: E402


class DemoSeedTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.sql = generator.build()

    def test_committed_file_is_what_the_generator_writes(self):
        self.assertTrue(checker.SEED_FILE.read_text(encoding="utf-8") == self.sql,
                        "run: python3 scripts/demo/generate_demo_seed.py src/main/resources/db/demo/seed-demo.sql")

    def test_same_anchor_gives_the_same_file_and_another_anchor_does_not(self):
        self.assertTrue(generator.build() == self.sql)
        self.assertFalse(generator.build(dt.date(2027, 1, 20)) == self.sql)

    def test_dataset_passes_the_file_checks_for_several_anchor_dates(self):
        for anchor in ("2026-10-10", "2026-12-28", "2027-01-20", "2027-03-15", "2027-06-30"):
            with self.subTest(anchor=anchor):
                sql = generator.build(dt.date.fromisoformat(anchor))
                problems, _ = checker.check(sql)
                self.assertEqual([], problems[:5])
                rows = checker.tables(sql)
                self.assertEqual((12, 12, 16), tuple(len(rows[name]) for name in ("customers", "trucks", "driver_profiles")))
                self.assertTrue(250 <= len(rows["loads"]) <= 350, len(rows["loads"]))

    def test_vat_follows_the_invoice_date(self):
        rows = checker.tables(generator.build(dt.date(2027, 1, 20)))
        issued = {invoice["id"]: invoice["created_at"][:10] for invoice in rows["invoices"]}
        rates = {(issued[line["invoice_id"]] >= "2027-01-01", float(line["tax_rate_percent"])) for line in rows["invoice_line_items"]}
        self.assertEqual({(False, 8.0), (True, 10.0)}, rates)

    def test_payments_stay_pending(self):
        self.assertEqual({"PENDING"}, {payment["status"] for payment in checker.tables(self.sql)["payments"]})

    def test_the_checks_notice_mistakes(self):
        arrival = re.search(r"'DELIVERY',.*", self.sql).group()
        mistakes = {
            "mục 8": self.sql.replace("Gọi thủ kho nhận trước 1 tiếng.", "Ghi chú demo.", 1),
            "mục 5": re.sub(r"'(KQHU\d{6})(\d)'", lambda m: f"'{m[1]}{(int(m[2]) + 1) % 10}'", self.sql, count=1),
            "mục 2": self.sql.replace(arrival, arrival.replace("Lô ", "Số ", 1), 1),
        }
        for item, broken in mistakes.items():
            with self.subTest(item=item):
                self.assertNotEqual(self.sql, broken)
                self.assertTrue([problem for problem in checker.check(broken)[0] if problem.startswith(item)])


if __name__ == "__main__":
    unittest.main()
