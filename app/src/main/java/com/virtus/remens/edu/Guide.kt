package com.virtus.remens.edu

import com.virtus.remens.data.L

data class GuideItem(val icon: String, val trTitle: String, val trSteps: List<String>, val enTitle: String, val enSteps: List<String>) {
    val title get() = (if (L.en) enTitle else trTitle).replace("AKLIMDA", L.brand)
    val steps get() = (if (L.en) enSteps else trSteps).map { it.replace("AKLIMDA", L.brand) }
}

/** Uygulama içi kullanma kılavuzu: kısa, adım adım. */
object Guide {
    val items = listOf(
        GuideItem("⚙️", "Ayarları nasıl değiştiririm?", listOf(
            "Alttaki \"Ayarlar\"a dokun.",
            "Üstteki büyük kutulardan konunu seç: İlaç, Namaz, Sağlık, Bildirim, Kişisel, Güvenlik, Yardım.",
            "Altında yalnız o konunun ayarları çıkar. Değiştirdiğin an kaydedilir, ayrıca kaydetmen gerekmez.",
            "\"Bildirim\" kutusunda kırmızı ünlem varsa dokun ve \"Düzelt\"e bas; yoksa alarmlar çalmayabilir.",
            "Regl ayarları \"Döngü\" kutusundadır. Kullanmıyorsan Ayarlar > Kişisel'den \"Regl / döngü takibi\"ni kapat; kutu ve regl ekranları gizlenir."
        ), "How do I change settings?", listOf(
            "Tap \"Settings\" at the bottom.",
            "Pick a topic from the large boxes at the top: Medicine, Prayer, Health, Alerts, Personal, Security, Help.",
            "Only that topic's settings appear below. Changes are saved at once.",
            "If \"Alerts\" shows a red mark, tap it and press \"Fix\"; otherwise alarms may not ring.",
            "Period settings are in the \"Cycle\" box. If you don't use them, turn off \"Period / cycle tracking\" in Settings > Personal; the box and period screens disappear."
        )),
        GuideItem("🚀", "İlk kurulum", listOf(
            "Hedefini seç (takip, gebelik isteği, gebelik, doğum kontrol, menopoz).",
            "Son regl başlangıç tarihini gir. Hatırlamıyorsan boş bırak, ilk reglinde \"Regl başladı\"ya dokun.",
            "Uyanış ve yatış saatini gir; tüm hatırlatmalar bu saatlere göre kurulur.",
            "İstersen PIN koy. Bildirim izni sorulunca \"İzin ver\" de."
        ), "First setup", listOf(
            "Choose your goal (tracking, trying to conceive, pregnancy, contraception, menopause).",
            "Enter the first day of your last period. If you don't remember, leave it and tap \"Period started\" when it comes.",
            "Enter your wake-up and bedtime; all reminders are set around them.",
            "Set a PIN if you like. Tap \"Allow\" when asked for notifications."
        )),
        GuideItem("🩸", "Reglimi nasıl kaydederim?", listOf(
            "Regl başladığı gün Bugün ekranında \"Regl başladı\"ya dokun.",
            "Bittiğinde \"Regl bitti\"ye dokun. Unutursan AKLIMDA ertesi gün sorar.",
            "Geçmiş bir tarih için Takvim'de güne dokun, \"Regl başladı / bitti\" seç.",
            "Eski kayıtlarını Ayarlar > Döngü > Regl kayıtlarını düzenle bölümünden toplu ekleyebilirsin."
        ), "How do I log my period?", listOf(
            "On the day it starts, tap \"Period started\" on the Today screen.",
            "Tap \"Period ended\" when it's over. If you forget, AKLIMDA asks the next day.",
            "For a past date, tap the day in Calendar and choose \"Period started / ended\".",
            "Add older periods in bulk via Settings > Cycle > Edit period records."
        )),
        GuideItem("📝", "Günlük kayıt", listOf(
            "Sağ alttaki + düğmesine dokun.",
            "Kanama, ağrı, semptom ve ruh halini seç; yalnızca olanları işaretlemen yeterli.",
            "Gebelik istiyorsan mukus, bazal ateş ve LH testini de gir; ovulasyon tespiti kesinleşir.",
            "\"Kaydet\"e dokun. Ne kadar düzenli kaydedersen tahminler o kadar iyileşir."
        ), "Daily log", listOf(
            "Tap the + button at the bottom right.",
            "Pick bleeding, pain, symptoms and mood; mark only what applies.",
            "If trying to conceive, also enter mucus, basal temperature and LH tests to confirm ovulation.",
            "Tap \"Save\". The more regularly you log, the better the predictions."
        )),
        GuideItem("🔮", "Tahminleri okumak", listOf(
            "Bugün ekranındaki halka döngünü gösterir: kırmızı regl, yeşil verimli günler, koyu yeşil ovulasyon, nokta bugün.",
            "\"±2 gün\" tahminin olası aralığıdır; güven yüzdesi kayıt arttıkça yükselir.",
            "Takvimde açık kırmızı günler tahmini regldir.",
            "Takvim tahmini doğum kontrol yöntemi değildir."
        ), "Reading predictions", listOf(
            "The ring on Today shows your cycle: red period, green fertile days, dark green ovulation, dot is today.",
            "\"±2 days\" is the likely range; the confidence percentage rises as you log more.",
            "Light red days on the calendar are predicted periods.",
            "Calendar predictions are not contraception."
        )),
        GuideItem("💊", "İlaç, vitamin, takviye ekleme", listOf(
            "İlaçlar sekmesinde + düğmesine dokun.",
            "\"Karekod / barkod okut\"a dokun. AKLIMDA TİTCK listesinde ve (Gemini anahtarın varsa) internette arar; çıkan sonuçlardan doğru olanı seç.",
            "Bulunamazsa ilacın adını yaz ve dozunu gir (ör. 1 tablet).",
            "Günde kaç kez alacağını ve kaç gün kullanacağını seç; saatler otomatik ayarlanır.",
            "\"Kaydet\"e dokun. Stok, son kullanma, özel plan gibi ayarlar \"Gelişmiş ayarlar\" altındadır."
        ), "Adding medication, vitamins, supplements", listOf(
            "Tap + in the Meds tab.",
            "Tap \"Scan QR / barcode\". AKLIMDA searches the TİTCK list and (if you have a Gemini key) the internet; pick the right result.",
            "If nothing is found, type the medicine name and its dose (e.g. 1 tablet).",
            "Choose how many times a day and for how many days; times are set automatically.",
            "Tap \"Save\". Stock, expiry and special schedules are under \"Advanced settings\"."
        )),
        GuideItem("⏰", "İlaç hatırlatmasına cevap", listOf(
            "Bildirimdeki \"Aldım\"a dokun; doz işaretlenir ve stoktan düşer.",
            "\"Ertele\" 10 dakika sonra yeniden hatırlatır (süreyi Ayarlar > İlaç'tan değiştir).",
            "\"Atla\" dozu atlanmış olarak kaydeder.",
            "Gerektiğinde alınan ilaçlarda (ağrı kesici) \"Aldım\" dediğinde günlük sınır ve çift doz kontrol edilir.",
            "Kutuyu okutarak da \"Aldım\" diyebilirsin: İlaçlar > Barkodla \"Aldım\"."
        ), "Responding to medication reminders", listOf(
            "Tap \"Taken\" in the notification; the dose is marked and stock is reduced.",
            "\"Snooze\" reminds you again in 10 minutes (change it in Settings > Medicine).",
            "\"Skip\" records the dose as skipped.",
            "For as-needed medicines (pain relief), tapping \"Taken\" checks your daily limit and double dosing.",
            "You can also mark a dose by scanning the box: Meds > \"Taken\" by barcode."
        )),
        GuideItem("🔔", "Bildirimler gelmiyorsa", listOf(
            "Ayarlar > Bildirim'e dokun. ❌ görünen satırlarda \"Düzelt\"e bas; hepsi ✅ olmalı.",
            "Telefon ayarlarında AKLIMDA'yı pil optimizasyonundan çıkar (özellikle Xiaomi, Huawei, Samsung).",
            "Ayarlar'da ilgili sekmede (İlaç, Namaz, Sağlık) hatırlatmanın açık olduğunu kontrol et.",
            "Telefonu yeniden başlattıktan sonra hatırlatmalar otomatik yeniden kurulur; namaz alarmı ekran kilidini açmasan da çalar.",
            "Telefon tamamen kapalıysa ya da telefon ayarlarından \"Durmaya zorla\" denmişse alarm çalamaz; uygulamayı bir kez aç. 30 dakika içinde açarsan kaçan alarm çalar."
        ), "If notifications don't arrive", listOf(
            "Tap Settings > Alerts. Press \"Fix\" on any line with ❌; all should be ✅.",
            "In phone settings, exclude AKLIMDA from battery optimisation (especially Xiaomi, Huawei, Samsung).",
            "Check that the reminder is switched on in its Settings tab (Medicine, Prayer, Health).",
            "Reminders are set up again automatically after a restart; the prayer alarm rings even before you unlock the screen.",
            "If the phone is fully off or the app was force-stopped, alarms can't ring; open the app once. If you do within 30 minutes, the missed alarm rings."
        )),
        GuideItem("💧", "Su, egzersiz, uyku ve sağlık takibi", listOf(
            "Ayarlar > Sağlık'tan istediğin takibi aç (su, egzersiz, uyku, kilo, tansiyon, cilt, tahliller, randevular).",
            "Su kartındaki \"+250 ml\" ile ya da bildirimdeki düğmeyle su ekle.",
            "Saat veya sağlık uygulaması kullanıyorsan Ayarlar > Sağlık > Gelişmiş bölümünden Health Connect'i aç; adım, uyku ve kilo otomatik gelir.",
            "Analiz sekmesi tüm grafikleri ve kişisel kalıplarını gösterir."
        ), "Water, exercise, sleep and health tracking", listOf(
            "Turn on what you want in Settings > Health (water, exercise, sleep, weight, blood pressure, skin, labs, appointments).",
            "Add water with \"+250 ml\" on the water card or the notification button.",
            "If you use a watch or health app, turn on Health Connect in Settings > Health > Advanced; steps, sleep and weight come in automatically.",
            "The Analysis tab shows all charts and your personal patterns."
        )),
        GuideItem("⚠️", "Uyarılar ne anlama gelir?", listOf(
            "Turuncu: dikkat et (ör. düzensiz döngü, ilaç etkileşimi).",
            "Kırmızı: hekime danış (ör. çok yoğun kanama, 90 gün regl yok, gebelikte kanama).",
            "Uyarılar tanı değildir; hekiminle konuşurken Ayarlar > Sağlık > Doktor raporu (PDF) çok işe yarar.",
            "Acil durumda 112'yi ara."
        ), "What do alerts mean?", listOf(
            "Orange: pay attention (e.g. irregular cycle, drug interaction).",
            "Red: see a doctor (e.g. very heavy bleeding, no period for 90 days, bleeding in pregnancy).",
            "Alerts are not a diagnosis; Settings > Health > Doctor report (PDF) is very useful at your appointment.",
            "In an emergency call 112."
        )),
        GuideItem("💬", "Asistan", listOf(
            "Bugün ekranında \"Asistana sor\"a dokun.",
            "Hazır sorulardan birini seç ya da kendi sorunu yaz: \"Reglim neden gecikti?\" gibi.",
            "Asistan normalde yalnızca telefondaki verilerle çalışır.",
            "Daha geniş sorular için Ayarlar > Yardım > Gelişmiş bölümünden kendi Gemini anahtarını girebilirsin."
        ), "Assistant", listOf(
            "Tap \"Ask the assistant\" on Today.",
            "Pick a suggested question or type your own, e.g. \"Why is my period late?\".",
            "By default the assistant works only with data on your phone.",
            "For broader questions you can enter your own Gemini key in Settings > Help > Advanced."
        )),
        GuideItem("👨‍👩‍👧", "Profiller ve paylaşım", listOf(
            "Ayarlar > Kişisel > + Profil ekle ile aynı telefonda başka biri için ayrı profil aç.",
            "Profil adına dokunarak geçiş yap; her profilin PIN'i ve verisi ayrıdır.",
            "Ayarlar > Sağlık > Gelişmiş > Partner / aile ile paylaş: neyi paylaşacağını seç, \"Özeti paylaş\" ile mesaj olarak gönder."
        ), "Profiles and sharing", listOf(
            "Create a separate profile for someone else on the same phone with Settings > Personal > + Add profile.",
            "Tap a profile name to switch; each profile has its own PIN and data.",
            "Settings > Health > Advanced > Share with partner / family: choose what to share and send it as a message with \"Share summary\"."
        )),
        GuideItem("🔒", "Gizlilik ve güvenlik", listOf(
            "Tüm verin şifreli olarak yalnızca telefonunda saklanır; hesap yoktur.",
            "Ayarlar > Güvenlik: PIN, parmak izi, kilit ekranında gizli bildirim ve \"Notlarım\" adıyla kamuflaj simgesi.",
            "Panik silme tüm verileri anında siler; geri alınamaz."
        ), "Privacy and security", listOf(
            "All your data is stored encrypted only on your phone; there is no account.",
            "Settings > Security: PIN, fingerprint, private lock-screen notifications and a disguise icon named \"Notes\".",
            "Panic wipe deletes all data instantly; it cannot be undone."
        )),
        GuideItem("💾", "Yedekleme ve telefon değiştirme", listOf(
            "Ayarlar > Güvenlik > Yedek al: bir parola belirle, dosyayı Google Drive'a veya telefona kaydet.",
            "Otomatik yedeği kur: AKLIMDA her hafta aynı dosyanın üzerine şifreli yedek yazar.",
            "Yeni telefonda AKLIMDA'yı kur, kurulumu geç, Ayarlar > Güvenlik > Yedekten yükle ile dosyayı seç ve parolanı gir.",
            "Başka uygulamadan geliyorsan Ayarlar > Döngü > Başka uygulamadan içe aktar."
        ), "Backup and changing phones", listOf(
            "Settings > Security > Back up: set a password and save the file to Google Drive or your phone.",
            "Set up automatic backup: AKLIMDA writes an encrypted backup over the same file every week.",
            "On a new phone install AKLIMDA, finish setup, then Settings > Security > Restore from backup, pick the file and enter your password.",
            "Coming from another app? Settings > Cycle > Import from another app."
        )),
        GuideItem("🌗", "Mod seçimi: Döngü, Gebelik, Menopoz", listOf(
            "Ayarlar > Döngü > \"Hangi dönemdesin?\" bölümünden modunu seç.",
            "Gebelik modunda son adet tarihini gir; hafta, trimester ve tahmini doğum tarihi hesaplanır.",
            "Modu istediğin an değiştirebilirsin; kayıtların silinmez."
        ), "Mode: Cycle, Pregnancy, Menopause", listOf(
            "Pick your mode in Settings > Cycle > \"Which stage are you in?\".",
            "In Pregnancy mode enter your last period date; week, trimester and due date are calculated.",
            "You can switch modes any time; your logs are kept."
        )),
        GuideItem("🤰", "Gebelik modu", listOf(
            "Bugün ekranında bebeğin haftalık boyutu ve kalan hafta görünür.",
            "\"Doğum öncesi kontroller\" listesinde yaptırdıklarına dokunarak işaretle.",
            "Bir kontrolün haftası gelince bildirim alırsın.",
            "Gebelikte riskli ilaçlar için otomatik uyarı verilir; ilaç kullanmadan önce hekimine danış."
        ), "Pregnancy mode", listOf(
            "The Today screen shows your baby's weekly size and the weeks left.",
            "Tap items in \"Antenatal check-ups\" to mark them done.",
            "You get a notification when a check-up's week arrives.",
            "Risky medicines in pregnancy are flagged automatically; ask your doctor before taking any."
        )),
        GuideItem("🌙", "Menopoz modu", listOf(
            "Günlük kayıtta sıcak basması sayısını, gece terlemesini ve uyku kalitesini gir.",
            "Bugün ekranında haftalık eğilim ve son reglden geçen gün sayısı görünür.",
            "12 ay regl olmadıktan sonra kanama olursa uygulama uyarır; mutlaka hekime başvur."
        ), "Menopause mode", listOf(
            "In the daily log enter hot flashes, night sweats and sleep quality.",
            "The Today screen shows the weekly trend and days since your last period.",
            "If you bleed after 12 months without a period the app warns you; see a doctor."
        )),
        GuideItem("📈", "Tahminler ve örüntüler", listOf(
            "Regl tahmini \"%80 olasılıkla 12 – 14 Ara\" gibi bir aralıkla gösterilir.",
            "Ovulasyon testi ve bazal ateş girersen tahmin sana göre öğrenir ve daralır.",
            "En az 3 döngü kayıttan sonra \"Senin örüntülerin\" kartı çıkar (ör. reglden önce baş ağrısı).",
            "Telefonunda Gemini Nano varsa \"Yapay zekâ ile yorumla\" ile kısa öneriler alırsın."
        ), "Predictions and patterns", listOf(
            "Your period prediction is shown as a range such as \"80% likely Dec 12 – 14\".",
            "Logging ovulation tests and BBT makes it learn your own cycle and narrows the range.",
            "After at least 3 cycles of logs a \"Your patterns\" card appears (e.g. headache before your period).",
            "If your phone has Gemini Nano, \"Interpret with AI\" gives short tips."
        )),
        GuideItem("🎙️", "Sesle kayıt", listOf(
            "Bugün ekranında \"Sesle kaydet\"e dokun ve konuş: \"Başım ağrıyor, parol içtim, 2 bardak su\".",
            "Anlaşılanlar listelenir; doğruysa \"Kaydet\"e dokun.",
            "Belirti, ağrı, ilaç dozu, su ve regl başlangıcı/bitişi tanınır; cümle günlüğe not olarak da eklenir."
        ), "Voice logging", listOf(
            "Tap \"Log by voice\" on the Today screen and speak, e.g. \"Headache, took paracetamol, 2 glasses of water\".",
            "What was understood is listed; tap \"Save\" if it's right.",
            "Symptoms, pain, medicine doses, water and period start/end are recognised; the sentence is also saved as a note."
        )),
        GuideItem("💊", "İlaç hatırlatmaları: hızlı işlem ve alarm", listOf(
            "Bildirimdeki Aldım / Ertele / Atla düğmeleri kilit ekranında da çalışır.",
            "Ayarlar > İlaç: sesin ilaç saatinde mi, 1 saat önce mi çalacağını ya da hiç çalmayacağını seç. \"Bildirim alanında göster\" dozu 1 saat kala sessizce yazar.",
            "Ayarlar > İlaç > \"Tam ekran hatırlat\"ı açarsan ekran kilitliyken fotoğraflı tam ekran açılır.",
            "Ana ekrana \"Sıradaki doz\" ve \"Döngü günü\" widget'larını ekleyebilirsin (ana ekrana uzun bas > Widget'lar)."
        ), "Medicine reminders: quick actions and alarm", listOf(
            "Taken / Snooze / Skip buttons in the notification also work on the lock screen.",
            "Settings > Medicine: choose whether the sound plays at medicine time, 1 hour before or not at all. \"Show in the notification area\" shows the dose silently 1 hour before.",
            "Turn on Settings > Medicine > \"Full-screen reminder\" to open a full-screen photo reminder even when locked.",
            "Add the \"Next dose\" and \"Cycle day\" widgets to your home screen (long-press home > Widgets)."
        )),
        GuideItem("🕌", "Namaz vakitleri ve Ramazan", listOf(
            "Alttaki \"Namaz\" sekmesine dokun, \"Namaz vakitlerini hatırlat\"ı aç ve konum iznini ver (istemezsen şehir/ilçe yaz).",
            "Vakitler Diyanet İşleri tablosundan alınır; internet yoksa Diyanet yöntemiyle telefonda hesaplanır.",
            "Konum 6 saatte bir güncellenir. Uygulama kapalıyken de güncellensin istersen \"Arka planda da güncelle\"ye dokun.",
            "Sabah alarmı ezan saatinde çalar: Hanefi mezhebine göre güneş doğmadan 60 dakika önce. Ayarlar > Namaz'dan süreyi 30–90 dakika yapabilir ya da \"İmsakta\"yı seçebilirsin. Ezan saati ile göre değişebilir; Ramazan'da alarm kendiliğinden imsakta çalar.",
            "Ayarlar > Namaz: hangi vakitler, 15–30 dk önce de hatırlatma, alarm sesi ve süresi. \"Telefondan ezan kaydı seç\" ile kendi kaydını kullanabilirsin.",
            "Ramazan'da sahur (30–90 dk önce), imsak ve iftar hatırlatmaları kendiliğinden başlar.",
            "Ayarlar > Bildirim'deki tüm maddeler ✅ olmalı; \"Alarmı dene\" ile kilit ekranında dene.",
            "Bildirim alanında sürekli duran sessiz kart (sıradaki vakit; son 1 saatte sıradaki ilaç) uygulamanın kapatılmasını önler. Xiaomi, Oppo, Huawei gibi telefonlarda \"Otomatik başlatma\"yı da aç."
        ), "Prayer times and Ramadan", listOf(
            "Tap the \"Prayer\" tab at the bottom, turn on \"Remind me of prayer times\" and allow location (or type a city/district).",
            "Times come from the official Diyanet timetable; offline they are calculated on the phone with the Diyanet method.",
            "Location updates every 6 hours. To update while the app is closed, tap \"Update in background too\".",
            "The Fajr alarm rings at adhan time: 60 minutes before sunrise, per the Hanafi school. In Settings > Prayer you can set 30–90 minutes or choose \"At imsak\". Adhan time can differ by city; in Ramadan the alarm moves to imsak by itself.",
            "Settings > Prayer: which prayers, an extra reminder 15–30 min before, alarm sound and duration. Use \"Pick an adhan recording\" for your own file.",
            "During Ramadan, suhoor (30–90 min before), imsak and iftar reminders start automatically.",
            "All items in Settings > Alerts should be ✅; use \"Try the alarm\" on the lock screen.",
            "The silent card that stays in the notification area (next prayer; the next medicine in the last hour) keeps the app from being closed. On Xiaomi, Oppo, Huawei etc. also turn on \"Autostart\"."
        )),
        GuideItem("🛒", "Stok, reçete ve eczane", listOf(
            "İlaç ekranında elindeki adedi ve \"Reçete bitişi\" tarihini gir.",
            "Stok veya reçete bitmek üzereyken bildirim gelir; \"Yakın eczane\" ile haritada eczaneleri açarsın.",
            "Bugün ekranındaki \"Eczaneye uğra\" kartı bitmek üzere olanları listeler."
        ), "Stock, prescriptions and pharmacy", listOf(
            "Enter the count you have and the \"Prescription ends\" date on the medicine screen.",
            "You get a notification when stock or a prescription is about to run out; \"Nearby pharmacy\" opens the map.",
            "The \"Visit the pharmacy\" card on Today lists what's running low."
        )),
        GuideItem("🤖", "Fotoğraf ve yapay zekâ ile ilaç tanıma", listOf(
            "İlaçlar > İlaç ekle > \"Kutunun fotoğrafını çek\". Bulunan ilaçlar listelenir; doğru olana dokun, \"Günde kaç kez?\" ve \"Kaç gün?\" sorularını cevapla, \"Evet, ekle\"ye bas (dokunmazsan sabah-akşam, sürekli olarak eklenir).",
            "Telefonunda Gemini Nano varsa tanıma internetsiz, telefonda yapılır (Ayarlar > Yardım > Gelişmiş).",
            "TİTCK listesinde bulunmayan ilaçta \"Uluslararası kaynakta ara\" ile etken madde ve sınıf bulunur.",
            "Sonucu her zaman kutuyla karşılaştır."
        ), "Recognising medicines with photo and AI", listOf(
            "Medicines > Add medicine > \"Take a photo of the box\". Tap the right medicine, answer \"How many times a day?\" and \"For how many days?\", then \"Yes, add\" (default: morning and evening, ongoing).",
            "If your phone has Gemini Nano, recognition runs offline on the phone (Settings > Help > Advanced).",
            "For medicines not in the Turkish list, \"Search international source\" finds the ingredient and class.",
            "Always compare the result with the box."
        )),
        GuideItem("⚠️", "İlaç etkileşim uyarıları", listOf(
            "Eklediğin ilaçlar etken madde ve ilaç sınıfına (ATC) göre birbiriyle karşılaştırılır.",
            "Ciddi riskler (kanama, serotonin, kalp ritmi, tansiyon düşmesi vb.) Bugün ve İlaçlar ekranında gösterilir.",
            "Uyarılar bilgilendirme amaçlıdır; ilacını bırakmadan önce hekimine veya eczacına danış."
        ), "Medicine interaction warnings", listOf(
            "Your medicines are compared by active ingredient and drug class (ATC).",
            "Serious risks (bleeding, serotonin, heart rhythm, low blood pressure etc.) appear on Today and Medicines.",
            "Warnings are informational; talk to your doctor or pharmacist before stopping a medicine."
        )),
        GuideItem("🩺", "Sağlık taramaları (erkek)", listOf(
            "Erkek kullanıcıda Ayarlar > Sağlık > Sağlık taramaları bölümüne doğum yılını gir.",
            "Yaşına uygun taramalar (tansiyon, kolesterol, şeker, kolon, PSA) listelenir.",
            "Yaptırınca \"Yaptırdım\" ile tarihini işaretle; zamanı gelince hatırlatılır."
        ), "Health screenings (men)", listOf(
            "For male users, enter your birth year in Settings > Health > Health screenings.",
            "Age-appropriate screenings (blood pressure, cholesterol, sugar, colon, PSA) are listed.",
            "Mark the date with \"Done\"; you're reminded when it's due again."
        )),
        GuideItem("📄", "Doktor raporu ve QR", listOf(
            "Ayarlar > Sağlık > Doktor raporu: son 3, 6 veya 12 ayı PDF olarak paylaş.",
            "\"QR ile doktora göster\" ile hekim telefon kamerasıyla özetini okur; internet gerekmez.",
            "Rapor döngü, ilaçlar, etkileşimler, örüntüler ve tahlilleri içerir."
        ), "Doctor report and QR", listOf(
            "Settings > Health > Doctor report: share the last 3, 6 or 12 months as a PDF.",
            "With \"Show doctor via QR\" your doctor reads the summary with a phone camera; no internet needed.",
            "The report includes cycle, medicines, interactions, patterns and lab results."
        ))
    )
}
