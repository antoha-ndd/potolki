from pathlib import Path
import json
import re

html = Path(r'C:\Users\akoro\Downloads\apriori-color-map.html').read_text(encoding='utf-8')
match = re.search(r'const data = (\{.*?\});\s*const \{groups, statuses, checks\}', html, re.S)
if not match:
    raise SystemExit('Карта цветов не найдена')
data = json.loads(match.group(1))
sections = [
    '### 3.1. Цвет\n\n',
    'Палитра соответствует переданной карте цветов «Априори». Значения приведены для светлой и тёмной тем; цветовые токены приложения находятся в `ui/theme/Color.kt`, цвета статусов — в `ui/theme/Status.kt`.\n\n',
]
for title, rows in data['groups']:
    sections.append(f'**{title}**\n\n| Токен | Назначение | Светлая | Тёмная |\n|---|---|---|---|\n')
    for token, label, light, dark in rows:
        sections.append(f'| `{token}` | {label} | `#{light}` | `#{dark}` |\n')
    sections.append('\n')
sections.append('**Статусы заказов**\n\n| Статус | Светлая: текст | Светлая: фон | Тёмная: текст | Тёмная: фон |\n|---|---|---|---|---|\n')
for name, light, light_bg, dark, dark_bg in data['statuses']:
    sections.append(f'| {name} | `#{light}` | `#{light_bg}` | `#{dark}` | `#{dark_bg}` |\n')
sections.append('\nВ настройках на вкладке «Внешний вид» можно выбрать светлую, тёмную или системную тему. Выбор сохраняется на устройстве; по умолчанию приложение следует системной настройке.\n\n')
path = Path('docs/design/ui-redesign-spec.md')
doc = path.read_text(encoding='utf-8')
start = doc.index('### 3.1. Цвет')
end = doc.index('### 3.2. Типографика', start)
path.write_text(doc[:start] + ''.join(sections) + doc[end:], encoding='utf-8', newline='')
