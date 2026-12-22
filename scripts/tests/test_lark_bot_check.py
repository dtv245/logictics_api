import contextlib
import importlib.util
import io
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

path = Path(__file__).resolve().parents[1] / "lark_bot_check.py"
spec = importlib.util.spec_from_file_location("lark_bot_check", path)
tool = importlib.util.module_from_spec(spec)
spec.loader.exec_module(tool)

SECRET = "fixture-credential"


class LarkBotCheckTest(unittest.TestCase):
    def run_tool(self, replies, *arguments, group="oc_dispatch"):
        with tempfile.TemporaryDirectory() as directory:
            env = Path(directory) / "env"
            env.write_text(f"LARK_APP_ID=fixture-app\nLARK_APP_SECRET={SECRET}\nLARK_BOT_GROUP_CHAT_ID={group}\n")
            output = io.StringIO()
            with patch.dict("os.environ", {}, clear=True), patch.object(tool, "call", side_effect=replies) as call, \
                    patch("sys.argv", ["check", "--env", str(env), *arguments]), contextlib.redirect_stdout(output):
                result = tool.main()
        self.assertNotIn(SECRET, output.getvalue())
        return result, output.getvalue(), call

    def test_lists_every_page_and_sends_nothing_by_default(self):
        result, output, call = self.run_tool([
            {"tenant_access_token": "t"},
            {"data": {"items": [{"chat_id": "oc_a", "name": "A"}], "has_more": True, "page_token": "n"}},
            {"data": {"items": [{"chat_id": "oc_dispatch", "name": "Điều phối"}], "has_more": False}}])
        self.assertEqual(0, result)
        self.assertIn("oc_dispatch  Điều phối", output)
        self.assertEqual(3, call.call_count)

    def test_reports_a_group_without_the_bot_before_sending(self):
        result, output, call = self.run_tool(
            [{"tenant_access_token": "t"}, {"data": {"items": [], "has_more": False}}], "--send")
        self.assertEqual(1, result)
        self.assertIn("not in this group", output)
        self.assertEqual(2, call.call_count)

    def test_explains_a_missing_bot_feature(self):
        result, output, _ = self.run_tool([{"tenant_access_token": "t"}, tool.LarkError(232025, 400)])
        self.assertEqual(1, result)
        self.assertIn("bot feature", output)

    def test_refuses_to_send_credentials_without_tls(self):
        self.assertRaises(SystemExit, tool.base_url, {"LARK_BASE_URL": "http://open.larksuite.com"})


if __name__ == "__main__":
    unittest.main()
