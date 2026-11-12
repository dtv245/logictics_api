import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
from scripts.sanitize_diagnostics import collect, sanitize_text  # noqa: E402


class SanitizeDiagnosticsTest(unittest.TestCase):
    def test_sanitize_text_redacts_credentials_tokens_and_pii(self):
        raw = (
            "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJhIn0.signaturepart\n"
            "POSTGRES_PASSWORD=supersecret\n"
            "LARK_APP_SECRET=cli_secret_value\n"
            "jdbc:postgresql://db.internal:5432/logistics?user=admin&password=secret\n"
            "driver email driver@example.test\n"
        )

        clean = sanitize_text(raw)

        self.assertNotIn("supersecret", clean)
        self.assertNotIn("db.internal", clean)
        self.assertNotIn("driver@example.test", clean)
        self.assertNotIn("eyJhbGciOiJIUzI1NiJ9", clean)
        self.assertNotIn("cli_secret_value", clean)
        self.assertIn("<redacted>", clean)
        self.assertIn("<email>", clean)

    def test_collect_only_copies_allowed_text_files(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            source = root / "input"
            source.mkdir()
            (source / "maven.log").write_text("jdbc:postgresql://secret-host/db", encoding="utf-8")
            (source / "report.xml").write_text("<testsuite/>", encoding="utf-8")
            (source / "artifact.class").write_bytes(b"\xca\xfe\xba\xbe")

            written = collect([str(source)], root / "output")

            self.assertEqual(
                sorted(path.name for path in written),
                ["maven.log", "report.xml"],
            )
            self.assertNotIn("secret-host", (root / "output" / "maven.log").read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
