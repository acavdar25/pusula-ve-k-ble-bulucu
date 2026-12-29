/**
 * Günün Ayeti/Hadisi, Hicrî tabanlı Dini Günler Takvimi ve Zikirmatik şablonları.
 */

export const ZIKIR_PRESETS = [
  { id: 'subhanallah', title: 'Sübhanallah', arabic: 'سُبْحَانَ اللّٰهِ', meaning: 'Allah her türlü eksiklikten münezzehtir', defaultTarget: 33 },
  { id: 'elhamdulillah', title: 'Elhamdülillah', arabic: 'اَلْحَمْدُ لِلّٰهِ', meaning: 'Hamd yalnızca Allah’a mahsustur', defaultTarget: 33 },
  { id: 'allahuekber', title: 'Allahu Ekber', arabic: 'اَللّٰهُ أَكْبَرُ', meaning: 'Allah en büyüktür', defaultTarget: 33 },
  { id: 'tevhid', title: 'Lâ ilâhe illallah', arabic: 'لَا إِلٰهَ إِلَّا اللّٰهُ', meaning: 'Allah’tan başka ilah yoktur', defaultTarget: 100 },
  { id: 'istigfar', title: 'Estağfirullah', arabic: 'أَسْتَغْفِرُ اللّٰهَ', meaning: 'Allah’tan bağışlanma dilerim', defaultTarget: 100 },
  { id: 'salavat', title: 'Allahümme salli alâ Muhammed', arabic: 'اَللّٰهُمَّ صَلِّ عَلٰى مُحَمَّدٍ', meaning: 'Efendimize salât ve selam olsun', defaultTarget: 100 }
];

export const KAZA_KEYS = [
  { key: 'sabah', label: 'Sabah' },
  { key: 'ogle', label: 'Öğle' },
  { key: 'ikindi', label: 'İkindi' },
  { key: 'aksam', label: 'Akşam' },
  { key: 'yatsi', label: 'Yatsı' },
  { key: 'vitir', label: 'Vitir' }
];

export const DAILY_INSPIRATIONS = [
  { text: 'Yaratan Rabbinin adıyla oku!', source: 'Alak Suresi, 1', type: 'Ayet' },
  { text: 'Şüphesiz namaz, müminler üzerine vakitleri belirlenmiş bir farzdır.', source: 'Nisâ Suresi, 103', type: 'Ayet' },
  { text: 'Bilesiniz ki, kalpler ancak Allah’ı anmakla huzur bulur.', source: 'Ra’d Suresi, 28', type: 'Ayet' },
  { text: 'Şüphesiz zorlukla beraber bir kolaylık vardır.', source: 'İnşirah Suresi, 5', type: 'Ayet' },
  { text: 'Rabbim! İlmimi artır.', source: 'Tâhâ Suresi, 114', type: 'Ayet' },
  { text: 'Bana dua edin, duanıza icabet edeyim.', source: 'Mü’min Suresi, 60', type: 'Ayet' },
  { text: 'Sabır ve namaz ile Allah’tan yardım isteyin.', source: 'Bakara Suresi, 45', type: 'Ayet' },
  { text: 'Allah hiçbir kimseye güç yetireceğinden fazlasını yüklemez.', source: 'Bakara Suresi, 286', type: 'Ayet' },
  { text: 'Nerede olursanız olun, O sizinle beraberdir.', source: 'Hadîd Suresi, 4', type: 'Ayet' },
  { text: 'Ey iman edenler! Allah’ı çokça zikredin.', source: 'Ahzâb Suresi, 41', type: 'Ayet' },
  { text: 'Şükrederseniz elbette size nimetimi artırırım.', source: 'İbrahim Suresi, 7', type: 'Ayet' },
  { text: 'Kullarım sana beni sorduğunda, bilsinler ki ben çok yakınım.', source: 'Bakara Suresi, 186', type: 'Ayet' },
  { text: 'Ameller ancak niyetlere göredir.', source: 'Buhârî, Bed’ü’l-Vahy, 1', type: 'Hadis' },
  { text: 'Sizin en hayırlınız, Kur’an’ı öğrenen ve öğretendir.', source: 'Buhârî, Fezâilü’l-Kur’ân, 21', type: 'Hadis' },
  { text: 'Kolaylaştırınız, zorlaştırmayınız; müjdeleyiniz, nefret ettirmeyiniz.', source: 'Buhârî, İlim, 11', type: 'Hadis' },
  { text: 'Temizlik imanın yarısıdır.', source: 'Müslim, Tahâret, 1', type: 'Hadis' },
  { text: 'Güzel söz sadakadır.', source: 'Buhârî, Edeb, 34', type: 'Hadis' },
  { text: 'İnsanların en hayırlısı, insanlara faydalı olandır.', source: 'Taberânî, el-Mu’cemü’l-Evsat', type: 'Hadis' },
  { text: 'Namaz dinin direğidir.', source: 'Tirmizî, Îmân, 8', type: 'Hadis' },
  { text: 'Kulun Rabbine en yakın olduğu an, secde halidir.', source: 'Müslim, Salât, 215', type: 'Hadis' },
  { text: 'Allah’a en sevimli amel, az da olsa devamlı olanıdır.', source: 'Buhârî, Rikâk, 18', type: 'Hadis' },
  { text: 'Tebessüm etmek sadakadır.', source: 'Tirmizî, Birr, 36', type: 'Hadis' },
  { text: 'Dua, ibadetin özüdür.', source: 'Tirmizî, Deavât, 1', type: 'Hadis' },
  { text: 'Kim bir hayra vesile olursa, onu yapan gibi sevap alır.', source: 'Müslim, İmâre, 133', type: 'Hadis' }
];

