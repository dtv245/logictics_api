#!/usr/bin/env python3
"""Print eligible TODO tasks (does not launch Codex)."""
from pathlib import Path
import json
root=Path(__file__).resolve().parents[1]
tasks=json.loads((root/'TASKS.json').read_text(encoding='utf-8'))['tasks']
index={t['id']:t for t in tasks}
for t in tasks:
    if t['status']!='TODO': continue
    deps=t['dependencies']
    if all(index[d]['status']=='DONE' and index[d]['approved'] is True for d in deps):
        print(t['id'],t['priority'],t['title'])
