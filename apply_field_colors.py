from pathlib import Path
import re

root = Path('apps/android/app/src/main/java/ru/potolki/draw/ui')
for path in root.glob('*.kt'):
    source = path.read_text(encoding='utf-8')
    positions = []
    for match in re.finditer(r'(?<![A-Za-z0-9_])Button\s*\(', source):
        depth = 1
        i = match.end()
        state = None
        while i < len(source) and depth:
            char = source[i]
            nxt = source[i:i + 2]
            if state == 'line':
                if char == '\n': state = None
            elif state == 'block':
                if nxt == '*/': state = None; i += 1
            elif state in ('"', "'"):
                if char == '\\': i += 1
                elif char == state: state = None
            elif nxt == '//': state = 'line'; i += 1
            elif nxt == '/*': state = 'block'; i += 1
            elif char in ('"', "'"): state = char
            elif char == '(': depth += 1
            elif char == ')': depth -= 1
            i += 1
        if depth:
            raise RuntimeError(f'Unterminated call: {path}:{match.start()}')
        close = i - 1
        if re.search(r'\bcolors\s*=', source[match.end():close]):
            continue
        j = close
        while j > match.end() and source[j - 1].isspace(): j -= 1
        positions.append((j, ' colors = aprioriButtonColors(),' if source[j - 1] == ',' else ', colors = aprioriButtonColors()'))
    if positions:
        for pos, insertion in reversed(positions):
            source = source[:pos] + insertion + source[pos:]
        path.write_text(source, encoding='utf-8', newline='')
        print(f'{path.name}: {len(positions)}')