export function getInspirationForDate(date = new Date(), offset = 0) {
  const startOfYear = new Date(date.getFullYear(), 0, 0);
  const dayOfYear = Math.floor((date - startOfYear) / 86400000);
  const len = DAILY_INSPIRATIONS.length;
  const idx = (((dayOfYear + offset) % len) + len) % len;
  return DAILY_INSPIRATIONS[idx];
}

function getHijriNumericParts(date) {
  try {
    const parts = new Intl.DateTimeFormat('en-u-ca-islamic-umalqura', {
      day: 'numeric',
      month: 'numeric',
      year: 'numeric'
    }).formatToParts(date);
    return {
      day: Number(parts.find(p => p.type === 'day')?.value),
      month: Number(parts.find(p => p.type === 'month')?.value),
      year: Number(parts.find(p => p.type === 'year')?.value)
    };
  } catch {
    return null;
  }
}

/**
 * Önümüzdeki 370 gün içindeki kandil, Ramazan, bayram ve mübarek günleri Hicrî takvimden hesaplar.
 */
export function getUpcomingReligiousDays(fromDate = new Date()) {
  const specs = [
    { m: 1, d: 1, name: 'Hicrî Yılbaşı', hijri: '1 Muharrem' },
    { m: 1, d: 10, name: 'Aşure Günü', hijri: '10 Muharrem' },
    { m: 3, d: 12, name: 'Mevlid Kandili', hijri: '12 Rebiülevvel' },
    { m: 7, d: 1, name: 'Üç Ayların Başlangıcı', hijri: '1 Recep' },
    { m: 7, d: 27, name: 'Miraç Kandili', hijri: '27 Recep' },
    { m: 8, d: 15, name: 'Berat Kandili', hijri: '15 Şaban' },
    { m: 9, d: 1, name: 'Ramazan Başlangıcı', hijri: '1 Ramazan' },
    { m: 9, d: 27, name: 'Kadir Gecesi', hijri: '27 Ramazan' },
    { m: 10, d: 1, name: 'Ramazan Bayramı (1. Gün)', hijri: '1 Şevval' },
    { m: 12, d: 9, name: 'Arefe Günü', hijri: '9 Zilhicce' },
    { m: 12, d: 10, name: 'Kurban Bayramı (1. Gün)', hijri: '10 Zilhicce' }
  ];

  const base = new Date(fromDate.getFullYear(), fromDate.getMonth(), fromDate.getDate());
  const seen = new Set();
  const events = [];

  for (let i = 0; i <= 375; i++) {
    const dt = new Date(base.getFullYear(), base.getMonth(), base.getDate() + i);
    const h = getHijriNumericParts(dt);
    if (!h || !h.month || !h.day) continue;

    if (h.month === 7 && h.day >= 1 && h.day <= 7 && dt.getDay() === 4) {
      const k = `regaib_${h.year}`;
      if (!seen.has(k)) {
        seen.add(k);
        events.push({ name: 'Regaib Kandili', hijriLabel: `${h.day} Recep ${h.year}`, date: dt, daysUntil: i });
      }
    }

    for (const s of specs) {
      if (h.month === s.m && h.day === s.d) {
        const k = `${s.m}_${s.d}_${h.year}`;
        if (!seen.has(k)) {
          seen.add(k);
          events.push({ name: s.name, hijriLabel: `${s.hijri} ${h.year}`, date: dt, daysUntil: i });
        }
      }
    }
  }
  return events.sort((a, b) => a.daysUntil - b.daysUntil);
}
