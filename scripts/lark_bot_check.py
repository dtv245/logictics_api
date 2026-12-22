#!/usr/bin/env python3
"""Check the Lark bot configuration: credentials, bot feature, and the groups the bot is in.

Read-only unless --send is given, which posts one test message to the configured group.
Secrets are read from the environment or --env and are never printed.
"""
import argparse
import json
import os
from pathlib import Path
import sys
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode, urlsplit
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[1]
HINTS = {
    10014: "LARK_APP_SECRET is wrong",
    10003: "LARK_APP_ID is wrong",
    99991672: "the app lacks a permission: add im:message:send_as_bot and im:chat:readonly, then publish a new version",
    230002: "the bot is not in this group: add it in the group settings",
    230006: "turn on the bot feature of the app, then publish a new version",
    230027: "the app lacks a permission: add im:message:send_as_bot, then publish a new version",
    232025: "turn on the bot feature of the app, then publish a new version",
    232034: "the app is not published or not available in this Lark organisation",
}


class LarkError(Exception):
    def __init__(self, code, status=None):
        self.code = code
        hint = HINTS.get(code, "see the Lark error code list")
        super().__init__(f"Lark refused the request: code={code} http={status}: {hint}")


def environment(path):
    values = {}
    if path.exists():
        for line in path.read_text().splitlines():
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                key, value = line.split("=", 1)
                values[key.strip()] = value.strip().strip("\"'")
    values.update({key: value for key, value in os.environ.items() if key.startswith("LARK_")})
    return values


def base_url(config):
    url = (config.get("LARK_BASE_URL") or "https://open.larksuite.com").rstrip("/")
    if urlsplit(url).scheme != "https":
        raise SystemExit("LARK_BASE_URL must use https")
    return url


def call(url, body=None, token=None):
    headers = {"Content-Type": "application/json; charset=utf-8"}
    if token:
        headers["Authorization"] = "Bearer " + token
    data = None if body is None else json.dumps(body).encode()
    status = None
    try:
        with urlopen(Request(url, data=data, headers=headers), timeout=20) as response:
            status, raw = response.status, response.read()
    except HTTPError as error:
        status, raw = error.code, error.read()
    except URLError as error:
        raise SystemExit(f"Cannot reach Lark: {type(error.reason).__name__}")
    try:
        result = json.loads(raw)
    except ValueError:
        raise LarkError("not-json", status)
    if result.get("code") != 0:
        raise LarkError(result.get("code"), status)
    return result


def groups(base, token):
    found, page = [], ""
    while True:
        query = {"page_size": 100, **({"page_token": page} if page else {})}
        data = call(f"{base}/open-apis/im/v1/chats?{urlencode(query)}", token=token).get("data") or {}
        found += data.get("items") or []
        page = data.get("page_token") or ""
        if not data.get("has_more") or not page:
            return found


def test_card():
    return {
        "schema": "2.0",
        "header": {"title": {"tag": "plain_text", "content": "LogisticsX: tin thử"}, "template": "blue"},
        "body": {"elements": [{"tag": "div", "text": {
            "tag": "plain_text", "content": "Bot đã gửi được tin vào nhóm này."}}]},
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--env", type=Path, default=ROOT / ".env", help="env file, default: .env of this repository")
    parser.add_argument("--send", action="store_true", help="post one test message to LARK_BOT_GROUP_CHAT_ID")
    args = parser.parse_args()
    config = environment(args.env)
    for key in ("LARK_APP_ID", "LARK_APP_SECRET"):
        if not config.get(key):
            raise SystemExit(f"{key} is not set")
    base = base_url(config)
    try:
        token = call(base + "/open-apis/auth/v3/tenant_access_token/internal",
                     {"app_id": config["LARK_APP_ID"], "app_secret": config["LARK_APP_SECRET"]})["tenant_access_token"]
        print("Credentials: OK")
        chats = groups(base, token)
        print(f"Groups the bot is in: {len(chats)}")
        for chat in chats:
            print(f"  {chat.get('chat_id')}  {chat.get('name') or '(no name)'}")
        target = config.get("LARK_BOT_GROUP_CHAT_ID", "")
        if target and target not in {chat.get("chat_id") for chat in chats}:
            print("LARK_BOT_GROUP_CHAT_ID: the bot is not in this group")
            return 1
        if args.send:
            if not target:
                raise SystemExit("LARK_BOT_GROUP_CHAT_ID is not set")
            call(base + "/open-apis/im/v1/messages?receive_id_type=chat_id",
                 {"receive_id": target, "msg_type": "interactive", "content": json.dumps(test_card())}, token)
            print("Test message: sent")
        return 0
    except LarkError as error:
        print(error)
        return 1


if __name__ == "__main__":
    sys.exit(main())
