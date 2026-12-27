"""Static startup regressions; this is not an Android device launch test."""
from pathlib import Path
import xml.etree.ElementTree as ET

root = Path(__file__).parent / 'app/src/main'
chat = (root/'java/dev/arkcon/llm/Chat.kt').read_text()
startup = chat.split('override fun onCreate(savedInstanceState:Bundle?) {', 1)[1].split('private fun chooseChat', 1)[0]
assert 'var palette:ArkPalette=ArkPalette.forLight(false)' in chat
assert startup.lstrip().startswith('super.onCreate(savedInstanceState)')
assert startup.index('window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)') < startup.index('val root=column()')
assert startup.index('setTheme(lightStyle)') < startup.index('val root=column()')
assert 'all["lightTheme"] == true' in startup
assert 'if(lightStyle!=0)' in startup
assert 'getDrawable(resources.getIdentifier' not in startup
assert startup.index('setContentView(screen)') < startup.index('uiReady=true') < startup.index('screen.windowInsetsController')
assert 'window.insetsController' not in startup
assert 'if(uiReady) render(' in startup
assert 'catch(e:RuntimeException)' in chat.split('private fun restoreNavigationIfAllowed()', 1)[1].split('private val settingsWork', 1)[0]
styles={style.attrib['name'] for style in ET.parse(root/'res/values/styles.xml').getroot().findall('style')}
assert {'ArkTheme','ArkLightTheme','ArkDialog','ArkLightDialog'} <= styles
assert (root/'res/drawable/dialog_panel_light.xml').is_file()
print('Startup source guards passed (safe default, optional theme, private window, post-attachment appearance, restored drawer)')
