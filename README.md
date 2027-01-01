# AKLIMDA (eski adı ReMeNS)

<img src="release/icon.png" width="96">

**İndir:** [AKLIMDA.apk (son sürüm)](release/AKLIMDA.apk)

Android regl/döngü takibi, ilaç ve takviye hatırlatıcısı, sağlık takibi. Kotlin + Jetpack Compose, minSdk 26, targetSdk 35. Yapımcı: ViRTuS.

## Derleme
- Android Studio (Meerkat veya üstü) ile `ReMeNS` klasörünü aç; `app` (telefon) ve `wear` (saat) modülleri var.
- Komut satırı: `./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk` ve `wear/build/outputs/apk/release/wear-release.apk`
- Testler: `./gradlew :app:testDebugUnitTest`
- Gereksinim: JDK 17, Android SDK platform 36 (compileSdk 36, targetSdk 35, minSdk 26; saat minSdk 30).

## İmza anahtarı
Sürümler GitHub'daki "Sürümü imzala ve yayınla" iş akışıyla imzalanır; anahtar depoda değil, `IMZA_PAKETI` gizli değerindedir. Ayrıntı: `DEVIR_TESLIM.md` bölüm 6 ve 7.

## Yapı
- `data/` modeller, şifreli depolama (Android Keystore AES-256-GCM), ilaç listesi (~100 kayıt)
- `domain/CycleEngine` tahmin, ovulasyon (takvim, LH, bazal ateş 3-üzeri-6), semptom tahmini, anormallik uyarıları, kişisel kalıplar
- `domain/MedEngine` doz planları (günlük, N saatte bir, haftalık, döngü günü, paket, N günde bir, gerektiğinde), stok, uyum, etkileşim ve güvenlik uyarıları
- `notify/` tam zamanlı alarmlar, bildirim eylemleri (Aldım, Ertele, Atla, +su), açılışta yeniden kurulum, günlük ve haftalık akıllı kontroller
- `ui/` Bugün, Takvim, Günlük kayıt, İlaçlar, Namaz, Analiz, Ayarlar (sekmeli tek sayfa: İlaç, Namaz, Sağlık, Döngü, Bildirim, Kişisel, Güvenlik, Yardım)
- `widget/` ana ekran widget'ı, `report/` doktor için PDF raporu
- `health/` Health Connect, `wear/` saat köprüsü, `scan/` barkod ve metin tanıma, `assistant/`, `importer/`, `edu/`

## 4.5
- **Sabah alarmı ezan saatinde:** Hanefi mezhebine göre güneş doğmadan 60 dk önce (30-90 dk ayarlanır), varsayılan açık; güncelleyenlerde de böyle gelir. İstenirse "İmsakta". Ramazan'da kendiliğinden imsakta; hiçbir zaman imsaktan önce çalmaz. "Vakitten önce" hatırlatması seçilen saate göre kayar. Namaz ekranı, bildirim ve durum kartı ezan saatini ve imsakı ayrı yazar.
- **Ayarlar baştan düzenlendi** (alt menüde "Ben" yerine "Ayarlar"): tüm ayar ve hatırlatmalar tek sayfada, üstte hep görünen büyük sekmelerde. Düğmeler en az 56 dp, satırın tamamına dokunulur, sayılar büyük − / + ile değişir; az kullanılanlar "Gelişmiş" altında. İzin eksikse Bildirim sekmesinde kırmızı ünlem ve her sekmede "Düzeltmek için buraya dokun".
- **Alarm daha sağlam:** vakte saniyeler kala yeniden kurulan alarm artık düşmez; telefon kapalıyken ya da saat değişince kaçan namaz ve ilaç alarmı 30 dk içinde telafi edilir; telefon yeniden başlayıp ekran kilidi açılmamışken de namaz alarmı çalar.
- **Regl ayarları yalnız Döngü sekmesinde**, sekme yalnız döngü takibi açıkken görünür. Kadın kullanıcı döngü takibini ilk kurulumda ya da Ayarlar > Kişisel'den kapatabilir.

