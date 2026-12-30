/**
 * İkra v3.0.0 Web/PWA Modülü:
 * - Kur'an-ı Kerim (114 Sure, 30 Cüz, Hatim, Amiri Quran Mushaf hattı, Ayraç, Diyanet/Elmalılı/Vakfı, Ayet Sesli Dinleme)
 * - Cevşen-i Kebir (Büyük 100 Bâb + Küçük Cevşen + İshak Danış Sesli Dinleme + Ayraç)
 * - Namaz Tesbihatı (Kısa & Uzun 5 Vakit + Canlı Sayaç)
 * - Esmâü'l-Hüsnâ (99 İsim), Hisnü'l-Müslim Duaları & Pratik İlmihal
 * - Geniş Günün Ayeti (366 ayet) & Günün Hadisi (500 Riyâzü's-Sâlihîn)
 */

const V3_KEY = 'ikra_v3_prefs';
const SMALL_CEVSEN_BABS = [1, 2, 10, 15, 25, 36, 47, 55, 70, 88, 99, 100, 101];
const SUBHANEKE_AR = 'سُبْحَانَكَ يَا اَللّٰهُ تَعَالَيْتَ يَا رَحْمٰنُ اَجِرْنَا مِنَ النَّارِ بِعَفْوِكَ يَا رَحْمٰنُ';
const SUBHANEKE_TR = "Sübhâneke yâ Allâh, teâleyte yâ Rahmân, ecirnâ mine'n-nâr bi-afvike yâ Rahmân.";
const SUBHANEKE_MEAL = 'Bütün kusurlardan münezzehsin ey Allah! Yücesin ey Rahmân! Affınla bizi Cehennem ateşinden koru ey Rahmân!';

const RECITERS = [
  { id: 'ar.alafasy', label: 'Mişari el-Afâsî' },
  { id: 'ar.abdurrahmaansudais', label: 'Südeys (Kâbe)' },
  { id: 'ar.mahermuaiqly', label: 'Mahir el-Muaykli' },
  { id: 'ar.husary', label: 'Husarî' }
];

const SHORT_TESBIHAT = [
  { t: '1. Selamdan Sonra', ar: 'اَللّٰهُمَّ اَنْتَ السَّلَامُ وَمِنْكَ السَّلَامُ تَبَارَكْتَ يَا ذَا الْجَلَالِ وَالْاِكْرَامِ', tr: 'Allâhümme entes-selâmü ve minkes-selâm, tebârekte yâ zel-celâli vel-ikrâm.', m: "Allah'ım! Esenlik Sendendir; ey celâl ve ikram sahibi Rabbim, Sen yücesin.", c: 1 },
  { t: '2. Âyetel Kürsî (Bakara 255)', ar: 'اَللّٰهُ لَٓا اِلٰهَ اِلَّا هُوَ الْحَىُّ الْقَيُّومُۚ لَا تَاْخُذُهُ سِنَةٌ وَلَا نَوْمٌؕ لَهُ مَا فِى السَّمٰوَاتِ وَمَا فِى الْاَرْضِؕ', tr: "Allâhü lâ ilâhe illâ hüvel hayyül kayyûm. Lâ te'huzühû sinetün ve lâ nevm... Ve hüvel aliyyül azîm.", m: 'Allah, kendisinden başka ilâh olmayandır; diridir, kayyumdur. O yücedir, büyüktür.', c: 1 },
  { t: '3. Sübhânallâh (33 Defa)', ar: 'سُبْحَانَ اللّٰهِ', tr: 'Sübhânallâh', m: 'Allah bütün noksan sıfatlardan münezzehtir.', c: 33 },
  { t: '4. Elhamdülillâh (33 Defa)', ar: 'اَلْحَمْدُ لِلّٰهِ', tr: 'Elhamdülillâh', m: "Bütün hamd ve övgüler Allah'a mahsustur.", c: 33 },
  { t: '5. Allâhü Ekber (33 Defa)', ar: 'اَللّٰهُ اَكْبَرُ', tr: 'Allâhü Ekber', m: 'Allah en büyüktür.', c: 33 },
  { t: '6. Yüzüncü Tevhid & Kısa Dua', ar: 'لَٓا اِلٰهَ اِلَّا اللّٰهُ وَحْدَهُ لَا شَر۪يكَ لَهُۚ لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلٰى كُلِّ شَىْءٍ قَد۪يرٌ', tr: 'Lâ ilâhe illallâhü vahdehû lâ şerîke leh... Rabbenâ âtinâ fid-dünyâ haseneten ve fil-âhireti haseneten ve kınâ azâben-nâr. Âmin.', m: 'Allah birdir, ortağı yoktur. Rabbimiz dünyada ve ahirette iyilik ver, ateş azabından koru.', c: 1 }
];

