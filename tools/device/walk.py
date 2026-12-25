"""Taps through MewWallet by visible text and saves screenshots. Exits 1 when a step cannot be found."""
import re, subprocess, sys, time, xml.etree.ElementTree as ET
bad = []; n = 0
def adb(*a, **k): return subprocess.run(['adb', *a], capture_output=True, timeout=90, **k).stdout
def nodes():
    for _ in range(4):
        adb('shell', 'uiautomator', 'dump', '/sdcard/u.xml'); x = adb('exec-out', 'cat', '/sdcard/u.xml').decode('utf8', 'ignore')
        try: return [(e.get('text') or '', e.get('content-desc') or '', tuple(map(int, re.findall(r'\d+', e.get('bounds'))))) for e in ET.fromstring(x).iter('node')]
        except Exception: time.sleep(1)
    return []
def find(s, exact=False):
    for t, d, b in nodes():
        if (s == t or s == d) if exact else (s in t or s in d): return b
def tap(s, wait=12, exact=False, scroll=False):
    end = time.time() + wait
    while time.time() < end:
        b = find(s, exact)
        if b: adb('shell', 'input', 'tap', str((b[0]+b[2])//2), str((b[1]+b[3])//2)); time.sleep(1.2); return True
        if scroll: adb('shell', 'input', 'swipe', '500', '1500', '500', '800', '300')
        time.sleep(.6)
    print('NOT FOUND:', s, '| on screen:', [t or d for t, d, _ in nodes() if t or d][:30]); bad.append(s); return False
def see(s, wait=15):
    end = time.time() + wait
    while time.time() < end:
        if find(s): return True
        time.sleep(.6)
    print('NOT SEEN:', s, '| on screen:', [t or d for t, d, _ in nodes() if t or d][:30]); bad.append('see ' + s); return False
def shot(name):
    global n; n += 1; time.sleep(.8); open(f'shots/{n:02d}-{name}.png', 'wb').write(adb('exec-out', 'screencap', '-p'))
def back(): adb('shell', 'input', 'keyevent', '4'); time.sleep(1)
def start(*a): adb('shell', 'am', 'start', '-W', '-n', 'com.mewwallet.app/.MainActivity', *a)

def version(): return re.findall(r'versionCode=(\d+)', adb('shell', 'dumpsys', 'package', 'com.mewwallet.app').decode())[:1]
print('INSTALLED', version())
start(); see('ข้าม'); shot('onboarding')
for _ in range(4): tap('ถัดไป')
shot('setup'); tap('เริ่มใช้งาน')
if see('มีเวอร์ชันใหม่', 30): shot('update-offer'); tap('ไว้ก่อน', exact=True)
see('ยอดเงินรวมที่แอปคำนวณ'); shot('home-empty')
def add(kind, digits):
    tap(kind, exact=True); see('บันทึก')
    for d in digits: tap(d, exact=True)
    shot('add-' + digits); tap('บันทึก', exact=True); time.sleep(3); see('ยอดเงินรวมที่แอปคำนวณ')
add('รายรับ', '20000'); add('รายจ่าย', '1250'); shot('home')
for r, seen in (('รายการ', 'ค้นหาร้าน'), ('รายงาน', 'รายรับรวม'), ('ตั้งค่า', 'หมวดหมู่')): tap(r, exact=True); see(seen); shot(r)
for r, seen in (('บัญชี', 'สินทรัพย์'), ('งบประมาณ', 'เพิ่มงบ'), ("Mew's Dream", 'สร้างเป้าหมาย'), ('รายจ่ายประจำ', 'เพิ่มรายจ่ายประจำ'), ('ระบบอัตโนมัติ', 'สิทธิ์อ่านการแจ้งเตือน')): tap(r, exact=True, scroll=True); see(seen); shot(r.replace("'", '')); back()
tap('ระบบอัตโนมัติ', exact=True, scroll=True); tap('เลือกแอป', exact=True); see('ไม่พบแอปธนาคาร'); shot('bank-list')
if find('Chrome') or find('Calendar'): bad.append('non-bank app listed')
tap('ไม่เจอแอปธนาคาร'); time.sleep(1); shot('other-apps'); back(); back()
tap("Mew's Dream", exact=True, scroll=True); tap('🎲 ออมสุ่มทุกวัน', exact=True, scroll=True); tap('อยากเก็บให้ได้เท่าไหร่'); adb('shell', 'input', 'text', '15000'); time.sleep(1); see('เฉลี่ยวันละ'); shot('daily-new'); back() if find('q', True) else None
if not find('เริ่มออมกัน'): back()
tap('เริ่มออมกัน', scroll=True); see('วันนี้จะได้เท่าไหร่'); tap('สุ่มยอดวันนี้'); see('ออมแล้ว ♡'); shot('daily-drawn')
drawn = [t for t, _, _ in nodes() if re.fullmatch(r'฿\d+', t)]; print('DREW', drawn)
if not drawn or not 20 <= int(drawn[0][1:]) <= 62: bad.append('draw range')
tap('ออมแล้ว ♡', exact=True); see('วันนี้ออมแล้ว'); see('เหลืออีก 364 วัน'); tap('ดูปฏิทินการออม', scroll=True); time.sleep(1); shot('daily-saved'); back()
tap('เกี่ยวกับ MewWallet', scroll=True, wait=25); see('ถึงมิว'); shot('about'); back()
# share a slip from another app
adb('push', 'tools/device/slip-invented.png', '/sdcard/Pictures/slip.png')
adb('shell', 'am', 'broadcast', '-a', 'android.intent.action.MEDIA_SCANNER_SCAN_FILE', '-d', 'file:///sdcard/Pictures/slip.png'); time.sleep(4)
q = adb('shell', 'content', 'query', '--uri', 'content://media/external/images/media', '--projection', '_id:_display_name').decode()
m = re.search(r'_id=(\d+), _display_name=slip\.png', q)
if not m: print('no media row', q); bad.append('media')
else:
    start('-a', 'android.intent.action.SEND', '-d', f'content://media/external/images/media/{m.group(1)}', '-t', 'image/png', '--eu', 'android.intent.extra.STREAM', f'content://media/external/images/media/{m.group(1)}', '--grant-read-uri-permission')
    see('ตรวจสลิป', 90); shot('slip'); print('SLIP:', [t for t, _, _ in nodes() if t])
    tap('− รายจ่าย', scroll=True); shot('slip-form'); tap('เงินสด', scroll=True); shot('slip-category'); tap('บันทึก', exact=True); see('บันทึกแล้ว 1 รายการ'); shot('slip-saved')
adb('shell', 'am', 'force-stop', 'com.mewwallet.app'); start(); see('มีเวอร์ชันใหม่', 40); tap('ดูอัปเดต', exact=True); see('อัปเดตเลย'); shot('update-page'); tap('อัปเดตเลย', exact=True)
if find('ไปเปิดสิทธิ์'): shot('update-permission'); adb('shell', 'appops', 'set', 'com.mewwallet.app', 'REQUEST_INSTALL_PACKAGES', 'allow'); tap('ยกเลิก', exact=True); time.sleep(1); tap('อัปเดตเลย', exact=True)
end = time.time() + 150
while time.time() < end and version() != ['99']:
    for w in ('Update', 'UPDATE', 'Install', 'INSTALL', 'อัปเดต'):
        ns = [(t, b) for t, _, b in nodes() if t == w]
        if ns and not find('อัปเดตแอป'): shot('system-question'); b = ns[-1][1]; adb('shell', 'input', 'tap', str((b[0]+b[2])//2), str((b[1]+b[3])//2)); break
    time.sleep(2)
print('AFTER UPDATE', version(), [t for t, _, _ in nodes() if t][:14]); shot('update-end')
if version() != ['99']: bad.append('in-app update')
adb('shell', 'cmd', 'uimode', 'night', 'yes'); adb('shell', 'am', 'force-stop', 'com.mewwallet.app'); start(); see('ยอดเงินรวมที่แอปคำนวณ', 25); shot('after-update-dark')
if not find('฿17,499.50'): print('WRONG TOTAL'); bad.append('total')
tap('รายการ', exact=True); see('ค่าข้าว'); shot('list-dark'); tap('รายงาน', exact=True); shot('reports-dark'); tap('ตั้งค่า', exact=True); shot('settings-dark')
print('AFTER RESTART:', [t for t, _, _ in nodes() if t][:12])
print('PROBLEMS:', bad); sys.exit(1 if bad else 0)
