#!/usr/bin/env python3
"""Fail-closed tests for the isolated DB-V2 reset script's outer guard."""

import os
import subprocess
import unittest
from pathlib import Path


SCRIPT = Path(__file__).with_name("reset-v2-db.sh")


def run_reset(overrides: dict[str, str], *args: str) -> subprocess.CompletedProcess[str]:
    env = {"PATH": os.environ.get("PATH", ""), "HOME": os.environ.get("HOME", "")}
    env.update(overrides)
    return subprocess.run(
        ["bash", str(SCRIPT), *args],
        env=env,
        text=True,
        capture_output=True,
        check=False,
    )


class ResetGuardTests(unittest.TestCase):
    def test_requires_development_or_test_environment(self) -> None:
        result = run_reset({
            "ALLOW_DESTRUCTIVE_DB_RESET": "true",
            "DB_V2_RESET_TARGET": "logisticsx_v2_tenant_a_dev",
        })
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("APP_ENV", result.stderr)

    def test_requires_explicit_destructive_reset_flag(self) -> None:
        result = run_reset({
            "APP_ENV": "development",
            "DB_V2_RESET_TARGET": "logisticsx_v2_tenant_a_dev",
        })
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("ALLOW_DESTRUCTIVE_DB_RESET", result.stderr)

    def test_rejects_production_even_when_reset_flag_is_set(self) -> None:
        result = run_reset({
            "APP_ENV": "production",
            "ALLOW_DESTRUCTIVE_DB_RESET": "true",
            "DB_V2_RESET_TARGET": "logisticsx_v2_tenant_a_dev",
        })
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("APP_ENV", result.stderr)

    def test_rejects_database_outside_fixed_v2_allowlist(self) -> None:
        result = run_reset({
            "APP_ENV": "development",
            "ALLOW_DESTRUCTIVE_DB_RESET": "true",
            "DB_V2_RESET_TARGET": "us_logisticsx",
        })
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("allowlist", result.stderr.lower())

    def test_check_only_verifies_target_without_resetting_it(self) -> None:
        result = run_reset({
            "APP_ENV": "development",
            "ALLOW_DESTRUCTIVE_DB_RESET": "true",
            "DB_V2_RESET_TARGET": "logisticsx_v2_tenant_a_dev",
        }, "--check-only")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("no reset performed", result.stdout.lower())


if __name__ == "__main__":
    unittest.main()
