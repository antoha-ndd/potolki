from pathlib import Path
import json
import re

html = Path(r'C:\Users\akoro\Downloads\apriori-color-map.html').read_text(encoding='utf-8')
data = json.loads(re.search(r'const data = (\{.*?\});\s*const \{groups, statuses, checks\}', html, re.S).group(1))
source = Path('apps/android/app/src/main/java/ru/potolki/draw/ui/theme/Color.kt').read_text(encoding='utf-8')
palette = {}
for mode in ('Light', 'Dark'):
    block = re.search(r'val ' + mode + r' = Tokens\((.*?)\n    \)', source, re.S).group(1)
    palette[mode] = dict(re.findall(r'(\w+)\s*=\s*0xFF([0-9A-Fa-f]{6})', block))
aliases = {'areaFill': 'canvasAreaFill', 'focusHalo': 'canvasFocus'}
errors = []
count = 0
for _, rows in data['groups']:
    for token, _, light, dark in rows:
        target = aliases.get(token, token)
        for mode, expected in [('Light', light), ('Dark', dark)]:
            actual = palette[mode].get(target)
            if actual != expected:
                errors.append(f'{mode}.{target}: {actual} != {expected}')
            count += 1
status = Path('apps/android/app/src/main/java/ru/potolki/draw/ui/theme/Status.kt').read_text(encoding='utf-8')
for name, lt, lb, dt, db in data['statuses']:
    entries = re.findall(r'"' + re.escape(name) + r'"\s+to\s+\(0xFF([0-9A-Fa-f]{6})\s+to\s+0xFF([0-9A-Fa-f]{6})\)', status)
    if entries != [(lt, lb), (dt, db)]:
        errors.append(f'{name}: {entries}')
    count += 4
if errors:
    raise SystemExit('\n'.join(errors))
print(f'Сверено значений: {count}; все совпадают с картой цветов.')