const LONG_TESBIHAT_EXTRA = {
  sabah: [
    { t: 'Sabah 10x Tevhid', ar: 'لَٓا اِلٰهَ اِلَّا اللّٰهُ وَحْدَهُ لَا شَر۪يكَ لَهُ يُحْي۪ى وَيُم۪يتُ وَهُوَ عَلٰى كُلِّ شَىْءٍ قَد۪يرٌ', tr: 'Lâ ilâhe illallâhü vahdehû lâ şerîke leh yuhyî ve yümîtü ve hüve alâ külli şeyin kadîr.', m: 'Dirilten ve öldüren yalnız Allah’tır (10 defa).', c: 10 },
    { t: 'Sabah 7x Ecirnâ Minennâr', ar: 'اَللّٰهُمَّ اَجِرْنَا مِنَ النَّارِ', tr: "Allâhümme ecirnâ mine'n-nâr.", m: "Allah'ım bizi Cehennem ateşinden koru (7 defa).", c: 7 },
    { t: 'Haşr Suresi Son 3 Ayet', ar: 'هُوَ اللّٰهُ الَّذ۪ى لَٓا اِلٰهَ اِلَّا هُوَۚ عَالِمُ الْغَيْبِ وَالشَّهَادَةِۚ هُوَ الرَّحْمٰنُ الرَّح۪يمُ', tr: 'Hüvallâhüllezî lâ ilâhe illâ hû... (Haşr 22–24)', m: 'O, gaybı ve şehadeti bilen Rahmân ve Rahîm Allah’tır.', c: 1 }
  ],
  ogle: [
    { t: '33x Lâ ilâhe illallâh', ar: 'فَاعْلَمْ اَنَّهُ لَٓا اِلٰهَ اِلَّا اللّٰهُ', tr: 'Fa’lem ennehû lâ ilâhe illallâh (33 defa).', m: 'Bil ki Allah’tan başka ilâh yoktur.', c: 33 },
    { t: 'İsm-i Âzam Duası & Fetih 27–29', ar: 'يَا جَم۪يلُ يَا اَللّٰهُ ٭ يَا قَر۪يبُ يَا اَللّٰهُ ٭ يَا مُج۪يبُ يَا اَللّٰهُ', tr: 'Yâ Cemîlü yâ Allâh, yâ Karîbü yâ Allâh, yâ Mücîbü yâ Allâh... (Öğle sonrası Fetih 27–29 okunur.)', m: 'Güzel isimlerinin hakkı için duamızı kabul buyur.', c: 1 }
  ],
  ikindi: [
    { t: '33x Lâ ilâhe illallâh', ar: 'فَاعْلَمْ اَنَّهُ لَٓا اِلٰهَ اِلَّا اللّٰهُ', tr: 'Fa’lem ennehû lâ ilâhe illallâh (33 defa).', m: 'Bil ki Allah’tan başka ilâh yoktur.', c: 33 },
    { t: 'İsm-i Âzam & Nebe Suresi', ar: 'عَمَّ يَتَسَٓاءَلُونَ ۝ عَنِ النَّبَاِ الْعَظ۪يمِ', tr: 'İkindi namazından sonra Nebe (Amme) Suresi okunması güzel bir âdettir.', m: 'Kur’an sekmesinden 78. Nebe Suresini açabilirsiniz.', c: 1 }
  ],
  aksam: [
    { t: 'Akşam 10x Tevhid', ar: 'لَٓا اِلٰهَ اِلَّا اللّٰهُ وَحْدَهُ لَا شَر۪يكَ لَهُ يُحْي۪ى وَيُم۪يتُ', tr: 'Lâ ilâhe illallâhü vahdehû lâ şerîke leh yuhyî ve yümît (10 defa).', m: 'Akşam namazından sonra 10 kez okunur.', c: 10 },
    { t: 'Akşam 7x Ecirnâ Minennâr', ar: 'اَللّٰهُمَّ اَجِرْنَا مِنَ النَّارِ', tr: "Allâhümme ecirnâ mine'n-nâr (7 defa).", m: "Allah'ım bizi Cehennem ateşinden koru.", c: 7 },
    { t: 'Haşr Suresi Son 3 Ayet', ar: 'هُوَ اللّٰهُ الَّذ۪ى لَٓا اِلٰهَ اِلَّا هُوَ', tr: 'Hüvallâhüllezî lâ ilâhe illâ hû... (Haşr 22–24)', m: 'En güzel isimler O’nundur.', c: 1 }
  ],
  yatsi: [
    { t: '33x Lâ ilâhe illallâh', ar: 'فَاعْلَمْ اَنَّهُ لَٓا اِلٰهَ اِلَّا اللّٰهُ', tr: 'Fa’lem ennehû lâ ilâhe illallâh (33 defa).', m: 'Bil ki Allah’tan başka ilâh yoktur.', c: 33 },
    { t: 'Âmenerrasûlü (Bakara 285–286)', ar: 'اٰمَنَ الرَّسُولُ بِمَٓا اُنْزِلَ اِلَيْهِ مِنْ رَبِّه۪ وَالْمُؤْمِنُونَ', tr: 'Âmener-rasûlü bimâ ünzile ileyhi min rabbihî vel mü’minûn... Va’fü annâ vağfir lenâ verhamnâ.', m: 'Rabbimiz bizi affet, bağışla, bize merhamet et.', c: 1 }
  ]
};

const ILMIHAL_TOPICS = [
  { t: 'Abdestin Farzları (4)', d: '1) Yüzü yıkamak, 2) Elleri dirseklerle beraber yıkamak, 3) Başın 1/4’ünü meshetmek, 4) Ayakları topuklarla yıkamak.' },
  { t: 'Gusül (Boy Abdesti — 3 Farz)', d: '1) Ağza bol su alıp çalkalamak, 2) Burna genze kadar su çekmek, 3) Kuru yer kalmadan bütün bedeni yıkamak.' },
  { t: 'Namazın 12 Farzı', d: 'Dışındaki 6 Şart: Hadesten taharet, necasetten taharet, setr-i avret, istikbal-i kıble, vakit, niyet. İçindeki 6 Rükün: İftitah tekbiri, kıyam, kıraat, rükû, secde, son oturuş.' },
  { t: 'Beş Vakit Rekâtları', d: 'Sabah 4 (2S+2F) • Öğle 10 (4S+4F+2S) • İkindi 8 (4S+4F) • Akşam 5 (3F+2S) • Yatsı 13 (4S+4F+2S+3V).' },
  { t: 'Sehiv Secdesi', d: 'Son oturuşta Tahiyyat’tan sonra sağa selam verip iki secde yapılır; tekrar Tahiyyat, Salli-Bârik, Rabbenâ okunup selam verilir.' },
  { t: 'Kerahat Vakitleri', d: '1) Güneş doğduktan sonra ~45 dk, 2) Öğleden önce ~35 dk (zeval), 3) Akşamdan önce ~45 dk (yalnız o günün ikindi farzı kılınabilir).' },
  { t: 'Oruç & Sünnet Oruçlar', d: 'İmsak’tan Akşam’a kadar niyetli oruç. Unutarak yemek orucu bozmaz. Pazartesi–Perşembe ve Hicrî 13-14-15 (Eyyâm-ı Bîd) faziletli sünnet oruçlardır.' },
  { t: 'Zekât & Fitre', d: '80,18 g altın nisabı üzerinden 1 kamerî yıl geçince %2,5 (1/40) zekât farzdır.' }
];

