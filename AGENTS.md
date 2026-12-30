# AKLIMDA: yapay zekâ talimatları

Bu depoda çalışan her yapay zekâ (Claude ya da başkası) ve geliştirici için. İşe başlamadan önce **[DEVIR_TESLIM.md](DEVIR_TESLIM.md)** dosyasını oku: amaç, mimari, kararlar, yayın yolu, açık işler ve geçmiş orada.

## Bu depoya özel kurallar

- **`main`'deki `release/` klasörü canlı yayındır:** `update.json` ya da `AKLIMDA.apk` değişirse telefonlar günceller. Sahibi istemeden dokunma; imzasını yayındaki APK ile karşılaştırmadan APK koyma.
- İmza anahtarı depoda yoktur; GitHub gizli değeri `IMZA_PAKETI` içindedir, yedeği sahibinin Drive'ındadır. Yayın yalnız "Sürümü imzala ve yayınla" iş akışıyla ve sahibi isteyince yapılır. Yeni anahtar üretme.
- Paket adı `com.virtus.remens` ve imza değişmez.
- **Alarm ve bildirimler mutlaka çalmalı:** `notify/` ve `prayer/` değişikliklerinde açılış, yeniden başlatma, pil kısıtı ve tam ekran izni yollarını koru.
- Yeni arayüz metnini `L.t("...")` ile yaz, İngilizcesini `data/En.kt`ye ekle. Kullanıcıya görünen değişiklikte `edu/Guide.kt` kılavuzunu güncelle.
- Sağlık verisi telefondan izinsiz çıkmaz; yeni ağ isteği eklemeden önce sahibine sor. Tıbbi iddia ekleme.
- Ekranlar yaşlılar için okunaklı ve sade kalmalı. Google Play yayını sahibi söyleyene kadar yok.

## Genel çalışma kuralları (proje sahibinin kalıcı istekleri)

- Türkçe konuş ve yaz: yanıtlar, arayüz metinleri, belgeler, commit mesajları. Yanıtlar kısa ve öz olsun.
- İstenmeyen hiçbir şeyi yapma. Kapsam dışı değişiklik ya da "önlem olarak" müdahale gerekiyorsa önce bildir, onay bekle.
- İstek belirsizse yanlış yöne iş yapmak yerine önce tek kısa soru sor.
- Tasarruflu ilerle: az adım, az araç çağrısı, aynı dosyayı tekrar okuma, uzun günlüklerden yalnız ilgili satırları süz. GitHub Actions kotasını da boşa harcama. İstenmedikçe alt ajan başlatma.
- Dosyanın tamamını yeniden yazma, yalnız değişen kısmı değiştir. Basit ve hızlı test yeter; çalışan özellik bozulmasın.
- Uzun işlerde her aşama bitince kısaca raporla. Denenmeyen şeyi "denenmedi" diye söyle, çalıştığını varsayma.
- Yayın, dışarıya açılan ya da geri alınamayan her adım için sahibinin açık isteğini bekle (bu depoya özel yayın kuralı yukarıda).
- İmza anahtarları ve parolaları depoya girmez; depo dışında, sahibinin belirlediği tek ortak yerde durur. Anahtar üretme, değiştirme ya da taşıma işini sahibine sormadan yapma.

## Devir belgesini güncel tut (zorunlu)

`DEVIR_TESLIM.md` her an başka birine ya da başka bir yapay zekâya devredilecek kadar güncel olmalı. Kod, ayar, sürüm, karar, vazgeçilen fikir, bulunan hata: her iş, belgesi **aynı işin içinde** güncellenmeden bitmiş sayılmaz.

1. **İş günlüğü** bölümünün en üstüne tarihli bir kayıt ekle: ne istendi, ne yapıldı, neden öyle yapıldı, nasıl denendi, ne denenmedi, sürüm ve commit.
2. İşin değiştirdiği öteki bölümleri de düzelt: şu anki durum, mimari, derleme ve yayın, kararlar, bilinen sorunlar, açık işler.
3. Belgenin başındaki "Son güncelleme" tarihini değiştir.
4. Belge ile kod çelişirse kod esastır: kodu doğrula, belgeyi düzelt.
5. Yalnız belge değişen commit'in mesajına `[skip ci]` ekle ki derleme ya da yayın başlamasın.

Belgelere ve commit'lere asla yazılmaz: parola, anahtar, erişim kodu, gizli değerlerin içeriği, e-posta, telefon, ev ağına ait adres, özel bulut bağlantısı, kişisel bilgi. Gizli değerin yalnız **adı** yazılabilir.
