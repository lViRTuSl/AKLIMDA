import subprocess,re,time,os,sys,calendar
P='com.virtus.remens'; part=sys.argv[1]; os.makedirs('cekim',exist_ok=True)
def run(c,t=120):
    try: return subprocess.run(c,shell=True,capture_output=True,text=True,timeout=t).stdout
    except subprocess.TimeoutExpired: return 'ZAMAN ASIMI'
def sh(c,t=60): return run("adb shell '%s'"%c.replace("'","'\\''"),t)
def shot(n): run(f'adb exec-out screencap -p > cekim/{part}-{n}.png')
def root():
    run('adb root'); time.sleep(3); run('adb wait-for-device')
def base():
    sh('setprop persist.sys.timezone Europe/Istanbul'); sh('settings put global auto_time 0'); sh('settings put global auto_time_zone 0'); sh('settings put global hide_error_dialogs 1')
def seed(**k):
    sh('am start -W -f 0x10008000 -n %s/.SeedActivity %s'%(P,' '.join(('--ei' if isinstance(v,int) else '--es')+f' {a} {v}' for a,v in k.items()))); time.sleep(5)
def saat(d,h,m,s): sh('date @%d'%(calendar.timegm((2027,1,d,h,m,s))-10800)); time.sleep(2)
def simdi(): return sh('date "+%d %H:%M:%S"').strip()
def calar(s='PrayerAlarmService'): return 'ServiceRecord' in sh(f'dumpsys activity services {P}/.prayer.{s}')
def ses(): return len(re.findall(r'usage=USAGE_ALARM[^\n]*state:started|state:started[^\n]*usage=USAGE_ALARM',sh('dumpsys audio')))
def sus(s='PrayerAlarmService',a='com.virtus.remens.PRAYER_STOP'): sh(f'am startservice -n {P}/.prayer.{s} -a {a}'); time.sleep(1)
def kurulu():
    L=sh('dumpsys alarm').splitlines(); r={}
    for k,l in enumerate(L):
        m=re.search(r'tag=\*walarm\*:com\.virtus\.remens\.(ALARM|KILIT)\.(\d+)',l)
        if m and k+1<len(L):
            w=re.search(r'origWhen=(\S+ \d\d:\d\d:\d\d)',L[k+1]); r[m[1][0]+m[2]]=w[1] if w else '?'
    return r
def sabah():
    r=kurulu(); return {k:v for k,v in r.items() if re.match(r'A(300|800)\d0\d$',k)}