## 4.4
- **Sıradaki doz artık saatlerce önceden görünmez:** bildirim alanında yalnız doza 1 saat kala, sessizce, saati ve ilaç adıyla yazar (aynı saattekiler birlikte). Doz işaretlenince ya da saatinden 1 saat sonra kaybolur. Namaz açıksa vakit kartına eklenir.
- Ben > Hatırlatmalar > **Sıradaki ilaç dozu:** "Bildirim alanında göster" (açık/kapalı) ve ondan bağımsız "Sesli bildirim" (Doz saatinde / 1 saat önce / Kapalı).

## 4.3
- **Kalıcı durum bildirimi** (ön plan hizmeti, sessiz): namaz açıksa "🕌 Sıradaki: İkindi 15:22 · 1 sa 12 dk kaldı" + günün vakitleri; kapalıysa "💊 Sıradaki doz", alınan dozlar ve döngü günü. Dakikada bir güncellenir, dokununca ilgili sekme açılır.
- Xiaomi/Oppo/Huawei/Vivo gibi telefonlarda arka planda kapatılmayı önler; açılışta, yeniden başlatmada, her alarmda ve son uygulamalardan kaydırıldığında hizmet yeniden başlar; 30 dk'da bir alarmlar tazelenir.
- Alarm güvenilirliği: "Bildirim alanında sürekli kal" anahtarı ve üreticiye özel "Otomatik başlatma" ekranını açan düğme.

## 4.2
- **İlaç ekleme sihirbazı:** 1) Kutunun fotoğrafını çek (veya adını yaz) → 2) bulunan ilaçlar büyük kartlarla listelenir, doğru olana dokun → 3) "… eklensin mi?": günde kaç kez (1/2/3/gerektiğinde) ve kaç gün (sürekli/5/7/10/14/30), varsayılan sabah-akşam ve sürekli → "Evet, ekle". Uzun form isteğe bağlı ("Ayrıntılı form" / "Saatleri ayarla").
- **Ben sayfası sadeleşti:** üstte mod seçimi, Asistan/Bilgi/Kılavuz kutucukları, izin durumu kartı (tek yerden "Düzelt"); ayarlar açılır-kapanır konu grupları: Profil ve döngü, Hatırlatmalar, Sağlık kayıtları, Görünüm ve dil, Asistan ve yapay zekâ, İlaç listesi, Gizlilik, Yedek ve rapor, Güncelleme ve hakkında.
- Önerilen ayarlar bir kez otomatik açılır: ilaç, stok, randevu ve kırmızı uyarı hatırlatmaları, otomatik güncelleme.

## 4.1
- **Namaz sekmesi** (alt menü): büyük sayaç, büyük ve okunaklı vakit satırları, zile dokunarak vakit bazında alarm aç/kapat, "vakitten önce" ve alarm sesi için büyük düğmeler, "Alarmı dene", Ramazan'da imsak/iftar kartı; ayarlar aynı sayfada.
- **İlaç ekleme tek adım:** "Kutunun fotoğrafını çek" — karekod/barkod, OCR yazı tanıma, TİTCK listesi ve yapay zekâ birlikte çalışır; ekranda ne yapılacağı tek cümleyle yazar, birden çok sonuçta "Bu değil mi?" seçenekleri.

## 4.0.1
- GitHub deposu `lViRTuSl/AKLIMDA` oldu; uygulama güncelleme ve TİTCK listesi adresleri yeni depoya alındı (eski adres yönlendirmeyle çalışmaya devam eder).

## 4.0
- Uygulamanın adı **AKLIMDA** oldu (eski adı ReMeNS / ReMaNS). Paket adı ve imza aynı: eski sürümler otomatik güncelleme ile 4.0'a geçer, veriler korunur.
- Yeni simge: degrade zemin üzerinde onay işaretli zil + bildirim noktası (kadın: pembe-mor, erkek: mavi-turkuaz), Android 13+ tematik simge desteği, yeni bildirim simgesi.
- İndirme: `release/AKLIMDA.apk`.

