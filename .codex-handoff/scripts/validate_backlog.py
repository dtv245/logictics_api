#!/usr/bin/env python3
"""Validate LogisticsX task coverage and review gates. Standard library only."""
import json
from pathlib import Path
from collections import Counter
root=Path(__file__).resolve().parents[1]
data=json.loads((root/'TASKS.json').read_text(encoding='utf-8'))
tasks=data.get('tasks',[])
errors=[]
expected={f'TASK-{i:02d}' for i in range(1,30)}
ids=[t.get('id') for t in tasks]
if len(tasks)!=29 or set(ids)!=expected or len(set(ids))!=len(ids): errors.append('Task coverage incorrect: expected TASK-01..TASK-29 exactly once')
lookup={t.get('id'):t for t in tasks}
statuses={'TODO','IN_PROGRESS','BLOCKED','READY_FOR_REVIEW','DONE'}
if sum(t.get('status')=='IN_PROGRESS' for t in tasks)>1: errors.append('Only one task may be IN_PROGRESS')
for t in tasks:
    tid=t.get('id','?'); status=t.get('status')
    if status not in statuses: errors.append(f'{tid}: invalid status {status}')
    if status=='IN_PROGRESS' and t.get('execution_approved') is not True: errors.append(f'{tid}: IN_PROGRESS without explicit execution_approved=true')
    if not (root/'tasks'/f'{tid}.md').is_file(): errors.append(f'{tid}: missing task spec')
    deps=t.get('dependencies',[])
    if not isinstance(deps,list): errors.append(f'{tid}: dependencies must be list'); continue
    for dep in deps:
        if dep not in lookup: errors.append(f'{tid}: unknown dependency {dep}')
        if dep==tid: errors.append(f'{tid}: self dependency')
        if dep in lookup and int(dep.split('-')[1])>=int(tid.split('-')[1]): errors.append(f'{tid}: non-forward dependency {dep}')
    if status in {'IN_PROGRESS','READY_FOR_REVIEW','DONE'}:
        for dep in deps:
            if dep in lookup and not (lookup[dep].get('status')=='DONE' and lookup[dep].get('approved') is True):
                errors.append(f'{tid}: dependency {dep} not DONE & approved')
    ev=root/str(t.get('evidence',''))
    if status in {'READY_FOR_REVIEW','DONE'}:
        if not ev.is_file(): errors.append(f'{tid}: missing evidence')
        else:
            evidence=ev.read_text(encoding='utf-8')
            if 'NOT_STARTED' in evidence or 'Chưa chạy' in evidence or 'Chưa làm' in evidence or len(evidence)<250: errors.append(f'{tid}: incomplete evidence')
    if status=='DONE' and t.get('approved') is not True: errors.append(f'{tid}: DONE without reviewer approval')
    if status!='DONE' and t.get('approved') is True: errors.append(f'{tid}: final approval can only be true when DONE')
print('Backlog:', ', '.join(f'{k}={v}' for k,v in sorted(Counter(t.get('status','?') for t in tasks).items())))
if errors:
    print(f'FAILED: {len(errors)} issue(s)')
    for e in errors: print(' -',e)
    raise SystemExit(1)
print('PASS: complete task coverage and review gates')
