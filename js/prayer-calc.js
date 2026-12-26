/**
 * Çevrimdışı Astronomik Namaz Vakitleri Motoru + İsteğe Bağlı Diyanet API Senkronizasyonu.
 * Jean Meeus güneş denklemleri ile yüksek doğrulukta vakit hesaplar.
 */

const DEG = Math.PI / 180;
const RAD = 180 / Math.PI;

export const CALCULATION_METHODS = {
  DIYANET: {
    id: 'DIYANET',
    name: 'Diyanet İşleri (Türkiye)',
    shortName: 'Diyanet',
    aladhanId: 13,
    fajrAngle: 18,
    ishaAngle: 17,
    // Diyanet temkin payları (dakika)
    offsets: { imsak: -2, gunes: -7, ogle: 5, ikindi: 4, aksam: 7, yatsi: 0 }
  },
  MWL: {
    id: 'MWL',
    name: 'Dünya İslam Birliği (MWL)',
    shortName: 'MWL',
    aladhanId: 3,
    fajrAngle: 18,
    ishaAngle: 17,
    offsets: { imsak: 0, gunes: 0, ogle: 0, ikindi: 0, aksam: 0, yatsi: 0 }
  },
  UMM_AL_QURA: {
    id: 'UMM_AL_QURA',
    name: 'Ümmü’l-Kura (Mekke)',
    shortName: 'Mekke',
    aladhanId: 4,
    fajrAngle: 18.5,
    ishaMinutes: 90,
    offsets: { imsak: 0, gunes: 0, ogle: 0, ikindi: 0, aksam: 0, yatsi: 0 }
  },
  ISNA: {
    id: 'ISNA',
    name: 'Kuzey Amerika (ISNA)',
    shortName: 'ISNA',
    aladhanId: 2,
    fajrAngle: 15,
    ishaAngle: 15,
    offsets: { imsak: 0, gunes: 0, ogle: 0, ikindi: 0, aksam: 0, yatsi: 0 }
  },
  EGYPT: {
    id: 'EGYPT',
    name: 'Mısır Genel Kurumu',
    shortName: 'Mısır',
    aladhanId: 5,
    fajrAngle: 19.5,
    ishaAngle: 17.5,
    offsets: { imsak: 0, gunes: 0, ogle: 0, ikindi: 0, aksam: 0, yatsi: 0 }
  },
  KARACHI: {
    id: 'KARACHI',
    name: 'Karaçi İslam Bilimleri',
    shortName: 'Karaçi',
    aladhanId: 1,
    fajrAngle: 18,
    ishaAngle: 18,
    offsets: { imsak: 0, gunes: 0, ogle: 0, ikindi: 0, aksam: 0, yatsi: 0 }
  }
};

export const PRAYER_META = [
  { key: 'imsak', name: 'İmsak', subtitle: 'Fecir / Sabah başlangıcı', icon: 'imsak' },
  { key: 'gunes', name: 'Güneş', subtitle: 'Doğuş (Sabah sonu)', icon: 'gunes' },
  { key: 'ogle', name: 'Öğle', subtitle: 'Zevaliden sonra', icon: 'ogle' },
  { key: 'ikindi', name: 'İkindi', subtitle: 'Gölge vakti', icon: 'ikindi' },
  { key: 'aksam', name: 'Akşam', subtitle: 'Gün batımı', icon: 'aksam' },
  { key: 'yatsi', name: 'Yatsı', subtitle: 'Şafak kayboluşu', icon: 'yatsi' }
];

function fixAngle(a) {
  return ((a % 360) + 360) % 360;
}

function fixHour(h) {
  return ((h % 24) + 24) % 24;
}

function julianDate(year, month, day) {
  if (month <= 2) {
    year -= 1;
    month += 12;
  }
  const A = Math.floor(year / 100);
  const B = 2 - A + Math.floor(A / 4);
  return Math.floor(365.25 * (year + 4716)) + Math.floor(30.6001 * (month + 1)) + day + B - 1524.5;
}

function sunPosition(jd) {
  const D = jd - 2451545.0;
  const g = fixAngle(357.529 + 0.98560028 * D);
  const q = fixAngle(280.459 + 0.98564736 * D);
  const L = fixAngle(q + 1.915 * Math.sin(g * DEG) + 0.020 * Math.sin(2 * g * DEG));
  const e = 23.439 - 0.00000036 * D;

  const RA = (Math.atan2(Math.cos(e * DEG) * Math.sin(L * DEG), Math.cos(L * DEG)) * RAD) / 15;
  const eqt = q / 15 - fixHour(RA);
  const decl = Math.asin(Math.sin(e * DEG) * Math.sin(L * DEG)) * RAD;
  return { decl, eqt };
}