## 3.1.1
- Namaz alarmı: `setAlarmClock` (Doze/pil tasarrufundan muaf), ses ön plan hizmetinde alarm akışından çalınır (bildirim kanalı kapalı olsa da), kilit ekranında tam ekran "Sustur" ekranı, titreşim, ses %70'in altındaysa geçici yükseltme, süre 1/3/5/10 dk.
- Ses seçimi: sistem sesleri veya kendi ses dosyan (ezan kaydı).
- "Alarm güvenilirliği": bildirim izni, kanal, tam zamanında alarm, pil kısıtlaması, tam ekran izni, alarm ses seviyesi — tek dokunuşla düzeltme; "Test alarmı (10 sn)". Bugün ekranında uyarı.
- Hızlı açılış (QUICKBOOT) sonrası yeniden kurulum; 30 dk'dan geç kalan vakitte sessiz bildirim.

## 3.1
- **Namaz vakitleri (isteğe bağlı):** Ben > Namaz vakitleri (açılır/kapanır). Vakitler Diyanet İşleri resmî tablosundan (ezanvakti.emushaf.net), internet yoksa Diyanet yöntemiyle cihazda hesaplanır (imsak 18°, yatsı 17°, temkinli; test: İstanbul tablosuyla ±1 dk).
- Konum 6 saatte bir güncellenir (GPS/ağ; istenirse arka plan izni, ya da elle şehir/ilçe). Konumdan Diyanet ilçesi otomatik bulunur.
- Hatırlatma: vakit seçimi, vaktinde ve 15/30 dk önce, alarm sesi (kanal sesinden kendi ezan kaydını seçebilirsin), "Sustur" düğmesi, regl günlerinde isteğe bağlı sessiz.
- Ramazan (Diyanet hicri takvimi): sahur (30/45/60/90 dk önce), imsak ve iftar hatırlatmaları; Bugün ekranında iftara/imsaka geri sayım.

## 3.0.1
- Kullanma kılavuzuna 2.7–3.0 özellikleri için 11 yeni bölüm (TR/EN).

## 3.0
- **Mod seçimi** (Ben ekranının en üstünde): Döngü · Gebelik · Menopoz.
- **Gebelik modu:** trimester, haftalık bebek boyutu, T.C. Sağlık Bakanlığı rehberine göre doğum öncesi kontrol takvimi (işaretlenebilir, haftası gelince bildirim); riskli ilaç uyarıları otomatik.
- **Menopoz modu:** sıcak basması / gece terlemesi / uyku kalitesi kaydı, haftalık eğilim, 12 ay sayacı, menopoz sonrası kanama uyarısı.
- **Akıllı tahmin:** aykırı döngüler ayıklanır, kişisel luteal faz LH/BBT kayıtlarından öğrenilir, tahmin "%80 olasılıkla A – B" aralığıyla gösterilir.
- **Kişisel örüntüler:** "Baş ağrısı reglden ~2 gün önce artıyor", uyku/alkol/su/kafein ilişkileri; Nano ile yorum.
- **Sesle kayıt:** "Başım ağrıyor, parol içtim, 2 bardak su" → semptom, ağrı, ilaç dozu, su, regl başlangıcı; kurallar + cihazdaki Gemini Nano, kaydetmeden önce onay.
- **Doktor raporu:** PDF'e örüntüler, tüm etkileşim uyarıları, gebelik/menopoz/tarama bölümleri ve QR; uygulamada "QR ile doktora göster".
- **Eczane:** reçete bitiş tarihi, stok/reçete bildirimlerinde "Yakın eczane" düğmesi, Bugün ekranında eczane kartı.
- **Kilit ekranı:** gizli modda da Aldım/Ertele/Atla düğmeleri; isteğe bağlı tam ekran alarm.
- **Widget'lar:** Sıradaki doz ve Döngü günü (2x1, Android 12+ Material You renkleri).
- **Uluslararası ilaç kaynağı:** ABD NLM RxNorm/RxClass — TİTCK'da olmayan ilaçlarda etken madde ve ATC sınıfı.