const DUAS_WEB = [
  { cat: 'Sabah', t: 'Sabah Şükür Duası', ar: 'اَللّٰهُمَّ بِكَ اَصْبَحْنَا وَبِكَ اَمْسَيْنَا وَبِكَ نَحْيَا وَبِكَ نَمُوتُ وَاِلَيْكَ النُّشُورُ', tr: 'Allâhümme bike asbahnâ ve bike emseynâ ve bike nahyâ ve bike nemûtü ve ileyken-nüşûr.', m: "Allah'ım Seninle sabaha eriştik, dönüş yalnız Sanadır. (Tirmizî)" },
  { cat: 'Akşam', t: 'Korunma Duası (3 Defa)', ar: 'بِسْمِ اللّٰهِ الَّذ۪ى لَا يَضُرُّ مَعَ اسْمِه۪ شَىْءٌ فِى الْاَرْضِ وَلَا فِى السَّمَٓاءِ', tr: "Bismillâhillezî lâ yedurru measmihî şey'ün fil ardı ve lâ fis-semâi ve hüves-semîul alîm.", m: 'Adıyla yerde ve gökte hiçbir şeyin zarar veremeyeceği Allah’ın adıyla. (Ebû Dâvûd)' },
  { cat: 'Gece', t: 'Uyku Duası', ar: 'بِاسْمِكَ اللّٰهُمَّ اَمُوتُ وَاَحْيَا', tr: 'Bismikellâhümme emûtü ve ahyâ.', m: "Allah'ım Senin adınla uyur ve Senin adınla uyanırım. (Buhârî)" },
  { cat: 'Cuma', t: 'Cuma Salavatı', ar: 'اَللّٰهُمَّ صَلِّ عَلٰى سَيِّدِنَا مُحَمَّدٍ النَّبِىِّ الْاُمِّىِّ وَعَلٰى اٰلِه۪ وَصَحْبِه۪ وَسَلِّمْ', tr: 'Allâhümme salli alâ seyyidinâ Muhammedin-nebiyyil ümmiyyi ve alâ âlihî ve sahbihî ve sellim.', m: 'Cuma günü Kehf Suresi okumak ve bol salavat getirmek büyük fazilettir.' },
  { cat: 'Günlük', t: 'Şifa Duası', ar: 'اَذْهِبِ الْبَاْسَ رَبَّ النَّاسِ وَاشْفِ اَنْتَ الشَّاف۪ى', tr: "Ezhibil be'se rabben-nâs, veşfi enteş-şâfî lâ şifâe illâ şifâük.", m: 'Ey insanların Rabbi! Hastalığı gider, şifa ver. (Buhârî)' }
];

const ESMA_99_MINI = [
  ['اَللّٰهُ','Allah','Eşi benzeri olmayan tek İlâh',66],['اَلرَّحْمٰنُ','er-Rahmân','Bütün mahlûkata merhamet eden',298],
  ['اَلرَّحِيمُ','er-Rahîm','Ahirette müminlere rahmet eden',258],['اَلْمَلِكُ','el-Melik','Kâinatın gerçek hükümdarı',90],
  ['اَلْقُدُّوسُ','el-Kuddûs','Her eksiklikten münezzeh',170],['اَلسَّلَامُ','es-Selâm','Esenlik ve huzur kaynağı',131],
  ['اَلْمُؤْمِنُ','el-Mü’min','Güven ve emniyet veren',136],['اَلْعَزِيزُ','el-Azîz','Mutlak güç ve izzet sahibi',94],
  ['اَلْخَالِقُ','el-Hâlık','Her şeyi yoktan yaratan',731],['اَلْغَفَّارُ','el-Gaffâr','Günahları çokça bağışlayan',1281],
  ['اَلرَّزَّاقُ','er-Rezzâk','Bütün canlıların rızkını veren',308],['اَلْفَتَّاحُ','el-Fettâh','Hayır kapılarını açan',489],
  ['اَلْعَلِيمُ','el-Alîm','Her şeyi en ince ayrıntısıyla bilen',150],['اَللَّطِيفُ','el-Latîf','Lütuf ve incelik sahibi',129],
  ['اَلْحَفِيظُ','el-Hafîz','Her şeyi koruyup gözeten',998],['اَلْكَرِيمُ','el-Kerîm','İkramı ve cömertliği sonsuz',270],
  ['اَلْمُجِيبُ','el-Mücîb','Duaları kabul eden',55],['اَلْوَدُودُ','el-Vedûd','Kullarını çok seven',20],
  ['اَلْوَكِيلُ','el-Vekîl','Tevekkül edenlerin işini yürüten',66],['اَلْحَيُّ','el-Hayy','Ezelî ve ebedî diri olan',18],
  ['اَلْقَيُّومُ','el-Kayyûm','Kâinatı ayakta tutan',156],['اَلصَّمَدُ','es-Samed','Her şeyin muhtaç olduğu',134],
  ['اَلتَّوَّابُ','et-Tevvâb','Tövbeleri daima kabul eden',409],['اَلْعَفُوُّ','el-Afüvv','Günahları tamamen affeden',156],
  ['اَلنُّورُ','en-Nûr','Gökleri ve gönülleri aydınlatan',256],['اَلْهَادِي','el-Hâdî','Doğru yolu gösteren',20],
  ['اَلسَّبُورُ','es-Sabûr','Çok sabırlı olan',298]
];

function loadV3Prefs() {
  try {
    return {
      bmSurah: 1, bmAyah: 1, meal: 'diyanet', theme: 'sepia', fontPx: 26,
      showTranslit: false, reciter: 'ar.alafasy', hatim: [], cevsenBm: 1,
      ...JSON.parse(localStorage.getItem(V3_KEY) || '{}')
    };
  } catch {
    return { bmSurah: 1, bmAyah: 1, meal: 'diyanet', theme: 'sepia', fontPx: 26, showTranslit: false, reciter: 'ar.alafasy', hatim: [], cevsenBm: 1 };
  }
}

function saveV3Prefs(p) {
  try { localStorage.setItem(V3_KEY, JSON.stringify(p)); } catch {}
}

