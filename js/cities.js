/**
 * Türkiye'nin 81 ili, önemli ilçeler ve başlıca dünya şehirleri koordinat veritabanı.
 * Çevrimdışı arama ve en yakın şehir eşleştirme için kullanılır.
 */

export const CITIES = [
  // Türkiye — 81 İl
  { name: 'Adana', country: 'Türkiye', lat: 37.0000, lng: 35.3213, tz: 'Europe/Istanbul' },
  { name: 'Adıyaman', country: 'Türkiye', lat: 37.7648, lng: 38.2786, tz: 'Europe/Istanbul' },
  { name: 'Afyonkarahisar', country: 'Türkiye', lat: 38.7507, lng: 30.5567, tz: 'Europe/Istanbul' },
  { name: 'Ağrı', country: 'Türkiye', lat: 39.7191, lng: 43.0503, tz: 'Europe/Istanbul' },
  { name: 'Aksaray', country: 'Türkiye', lat: 38.3687, lng: 34.0370, tz: 'Europe/Istanbul' },
  { name: 'Amasya', country: 'Türkiye', lat: 40.6499, lng: 35.8353, tz: 'Europe/Istanbul' },
  { name: 'Ankara', country: 'Türkiye', lat: 39.9334, lng: 32.8597, tz: 'Europe/Istanbul', popular: true },
  { name: 'Antalya', country: 'Türkiye', lat: 36.8969, lng: 30.7133, tz: 'Europe/Istanbul', popular: true },
  { name: 'Ardahan', country: 'Türkiye', lat: 41.1105, lng: 42.7022, tz: 'Europe/Istanbul' },
  { name: 'Artvin', country: 'Türkiye', lat: 41.1828, lng: 41.8183, tz: 'Europe/Istanbul' },
  { name: 'Aydın', country: 'Türkiye', lat: 37.8560, lng: 27.8416, tz: 'Europe/Istanbul' },
  { name: 'Balıkesir', country: 'Türkiye', lat: 39.6484, lng: 27.8826, tz: 'Europe/Istanbul' },
  { name: 'Bartın', country: 'Türkiye', lat: 41.6344, lng: 32.3375, tz: 'Europe/Istanbul' },
  { name: 'Batman', country: 'Türkiye', lat: 37.8812, lng: 41.1351, tz: 'Europe/Istanbul' },
  { name: 'Bayburt', country: 'Türkiye', lat: 40.2552, lng: 40.2249, tz: 'Europe/Istanbul' },
  { name: 'Bilecik', country: 'Türkiye', lat: 40.0567, lng: 30.0665, tz: 'Europe/Istanbul' },
  { name: 'Bingöl', country: 'Türkiye', lat: 38.8854, lng: 40.4983, tz: 'Europe/Istanbul' },
  { name: 'Bitlis', country: 'Türkiye', lat: 38.4006, lng: 42.1095, tz: 'Europe/Istanbul' },
  { name: 'Bolu', country: 'Türkiye', lat: 40.7392, lng: 31.6089, tz: 'Europe/Istanbul' },
  { name: 'Burdur', country: 'Türkiye', lat: 37.7204, lng: 30.2908, tz: 'Europe/Istanbul' },
  { name: 'Bursa', country: 'Türkiye', lat: 40.1885, lng: 29.0610, tz: 'Europe/Istanbul', popular: true },
  { name: 'Çanakkale', country: 'Türkiye', lat: 40.1553, lng: 26.4142, tz: 'Europe/Istanbul' },
  { name: 'Çankırı', country: 'Türkiye', lat: 40.6013, lng: 33.6134, tz: 'Europe/Istanbul' },
  { name: 'Çorum', country: 'Türkiye', lat: 40.5506, lng: 34.9556, tz: 'Europe/Istanbul' },
  { name: 'Denizli', country: 'Türkiye', lat: 37.7765, lng: 29.0864, tz: 'Europe/Istanbul' },
  { name: 'Diyarbakır', country: 'Türkiye', lat: 37.9144, lng: 40.2306, tz: 'Europe/Istanbul', popular: true },
  { name: 'Düzce', country: 'Türkiye', lat: 40.8438, lng: 31.1565, tz: 'Europe/Istanbul' },
  { name: 'Edirne', country: 'Türkiye', lat: 41.6818, lng: 26.5623, tz: 'Europe/Istanbul' },
  { name: 'Elazığ', country: 'Türkiye', lat: 38.6810, lng: 39.2264, tz: 'Europe/Istanbul' },
  { name: 'Erzincan', country: 'Türkiye', lat: 39.7500, lng: 39.5000, tz: 'Europe/Istanbul' },
  { name: 'Erzurum', country: 'Türkiye', lat: 39.9000, lng: 41.2700, tz: 'Europe/Istanbul' },
  { name: 'Eskişehir', country: 'Türkiye', lat: 39.7767, lng: 30.5206, tz: 'Europe/Istanbul' },
  { name: 'Gaziantep', country: 'Türkiye', lat: 37.0662, lng: 37.3833, tz: 'Europe/Istanbul', popular: true },
  { name: 'Giresun', country: 'Türkiye', lat: 40.9128, lng: 38.3895, tz: 'Europe/Istanbul' },
  { name: 'Gümüşhane', country: 'Türkiye', lat: 40.4386, lng: 39.5086, tz: 'Europe/Istanbul' },
  { name: 'Hakkâri', country: 'Türkiye', lat: 37.5833, lng: 43.7333, tz: 'Europe/Istanbul' },
  { name: 'Hatay', country: 'Türkiye', lat: 36.2023, lng: 36.1613, tz: 'Europe/Istanbul' },
  { name: 'Iğdır', country: 'Türkiye', lat: 39.9237, lng: 44.0450, tz: 'Europe/Istanbul' },
  { name: 'Isparta', country: 'Türkiye', lat: 37.7648, lng: 30.5566, tz: 'Europe/Istanbul' },
  { name: 'İstanbul', country: 'Türkiye', lat: 41.0082, lng: 28.9784, tz: 'Europe/Istanbul', popular: true },
  { name: 'İzmir', country: 'Türkiye', lat: 38.4237, lng: 27.1428, tz: 'Europe/Istanbul', popular: true },
  { name: 'Kahramanmaraş', country: 'Türkiye', lat: 37.5858, lng: 36.9371, tz: 'Europe/Istanbul' },
  { name: 'Karabük', country: 'Türkiye', lat: 41.2061, lng: 32.6204, tz: 'Europe/Istanbul' },
  { name: 'Karaman', country: 'Türkiye', lat: 37.1759, lng: 33.2287, tz: 'Europe/Istanbul' },
  { name: 'Kars', country: 'Türkiye', lat: 40.6167, lng: 43.1000, tz: 'Europe/Istanbul' },
  { name: 'Kastamonu', country: 'Türkiye', lat: 41.3887, lng: 33.7827, tz: 'Europe/Istanbul' },
  { name: 'Kayseri', country: 'Türkiye', lat: 38.7312, lng: 35.4787, tz: 'Europe/Istanbul' },
  { name: 'Kırıkkale', country: 'Türkiye', lat: 39.8468, lng: 33.5153, tz: 'Europe/Istanbul' },
  { name: 'Kırklareli', country: 'Türkiye', lat: 41.7333, lng: 27.2167, tz: 'Europe/Istanbul' },
  { name: 'Kırşehir', country: 'Türkiye', lat: 39.1425, lng: 34.1709, tz: 'Europe/Istanbul' },
  { name: 'Kilis', country: 'Türkiye', lat: 36.7184, lng: 37.1212, tz: 'Europe/Istanbul' },
  { name: 'Kocaeli', country: 'Türkiye', lat: 40.8533, lng: 29.8815, tz: 'Europe/Istanbul' },
  { name: 'Konya', country: 'Türkiye', lat: 37.8746, lng: 32.4932, tz: 'Europe/Istanbul', popular: true },
  { name: 'Kütahya', country: 'Türkiye', lat: 39.4167, lng: 29.9833, tz: 'Europe/Istanbul' },
  { name: 'Malatya', country: 'Türkiye', lat: 38.3552, lng: 38.3095, tz: 'Europe/Istanbul' },
  { name: 'Manisa', country: 'Türkiye', lat: 38.6191, lng: 27.4289, tz: 'Europe/Istanbul' },
  { name: 'Mardin', country: 'Türkiye', lat: 37.3212, lng: 40.7245, tz: 'Europe/Istanbul' },
  { name: 'Mersin', country: 'Türkiye', lat: 36.8121, lng: 34.6415, tz: 'Europe/Istanbul' },
  { name: 'Muğla', country: 'Türkiye', lat: 37.2153, lng: 28.3636, tz: 'Europe/Istanbul' },
  { name: 'Muş', country: 'Türkiye', lat: 38.7432, lng: 41.5064, tz: 'Europe/Istanbul' },
  { name: 'Nevşehir', country: 'Türkiye', lat: 38.6244, lng: 34.7239, tz: 'Europe/Istanbul' },
  { name: 'Niğde', country: 'Türkiye', lat: 37.9667, lng: 34.6833, tz: 'Europe/Istanbul' },
  { name: 'Ordu', country: 'Türkiye', lat: 40.9839, lng: 37.8764, tz: 'Europe/Istanbul' },
  { name: 'Osmaniye', country: 'Türkiye', lat: 37.0742, lng: 36.2478, tz: 'Europe/Istanbul' },
  { name: 'Rize', country: 'Türkiye', lat: 41.0201, lng: 40.5234, tz: 'Europe/Istanbul' },
  { name: 'Sakarya', country: 'Türkiye', lat: 40.7569, lng: 30.3781, tz: 'Europe/Istanbul' },
  { name: 'Samsun', country: 'Türkiye', lat: 41.2867, lng: 36.3300, tz: 'Europe/Istanbul' },
  { name: 'Siirt', country: 'Türkiye', lat: 37.9333, lng: 41.9500, tz: 'Europe/Istanbul' },
  { name: 'Sinop', country: 'Türkiye', lat: 42.0231, lng: 35.1531, tz: 'Europe/Istanbul' },
  { name: 'Sivas', country: 'Türkiye', lat: 39.7477, lng: 37.0179, tz: 'Europe/Istanbul' },
  { name: 'Şanlıurfa', country: 'Türkiye', lat: 37.1674, lng: 38.7955, tz: 'Europe/Istanbul' },
  { name: 'Şırnak', country: 'Türkiye', lat: 37.5164, lng: 42.4611, tz: 'Europe/Istanbul' },
  { name: 'Tekirdağ', country: 'Türkiye', lat: 40.9833, lng: 27.5167, tz: 'Europe/Istanbul' },
  { name: 'Tokat', country: 'Türkiye', lat: 40.3167, lng: 36.5500, tz: 'Europe/Istanbul' },
  { name: 'Trabzon', country: 'Türkiye', lat: 41.0015, lng: 39.7178, tz: 'Europe/Istanbul', popular: true },
  { name: 'Tunceli', country: 'Türkiye', lat: 39.1079, lng: 39.5401, tz: 'Europe/Istanbul' },
  { name: 'Uşak', country: 'Türkiye', lat: 38.6823, lng: 29.4082, tz: 'Europe/Istanbul' },
  { name: 'Van', country: 'Türkiye', lat: 38.5012, lng: 43.3730, tz: 'Europe/Istanbul' },
  { name: 'Yalova', country: 'Türkiye', lat: 40.6500, lng: 29.2667, tz: 'Europe/Istanbul' },
  { name: 'Yozgat', country: 'Türkiye', lat: 39.8181, lng: 34.8147, tz: 'Europe/Istanbul' },
  { name: 'Zonguldak', country: 'Türkiye', lat: 41.4564, lng: 31.7987, tz: 'Europe/Istanbul' },

  // Türkiye — Önemli İlçeler
  { name: 'Alanya', country: 'Antalya, Türkiye', lat: 36.5444, lng: 31.9954, tz: 'Europe/Istanbul' },
  { name: 'Bodrum', country: 'Muğla, Türkiye', lat: 37.0344, lng: 27.4305, tz: 'Europe/Istanbul' },
  { name: 'Fethiye', country: 'Muğla, Türkiye', lat: 36.6220, lng: 29.1164, tz: 'Europe/Istanbul' },
  { name: 'Gebze', country: 'Kocaeli, Türkiye', lat: 40.8028, lng: 29.4307, tz: 'Europe/Istanbul' },
  { name: 'İskenderun', country: 'Hatay, Türkiye', lat: 36.5872, lng: 36.1735, tz: 'Europe/Istanbul' },
  { name: 'Tarsus', country: 'Mersin, Türkiye', lat: 36.9166, lng: 34.8952, tz: 'Europe/Istanbul' },
  { name: 'Üsküdar', country: 'İstanbul, Türkiye', lat: 41.0234, lng: 29.0152, tz: 'Europe/Istanbul' },
  { name: 'Kadıköy', country: 'İstanbul, Türkiye', lat: 40.9903, lng: 29.0293, tz: 'Europe/Istanbul' },

  // Dünya Şehirleri
  { name: 'Mekke', country: 'Suudi Arabistan', lat: 21.4225, lng: 39.8262, tz: 'Asia/Riyadh', popular: true },
  { name: 'Medine', country: 'Suudi Arabistan', lat: 24.4672, lng: 39.6111, tz: 'Asia/Riyadh' },
  { name: 'Kudüs', country: 'Filistin', lat: 31.7683, lng: 35.2137, tz: 'Asia/Jerusalem' },
  { name: 'Lefkoşa', country: 'KKTC', lat: 35.1856, lng: 33.3823, tz: 'Asia/Nicosia' },
  { name: 'Bakü', country: 'Azerbaycan', lat: 40.4093, lng: 49.8671, tz: 'Asia/Baku' },
  { name: 'Saraybosna', country: 'Bosna Hersek', lat: 43.8563, lng: 18.4131, tz: 'Europe/Sarajevo' },
  { name: 'Berlin', country: 'Almanya', lat: 52.5200, lng: 13.4050, tz: 'Europe/Berlin' },
  { name: 'Münih', country: 'Almanya', lat: 48.1351, lng: 11.5820, tz: 'Europe/Berlin' },
  { name: 'Köln', country: 'Almanya', lat: 50.9375, lng: 6.9603, tz: 'Europe/Berlin' },
  { name: 'Frankfurt', country: 'Almanya', lat: 50.1109, lng: 8.6821, tz: 'Europe/Berlin' },
  { name: 'Viyana', country: 'Avusturya', lat: 48.2082, lng: 16.3738, tz: 'Europe/Vienna' },
  { name: 'Amsterdam', country: 'Hollanda', lat: 52.3676, lng: 4.9041, tz: 'Europe/Amsterdam' },
  { name: 'Brüksel', country: 'Belçika', lat: 50.8503, lng: 4.3517, tz: 'Europe/Brussels' },
  { name: 'Paris', country: 'Fransa', lat: 48.8566, lng: 2.3522, tz: 'Europe/Paris' },
  { name: 'Londra', country: 'Birleşik Krallık', lat: 51.5074, lng: -0.1278, tz: 'Europe/London' },
  { name: 'Zürih', country: 'İsviçre', lat: 47.3769, lng: 8.5417, tz: 'Europe/Zurich' },
  { name: 'Stockholm', country: 'İsveç', lat: 59.3293, lng: 18.0686, tz: 'Europe/Stockholm' },
  { name: 'New York', country: 'ABD', lat: 40.7128, lng: -74.0060, tz: 'America/New_York' },
  { name: 'Los Angeles', country: 'ABD', lat: 34.0522, lng: -118.2437, tz: 'America/Los_Angeles' },
  { name: 'Toronto', country: 'Kanada', lat: 43.6532, lng: -79.3832, tz: 'America/Toronto' },
  { name: 'Kahire', country: 'Mısır', lat: 30.0444, lng: 31.2357, tz: 'Africa/Cairo' },
  { name: 'Dubai', country: 'BAE', lat: 25.2048, lng: 55.2708, tz: 'Asia/Dubai' },
  { name: 'Doha', country: 'Katar', lat: 25.2854, lng: 51.5310, tz: 'Asia/Qatar' },
  { name: 'Taşkent', country: 'Özbekistan', lat: 41.2995, lng: 69.2401, tz: 'Asia/Tashkent' },
  { name: 'Kuala Lumpur', country: 'Malezya', lat: 3.1390, lng: 101.6869, tz: 'Asia/Kuala_Lumpur' },
  { name: 'Cakarta', country: 'Endonezya', lat: -6.2088, lng: 106.8456, tz: 'Asia/Jakarta' },
  { name: 'Tokyo', country: 'Japonya', lat: 35.6762, lng: 139.6503, tz: 'Asia/Tokyo' },
  { name: 'Sidney', country: 'Avustralya', lat: -33.8688, lng: 151.2093, tz: 'Australia/Sydney' }
];