## 2.8
- Cihazdaki Gemini Nano (Android AICore, ML Kit GenAI Prompt API) desteği. Ben > Asistan ve yapay zekâ > "Cihazdaki Gemini Nano".
- İlaç kutusu fotoğrafı: barkod yoksa fotoğraf + OCR metni Nano'ya verilir; ad, etken madde, doz, form ve son kullanma tarihi çıkarılır, sonuç TİTCK listesiyle eşleştirilir (ATC dahil). Veri telefondan çıkmaz.
- Asistan: bulut Gemini kapalıyken cihaz içi Nano yanıtlar.
- Google kuralı gereği Nano yalnızca uygulama ön plandayken çalışır; arka plan işleri kuyruğa alınır, uygulama açılınca işlenir. Model indirme/ısıtma açılışta otomatik.
- Sıra: TİTCK listesi → Gemini Nano → bulut Gemini → yerel liste. Desteklemeyen telefonlarda eski davranış sürer.
- Kotlin 2.3.21'e yükseltildi.

## 2.7
- Erkekler için yaşa göre sağlık taramaları (Ben > Sağlık kayıtları > Sağlık taramaları): tansiyon, kolesterol, kan şekeri, kolon kanseri, PSA, genel kontrol; ayın 1'inde zamanı gelenler hatırlatılır, Bugün ekranında kart.
- Şifreli yedek artık ilaç kutusu fotoğraflarını da içerir (eski yedekler okunmaya devam eder).
- ATC sınıfına dayalı etkileşim kontrolü: aynı sınıf ilaç, antikoagülan/antiagregan + NSAİİ, serotonerjik ilaçlar, QT uzatanlar, emilim etkileşimleri, doğum kontrolü + enzim indükleyiciler, benzodiazepin + opioid, ACE/ARB etkileşimleri, lityum, PDE5 + nitrat/alfa bloker, klaritromisin + statin, PPI + klopidogrel, metotreksat, allopürinol, varfarin + antibiyotik, gebelikte riskli sınıflar. İlaçların ATC kodu TİTCK listesinden otomatik bulunur.

## 2.6
- İlk kurulumda kadın / erkek seçimi. Kadın: ReMeNS adı, pembe damla simgesi, tüm özellikler. Erkek: ReMaNS adı, mavi damla simgesi; regl/döngü takibi kapalı (Takvim sekmesi, kanama, doğurganlık, döngü uyarıları ve hatırlatmaları gizli), ilaç, takviye, su, egzersiz, sağlık takibi açık.
- Ayarlar > Profil: kullanıcı türü ve "Regl / döngü takibi" anahtarı; simge ve ad anında değişir (activity-alias).

## 2.5
- Kutu fotoğrafı (tam çözünürlük): metin/barkod alanına göre otomatik kırpma, fotoğraftan barkod ve ilaç adı tanıma; TİTCK listesi veya Gemini web aramasıyla ticari ad ve etkin madde forma otomatik doldurulur.
- Fotoğraf uygulama içinde şifreli saklanır (`med_photos/`); ilaç silinince fotoğrafı da silinir.
- İlaç hatırlatma bildiriminde fotoğraf; bildirime dokununca büyük fotoğraflı "Aldım / Ertele / Atla" ekranı.

## 2.4
- İlaç ekranı kutucuklu (tile) tasarım: günlük ilerleme halkası, kategoriye göre renkli doz kutuları, tek dokunuşla "aldım".
- Uygulama genelinde daha büyük ve dolgun yazı tipi.
- Tüm planlı ilaçlar için hatırlatma otomatik; işaretlenmeyen doz 30 dk sonra bir kez daha hatırlatılır.

