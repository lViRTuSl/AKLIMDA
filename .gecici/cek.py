import subprocess,re,time,os
P='com.virtus.remens'; os.makedirs('cekim',exist_ok=True)
def sh(c,**k): return subprocess.run('adb shell '+c if not c.startswith('adb') else c,shell=True,capture_output=True,text=True,**k).stdout
def shot(n): subprocess.run(f'adb exec-out screencap -p > cekim/{n}.png',shell=True)
def dump():
    for _ in range(3):
        sh("uiautomator dump /sdcard/u.xml"); x=sh('cat /sdcard/u.xml')
        if 'text="Wait"' in x:
            m=re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x); sh(f'input tap {m[1]} {int(m[2])+20}'); time.sleep(1); continue
        if '<hierarchy' in x: return x
        time.sleep(1)
    return ''
def tap(text,last=False):
    m=re.findall(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%re.escape(text),dump())
    if not m: print('YOK',text); return False
    a,b,c,d=map(int,m[-1 if last else 0]); sh(f'input tap {(a+c)//2} {(b+d)//2}'); time.sleep(1.2); return True
def down(y1=1900,y2=900): sh(f'input swipe 540 {y1} 540 {y2} 900'); time.sleep(1)
def seed(**k):
    sh('am start -W -f 0x10008000 -n %s/.SeedActivity %s'%(P,' '.join(('--ei' if isinstance(v,int) else '--es')+f' {a} {v}' for a,v in k.items()))); time.sleep(5)
print(sh('adb root')); time.sleep(4); sh('adb wait-for-device')
sh('setprop persist.sys.timezone Europe/Istanbul'); sh('settings put global auto_time 0'); sh('settings put system screen_off_timeout 1800000')
sh('settings put global hide_error_dialogs 1'); sh('am force-stop com.google.android.apps.nexuslauncher'); time.sleep(20)
print(sh('adb install -r app/build/outputs/apk/debug/app-debug.apk'))
seed(g='male')
for g in ['POST_NOTIFICATIONS','ACCESS_FINE_LOCATION','ACCESS_COARSE_LOCATION']: sh(f'pm grant {P} android.permission.{g}')
sh(f'dumpsys deviceidle whitelist +{P}'); sh(f'appops set {P} SCHEDULE_EXACT_ALARM allow')
seed(g='male',tab=5)
def cal(): return 'ServiceRecord' in sh(f'dumpsys activity services {P}/.prayer.PrayerAlarmService')
import calendar
def saat(h,m,sn): sh('date @%d'%(calendar.timegm((2027,1,2,h,m,sn))-10800)); time.sleep(1); print('saat:',sh('date').strip())
def kur(): print([l.strip() for k,l in enumerate(L) if k and 'remens.ALARM.3001' in L[k-1]][:2]) if (L:=sh('dumpsys alarm').splitlines()) else None
saat(6,5,30); time.sleep(3); kur(); time.sleep(105); print('06:07 imsakta çaldı mı:',cal(),sh('date').strip())
saat(6,37,10); time.sleep(3); kur(); time.sleep(97); print('06:38 çaldı mı:',cal(),sh('date').strip()); time.sleep(20); print('06:39 ezan saatinde çaldı mı:',cal(),sh('date').strip()); shot('51-alarm')
sh('cmd statusbar expand-notifications'); time.sleep(2); shot('52-bildirim'); sh('cmd statusbar collapse')
sh('input keyevent 224'); sh(f'pm clear {P}'); sh(f'am start -W -n {P}/.ui.MainActivity'); time.sleep(5); tap('Woman'); time.sleep(1); tap('Period / cycle tracking'); shot('60-kurulum')
print(sh('logcat -d -s AndroidRuntime:E')[-3000:])