let v3 = loadV3Prefs();
let quranMeta = null;
let cevsenData = null;
let streamAudio = null;
let streamKey = null;
let dailyVersesPool = null;
let dailyHadithsPool = null;
let v3VerseIdx = 0;
let v3HadithIdx = 0;

function stopStream() {
  if (streamAudio) {
    try { streamAudio.pause(); streamAudio.src = ''; } catch {}
    streamAudio = null;
  }
  streamKey = null;
}

function playStream(key, url, onEnd) {
  if (streamKey === key && streamAudio && !streamAudio.paused) {
    stopStream();
    return false;
  }
  stopStream();
  streamKey = key;
  streamAudio = new Audio(url);
  streamAudio.onended = () => {
    streamKey = null;
    if (onEnd) onEnd();
  };
  streamAudio.play().catch(() => {});
  return true;
}

async function ensureDailyPools() {
  try {
    const [vr, hr] = await Promise.all([
      fetch('./data/daily_verses.json').then(r => r.json()),
      fetch('./data/hadiths_full.json').then(r => r.json())
    ]);
    dailyVersesPool = vr;
    dailyHadithsPool = hr;
    const now = new Date();
    const daySeed = now.getFullYear() * 366 + Math.floor((now - new Date(now.getFullYear(), 0, 0)) / 86400000);
    v3VerseIdx = daySeed % vr.length;
    v3HadithIdx = daySeed % hr.length;
    renderEnhancedDailyCards();
  } catch {}
}

function renderEnhancedDailyCards() {
  if (dailyVersesPool && dailyVersesPool.length) {
    const v = dailyVersesPool[v3VerseIdx % dailyVersesPool.length];
    const vt = document.getElementById('daily-verse-text');
    const vs = document.getElementById('daily-verse-source');
    if (vt) vt.textContent = `“${v.tr}”`;
    if (vs) vs.textContent = `— ${v.sn} Suresi, ${v.a} • Diyanet Meali (6.236 Ayet)`;
  }
  if (dailyHadithsPool && dailyHadithsPool.length) {
    const h = dailyHadithsPool[v3HadithIdx % dailyHadithsPool.length];
    const ht = document.getElementById('daily-hadith-text');
    const hs = document.getElementById('daily-hadith-source');
    if (ht) ht.textContent = `“${h.t}”`;
    if (hs) hs.textContent = `— ${h.s}`;
  }
}

async function openQuranModal() {
  const modal = document.getElementById('modal-quran');
  if (!modal) return;
  modal.classList.add('open');
  if (!quranMeta) {
    const body = document.getElementById('quran-modal-body');
    if (body) body.innerHTML = '<div style="padding:20px;text-align:center">Kur’an-ı Kerim hazırlanıyor…</div>';
    quranMeta = await fetch('./data/quran/meta.json').then(r => r.json());
  }
  renderQuranIndex('surahs');
}

function renderQuranIndex(tab = 'surahs') {
  const body = document.getElementById('quran-modal-body');
  if (!body || !quranMeta) return;
  stopStream();
  const bmSurah = quranMeta.surahs.find(s => s.n === v3.bmSurah) || quranMeta.surahs[0];

  let html = `
    <div style="background:var(--emerald);color:#fff;border-radius:14px;padding:12px 14px;display:flex;justify-content:space-between;align-items:center;gap:10px;margin-bottom:10px">
      <div>
        <div style="font-size:10px;opacity:0.8;letter-spacing:0.6px">KALDIĞIM YER (AYRAÇ)</div>
        <div style="font-weight:700;font-size:15px">${bmSurah.tr} Suresi • ${v3.bmAyah}. Ayet</div>
      </div>
      <button class="pill-btn" id="v3-q-continue" style="background:#f3d078;color:#15201c;border:none;font-weight:700">Devam Et</button>
    </div>
    <div style="display:flex;gap:6px;margin-bottom:10px">
      <button class="pill-btn ${tab==='surahs'?'primary':''}" data-qtab="surahs" style="flex:1;justify-content:center">Sureler (114)</button>
      <button class="pill-btn ${tab==='juz'?'primary':''}" data-qtab="juz" style="flex:1;justify-content:center">Cüzler (30)</button>
      <button class="pill-btn ${tab==='hatim'?'primary':''}" data-qtab="hatim" style="flex:1;justify-content:center">Hatim (${v3.hatim.length}/30)</button>
    </div>
  `;

  if (tab === 'surahs') {
    html += `<input id="v3-q-search" class="field-input" placeholder="Sure ara (Yâsîn, Kehf, Mülk, 36)..." style="margin-bottom:8px" />`;
    html += `<div id="v3-q-list" style="display:flex;flex-direction:column;gap:6px">`;
    for (const s of quranMeta.surahs) {
      html += `<button class="v3-list-row" data-open-surah="${s.n}">
        <span class="v3-num-badge">${s.n}</span>
        <span style="flex:1;text-align:left"><strong>${s.tr}</strong><br><small style="color:var(--text-muted)">${s.c} ayet • ${s.juz}. Cüz • ${s.rev}</small></span>
        <span class="mushaf-ar" style="font-size:20px;color:var(--brass)">${s.ar}</span>
      </button>`;
    }
    html += `</div>`;
  } else if (tab === 'juz') {
    html += `<div style="display:flex;flex-direction:column;gap:6px">`;
    for (const j of quranMeta.juz) {
      const done = v3.hatim.includes(j.j);
      html += `<button class="v3-list-row" data-open-surah="${j.s}" data-open-ayah="${j.a}">
        <span class="v3-num-badge" style="${done?'background:var(--emerald);color:#fff':''}">${j.j}</span>
        <span style="flex:1;text-align:left"><strong>${j.j}. Cüz</strong><br><small style="color:var(--text-muted)">${j.tr} ${j.a}. ayetten • Sayfa ${j.p}</small></span>
        <span>${done ? '✓' : '›'}</span>
      </button>`;
    }
    html += `</div>`;
  } else {
    html += `<div style="font-size:12px;color:var(--text-muted);margin-bottom:8px">Okuduğunuz cüzleri işaretleyin (${v3.hatim.length} / 30 tamamlandı):</div>`;
    html += `<div style="display:grid;grid-template-columns:repeat(5,1fr);gap:6px">`;
    for (let i = 1; i <= 30; i++) {
      const done = v3.hatim.includes(i);
      html += `<button class="pill-btn ${done?'primary':''}" data-toggle-juz="${i}" style="justify-content:center;padding:10px 4px">${i}. Cüz</button>`;
    }
    html += `</div>`;
  }

  body.innerHTML = html;
  body.querySelector('#v3-q-continue')?.addEventListener('click', () => openSurahReader(v3.bmSurah, v3.bmAyah));
  body.querySelectorAll('[data-qtab]').forEach(b => b.addEventListener('click', () => renderQuranIndex(b.dataset.qtab)));
  body.querySelectorAll('[data-open-surah]').forEach(b => b.addEventListener('click', () => openSurahReader(Number(b.dataset.openSurah), Number(b.dataset.openAyah || 1))));
  body.querySelectorAll('[data-toggle-juz]').forEach(b => b.addEventListener('click', () => {
    const n = Number(b.dataset.toggleJuz);
    v3.hatim = v3.hatim.includes(n) ? v3.hatim.filter(x => x !== n) : [...v3.hatim, n];
    saveV3Prefs(v3);
    renderQuranIndex('hatim');
  }));
  const search = body.querySelector('#v3-q-search');
  if (search) {
    search.addEventListener('input', () => {
      const q = search.value.trim().toLowerCase();
      body.querySelectorAll('#v3-q-list [data-open-surah]').forEach(el => {
        el.style.display = el.textContent.toLowerCase().includes(q) ? 'flex' : 'none';
      });
    });
  }
}