function midDay(jDate, lng, time) {
  const eqt = sunPosition(jDate + time - lng / 360).eqt;
  return fixHour(12 - eqt);
}

function sunAngleTime(jDate, lat, lng, angle, time, ccw = false) {
  const decl = sunPosition(jDate + time - lng / 360).decl;
  const noon = midDay(jDate, lng, time);
  const cosVal =
    (-Math.sin(angle * DEG) - Math.sin(decl * DEG) * Math.sin(lat * DEG)) /
    (Math.cos(decl * DEG) * Math.cos(lat * DEG));

  // Yüksek enlemlerde (kutup dairesi yakını) güneş bu açıya inmeyebilir
  if (cosVal < -1 || cosVal > 1) return null;

  const t = (Math.acos(cosVal) * RAD) / 15;
  return noon + (ccw ? -t : t);
}

function asrTime(jDate, lat, lng, factor, time) {
  const decl = sunPosition(jDate + time - lng / 360).decl;
  const angle = -Math.atan(1 / (factor + Math.tan(Math.abs(lat - decl) * DEG))) * RAD;
  return sunAngleTime(jDate, lat, lng, angle, time, false);
}

/**
 * Belirli bir IANA saat diliminin belirli bir tarihteki UTC ofsetini (saat cinsinden) döndürür.
 */
export function getTimezoneOffsetHours(date, timeZone) {
  try {
    const dtf = new Intl.DateTimeFormat('en-US', {
      timeZone,
      hour12: false,
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit'
    });
    const parts = Object.fromEntries(dtf.formatToParts(date).map(p => [p.type, p.value]));
    const asUtc = Date.UTC(
      Number(parts.year),
      Number(parts.month) - 1,
      Number(parts.day),
      Number(parts.hour === '24' ? 0 : parts.hour),
      Number(parts.minute),
      Number(parts.second)
    );
    return Math.round((asUtc - date.getTime()) / 60000) / 60;
  } catch {
    return -date.getTimezoneOffset() / 60;
  }
}

/**
 * Belirli bir tarih ve konum için namaz vakitlerini saat (ondalıklı saat) ve HH:MM olarak hesaplar.
 */
export function calculatePrayerTimes({
  date = new Date(),
  lat,
  lng,
  timeZone = 'Europe/Istanbul',
  methodId = 'DIYANET',
  asrSchool = 'SHAFI' // 'SHAFI' (1 — Diyanet/Standart) veya 'HANAFI' (2)
}) {
  const method = CALCULATION_METHODS[methodId] || CALCULATION_METHODS.DIYANET;
  const year = date.getFullYear();
  const month = date.getMonth() + 1;
  const day = date.getDate();

  const tzOffset = getTimezoneOffsetHours(new Date(year, month - 1, day, 12, 0, 0), timeZone);
  const jDate = julianDate(year, month, day);
  const asrFactor = asrSchool === 'HANAFI' ? 2 : 1;

  // İteratif güneş vakti hesaplaması (yüksek hassasiyet için 2 geçiş)
  let t = {
    imsak: 5 / 24,
    gunes: 6 / 24,
    ogle: 12 / 24,
    ikindi: 13 / 24,
    aksam: 18 / 24,
    yatsi: 18 / 24
  };

  for (let i = 0; i < 2; i++) {
    const gunes = sunAngleTime(jDate, lat, lng, 0.833, t.gunes, true) ?? 6;
    const aksam = sunAngleTime(jDate, lat, lng, 0.833, t.aksam, false) ?? 18;
    const ogle = midDay(jDate, lng, t.ogle);
    const ikindi = asrTime(jDate, lat, lng, asrFactor, t.ikindi) ?? ogle + 3.5;

    let imsak = sunAngleTime(jDate, lat, lng, method.fajrAngle, t.imsak, true);
    let yatsi = method.ishaMinutes
      ? aksam + method.ishaMinutes / 60
      : sunAngleTime(jDate, lat, lng, method.ishaAngle, t.yatsi, false);

    // Yüksek enlem yedek kuralı (Gecenin 1/7'si yaklaşımı)
    const nightDuration = fixHour(gunes - aksam);
    if (imsak === null) {
      imsak = gunes - nightDuration / 7;
    }
    if (yatsi === null) {
      yatsi = aksam + nightDuration / 7;
    }

    t = {
      imsak: imsak / 24,
      gunes: gunes / 24,
      ogle: ogle / 24,
      ikindi: ikindi / 24,
      aksam: aksam / 24,
      yatsi: yatsi / 24
    };
  }

  // Yerel saate çevir ve yöntem ofsetlerini ekle
  const result = {};
  for (const key of Object.keys(t)) {
    const rawHours = t[key] * 24 + tzOffset - lng / 15 + (method.offsets[key] || 0) / 60;
    const totalMinutes = Math.round(fixHour(rawHours) * 60) % 1440;
    const hours = Math.floor(totalMinutes / 60);
    const minutes = totalMinutes % 60;
    result[key] = {
      hours,
      minutes,
      totalMinutes,
      formatted: `${String(hours).padStart(2, '0')}:${String(minutes).padStart(2, '0')}`
    };
  }

  return {
    times: result,
    source: 'offline',
    methodName: method.shortName,
    tzOffset
  };
}

