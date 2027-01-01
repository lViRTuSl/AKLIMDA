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
    sh('am start -W -n %s/.SeedActivity %s'%(P,' '.join(('--ei' if isinstance(v,int) else '--es')+f' {a} {v}' for a,v in k.items()))); time.sleep(5)
print(sh('adb root')); time.sleep(4); sh('adb wait-for-device')
sh('setprop persist.sys.timezone Europe/Istanbul'); sh('settings put global auto_time 0'); sh('settings put system screen_off_timeout 1800000')
sh('settings put global hide_error_dialogs 1'); sh('am force-stop com.google.android.apps.nexuslauncher'); time.sleep(20)
print(sh('adb install -r app/build/outputs/apk/debug/app-debug.apk'))
seed(g='male'); shot('00-izinsiz')
for g in ['POST_NOTIFICATIONS','ACCESS_FINE_LOCATION','ACCESS_COARSE_LOCATION']: sh(f'pm grant {P} android.permission.{g}')
sh(f'dumpsys deviceidle whitelist +{P}'); sh(f'appops set {P} SCHEDULE_EXACT_ALARM allow')
seed(g='male'); shot('01-erkek-ilac')
for i,t in enumerate(['Namaz','Sağlık','Bildirim','Kişisel','Güvenlik','Yardım']):
    tap(t); shot(f'1{i}-erkek-{t}')
    for j in range(7 if t in('Namaz','Sağlık') else 2): down(); shot(f'1{i}-erkek-{t}-{j+1}')
tap('Namaz',last=True); shot('20-namaz-ekrani'); down(); shot('21-namaz-ekrani')
tap('Bugün'); shot('22-bugun')
al=sh('dumpsys alarm'); L=al.splitlines(); open('cekim/alarm.txt','w').write('\n'.join(l for k,l in enumerate(L) if 'remens.ALARM' in l or (k and 'remens.ALARM' in L[k-1]) or 'Alarm clock' in l)[:20000])
seed(g='female'); tap('Döngü'); shot('30-kadin-dongu')
for j in range(3): down(); shot(f'30-kadin-dongu-{j+1}')
tap('Kişisel'); shot('31-kadin-kisisel')
seed(g='male',t='night'); tap('Namaz'); shot('40-koyu-namaz'); down(); shot('40-koyu-namaz-1')
sh('settings put system font_scale 1.5'); seed(g='female'); shot('41-buyuk-yazi'); tap('Namaz'); down(); shot('41-buyuk-yazi-1'); sh('settings put system font_scale 1.0')
seed(g='male',l='en'); shot('42-ingilizce'); 
# Gerçek alarm: 06:07'de susmalı, 06:39 civarında çalmalı
seed(g='male',tab=5)
def saat(h): sh(f"date -s '{h}'"); sh('am broadcast -a android.intent.action.TIME_SET'); time.sleep(2)
def cal(): return 'ServiceRecord' in sh(f'dumpsys activity services {P}/.prayer.PrayerAlarmService')
saat('2027-01-05 05:30:00'); seed(g='male',tab=5); shot('50-saat0530'); time.sleep(3)
import json
x=dump(); print('sabah ekranı:',re.findall(r'text="([^"]*(?:İmsak|ezan)[^"]*)"',x))
m=re.search(r'İmsak (\d\d:\d\d)',x); e=re.search(r'Sıradaki: Sabah ezanı · (\d\d:\d\d)',x); print(m and m[1], e and e[1])
def once(hm,sec): h,mi=map(int,hm.split(':')); t=h*3600+mi*60-sec; return '%02d:%02d:%02d'%(t//3600,t//60%60,t%60)
if m and e:
    saat('2027-01-05 '+once(m[1],25)); time.sleep(55); print('imsakta çaldı mı:',cal(), sh('date'))
    saat('2027-01-05 '+once(e[1],25)); time.sleep(10); print('ezandan önce:',cal(), sh('date')); time.sleep(30); print('ezan saatinde çaldı mı:',cal(), sh('date')); shot('51-alarm')
print(sh('logcat -d -s AndroidRuntime:E')[-3000:])
