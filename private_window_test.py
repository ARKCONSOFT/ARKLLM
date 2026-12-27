"""Source guard for app-owned private window presentation."""
from pathlib import Path
import re
src = Path(__file__).parent / 'app/src/main/java/dev/arkcon/llm'
chat = (src/'Chat.kt').read_text()
helper = (src/'PrivateWindows.kt').read_text()
assert 'window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)' in chat
assert 'if(gate.enabled) window.addFlags' not in chat
assert 'clearFlags(WindowManager.LayoutParams.FLAG_SECURE)' not in chat
assert helper.index('addFlags(WindowManager.LayoutParams.FLAG_SECURE)') < helper.index('    show()')
assert 'create().showSecure()' in helper
for file in src.glob('*.kt'):
    contents=file.read_text()
    assert not re.search(r'\bSpinner\s*\(', contents), file
    for line in contents.splitlines():
        if file.name=='PrivateWindows.kt' or 'Toast.' in line or 'Toast.makeText' in line:
            continue
        if re.search(r'\.show\(\)', line):
            remainder=line.replace('pdf.show()','').replace('voices.show()','')
            assert '.show()' not in remainder, (file,line)
print('Private window source guard passed (all app dialog show paths use FLAG_SECURE)')