/**
 * Çevrimiçi ise Aladhan API (Diyanet metodu dahil) üzerinden güncel vakitleri çeker,
 * başarısız veya çevrimdışı olursa otomatik çevrimdışı hesaba döner.
 */
export async function fetchPrayerTimesWithFallback({
  date = new Date(),
  lat,
  lng,
  timeZone = 'Europe/Istanbul',
  methodId = 'DIYANET',
  asrSchool = 'SHAFI',
  useOnlineApi = true
}) {
  const offline = calculatePrayerTimes({ date, lat, lng, timeZone, methodId, asrSchool });
  if (!useOnlineApi || typeof fetch === 'undefined') return offline;

  const method = CALCULATION_METHODS[methodId] || CALCULATION_METHODS.DIYANET;
  const dd = String(date.getDate()).padStart(2, '0');
  const mm = String(date.getMonth() + 1).padStart(2, '0');
  const yyyy = date.getFullYear();
  const schoolParam = asrSchool === 'HANAFI' ? 1 : 0;

  const cacheKey = `mikat_api_${yyyy}-${mm}-${dd}_${lat.toFixed(2)}_${lng.toFixed(2)}_${methodId}_${schoolParam}`;
  try {
    const cached = localStorage.getItem(cacheKey);
    if (cached) {
      return JSON.parse(cached);
    }
  } catch {
    // localStorage kısıtlı olabilir
  }

  try {
    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), 3500);
    const url = `https://api.aladhan.com/v1/timings/${dd}-${mm}-${yyyy}?latitude=${lat.toFixed(4)}&longitude=${lng.toFixed(4)}&method=${method.aladhanId}&school=${schoolParam}`;
    const resp = await fetch(url, { signal: controller.signal });
    clearTimeout(timeoutId);

    if (!resp.ok) return offline;
    const json = await resp.json();
    const timings = json?.data?.timings;
    if (!timings) return offline;

    const mapKey = {
      imsak: 'Fajr',
      gunes: 'Sunrise',
      ogle: 'Dhuhr',
      ikindi: 'Asr',
      aksam: 'Maghrib',
      yatsi: 'Isha'
    };

    const parsed = {};
    for (const [k, apiKey] of Object.entries(mapKey)) {
      const clean = String(timings[apiKey] || '').slice(0, 5);
      const [h, m] = clean.split(':').map(Number);
      if (Number.isNaN(h) || Number.isNaN(m)) return offline;
      parsed[k] = {
        hours: h,
        minutes: m,
        totalMinutes: h * 60 + m,
        formatted: `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`
      };
    }

    const payload = {
      times: parsed,
      source: 'online',
      methodName: method.shortName,
      tzOffset: offline.tzOffset
    };

    try {
      localStorage.setItem(cacheKey, JSON.stringify(payload));
    } catch {
      // ignore storage quota
    }
    return payload;
  } catch {
    return offline;
  }
}

/**
 * Seçilen zaman dilimindeki şu anki saat, dakika ve saniyeyi verir.
 */
