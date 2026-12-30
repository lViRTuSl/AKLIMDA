# AKLIMDA: devir teslim belgesi

Son güncelleme: 2026-12-30 · Yayındaki sürüm: **4.3.0** (`versionCode` 19, 21 Aralık 2026) · Depo: `lViRTuSl/AKLIMDA` (herkese açık) · Paket: `com.virtus.remens` · Eski adlar: ReMeNS, ReMaNS

Bu belge projeyi hiç bilmeyen birinin ya da bir yapay zekânın kaldığı yerden devam edebilmesi içindir. Yapay zekâ kuralları `AGENTS.md`, sürüm sürüm ayrıntılı özellik listesi `README.md` dosyasındadır. Doğrulanmayan şeyler açıkça işaretlidir.

## 1. Amaç ve kapsam

Android telefonlar için hatırlatma ve sağlık uygulaması. Dört ana iş yapar:
1. **Döngü:** regl/ovulasyon tahmini, semptom ve kayıtlar; gebelik ve menopoz modları.
2. **İlaç:** vitamin, takviye, antibiyotik, ağrı kesici dahil ilaç takibi, doz hatırlatma, stok, etkileşim uyarıları, kutu fotoğrafından tanıma.
3. **Sağlık:** su, egzersiz, uyku, kilo, tansiyon, tahliller, randevular, erkekler için yaşa göre taramalar, doktor raporu.
4. **Namaz vakitleri (isteğe bağlı):** vaktinde ve önceden hatırlatma, alarm, Ramazan'da sahur/imsak/iftar.

Regl takip uygulaması olarak başladı (ReMeNS), erkek modu eklendi (ReMaNS), 4.0'da genel hatırlatma uygulaması olup AKLIMDA adını aldı. Paket adı ve imza hiç değişmedi, eski kurulumlar güncellenmeye devam eder.

Uygulama tıbbi cihaz değildir, doğum kontrol yöntemi olarak sunulmaz. Etkileşim kuralları yaygın bilinen örneklerdir; geniş yayından önce eczacı ya da hekim gözden geçirmelidir.

## 2. Şu anki durum

- Yayındaki sürüm 4.3.0'dır (`release/`). `main`'deki kod 4.4.0'dır (`versionCode` 20) ama **yayınlanmadı**: sahibi 30 Aralık 2026'da yayını onayladı, imzalama ve yayın adımı bekliyor (bölüm 7).
- GitHub "Releases" kullanılmaz: APK `release/AKLIMDA.apk`, sürüm bilgisi `release/update.json` içindedir.
- TİTCK ilaç listesi (~23.200 satır) her pazartesi kendiliğinden güncellenir; son güncelleme 28 Aralık 2026.
- **Yeni sürüm çıkarmanın ön koşulu imza anahtarıdır:** GitHub'da ekli değildir (bölüm 7).
- Tanıtım sitesinde (`lvirtusl.github.io`) yer alır.

## 3. Depo haritası

```
app/src/main/java/com/virtus/remens/
  data/       modeller, şifreli depo (Repo, Crypto), TİTCK listesi (DrugList), yerel ilaç bilgisi (MedDb), fotoğraf, güncelleyici, dil (L, En)
  domain/     CycleEngine (tahmin), MedEngine (doz planı, etkileşim), Modes (gebelik/menopoz), Patterns (örüntüler), Screening (taramalar), Voice (sesle kayıt), Actions
  notify/     Scheduler (tam zamanlı alarmlar), Notifier, Receivers, StatusService (kalıcı durum bildirimi)
  prayer/     PrayerRepo (Diyanet tablosu), PrayerCalc (cihazda hesap), PrayerPlan, PrayerAlarm, PrayerNotify
  scan/       barkod/karekod, OCR, çevrim içi arama, RxNorm     ai/ Gemini Nano     assistant/ asistan
  ui/         Bugün, Takvim, Günlük kayıt, İlaçlar, Namaz, Analiz, Ben, ilk kurulum, tema
  widget/ report/ (PDF) health/ (Health Connect) importer/ (Clue, Flo) edu/ (bilgi, kılavuz) wear/ (saat köprüsü)
app/src/test/ EngineTest, PrayerTest, RealListTest
data/ilac_listesi.tsv        TİTCK listesinin yedek kopyası (barkod, ad, etkin madde, firma, ATC)
release/                     yayındaki APK + update.json
tools/update_drug_list.py    TİTCK listesini indirip TSV'ye çevirir
wear/                        Wear OS uygulaması; DURDURULDU, settings.gradle.kts içinde kapalı
.github/workflows/build.yml  test + derleme    ilac-listesi.yml  haftalık liste
```