async function openSurahReader(surahNum, jumpAyah = 1) {
  const body = document.getElementById('quran-modal-body');
  if (!body) return;
  stopStream();
  body.innerHTML = '<div style="padding:20px;text-align:center">Sure yükleniyor…</div>';
  const surah = await fetch(`./data/quran/s${surahNum}.json`).then(r => r.json());

  const themeClass = v3.theme === 'night' ? 'q-night' : (v3.theme === 'sepia' ? 'q-sepia' : 'q-paper');
  let html = `
    <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;margin-bottom:8px;flex-wrap:wrap">
      <button class="pill-btn" id="v3-q-back">← Sureler</button>
      <div style="font-weight:700;font-size:15px">${surah.n}. ${surah.tr} Suresi (${surah.c})</div>
      <div style="display:flex;gap:4px">
        <select id="v3-meal-sel" class="muezzin-select" style="max-width:130px">
          <option value="diyanet" ${v3.meal==='diyanet'?'selected':''}>Diyanet Meali</option>
          <option value="yazir" ${v3.meal==='yazir'?'selected':''}>Elmalılı Yazır</option>
          <option value="vakfi" ${v3.meal==='vakfi'?'selected':''}>Diyanet Vakfı</option>
          <option value="all" ${v3.meal==='all'?'selected':''}>3 Meal Birlikte</option>
        </select>
        <select id="v3-rec-sel" class="muezzin-select" style="max-width:115px">
          ${RECITERS.map(r => `<option value="${r.id}" ${v3.reciter===r.id?'selected':''}>${r.label}</option>`).join('')}
        </select>
      </div>
    </div>
    <div style="display:flex;gap:6px;margin-bottom:10px;flex-wrap:wrap">
      <button class="pill-btn ${v3.theme==='sepia'?'primary':''}" data-qtheme="sepia">Mushaf</button>
      <button class="pill-btn ${v3.theme==='paper'?'primary':''}" data-qtheme="paper">Beyaz</button>
      <button class="pill-btn ${v3.theme==='night'?'primary':''}" data-qtheme="night">Gece</button>
      <button class="pill-btn ${v3.showTranslit?'primary':''}" id="v3-q-translit">Okunuş</button>
    </div>
    <div class="v3-reader-wrap ${themeClass}">
  `;

  surah.a.forEach((a, idx) => {
    const [gnum, anum, juz, page, ar, diy, yaz, vak, trn] = a;
    const isBm = v3.bmSurah === surah.n && v3.bmAyah === anum;
    let mealHtml = '';
    if (v3.meal === 'diyanet' || v3.meal === 'all') mealHtml += `<p><strong>Diyanet:</strong> ${diy}</p>`;
    if (v3.meal === 'yazir' || v3.meal === 'all') mealHtml += `<p><strong>Elmalılı:</strong> ${yaz}</p>`;
    if (v3.meal === 'vakfi' || v3.meal === 'all') mealHtml += `<p><strong>Diyanet Vakfı:</strong> ${vak}</p>`;

    html += `
      <div class="v3-ayah-card ${isBm?'bookmarked':''}" id="ayah-${anum}">
        <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:6px">
          <span class="v3-mini-pill">${surah.tr} ${anum} • Cüz ${juz} • S.${page}</span>
          <div style="display:flex;gap:5px">
            <button class="pill-btn" data-play-ayah="${idx}" data-gnum="${gnum}">▶ Dinle</button>
            <button class="pill-btn ${isBm?'primary':''}" data-bm-ayah="${anum}">🔖 ${isBm?'Ayraç':'İşaretle'}</button>
          </div>
        </div>
        <div class="mushaf-ar" style="font-size:${v3.fontPx}px;line-height:2.05;text-align:right;direction:rtl">${ar} ﴿${anum}﴾</div>
        ${v3.showTranslit ? `<div style="font-size:12px;color:var(--brass);margin:6px 0">${trn}</div>` : ''}
        <div class="v3-meal-box">${mealHtml}</div>
      </div>
    `;
  });
  html += `</div>`;
  body.innerHTML = html;

  body.querySelector('#v3-q-back')?.addEventListener('click', () => renderQuranIndex('surahs'));
  body.querySelector('#v3-meal-sel')?.addEventListener('change', e => { v3.meal = e.target.value; saveV3Prefs(v3); openSurahReader(surahNum, jumpAyah); });
  body.querySelector('#v3-rec-sel')?.addEventListener('change', e => { v3.reciter = e.target.value; saveV3Prefs(v3); });
  body.querySelector('#v3-q-translit')?.addEventListener('click', () => { v3.showTranslit = !v3.showTranslit; saveV3Prefs(v3); openSurahReader(surahNum, jumpAyah); });
  body.querySelectorAll('[data-qtheme]').forEach(b => b.addEventListener('click', () => { v3.theme = b.dataset.qtheme; saveV3Prefs(v3); openSurahReader(surahNum, jumpAyah); }));
  body.querySelectorAll('[data-bm-ayah]').forEach(b => b.addEventListener('click', () => {
    v3.bmSurah = surahNum;
    v3.bmAyah = Number(b.dataset.bmAyah);
    saveV3Prefs(v3);
    openSurahReader(surahNum, v3.bmAyah);
  }));

  const playIdx = idx => {
    if (idx >= surah.a.length) return;
    const gnum = surah.a[idx][0];
    const url = `https://cdn.islamic.network/quran/audio/128/${v3.reciter}/${gnum}.mp3`;
    body.querySelectorAll('.v3-ayah-card').forEach(c => c.classList.remove('playing'));
    const card = body.querySelector(`#ayah-${surah.a[idx][1]}`);
    const started = playStream(`q_${gnum}`, url, () => playIdx(idx + 1));
    if (started && card) {
      card.classList.add('playing');
      card.scrollIntoView({ behavior: 'smooth', block: 'center' });
    }
  };
  body.querySelectorAll('[data-play-ayah]').forEach(b => b.addEventListener('click', () => playIdx(Number(b.dataset.playAyah))));

  if (jumpAyah > 1) {
    setTimeout(() => body.querySelector(`#ayah-${jumpAyah}`)?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 120);
  }
}

