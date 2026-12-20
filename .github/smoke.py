"""Use only disposable localhost pages in the emulator, never a real ledger."""
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
import re
from subprocess import CalledProcessError, TimeoutExpired
from subprocess import check_output
from tempfile import TemporaryDirectory
from threading import Thread
import time
from xml.etree import ElementTree as ET

PACKAGE = 'io.github.jjjjcg.ezbookkeeping'


def adb(*args):
    return check_output(['adb', *map(str, args)], timeout=20)


def screenshot(name):
    Path('screenshots/' + name + '.png').write_bytes(adb('exec-out', 'screencap', '-p'))


def find(value, attr='text'):
    until = time.monotonic() + 32
    while time.monotonic() < until:
        try:
            adb('shell', 'uiautomator', 'dump', '/sdcard/tree.xml')
            ui = ET.fromstring(adb('exec-out', 'cat', '/sdcard/tree.xml'))
            for node in ui.iter('node'):
                if value in node.get(attr, ''):
                    return node
        except (ET.ParseError, CalledProcessError, TimeoutExpired):
            pass
        time.sleep(.5)
    screenshot('error')
    print(adb('exec-out', 'cat', '/sdcard/tree.xml').decode()[:4800])
    raise AssertionError('Missing: ' + value)


def tap(value, attr='text'):
    x, y, x2, y2 = map(int, re.findall(r'\d+', find(value, attr).get('bounds')))
    adb('shell', 'input', 'tap', (x+x2)//2, (y+y2)//2)


def field(n, text):
    tap('android.widget.EditText', 'class') if n == 0 else tap(n)
    adb('shell', 'input', 'text', text)
    time.sleep(.6)
    if 'mInputShown=true' in adb('shell', 'dumpsys', 'input_method').decode():
        adb('shell', 'input', 'keyevent', 4)


def launch():
    adb('shell', 'am', 'start', '-W', '-n', PACKAGE+'/.MainActivity')


with TemporaryDirectory() as d:
    for port, page in [(8765,'EXTERNAL_OK'), (8766,'LOCAL_OK')]:
        folder = Path(d, str(port))
        folder.mkdir()
        (folder/'index.html').write_text('<meta name="viewport" content="width=device-width"><h1>'+page+'</h1>')
        server = ThreadingHTTPServer(('127.0.0.1', port), partial(SimpleHTTPRequestHandler, directory=folder))
        Thread(target=server.serve_forever,daemon=True).start()
        adb('reverse', 'tcp:'+str(port), 'tcp:'+str(port))
    launch()
    find('android.widget.EditText', 'class')
    screenshot('settings')
    field(0, 'http://127.0.0.1:8765')
    tap('保存并打开账本')
    tap('继续保存')
    find('EXTERNAL_OK')
    screenshot('public')
    adb('shell','am','force-stop',PACKAGE)
    launch()
    find('EXTERNAL_OK')
    print('PASS: startup, external address and persistence')
    # Exercise both URLs using the emulator's own default Wi-Fi, not a mocked SSID.
    adb('shell', 'pm', 'grant', PACKAGE, 'android.permission.ACCESS_COARSE_LOCATION')
    adb('shell', 'pm', 'grant', PACKAGE, 'android.permission.ACCESS_FINE_LOCATION')
    adb('shell', 'cmd', 'location', 'set-location-enabled', 'true')
    adb('shell', 'svc', 'wifi', 'enable')
    print(adb('shell','cmd','wifi','status').decode()[:500])
    adb('shell','svc','data','disable')
    time.sleep(2)
    tap('连接设置')
    tap('修改连接设置')
    tap('指定 Wi-Fi')
    field('https://nas.local:8080', 'http://127.0.0.1:8766')
    adb('shell','input','swipe',500,1650,500,640,320)
    time.sleep(.5)
    tap('使用当前 Wi-Fi')
    screenshot('routing')
    tap('保存并打开账本')
    tap('继续保存')
    find('LOCAL_OK')
    screenshot('local')
    adb('shell','svc','data','enable')
    adb('shell','svc','wifi','disable')
    find('EXTERNAL_OK')
    adb('shell','svc','wifi','enable')
    find('LOCAL_OK')
    print('PASS: SSID match, departure and reconnection')
    adb('shell','am','force-stop',PACKAGE)
    adb('reverse','--remove','tcp:8766')
    launch()
    find('EXTERNAL_OK')
    find('内网不可用')
    screenshot('fallback')
    print('PASS: failed initial LAN request falls back to external')