Kotlin 2.3 + Jetpack Compose, compileSdk 36, targetSdk 35, minSdk 26, JDK 17.

## 4. Mimari ve önemli noktalar

- **Veri telefonda ve şifrelidir:** Android Keystore ile AES-256-GCM; her profil ayrı dosya. Sunucu yoktur. Şifreli yedek kullanıcının seçtiği dosyaya yazılır.
- **Hatırlatma güvenilirliği en kritik iştir** (sahibinin sözü: alarm ve bildirim mutlaka çalmalı). Tam zamanlı alarm; namaz alarmı `setAlarmClock` ile, ses ön plan hizmetinde alarm akışından çalar, kilit ekranında "Sustur" ekranı çıkar. `StatusService` sessiz kalıcı bildirimle uygulamayı ayakta tutar; açılışta, yeniden başlatmada, her alarmda ve son uygulamalardan silinince yeniden başlar, 30 dakikada bir alarmları tazeler. Xiaomi, Oppo, Huawei, Vivo için "otomatik başlatma" ekranını açan düğme vardır.
- **İlaç dozu bildirimi (4.4):** iki bağımsız ayar. `doseCard`: `StatusService` kartı dozu yalnız son 1 saatte yazar (`MedEngine.upcoming`; saati geçen işaretsiz doz 1 saat daha kalır); `keepAlive` kapalıysa kart yalnız bu aralıkta çıkar. Ses: `RType.MEDS` kapalı = "Kapalı", `doseBefore` = "1 saat önce", ikisi de değilse "Doz saatinde" (varsayılan, eski davranış). `K_MED_PRE` alarmı doza 1 saat kala çalışır; ses istenmiyorsa telefonu uyandırmayan "soft" alarmdır. "1 saat önce"de doz saatindeki bildirim yalnız ön uyarı gerçekten çaldıysa sessizdir (`Scheduler.rang`), kaçtıysa sesli gelir.
- **Doz planları:** günlük, N saatte bir, haftalık, döngü günü, paket, N günde bir, gerektiğinde. İşaretlenmeyen doz 30 dakika sonra bir kez daha hatırlatılır.
- **İlaç bulma sırası:** TİTCK listesi → cihazdaki Gemini Nano → bulut Gemini (kullanıcının kendi anahtarıyla) → yerel liste; TİTCK'da olmayanlar için ABD RxNorm/RxClass. Gemini Nano Google kuralı gereği yalnız uygulama öndeyken çalışır; arka plan işleri kuyruğa alınır. `robots.txt` ile yasaklayan ilaç siteleri taranmaz.
- **TİTCK listesi:** uygulama 30 günde bir kendisi indirir, ulaşamazsa depodaki TSV'yi okur.
- **Namaz vakti:** Diyanet'in resmî tablosu (ezanvakti.emushaf.net), internet yoksa cihazda Diyanet yöntemiyle hesap (İstanbul tablosuyla ±1 dk). Konum 6 saatte bir ya da elle.
- **Kadın/erkek kurulumu:** erkekte döngü kapalı (ayarlardan açılır); ad ve simge `activity-alias` ile değişir.
- **Dil:** Türkçe metin anahtardır; `L.t("...")` İngilizcede `data/En.kt` sözlüğünden çevirir. **Yeni metin eklerken `En.kt`ye karşılığını da ekle.**
- **Güncelleme:** `raw.githubusercontent.com/.../main/release/update.json` okunur; `versionCode` büyükse APK indirilir ve kurulum ekranı açılır. Yani `main`'deki `release/` klasörü canlı yayındır: oraya yazılan her şey telefonlara gider.