async function openIbadetModal(section = 'cevsen') {
  const modal = document.getElementById('modal-ibadet');
  if (!modal) return;
  modal.classList.add('open');
  renderIbadetSection(section);
}

async function renderIbadetSection(section = 'cevsen', subOpt = {}) {
  const body = document.getElementById('ibadet-modal-body');
  if (!body) return;
  stopStream();

  let html = `
    <div style="display:flex;gap:6px;flex-wrap:wrap;margin-bottom:10px">
      <button class="pill-btn ${section==='cevsen'?'primary':''}" data-isec="cevsen">Cevşen-i Kebir</button>
      <button class="pill-btn ${section==='tesbihat'?'primary':''}" data-isec="tesbihat">Namaz Tesbihatı</button>
      <button class="pill-btn ${section==='esma'?'primary':''}" data-isec="esma">Esmâ-i Hüsnâ</button>
      <button class="pill-btn ${section==='duas'?'primary':''}" data-isec="duas">Dualar</button>
      <button class="pill-btn ${section==='ilmihal'?'primary':''}" data-isec="ilmihal">İlmihal</button>
    </div>
  `;

  if (section === 'cevsen') {
    if (!cevsenData) {
      body.innerHTML = html + '<div style="padding:20px;text-align:center">Cevşen-i Kebir yükleniyor…</div>';
      cevsenData = await fetch('./data/cevsen_full.json').then(r => r.json());
    }
    const small = !!subOpt.small;
    const list = small ? cevsenData.filter(b => SMALL_CEVSEN_BABS.includes(b.b)) : cevsenData;
    html += `
      <div style="display:flex;gap:6px;margin-bottom:10px;flex-wrap:wrap">
        <button class="pill-btn ${!small?'primary':''}" id="v3-cev-big">Büyük Cevşen (100 Bâb)</button>
        <button class="pill-btn ${small?'primary':''}" id="v3-cev-small">Küçük Cevşen (Seçme)</button>
        <button class="pill-btn" id="v3-cev-bm">🔖 Ayraç: ${v3.cevsenBm}. Bâb</button>
      </div>
      <div style="display:flex;flex-direction:column;gap:10px">
    `;
    list.forEach((b, idx) => {
      const isBm = v3.cevsenBm === b.b;
      html += `
        <div class="v3-ayah-card ${isBm?'bookmarked':''}" id="cev-bab-${b.b}">
          <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:6px">
            <strong>${b.b === 101 ? 'Cevşen Hatim Duası' : `${b.b}. Bâb`}</strong>
            <div style="display:flex;gap:5px">
              <button class="pill-btn" data-play-cev="${idx}">▶ İshak Danış Dinle</button>
              <button class="pill-btn ${isBm?'primary':''}" data-bm-cev="${b.b}">🔖</button>
            </div>
          </div>
          <div class="mushaf-ar" style="font-size:21px;line-height:2;text-align:right;direction:rtl">${b.ar.join(' ٭ ')}</div>
          <div style="font-size:12.5px;margin:6px 0;font-weight:500">${b.tr.join(' • ')}</div>
          <div style="font-size:12px;color:var(--text-muted)">${b.me.join(' ')}</div>
          ${b.b <= 100 ? `<div style="margin-top:8px;padding:8px 10px;border-radius:10px;background:var(--brass-soft)">
            <div class="mushaf-ar" style="font-size:18px;text-align:right;direction:rtl;color:var(--emerald)">${SUBHANEKE_AR}</div>
            <div style="font-size:11.5px;font-weight:700;color:var(--brass)">${SUBHANEKE_TR}</div>
            <div style="font-size:11px;color:var(--text-muted)">${SUBHANEKE_MEAL}</div>
          </div>` : ''}
        </div>
      `;
    });
    html += `</div>`;
    body.innerHTML = html;
    body.querySelector('#v3-cev-big')?.addEventListener('click', () => renderIbadetSection('cevsen', { small: false }));
    body.querySelector('#v3-cev-small')?.addEventListener('click', () => renderIbadetSection('cevsen', { small: true }));
    body.querySelector('#v3-cev-bm')?.addEventListener('click', () => body.querySelector(`#cev-bab-${v3.cevsenBm}`)?.scrollIntoView({ behavior: 'smooth' }));
    body.querySelectorAll('[data-bm-cev]').forEach(btn => btn.addEventListener('click', () => {
      v3.cevsenBm = Number(btn.dataset.bmCev);
      saveV3Prefs(v3);
      renderIbadetSection('cevsen', { small });
    }));
    const playBab = idx => {
      if (idx >= list.length) return;
      const b = list[idx];
      const pad = String(b.b).padStart(3, '0');
      const url = `https://cdn.jsdelivr.net/gh/saidsamiryilmaz/cevsen-ses@main/ses/${pad}.mp3`;
      body.querySelectorAll('.v3-ayah-card').forEach(c => c.classList.remove('playing'));
      const card = body.querySelector(`#cev-bab-${b.b}`);
      const started = playStream(`cev_${b.b}`, url, () => playBab(idx + 1));
      if (started && card) {
        card.classList.add('playing');
        card.scrollIntoView({ behavior: 'smooth', block: 'center' });
      }
    };
    body.querySelectorAll('[data-play-cev]').forEach(btn => btn.addEventListener('click', () => playBab(Number(btn.dataset.playCev))));
  } else if (section === 'tesbihat') {
    const longMode = !!subOpt.long;
    const vakit = subOpt.vakit || 'sabah';
    const steps = longMode ? [...SHORT_TESBIHAT.slice(0, 5), ...(LONG_TESBIHAT_EXTRA[vakit] || []), SHORT_TESBIHAT[5]] : SHORT_TESBIHAT;
    html += `
      <div style="display:flex;gap:6px;margin-bottom:8px">
        <button class="pill-btn ${!longMode?'primary':''}" id="v3-tes-short" style="flex:1;justify-content:center">Kısa Tesbihat</button>
        <button class="pill-btn ${longMode?'primary':''}" id="v3-tes-long" style="flex:1;justify-content:center">Uzun Tesbihat (5 Vakit)</button>
      </div>
      ${longMode ? `<div style="display:flex;gap:5px;margin-bottom:8px;flex-wrap:wrap">
        ${[['sabah','Sabah'],['ogle','Öğle'],['ikindi','İkindi'],['aksam','Akşam'],['yatsi','Yatsı']].map(([k,l]) =>
          `<button class="pill-btn ${vakit===k?'primary':''}" data-tesv="${k}">${l}</button>`
        ).join('')}
      </div>` : ''}
      <div style="display:flex;flex-direction:column;gap:8px">
        ${steps.map((s, i) => `
          <div class="v3-ayah-card">
            <div style="display:flex;justify-content:space-between;align-items:center">
              <strong style="color:var(--emerald)">${s.t}</strong>
              ${s.c > 1 ? `<button class="pill-btn primary" data-tcount="${i}" data-max="${s.c}" data-cur="0">0 / ${s.c}</button>` : ''}
            </div>
            <div class="mushaf-ar" style="font-size:21px;line-height:1.95;text-align:right;direction:rtl;margin:6px 0">${s.ar}</div>
            <div style="font-size:12.5px;font-weight:500">${s.tr}</div>
            <div style="font-size:12px;color:var(--text-muted);margin-top:3px">${s.m}</div>
          </div>
        `).join('')}
      </div>
    `;
    body.innerHTML = html;
    body.querySelector('#v3-tes-short')?.addEventListener('click', () => renderIbadetSection('tesbihat', { long: false }));
    body.querySelector('#v3-tes-long')?.addEventListener('click', () => renderIbadetSection('tesbihat', { long: true, vakit }));
    body.querySelectorAll('[data-tesv]').forEach(b => b.addEventListener('click', () => renderIbadetSection('tesbihat', { long: true, vakit: b.dataset.tesv })));
    body.querySelectorAll('[data-tcount]').forEach(b => b.addEventListener('click', () => {
      const max = Number(b.dataset.max);
      const next = Math.min(max, Number(b.dataset.cur) + 1);
      b.dataset.cur = String(next);
      b.textContent = next >= max ? `${next}/${max} ✓` : `${next} / ${max}`;
    }));
  } else if (section === 'esma') {
    html += `<div style="display:flex;flex-direction:column;gap:7px">
      ${ESMA_99_MINI.map(([ar, tr, m, cnt], idx) => `
        <div class="v3-ayah-card" style="display:flex;justify-content:space-between;align-items:center;gap:10px">
          <div><strong>${idx + 1}. ${tr}</strong> <small style="color:var(--brass)">(${cnt} zikir)</small><div style="font-size:12px;color:var(--text-muted)">${m}</div></div>
          <div class="mushaf-ar" style="font-size:23px;color:var(--emerald)">${ar}</div>
        </div>
      `).join('')}
    </div>`;
    body.innerHTML = html;
  } else if (section === 'duas') {
    html += `<div style="display:flex;flex-direction:column;gap:9px">
      ${DUAS_WEB.map(d => `
        <div class="v3-ayah-card">
          <div style="font-size:10px;font-weight:700;color:var(--brass);text-transform:uppercase">${d.cat}</div>
          <strong>${d.t}</strong>
          <div class="mushaf-ar" style="font-size:21px;line-height:1.95;text-align:right;direction:rtl;margin:5px 0">${d.ar}</div>
          <div style="font-size:12.5px;font-weight:500">${d.tr}</div>
          <div style="font-size:12px;color:var(--text-muted);margin-top:3px">${d.m}</div>
        </div>
      `).join('')}
    </div>`;
    body.innerHTML = html;
  } else {
    html += `<div style="display:flex;flex-direction:column;gap:8px">
      ${ILMIHAL_TOPICS.map(t => `
        <div class="v3-ayah-card">
          <strong style="color:var(--emerald)">${t.t}</strong>
          <div style="font-size:12.5px;color:var(--text-muted);margin-top:4px;line-height:1.5">${t.d}</div>
        </div>
      `).join('')}
    </div>`;
    body.innerHTML = html;
  }

  body.querySelectorAll('[data-isec]').forEach(b => b.addEventListener('click', () => renderIbadetSection(b.dataset.isec)));
}