export function getNowInTimezone(timeZone) {
  const now = new Date();
  try {
    const dtf = new Intl.DateTimeFormat('en-GB', {
      timeZone,
      hour12: false,
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit'
    });
    const parts = Object.fromEntries(dtf.formatToParts(now).map(p => [p.type, p.value]));
    const hours = Number(parts.hour === '24' ? 0 : parts.hour);
    const minutes = Number(parts.minute);
    const seconds = Number(parts.second);
    return {
      hours,
      minutes,
      seconds,
      totalSeconds: hours * 3600 + minutes * 60 + seconds
    };
  } catch {
    return {
      hours: now.getHours(),
      minutes: now.getMinutes(),
      seconds: now.getSeconds(),
      totalSeconds: now.getHours() * 3600 + now.getMinutes() * 60 + now.getSeconds()
    };
  }
}

/**
 * Mevcut vakti, sıradaki vakti, kalan süreyi ve kerahat durumunu döndürür.
 */
export function getPrayerStatus(times, nowSec) {
  const order = ['imsak', 'gunes', 'ogle', 'ikindi', 'aksam', 'yatsi'];
  const points = order.map(k => ({
    key: k,
    meta: PRAYER_META.find(m => m.key === k),
    sec: times[k].totalMinutes * 60,
    formatted: times[k].formatted
  }));

  let nextIdx = points.findIndex(p => p.sec > nowSec);
  let isTomorrow = false;
  if (nextIdx === -1) {
    nextIdx = 0;
    isTomorrow = true;
  }

  const currentIdx = (nextIdx + points.length - 1) % points.length;
  const current = points[currentIdx];
  const next = points[nextIdx];

  let remainingSec = next.sec - nowSec;
  if (isTomorrow) remainingSec += 86400;

  let spanSec = next.sec - current.sec;
  if (spanSec <= 0) spanSec += 86400;
  const elapsedSec = spanSec - remainingSec;
  const progress = Math.max(0, Math.min(1, elapsedSec / spanSec));

  // Kerahat vakti kontrolü (İşrak: güneşten 45 dk sonraya kadar, İstiva: öğleden 45 dk önce, İsfirar: akşamdan 45 dk önce)
  const gunesSec = times.gunes.totalMinutes * 60;
  const ogleSec = times.ogle.totalMinutes * 60;
  const aksamSec = times.aksam.totalMinutes * 60;
  let kerahat = null;
  if (nowSec >= gunesSec && nowSec < gunesSec + 45 * 60) {
    kerahat = 'Kerahat vakti (Güneş doğuşundan sonraki ~45 dk)';
  } else if (nowSec >= ogleSec - 45 * 60 && nowSec < ogleSec) {
    kerahat = 'Kerahat vakti (Öğle öncesi istiva vakti)';
  } else if (nowSec >= aksamSec - 45 * 60 && nowSec < aksamSec) {
    kerahat = 'Kerahat vakti (Gün batımı öncesi — yalnız o günün ikindisi kılınabilir)';
  }

  return {
    current,
    next,
    remainingSec,
    progress,
    kerahat
  };
}

export function formatCountdown(totalSec) {
  const s = Math.max(0, Math.floor(totalSec));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = s % 60;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`;
}

export function formatGregorianTr(date) {
  return new Intl.DateTimeFormat('tr-TR', {
    day: 'numeric',
    month: 'long',
    year: 'numeric',
    weekday: 'long'
  }).format(date);
}

export function formatHijriTr(date) {
  const HIJRI_MONTHS_TR = [
    'Muharrem', 'Safer', 'Rebiülevvel', 'Rebiülahir',
    'Cemaziyelevvel', 'Cemaziyelahir', 'Recep', 'Şaban',
    'Ramazan', 'Şevval', 'Zilkade', 'Zilhicce'
  ];
  try {
    const parts = new Intl.DateTimeFormat('en-u-ca-islamic-umalqura', {
      day: 'numeric',
      month: 'numeric',
      year: 'numeric'
    }).formatToParts(date);
    const day = parts.find(p => p.type === 'day')?.value;
    const monthNum = Number(parts.find(p => p.type === 'month')?.value);
    const year = parts.find(p => p.type === 'year')?.value;
    if (day && monthNum >= 1 && monthNum <= 12 && year) {
      return `${day} ${HIJRI_MONTHS_TR[monthNum - 1]} ${year}`;
    }
  } catch {
    // Fallback
  }
  return '';
}
