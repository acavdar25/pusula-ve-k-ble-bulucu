# İkra — Pusula, Kıble Bulucu ve Namaz Vakitleri (v2.1.0)

*Yaratan Rabbinin adıyla...* Konumunuza göre doğru namaz vakitlerini, 5 vakte özel gerçek Kâbe (Mescid-i Haram) ezanlarını, otomatik Cuma/namaz sessiz modunu, büyük daire (great-circle) hassasiyetinde Kıble yönünü ve harita destekli pusulayı bir araya getiren Web/PWA ve saf yerel Android (Kotlin + Jetpack Compose) uygulaması.

## Öne Çıkan Özellikler

- **5 Vakte Özel 5 Farklı Kâbe (Mescid-i Haram) Müezzini:**
  - **Sabah:** Şeyh Ali Ahmed Molla
  - **Öğle:** Şeyh Abdullah Basnawi
  - **İkindi:** Şeyh Faruk Hadrawi
  - **Akşam:** Şeyh Yunus Hoca
  - **Yatsı:** Şeyh Ali Şakir
  - Her müezzin için hem **Kısa Ezan (18–20 sn açılış tekbirleri)** hem **Uzun Ezan (Tam Ezan)** seçenekleri, Ayarlar’dan vakit bazlı değiştirme ve anında ön dinleme.
- **Farklı Bildirim Sesleri ve Akıllı Uyarılar:**
  - **Hicaz Makamı Melodisi**, **Kristal Huzur Çanı**, **Dingin Armonik Tını**, **Telefon Bildirim Sesi** ve **Sadece Titreşim** modları.
  - Vakit öncesi ön uyarı (**10 / 15 / 30 dk kala**), **20 dk kala Vakit Çıkış / Kerahat Uyarısı** ve **Cuma Namazı Hatırlatıcısı**.
  - **Cuma Vaktinde ve Namazda Otomatik Sessize Al (Android):** Cuma Öğleden 15 dk önce (veya seçilen her vakitte 15/20/30 dk boyunca) telefonu otomatik sessize alır, süre sonunda eski ses moduna geri döndürür.
- **Uygulama İçi Otomatik Güncelleme:**
  - Android’de açılışta GitHub Releases’tan yeni sürümü otomatik denetler, sürüm notlarıyla uyarı verir ve **“Şimdi Güncelle”** ile APK’yı indirip kurulum ekranını açar.
  - Web/PWA’da yeni sürüm algılandığında tek tıkla güncelleme şeridi gösterir.
- **Tek Ekrana Sığan 3×2 Namaz Vakitleri & Ana Ekran Widget’ı:**
  - Tüm 6 vakit (İmsak, Güneş, Öğle, İkindi, Akşam, Yatsı) tek ekranda, canlı geri sayım, Güneş Yayı, Günün Ayeti/Hadisi ve Android 4×2 Ana Ekran Widget’ı.
- **Kıble Bulucu, Harita Hattı & Yakındaki Camiler:**
  - Gerçek 3B eğim telafili pusula (`TYPE_ROTATION_VECTOR` + `GeomagneticField`), canlı su terazisi, Güneş ile doğrulama ve uydu haritası üzerinde Kâbe’ye altın Kıble hattı + yakın camiler.
- **Zikirmatik / Tesbihat (33-33-33), Kaza Namazı Takibi ve Dini Günler Takvimi:**
  - Titreşimli Zikirmatik, 6 vakit Kaza borç takibi, 30 günlük İmsakiye ve Hicrî Kandil/Ramazan/Bayram geri sayımları.

## Canlı Kullanım & Android APK

- **Web / PWA (Canlı):** https://acavdar25.github.io/pusula-ve-k-ble-bulucu/
- **Android APK (Releases):** https://github.com/acavdar25/pusula-ve-k-ble-bulucu/releases/latest