## 5. Derleme ve test

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease      # keystore.properties yoksa imzasız çıkar
```

`RealListTest` gerçek TİTCK dosyasının küçük örneğiyle çalışır. `main`'e gönderim (yalnız `data/` ya da `release/` değişmediyse) testleri ve derlemeyi çalıştırır, yayınlamaz. Yalnız belge değişen commit'te mesaja `[skip ci]` yaz.

## 6. Yayın

1. `app/build.gradle.kts` içinde `versionCode` ve `versionName` artırılır; kılavuz (`edu/Guide.kt`), `README.md` ve bu belge güncellenir.
2. Aynı anahtarla imzalı APK derlenir: `./gradlew :app:assembleRelease`.
3. APK `release/AKLIMDA.apk` olarak kopyalanır; `release/update.json` içindeki `versionCode`, `versionName`, `notes`, `notesEn` güncellenir.
4. `main`'e gönderilir. Telefonlar sürümü kendisi bulur.

İmzayı göndermeden önce doğrula: `apksigner verify --print-certs` çıktısı yayındaki `release/AKLIMDA.apk` ile aynı sertifikayı göstermeli. Google Play yayını en sona bırakıldı; sahibi söyleyene kadar yapılmaz.

## 7. İmza

Anahtar `keystore/remens-release.jks`, bilgileri `keystore.properties` dosyasındadır; ikisi de `.gitignore` içindedir ve depoda yoktur. Anahtar paketi projenin 2.0 sürümüyle sahibine teslim edildi. İş akışı `KEYSTORE_BASE64` ve `KEYSTORE_PASSWORD` gizli değerleri varsa imzalayacak biçimde yazılmıştır, ancak **21 Aralık 2026 çalışmasında imza adımı atlandı: bu değerler depoya eklenmemiş.** Bugüne kadarki sürümler GitHub dışında imzalandı.

**Anahtarın yeri (30 Aralık 2026, sahibinin kararı):** Google Drive'da "İmza Anahtarları (paylaşma)\AKLIMDA" klasörü; `remens-release.jks` ve `keystore.properties` orada. Öteki uygulamaların anahtarları gibi bundan sonra Drive'da saklanır; depoya, belgeye ya da mesaja kopyalanmaz.

**Ortak biçim (sahibinin isteği, 30 Aralık 2026; paket henüz oluşturulmadı):** "İmza Anahtarları (paylaşma)" ana klasöründe `AKLIMDA-IMZA_PAKETI.txt`. ViDDoWN'daki gibi tar.gz'nin base64 metnidir: `eski.jks` + `bilgi.env` (`ESKI_AD`, `ESKI_PAROLA`, `ESKI_ANAHTAR_PAROLA`). Fark: AKLIMDA'nın tek anahtarı vardır, `yeni.p12` ve geçiş bilgisi yoktur; ViDDoWN'ın iki anahtarlı `imzala.sh` betiği burada olduğu gibi kullanılamaz. Paketi sahibi kendi bilgisayarında betikle oluşturur; GitHub gizli değerinin adı `IMZA_PAKETI` olacak, `build.yml` buna göre değişecek.

Proje kanalındaki bulut oturumu Android araçlarının ve GitHub derleme çıktılarının indirildiği adreslere erişemiyor; orada APK derlenip imzalanamaz. Yayın ya bu erişimi olan bir ortamda ya da gizli değerler eklenerek GitHub derlemesinde yapılır. Yeni anahtar üretilirse hiçbir kurulu uygulama güncellenemez.

## 8. Sahibinin kararları

- Ad AKLIMDA; eski kurulumlar güncelleme almaya devam etmeli (paket adı ve imza değişmez).
- Sürümler GitHub'dan yürür, Google Play yok (şimdilik). Derlemeyi yapay zekâ yapar.
- Yaşlılar da kullanacak: okunaklı, büyük yazılı, sade ekranlar; ekranda ne yapılacağı tek cümleyle yazmalı.
- İlaç ekleme tek adım: fotoğraf/OCR, barkod ve karekod birleşik. Elle girişte yalnız ad, doz ve kaç gün.
- Görünüm canlı renkli ve modern, 5 tema (biri koyu ve ciddi).
- Namaz ayrı sekme; gebelik ve menopoz modu ayarların en üstünde.
- Wear OS sürümü durduruldu. Çift modu ve aile ilaç dolabı şimdilik gereksiz görüldü.
- Erkek sağlık taramaları, fotoğraflı yedek ve ATC etkileşim denetimi istendi ve yapıldı.

## 9. Bilinen sınırlar ve doğrulanmayanlar

- Üreticilerin arka plan kısıtları (Xiaomi vb.) yazılımla tam aşılamaz; 4.3'ün gerçek Xiaomi telefondaki sonucu bu belgeye ulaşmadı.
- `Scheduler.collect` "şimdi + 30 sn" sonrasına bakar: doza 30 saniyeden az kala veri değişirse o dozun alarmı yarına kayar (eskiden beri var, 4.4'te dokunulmadı).
- Kalıcı kart ön plan hizmetine ait olduğu için doz yokken de "Hatırlatmalar açık" yazısıyla durur; Android bu kartı gizlemeye izin vermez, "Bildirim alanında sürekli kal" kapatılırsa kalkar.
- Etkileşim kuralları tam bir veritabanı değildir.
- Gemini Nano yalnız destekleyen telefonlarda çalışır; sahibi kendi telefonunda çalıştığını doğruladı.
- Diyanet tablosu üçüncü taraf bir adresten okunur; adres kapanırsa cihaz içi hesap devreye girer.
- APK depoda tutulduğu için her sürüm depo geçmişini ~3 MB büyütür.

## 10. Açık işler

1. `AKLIMDA-IMZA_PAKETI.txt` paketinin oluşturulması ve `IMZA_PAKETI` gizli değeri olarak GitHub'a eklenmesi (sahibinin adımı; asıl iki dosyanın Drive yedeği tamam).
2. 4.4.0'ın yayını: `main`'i yayındaki anahtarla imzala, imzalı APK'nın sertifikasını `release/AKLIMDA.apk` ile karşılaştır, `release/` klasörünü güncelle.
3. İstenirse Google Play hazırlığı.
4. Etkileşim kurallarının uzman gözden geçirmesi.

## 11. İş günlüğü

En yeni üstte. Her iş buraya tarihli olarak eklenir. (TİTCK listesinin haftalık otomatik güncellemesi yazılmaz.)

- **2026-12-30 · 4.4.0 (yayınlanmadı)** Sahibinin isteği: sıradaki doz saatlerce önceden bildirimde durmasın; yalnız 1 saat kala bildirim alanında sessizce yazsın; sesli bildirim ayrı ayarlansın (1 saat önce / doz saatinde / kapalı). Yapıldı: `MedEngine.upcoming`, `StatusService`, `Scheduler` (`K_MED_PRE`), `Receivers`, ayar ekranında "Sıradaki ilaç dozu" bölümü (ilaç erteleme ve tam ekran seçeneği de buraya alındı, eski "İlaç ve takviye hatırlatmaları" anahtarının yerini "Sesli bildirim" aldı), kılavuz ve İngilizce metinler. Varsayılanlar: kart açık, ses doz saatinde; mevcut kullanıcıların sesi değişmez. "1 saat önce" bildiriminin kimliği doz bildiriminden ayrıdır ki önceki işaretsiz dozun bildirimini silmesin. Sahibi yayını onayladı; imza anahtarını Drive'daki ortak klasöre koydu; bulut oturumu derleme çıktısını indiremediği için sürüm henüz çıkmadı. Deneme: birim testi (1 saat sınırı, aynı saatte iki ilaç, işaretlenen doz, gece yarısı) ve GitHub derlemesi. Gerçek telefonda denenmedi.
- **2026-12-30** Devir belgesi, `AGENTS.md` ve `CLAUDE.md` eklendi. Kod değişmedi, sürüm çıkmadı.
- **2026-12-21 · 4.3.0** Kalıcı durum bildirimi, arka planda kapanmayı önleme.
- **2026-12-14 · 4.2.0** İlaç ekleme sihirbazı, sade Ben sayfası, önerilen ayarlar.
- **2026-12-14 · 4.1.0** Namaz sekmesi, tek adımda fotoğraftan ilaç ekleme.
- **2026-12-14 · 4.0.1** Depo adı AKLIMDA; güncelleme adresleri yenilendi.
- **2026-12-14 · 4.0.0** Yeni ad ve simge.
- **2026-12-13 · 3.1.1** Namaz alarmı güvenilirliği.
- **2026-12-12 · 3.1.0** Namaz vakitleri ve Ramazan hatırlatmaları.
- **2026-12-03 · 3.0.0-3.0.1** Gebelik ve menopoz modları, örüntüler, sesle kayıt, QR'lı rapor, eczane, widget'lar, RxNorm; kılavuz.
- **2026-12-03 · 2.8.0** Cihaz içi Gemini Nano.
- **2026-12-03 · 2.7.0** Erkek sağlık taramaları, fotoğraflı yedek, ATC etkileşimleri.
- **2026-12-03 · 2.6.0** Kadın/erkek modu.
- **2026-12-03 · 2.5.0** Fotoğraflı ilaç kutusu.
- **2026-12-03 · 2.4.0** Kutucuklu ilaç ekranı, otomatik hatırlatma.
- **2026-12-03 · 2.3.0** Depodaki ilk sürüm: temalar, TİTCK listesi, otomatik güncelleme. (2.0-2.2 depodan önce yapıldı, özellikleri `README.md` içinde.)

## 12. Commit geçmişi

30 Aralık 2026'ya kadar olan bütün commit'ler; sonrası için `git log`.

- 2026-12-28 `7f41079` TİTCK ilaç listesi güncellendi
- 2026-12-21 `706ca7f` 4.3.0: kalıcı durum bildirimi, arka planda kapanmayı önleme
- 2026-12-21 `a7280a9` TİTCK ilaç listesi güncellendi
- 2026-12-14 `7cbf0f2` TİTCK ilaç listesi güncellendi
- 2026-12-14 `df9c1c7` 4.2.0: ilaç ekleme sihirbazı, sade Ben sayfası, önerilen ayarlar
- 2026-12-14 `8479fc2` 4.1.0: Namaz sekmesi, tek adımda fotoğraftan ilaç ekleme
- 2026-12-14 `449b342` 4.0.1: depo adı AKLIMDA, adresler güncellendi
- 2026-12-14 `f082131` release: AKLIMDA.apk eklendi
- 2026-12-14 `4eb4965` 4.0.0: yeni ad AKLIMDA ve yeni simge
- 2026-12-13 `fdefe34` 3.1.1: namaz alarmı güvenilirliği (alarm saati, alarm servisi, tam ekran, test)
- 2026-12-12 `f37b973` 3.1.0: namaz vakitleri ve Ramazan hatırlatmaları
- 2026-12-07 `09b5988` TİTCK ilaç listesi güncellendi
- 2026-12-03 `6e128c1` 3.0.1: kullanma kılavuzu güncellendi
- 2026-12-03 `e3f698b` 3.0.0: gebelik/menopoz modları, örüntüler, sesle kayıt, QR rapor, eczane, widget'lar, RxNorm
- 2026-12-03 `2e5d92b` 2.8.0: cihaz içi Gemini Nano (AICore) ile fotoğraf tanıma ve asistan
- 2026-12-03 `660abba` 2.7.0: erkek sağlık taramaları, fotoğraflı yedek, ATC tabanlı etkileşim kontrolü
- 2026-12-03 `fe93ecd` ReMeNS/ReMaNS 2.6.0: kadın/erkek modu, cinsiyete göre ad ve simge
- 2026-12-03 `5d7bef0` ReMeNS 2.5.0: fotoğraflı ilaç kutusu, otomatik kırpma ve form doldurma, fotoğraflı hatırlatma
- 2026-12-03 `c99d4f0` ReMeNS 2.4.0: kutucuklu ilaç ekranı, büyük yazı tipi, otomatik hatırlatmalar
- 2026-12-03 `331f709` Gerçek TİTCK listesiyle test
- 2026-12-03 `d9a4023` TİTCK ilaç listesi güncellendi
- 2026-12-03 `82e6164` İlaç listesi betiği: data klasörünü oluştur
- 2026-12-03 `f30751c` Güncelleme bilgisi (update.json) eklendi
- 2026-12-03 `5d9fa38` ReMeNS 2.3.0: regl, ilaç ve sağlık takibi; temalar, TİTCK ilaç listesi, otomatik güncelleme