## 2.3
- 5 tema (Gül, Gün batımı, Okyanus, Lavanta, Gece/koyu) + Sistem; Ben > Görünüm ve ilk kurulumda seçilir. Renkli degrade ana ekran, yuvarlak modern kartlar.
- TİTCK "Ruhsatlı Beşeri Tıbbi Ürünler Listesi" uygulama tarafından otomatik indirilir (30 günde bir). Ulaşılamazsa GitHub'daki `data/ilac_listesi.tsv` kullanılır; bu dosyayı `.github/workflows/ilac-listesi.yml` her hafta günceller.
- GitHub'dan otomatik güncelleme: uygulama `release/update.json` dosyasını kontrol eder, yeni sürümde `release/AKLIMDA.apk`'yı indirip kurulum ekranını açar.

### Yeni sürüm yayımlama
1. `app/build.gradle.kts` içinde `versionCode` ve `versionName`'i artır, sürüm notunu `tools/surum_notu.json` içine yaz, `main`'e gönder.
2. GitHub'da "Sürümü imzala ve yayınla" iş akışını çalıştır; imzalar, imzayı yayındakiyle karşılaştırır ve `release/` klasörünü günceller.

## 2.2
- Hibrit karekod/barkod ile ilaç bulma: cihazdaki TİTCK ilaç listesi (Excel/CSV, Ben > İlaç listesi) + Gemini ile Google Arama (kullanıcının API anahtarı) + "Web'de ara". Sonuçlar kullanıcıya seçenek olarak sunulur.
- Sade ilaç ekleme: ad, doz, günde kaç kez, kaç gün; diğer ayarlar "Gelişmiş" altında.
- Wear OS saat uygulaması şimdilik durduruldu (`wear` modülü derlemeye dahil değil; `settings.gradle.kts` içinde yeniden açılabilir).
- Not: ilacrehberi.com gibi siteler robots.txt ile otomatik erişimi yasakladığı için doğrudan kazıma yapılmaz.

## 2.1
- Uygulama içi kullanma kılavuzu (Ben > Kullanma kılavuzu, Bugün > Yardım)

## 2.0 ile gelenler
- Çoklu profil (ayrı şifreli dosyalar, tüm profillerin hatırlatmaları çalışır)
- Health Connect: adım, uyku, kilo, nabız okuma; regl kayıtları iki yönlü
- Wear OS saat uygulaması (`wear` modülü): bugünkü dozlar, su, döngü özeti; saatten "Aldım" ve "+su"
- Barkod (Google kod tarayıcı, ilaç karekodundan GTIN) ve kutu fotoğrafından cihaz içi metin tanıma ile ilaç ekleme
- Asistan: cihaz içi kural tabanlı yanıtlar + isteğe bağlı Gemini (kullanıcının kendi API anahtarıyla, anonim özet)
- Otomatik haftalık şifreli yedek (seçilen dosyaya; Google Drive dahil)
- Clue / Flo JSON ve CSV'den regl geçmişi içe aktarma
- Partner/aile ile seçmeli özet paylaşımı (sunucusuz)
- 15 yazılık bilgi kütüphanesi (TR/EN)
- İngilizce dil (sistem / Türkçe / English)

## Dil desteği
Türkçe metinler anahtardır; `L.t("...")` / `L.tf("... {0}", x)` İngilizce seçiliyse `data/En.kt` sözlüğünden çevirir. Yeni metin eklerken `En.kt`'ye karşılığını ekle.

## Önemli
İlaç etkileşim kuralları yaygın bilinen örneklerdir, tam bir veritabanı değildir. Yayından önce bir eczacı veya hekim tarafından gözden geçirilmeli ve lisanslı bir etkileşim veritabanı ile genişletilmelidir. Uygulama tıbbi cihaz değildir, doğum kontrol yöntemi olarak sunulmamalıdır.
