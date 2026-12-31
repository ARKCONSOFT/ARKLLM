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
nav = chat.split('private fun showNavigation', 1)[1].split('private fun historyGroup', 1)[0]
assert 'MenuNav(initial)' in nav
assert 'dialog.navigateBack()' in nav
assert nav.index('dialog.showSecure()') < nav.index('PRIORITY_OVERLAY')
assert 'PRIORITY_OVERLAY' in nav
assert 'unregisterOnBackInvokedCallback' in nav
assert 'PRIORITY_DEFAULT' not in nav
ark = (root/'java/dev/arkcon/llm/Ark.kt').read_text()
assert 'if(!isolated && Memory.payload(q)==null)' in ark
assert 'if(!isolated && !resume)' in ark
assert 'if(resume && !isolated &&' in ark
assert 'val notes=if(isolated) Notes() else Memory.read(prefs)' in ark
assert 'val lessons=if(!isolated) Learning.read(this@Ark) else emptyList()' in ark
assert 'if(stopped) {c.cancelProcess();throw CancellationException()}' in ark
assert 'outcome=if(stopped) "Stopped"' in ark
assert 'fun finish(' not in chat
assert 'finishAffinity' not in chat
assert 'catch(e:Throwable)' in chat.split('private fun authenticate',1)[1]
assert 'override fun onPostResume()' in chat
vault=(root/'java/dev/arkcon/llm/Vault.kt').read_text()
assert 'cleanupFailureBlocksOpen()' in vault
assert 'readLegacyFallback()' in vault
assert 'mayCreateHistoryKey' in vault
assert 'throw IllegalStateException("Encrypted history retained; secure cleanup pending.' not in vault
styles={style.attrib['name'] for style in ET.parse(root/'res/values/styles.xml').getroot().findall('style')}
assert {'ArkTheme','ArkLightTheme','ArkDialog','ArkLightDialog'} <= styles
assert (root/'res/drawable/dialog_panel_light.xml').is_file()
print('Startup source guards passed (safe default, optional theme, private window, post-attachment appearance, restored drawer, nested menu back, isolated requests, stop cancellation)')