// Türkçe / İngilizce Dil Değiştirici
const WEB_I18N = {
  tr: {
    appName: 'İkra Namaz',
    docTitle: 'İkra Namaz — Pusula, Kıble Bulucu ve Namaz Vakitleri',
    brandSub: 'Pusula, Kıble ve Namaz Vakitleri',
    btnQuran: "Kur'an",
    btnIbadet: 'İbadet',
    btnZikir: 'Zikir & Kaza',
    btnTakvim: 'Takvim',
    prayerHeading: 'Namaz Vakitleri',
    compassHeading: 'Kıble & Pusula',
    modeQibla: 'Kıble',
    modeMap: 'Harita',
    modeClassic: 'Pusula',
    gpsBtn: 'Canlı GPS',
    splashVerse: 'Yaratan Rabbinin adıyla oku',
    splashRef: 'Alak Suresi, 1'
  },
  en: {
    appName: 'Iqra Salah',
    docTitle: 'Iqra Salah — Qibla Compass & Worldwide Prayer Times',
    brandSub: 'Qibla Compass & Worldwide Prayer Times',
    btnQuran: "Qur'an",
    btnIbadet: 'Worship',
    btnZikir: 'Dhikr & Qada',
    btnTakvim: 'Calendar',
    prayerHeading: 'Prayer Times',
    compassHeading: 'Qibla & Compass',
    modeQibla: 'Qibla',
    modeMap: 'Map',
    modeClassic: 'Compass',
    gpsBtn: 'Live GPS',
    splashVerse: 'Read in the name of your Lord who created',
    splashRef: 'Surah Al-Alaq, 1'
  }
};

