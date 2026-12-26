# İkra — Pusula, Kıble Bulucu ve Namaz Vakitleri

*Yaratan Rabbinin adıyla...* Konumunuza göre doğru namaz vakitlerini, büyük daire (great-circle) hassasiyetinde Kıble yönünü ve Güneş destekli pusulayı bir araya getiren Web/PWA ve saf yerel Android (Kotlin) uygulaması.

## Özellikler

- **Konuma Göre Namaz Vakitleri:**
  - Çevrimdışı astronomik hesaplama motoru (Jean Meeus güneş denklemleri) + isteğe bağlı **Diyanet İşleri (Aladhan API)** eşitleme.
  - Sıradaki vakte canlı geri sayım (`SS:DD:SN`) ve gün içindeki güneş konumunu gösteren **Güneş Yayı**.
  - **Hicrî ve Miladî** takvim, günler arası geçiş ve **30 Günlük Aylık İmsakiye** tablosu.
  - **Kerahat vakti** hatırlatıcısı ve vakit bazlı sesli/tarayıcı bildirimleri.
  - Diyanet, MWL, Ümmü’l-Kura, ISNA, Mısır, Karaçi yöntemleri ile Standart (Şâfiî) / Hanefî ikindi seçimi.
- **Kıble Bulucu & Gerçek Donanım Pusulası:**
  - Kâbe’ye (21.4225°K, 39.8262°D) gerçek yön açısı ve kuş uçuşu mesafe (km).
  - **Canlı GPS (`watchPosition`):** Hareket ettikçe koordinat, doğruluk (`±m`), rakım ve ilçe/il bilgisini günceller.
  - **3B Eğim Telafili Gerçek Pusula:** Android `AbsoluteOrientationSensor` (kuaterniyon), iOS `webkitCompassHeading` + doğruluk uyarısı ve `deviceorientationabsolute` üzerinde 3B Euler eğim telafisi.
  - **Gerçek Kuzey (Manyetik Sapma) Düzeltmesi** ve pusula merkezinde gerçek ivmeölçer/jiroskopla çalışan **canlı su terazisi**.
  - Kıble hizalandığında (±4°) görsel onay, titreşim ve hafif sesli geri bildirim.
  - **Güneş ile Kıble Doğrulama:** Gündüz saatlerinde Güneş’in anlık azimutunu kadranda gösterir ve sensör sapması olsa bile Güneş’e göre Kıble yönünü metin olarak tarif eder.
- **Akıllı Konum Yönetimi:**
  - Tek tıkla GPS konum tespiti.
  - Türkiye’nin **81 ili**, önemli ilçeler ve başlıca dünya şehirlerinde Türkçe karakter uyumlu anlık arama.
  - Özel enlem/boylam girişi.
- **Gündüz / Gece Teması ve Çevrimdışı PWA:** Harici derleme adımı gerektirmez; telefon ana ekranına uygulama olarak eklenebilir.

## Yerel Çalıştırma (Web / PWA)

Herhangi bir statik sunucu ile çalıştırabilirsiniz:

```bash
python3 -m http.server 8080
```

Ardından tarayıcıda `http://localhost:8080` adresini açın.

## Saf Yerel Android Uygulaması (`android/`)

`android/` klasöründe **Kotlin + Jetpack Compose (Material 3)** ile yazılmış yerel Android sürümü bulunur:
- Doğrudan Android `SensorManager` (`TYPE_ROTATION_VECTOR` + yerleşik `GeomagneticField` manyetik sapma) ile 3B eğim telafili pusula ve canlı su terazisi.
- `LocationManager` + Türkçe `Geocoder` ile gerçek GPS takibi.
- `AlarmManager` + `NotificationChannel` ile uygulama kapalıyken bile çalışan vakit bildirimleri.
- Hazır kurulum `.apk` dosyasını deponun **Releases** bölümünden indirebilir veya `android/` klasöründe `gradle assembleRelease` komutuyla derleyebilirsiniz.