/**
 * Türkçe karakterleri sadeleştirerek esnek arama metni üretir.
 */
export function normalizeTr(str) {
  return (str || '')
    .replace(/İ/g, 'i')
    .replace(/I/g, 'i')
    .replace(/ı/g, 'i')
    .toLowerCase()
    .replace(/[âá]/g, 'a')
    .replace(/ç/g, 'c')
    .replace(/ğ/g, 'g')
    .replace(/ö/g, 'o')
    .replace(/ş/g, 's')
    .replace(/ü/g, 'u')
    .trim();
}

export function searchCities(query, limit = 12) {
  const q = normalizeTr(query);
  if (!q) {
    return CITIES.filter(c => c.popular);
  }
  const scored = [];
  for (const city of CITIES) {
    const nName = normalizeTr(city.name);
    const nCountry = normalizeTr(city.country);
    let score = 0;
    if (nName === q) score = 100;
    else if (nName.startsWith(q)) score = 80;
    else if (nName.includes(q)) score = 50;
    else if (nCountry.includes(q)) score = 25;
    if (score > 0) scored.push({ city, score });
  }
  scored.sort((a, b) => b.score - a.score || a.city.name.localeCompare(b.city.name, 'tr'));
  return scored.slice(0, limit).map(s => s.city);
}

/**
 * Verilen enlem/boylama en yakın kayıtlı şehri çevrimdışı olarak bulur.
 */
export function findNearestCity(lat, lng) {
  let best = null;
  let minDistSq = Infinity;
  for (const c of CITIES) {
    const dLat = c.lat - lat;
    const dLng = (c.lng - lng) * Math.cos((lat * Math.PI) / 180);
    const dSq = dLat * dLat + dLng * dLng;
    if (dSq < minDistSq) {
      minDistSq = dSq;
      best = c;
    }
  }
  // ~111 km per degree; if within ~60 km, return city name; otherwise generic coordinate label
  const distKm = Math.sqrt(minDistSq) * 111.32;
  if (best && distKm < 65) {
    return { ...best, lat, lng, detected: true };
  }
  return {
    name: `${lat.toFixed(3)}°, ${lng.toFixed(3)}°`,
    country: 'GPS Konumu',
    lat,
    lng,
    tz: Intl.DateTimeFormat().resolvedOptions().timeZone || 'Europe/Istanbul',
    detected: true
  };
}