def uygulama(): return sh(f'pidof {P}').strip()
def deney(ad,d,hazirla=None,once=45,servis='PrayerAlarmService',dur=True,hm=(6,39)):
    t=hm[0]*3600+hm[1]*60
    if hazirla: hazirla()
    x=t-once; saat(d,x//3600,x//60%60,x%60); a=sabah(); oncesi=calar(servis)
    time.sleep(once+9); c=calar(servis); print(f'{"GECTI" if c and not oncesi else "KALDI"} | {ad} | {simdi()} | once={oncesi} caliyor={c} ses={ses()} | {a}',flush=True)
    shot(ad.split()[0]); 
    if dur: sus(servis,'STOP' if servis!='PrayerAlarmService' else 'com.virtus.remens.PRAYER_STOP')
    return c
def reboot():
    run('adb reboot',60); time.sleep(8); run('adb wait-for-device',180)
    for _ in range(60):
        if sh('getprop sys.boot_completed').strip()=='1': break
        time.sleep(2)
    root(); base(); time.sleep(12)
def izin():
    for g in ['POST_NOTIFICATIONS','ACCESS_FINE_LOCATION','ACCESS_COARSE_LOCATION']: sh(f'pm grant {P} android.permission.{g}')
root(); base(); time.sleep(15)
if part=='a':
    print(run('adb install -r eski.apk')); seed(g='male',tab=5); izin(); seed(g='male',tab=5)
    print('4.4.0:',sh(f'dumpsys package {P} | grep versionName').strip())
    saat(2,6,6,36); print('4.4.0, imsaka 24 sn kala kurulu sabah alarmi:',sabah(), simdi()); time.sleep(33); print('4.4.0 24 sn kala: caldi mi',calar()); sus()
    saat(2,12,0,0); sh('input keyevent 3'); print(run('adb install -r yeni.apk')); time.sleep(12)
    print('guncellendi:',sh(f'dumpsys package {P} | grep versionName').strip(), sabah())
    deney('guncelleme sonrasi, uygulama acilmadan',3)
    deney('24sn vakte 24 sn kala saat degisti',4,once=24)
    deney('ekran kapali',5,lambda: sh('input keyevent 223'))
    print('ekran:',sh('dumpsys power | grep mWakefulness=').strip()); sh('input keyevent 224'); sh('wm dismiss-keyguard')
    def at():
        sh('input keyevent 3'); time.sleep(1)
        for t in re.findall(r'taskId=(\d+): com\.virtus',sh('am stack list')): sh(f'am stack remove {t}')
        time.sleep(4); print('atildiktan sonra surec:',uygulama())
    deney('atilmis son uygulamalardan',6,at)
    def oldur(): sh(f'kill -9 {uygulama()}'); sh('am stop-service -n %s/.notify.StatusService'%P); sh(f'kill -9 {uygulama()}'); print('oldurulen surec sonrasi:',uygulama())
    saat(7,6,37,40); oldur(); time.sleep(95); print('GECTI' if calar() else 'KALDI','| oldurulmus surec |',simdi(),ses()); shot('oldurulmus'); sus()
    # kacan alarm: saat 06:37 -> 06:50
    saat(8,6,37,0); saat(8,6,50,0); time.sleep(8); print('GECTI' if calar() else 'KALDI','| kacan alarm telafisi 06:50 |',simdi(),ses()); sus(); time.sleep(4); sh(f'am broadcast -n {P}/.notify.BootReceiver -a android.intent.action.TIMEZONE_CHANGED'); time.sleep(6); print('KALDI' if calar() else 'GECTI','| ayni alarm ikinci kez calmiyor'); 
else:
    print(run('adb install -r yeni.apk')); seed(g='male',tab=5); izin(); seed(g='male',tab=5)
    # ayar degisikligi
    def dump():
        for _ in range(3):
            sh('uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml')
            if '<hierarchy' in x: return x
            time.sleep(1)
        return ''
    def tap(text):
        m=re.findall(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%re.escape(text),dump())
        if not m: print('YOK',text); return
        a,b,c,d=map(int,m[0]); sh(f'input tap {(a+c)//2} {(b+d)//2}'); time.sleep(2)
    saat(2,5,0,0); print('ayar: ezan',sabah()); seed(g='male',tab=4); tap('Namaz'); tap('İmsakta'); print('ayar: imsak',sabah()); shot('imsak')
    deney('imsak secilince 06:07',2,hm=(6,7)); tap('Ezan saatinde'); print('ayar: yeniden ezan',sabah())
    # Doze, pil izni yok
    def doze():
        sh(f'dumpsys deviceidle whitelist -{P}'); sh('input keyevent 223'); sh('dumpsys battery unplug'); sh('dumpsys deviceidle enable'); print(sh('dumpsys deviceidle force-idle').strip())
    saat(3,6,36,30); doze(); print('doze:',sh('dumpsys deviceidle get deep').strip()); time.sleep(163); print('GECTI' if calar() else 'KALDI','| uyku modu (Doze) |',simdi(),ses()); shot('doze'); sus()
    sh('dumpsys deviceidle unforce'); sh('dumpsys battery reset'); sh('input keyevent 224')
    saat(3,12,0,0); reboot(); print('yeniden basladi, uygulama acilmadi:',sabah())
    deney('yeniden baslatma sonrasi',4)
    saat(4,12,0,0); time.sleep(3); print(sh('locksettings set-pin 1234').strip()); reboot(); print('kilitli acilis:',sh('dumpsys user | grep State:').strip()[:80],'| ana surec:',repr(uygulama()),'|',kurulu())
    c=deney('kilitli PIN girilmeden',5,servis='LockedAlarmService'); 
    sh('input keyevent 224'); sh('input keyevent 82'); time.sleep(2); sh('input text 1234'); sh('input keyevent 66'); time.sleep(25)
    print('kilit acildi:',sh('dumpsys user | grep State:').strip()[:80],simdi(),sabah()); print('KALDI' if calar() or calar('LockedAlarmService') else 'GECTI','| kilit acilinca ayni alarm tekrar calmiyor | kilit alarmlari:',[k for k in kurulu() if k[0]=='K'])
    deney('kilit acildiktan sonra ertesi gun',6)
open(f'cekim/{part}-log.txt','w').write(run('adb logcat -d -s AndroidRuntime:E ActivityManager:W')[-6000:])
print(run('adb logcat -d -s AndroidRuntime:E')[-2500:])