function applyWebLanguage(lang) {
  const dict = WEB_I18N[lang] || WEB_I18N.tr;
  const setTxt = (sel, txt) => { const el = document.querySelector(sel); if (el) el.textContent = txt; };
  document.title = dict.docTitle;
  setTxt('.ikra-splash-brand', dict.appName);
  setTxt('.brand-title', dict.appName);
  setTxt('.ikra-splash-verse', dict.splashVerse);
  setTxt('.ikra-splash-ref', dict.splashRef);
  setTxt('.brand-sub', dict.brandSub);
  setTxt('#btn-open-quran span', dict.btnQuran);
  setTxt('#btn-open-ibadet span', dict.btnIbadet);
  setTxt('#btn-open-zikir span', dict.btnZikir);
  setTxt('#btn-open-imsakiye span', dict.btnTakvim);
  setTxt('#prayer-heading', dict.prayerHeading);
  setTxt('#compass-heading', dict.compassHeading);
  setTxt('#mode-qibla', dict.modeQibla);
  setTxt('#mode-map', dict.modeMap);
  setTxt('#mode-classic', dict.modeClassic);
  setTxt('#lang-btn-label', lang.toUpperCase());
  document.documentElement.lang = lang;
}

// Dünya Geneli Şehir Arama (Open-Meteo Geocoding API — yerel saat dilimi dahil)
let globalSearchTimer = null;
function initWorldwideCitySearch() {
  const input = document.getElementById('city-search-input');
  const listEl = document.getElementById('city-list');
  if (!input || !listEl) return;
  input.placeholder = 'Dünyadan herhangi bir şehir ara (Tokyo, Londra, İstanbul...)';

  input.addEventListener('input', () => {
    clearTimeout(globalSearchTimer);
    const q = input.value.trim();
    if (q.length < 2) return;
    globalSearchTimer = setTimeout(async () => {
      try {
        const lang = v3.lang || 'tr';
        const res = await fetch(`https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(q)}&count=8&language=${lang}&format=json`).then(r => r.json());
        const items = res.results || [];
        if (!items.length) return;
        const header = document.createElement('div');
        header.style.cssText = 'font-size:11px;font-weight:700;color:var(--emerald);padding:8px 4px 4px';
        header.textContent = lang === 'en' ? 'Worldwide Results (with Local Timezone)' : 'Dünya Geneli Sonuçlar (Yerel Saat Dilimiyle)';
        listEl.appendChild(header);
        for (const r of items) {
          const country = [r.admin1, r.country].filter(Boolean).join(', ') || 'World';
          const btn = document.createElement('button');
          btn.type = 'button';
          btn.className = 'city-item';
          btn.innerHTML = `<div><strong>${r.name}</strong><div class="city-country">${country} • ${r.timezone || 'UTC'}</div></div><span class="mono" style="font-size:11px;color:var(--text-muted)">${r.latitude.toFixed(2)}°, ${r.longitude.toFixed(2)}°</span>`;
          btn.addEventListener('click', () => {
            window.dispatchEvent(new CustomEvent('ikra:select-world-city', {
              detail: { name: r.name, country, lat: r.latitude, lng: r.longitude, tz: r.timezone || 'UTC' }
            }));
          });
          listEl.appendChild(btn);
        }
      } catch {}
    }, 350);
  });
}

// Başlat
window.addEventListener('DOMContentLoaded', () => {
  ensureDailyPools();
  initWorldwideCitySearch();
  applyWebLanguage(v3.lang || 'tr');

  document.getElementById('btn-toggle-lang')?.addEventListener('click', () => {
    v3.lang = (v3.lang === 'en') ? 'tr' : 'en';
    saveV3Prefs(v3);
    applyWebLanguage(v3.lang);
  });
  document.getElementById('btn-open-quran')?.addEventListener('click', () => openQuranModal());
  document.getElementById('btn-open-ibadet')?.addEventListener('click', () => openIbadetModal('cevsen'));
  document.getElementById('btn-next-verse')?.addEventListener('click', () => {
    if (dailyVersesPool && dailyVersesPool.length) {
      v3VerseIdx = (v3VerseIdx + 1) % dailyVersesPool.length;
      setTimeout(renderEnhancedDailyCards, 20);
    }
  });
  document.getElementById('btn-next-hadith')?.addEventListener('click', () => {
    if (dailyHadithsPool && dailyHadithsPool.length) {
      v3HadithIdx = (v3HadithIdx + 1) % dailyHadithsPool.length;
      setTimeout(renderEnhancedDailyCards, 20);
    }
  });
  document.querySelectorAll('#modal-quran .modal-close, #modal-ibadet .modal-close').forEach(btn => {
    btn.addEventListener('click', () => {
      stopStream();
      btn.closest('.modal-backdrop')?.classList.remove('open');
    });
  });
});
