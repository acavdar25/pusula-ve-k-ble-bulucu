/**
 * Doğrulanmış çevrimdışı içerik arşivi:
 * - Kur'an-ı Kerim Ayetleri: Diyanet İşleri Başkanlığı Meali
 * - Hadis-i Şerifler: Kütüb-i Sitte (Sahîh-i Buhârî, Sahîh-i Müslim, Sünen-i Tirmizî, Sünen-i İbn Mâce)
 * - Hicrî tabanlı Dini Günler Takvimi ve Zikirmatik şablonları.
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

export const DAILY_VERSES = [
  { text: 'Yaratan Rabbinin adıyla oku!', source: 'Alak Suresi, 1 • Diyanet Meali', type: 'Ayet' },
  { text: 'Şüphesiz namaz, müminler üzerine vakitleri belirlenmiş bir farzdır.', source: 'Nisâ Suresi, 103 • Diyanet Meali', type: 'Ayet' },
  { text: 'Bilesiniz ki, kalpler ancak Allah’ı anmakla huzur bulur.', source: 'Ra’d Suresi, 28 • Diyanet Meali', type: 'Ayet' },
  { text: 'Şüphesiz zorlukla beraber bir kolaylık vardır.', source: 'İnşirah Suresi, 5 • Diyanet Meali', type: 'Ayet' },
  { text: 'Rabbim! İlmimi artır.', source: 'Tâhâ Suresi, 114 • Diyanet Meali', type: 'Ayet' },
  { text: 'Bana dua edin, duanıza icabet edeyim.', source: 'Mü’min Suresi, 60 • Diyanet Meali', type: 'Ayet' },
  { text: 'Sabır ve namaz ile Allah’tan yardım isteyin.', source: 'Bakara Suresi, 45 • Diyanet Meali', type: 'Ayet' },
  { text: 'Allah, bir kimseyi ancak gücünün yettiği şeyle yükümlü kılar.', source: 'Bakara Suresi, 286 • Diyanet Meali', type: 'Ayet' },
  { text: 'Nerede olursanız olun, O sizinle beraberdir.', source: 'Hadîd Suresi, 4 • Diyanet Meali', type: 'Ayet' },
  { text: 'İyilikle kötülük bir olmaz. Kötülüğü en güzel bir şekilde sav.', source: 'Fussilet Suresi, 34 • Diyanet Meali', type: 'Ayet' },
  { text: 'Ey iman edenler! Allah’ı çokça zikredin.', source: 'Ahzâb Suresi, 41 • Diyanet Meali', type: 'Ayet' },
  { text: 'Eğer şükrederseniz, elbette size (nimetimi) artırırım.', source: 'İbrahim Suresi, 7 • Diyanet Meali', type: 'Ayet' },
  { text: 'Kullarım, beni senden sorarlarsa, (bilsinler ki) gerçekten ben (onlara çok) yakınım.', source: 'Bakara Suresi, 186 • Diyanet Meali', type: 'Ayet' },
  { text: 'Rabbimiz! Bize dünyada da iyilik ver, ahirette de iyilik ver ve bizi ateş azabından koru.', source: 'Bakara Suresi, 201 • Diyanet Meali', type: 'Ayet' },
  { text: 'Namazı dosdoğru kılın, zekâtı verin ve rükû edenlerle birlikte rükû edin.', source: 'Bakara Suresi, 43 • Diyanet Meali', type: 'Ayet' },
  { text: 'Şüphesiz Allah, sabredenlerle beraberdir.', source: 'Bakara Suresi, 153 • Diyanet Meali', type: 'Ayet' },
  { text: 'Muhakkak ki namaz, hayâsızlıktan ve kötülükten alıkoyar.', source: 'Ankebût Suresi, 45 • Diyanet Meali', type: 'Ayet' },
  { text: 'Öyleyse siz beni anın ki ben de sizi anayım. Bana şükredin, nankörlük etmeyin.', source: 'Bakara Suresi, 152 • Diyanet Meali', type: 'Ayet' },
  { text: 'Kim Allah’a tevekkül ederse, O kendisine yeter.', source: 'Talâk Suresi, 3 • Diyanet Meali', type: 'Ayet' },
  { text: 'Şüphesiz Allah, adaleti, iyilik yapmayı ve yakınlara yardım etmeyi emreder.', source: 'Nahl Suresi, 90 • Diyanet Meali', type: 'Ayet' }
];

export const DAILY_HADITHS = [
  { text: 'Ameller ancak niyetlere göredir. Herkese niyet ettiği şey vardır.', source: 'Sahîh-i Buhârî, Bed’ü’l-Vahy, 1', type: 'Hadis' },
  { text: 'Sizin en hayırlınız, Kur’an’ı öğrenen ve öğretendir.', source: 'Sahîh-i Buhârî, Fezâilü’l-Kur’ân, 21', type: 'Hadis' },
  { text: 'Kolaylaştırınız, zorlaştırmayınız; müjdeleyiniz, nefret ettirmeyiniz.', source: 'Sahîh-i Buhârî, İlim, 11', type: 'Hadis' },
  { text: 'Temizlik imanın yarısıdır.', source: 'Sahîh-i Müslim, Tahâret, 1', type: 'Hadis' },
  { text: 'Güzel söz sadakadır.', source: 'Sahîh-i Buhârî, Edeb, 34', type: 'Hadis' },
  { text: 'Namaz dinin direğidir.', source: 'Sünen-i Tirmizî, Îmân, 8', type: 'Hadis' },
  { text: 'Kulun Rabbine en yakın olduğu an, secde halidir. O halde secdede çok dua ediniz.', source: 'Sahîh-i Müslim, Salât, 215', type: 'Hadis' },
  { text: 'İki nimet vardır ki insanların çoğu bunda aldanmıştır: Sağlık ve boş vakit.', source: 'Sahîh-i Buhârî, Rikâk, 1', type: 'Hadis' },
  { text: 'Mümin, insanların canları ve malları konusunda kendisinden emin oldukları kimsedir.', source: 'Sünen-i Tirmizî, Îmân, 12', type: 'Hadis' },
  { text: 'Merhamet etmeyene merhamet olunmaz.', source: 'Sahîh-i Buhârî, Edeb, 18', type: 'Hadis' },
  { text: 'Allah’a en sevimli amel, az da olsa devamlı olanıdır.', source: 'Sahîh-i Buhârî, Rikâk, 18', type: 'Hadis' },
  { text: 'Kardeşinin yüzüne tebessüm etmen senin için bir sadakadır.', source: 'Sünen-i Tirmizî, Birr, 36', type: 'Hadis' },
  { text: 'İlim talep etmek her Müslümana farzdır.', source: 'Sünen-i İbn Mâce, Mukaddime, 17', type: 'Hadis' },
  { text: 'Dua, ibadetin özüdür.', source: 'Sünen-i Tirmizî, Deavât, 1', type: 'Hadis' },
  { text: 'Kim bir hayra vesile olursa, onu yapan gibi sevap alır.', source: 'Sahîh-i Müslim, İmâre, 133', type: 'Hadis' },
  { text: 'Hiçbiriniz kendisi için istediğini mümin kardeşi için de istemedikçe kâmil iman etmiş olmaz.', source: 'Sahîh-i Buhârî, Îmân, 7', type: 'Hadis' },
  { text: 'Müslüman, dilinden ve elinden diğer Müslümanların güvende olduğu kimsedir.', source: 'Sahîh-i Buhârî, Îmân, 4', type: 'Hadis' },
  { text: 'Beş vakit namaz ve bir cuma diğer cumaya kadar, büyük günahlardan kaçınıldıkça aradaki günahlara kefarettir.', source: 'Sahîh-i Müslim, Tahâret, 16', type: 'Hadis' },
  { text: 'Allah’ım! Faydasız ilimden, ürpermeyen kalpten, doymayan nefisten ve kabul olunmayan duadan sana sığınırım.', source: 'Sahîh-i Müslim, Zikir, 73', type: 'Hadis' },
  { text: 'Kıyamet gününde müminin mizanında güzel ahlaktan daha ağır hiçbir şey bulunmayacaktır.', source: 'Sünen-i Tirmizî, Birr, 62', type: 'Hadis' }
];

export const DAILY_INSPIRATIONS = [...DAILY_VERSES, ...DAILY_HADITHS];

function dayOfYear(date) {
  const startOfYear = new Date(date.getFullYear(), 0, 0);
  return Math.floor((date - startOfYear) / 86400000);
}

export function getVerseForDate(date = new Date(), offset = 0) {
  const len = DAILY_VERSES.length;
  const idx = (((dayOfYear(date) + offset) % len) + len) % len;
  return DAILY_VERSES[idx];
}

export function getHadithForDate(date = new Date(), offset = 0) {
  const len = DAILY_HADITHS.length;
  const idx = (((dayOfYear(date) + offset) % len) + len) % len;
  return DAILY_HADITHS[idx];
}

export function getInspirationForDate(date = new Date(), offset = 0) {
  const len = DAILY_INSPIRATIONS.length;
  const idx = (((dayOfYear(date) + offset) % len) + len) % len;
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
