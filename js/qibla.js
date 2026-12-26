/**
 * Kıble açısı, Kâbe mesafesi, pusula yönleri ve Güneş azimut/yükseklik hesaplamaları.
 */

export const KAABA = {
  lat: 21.422487,
  lng: 39.826206
};

const DEG = Math.PI / 180;
const RAD = 180 / Math.PI;

export function normalizeAngle(deg) {
  return ((deg % 360) + 360) % 360;
}

/**
 * En kısa açı farkını [-180, 180] aralığında verir.
 * Pozitif değer sağa (saat yönünde), negatif değer sola dönülmesi gerektiğini gösterir.
 */
export function signedAngleDiff(target, current) {
  let diff = normalizeAngle(target - current);
  if (diff > 180) diff -= 360;
  return diff;
}

/**
 * Küresel trigonometri ile büyük daire (great-circle) Kıble yönünü (0°-360° Kuzeyden saat yönünde) hesaplar.
 */
export function calculateQiblaBearing(lat, lng) {
  const phi1 = lat * DEG;
  const phi2 = KAABA.lat * DEG;
  const dLambda = (KAABA.lng - lng) * DEG;

  const y = Math.sin(dLambda) * Math.cos(phi2);
  const x = Math.cos(phi1) * Math.sin(phi2) - Math.sin(phi1) * Math.cos(phi2) * Math.cos(dLambda);
  const bearing = Math.atan2(y, x) * RAD;
  return normalizeAngle(bearing);
}

/**
 * Haversine formülü ile Kâbe'ye olan kuş uçuşu mesafeyi kilometre cinsinden hesaplar.
 */
export function calculateDistanceToKaaba(lat, lng) {
  const R = 6371.0088; // Dünya ortalama yarıçapı (km)
  const phi1 = lat * DEG;
  const phi2 = KAABA.lat * DEG;
  const dPhi = (KAABA.lat - lat) * DEG;
  const dLambda = (KAABA.lng - lng) * DEG;

  const a =
    Math.sin(dPhi / 2) ** 2 +
    Math.cos(phi1) * Math.cos(phi2) * Math.sin(dLambda / 2) ** 2;
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  return R * c;
}

const DIRECTIONS_TR = [
  { abbr: 'K', name: 'Kuzey' },
  { abbr: 'KD', name: 'Kuzeydoğu' },
  { abbr: 'D', name: 'Doğu' },
  { abbr: 'GD', name: 'Güneydoğu' },
  { abbr: 'G', name: 'Güney' },
  { abbr: 'GB', name: 'Güneybatı' },
  { abbr: 'B', name: 'Batı' },
  { abbr: 'KB', name: 'Kuzeybatı' }
];

export function getCardinalDirection(deg) {
  const idx = Math.round(normalizeAngle(deg) / 45) % 8;
  return DIRECTIONS_TR[idx];
}

/**
 * Kullanıcının mevcut bakış yönüne göre Kıbleye hizalanma rehberi üretir.
 */
export function getQiblaGuidance(heading, qiblaBearing, tolerance = 4) {
  const diff = signedAngleDiff(qiblaBearing, heading);
  const absDiff = Math.abs(diff);

  if (absDiff <= tolerance) {
    return {
      aligned: true,
      diff,
      absDiff,
      label: 'Kıble Doğru Yönde',
      sublabel: `Hizalandı (±${absDiff.toFixed(0)}°)`,
      direction: 'aligned'
    };
  }
  if (diff > 0) {
    return {
      aligned: false,
      diff,
      absDiff,
      label: `Sağa ${Math.round(absDiff)}° dönün`,
      sublabel: 'Kıble işaretini üst çizgiye getirin',
      direction: 'right'
    };
  }
  return {
    aligned: false,
    diff,
    absDiff,
    label: `Sola ${Math.round(absDiff)}° dönün`,
    sublabel: 'Kıble işaretini üst çizgiye getirin',
    direction: 'left'
  };
}

/**
 * Verilen tarih ve konum için Güneş'in azimut (0°-360°) ve ufuk yüksekliği (derece) değerlerini hesaplar.
 * Pusula sensörü olmadan veya kalibrasyonu doğrulamak için Güneş'e göre Kıble yönünü gösterir.
 */
export function calculateSunPosition(date, lat, lng) {
  // Julian Day (UTC)
  const jd = date.getTime() / 86400000 + 2440587.5;
  const n = jd - 2451545.0;

  // Ortalama boylam ve anomali
  const L = normalizeAngle(280.460 + 0.9856474 * n);
  const g = normalizeAngle(357.528 + 0.9856003 * n) * DEG;

  // Ekliptik boylam ve eğiklik
  const lambda = (L + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g)) * DEG;
  const epsilon = (23.439 - 0.0000004 * n) * DEG;

  // Sağ açıklık (RA) ve deklinasyon (dec)
  const sinDec = Math.sin(epsilon) * Math.sin(lambda);
  const dec = Math.asin(sinDec);
  const ra = Math.atan2(Math.cos(epsilon) * Math.sin(lambda), Math.cos(lambda));

  // Greenwich Ortalama Yıldız Zamanı (GMST)
  const gmst = normalizeAngle(280.46061837 + 360.98564736629 * n);
  const lst = normalizeAngle(gmst + lng) * DEG;

  // Saat açısı (Hour Angle)
  const ha = lst - ra;
  const phi = lat * DEG;

  const sinAlt = Math.sin(phi) * Math.sin(dec) + Math.cos(phi) * Math.cos(dec) * Math.cos(ha);
  const altitude = Math.asin(Math.max(-1, Math.min(1, sinAlt))) * RAD;

  const y = -Math.sin(ha);
  const x = Math.tan(dec) * Math.cos(phi) - Math.sin(phi) * Math.cos(ha);
  const azimuth = normalizeAngle(Math.atan2(y, x) * RAD);

  return {
    azimuth,
    altitude,
    isDaylight: altitude > -0.833
  };
}

/**
 * Güneş'e göre Kıble yönü için anlaşılır Türkçe rehber metni üretir.
 */
export function getSolarQiblaHint(date, lat, lng, qiblaBearing) {
  const sun = calculateSunPosition(date, lat, lng);
  if (!sun.isDaylight) {
    return {
      available: false,
      sun,
      text: 'Güneş ufuk altında; gece saatlerinde pusula sensörü veya harita yönünü kullanın.'
    };
  }
  const diff = signedAngleDiff(qiblaBearing, sun.azimuth);
  const absDiff = Math.round(Math.abs(diff));
  if (absDiff <= 5) {
    return {
      available: true,
      sun,
      text: `Şu an Güneş (${Math.round(sun.azimuth)}°) neredeyse tam Kıble yönünde!`
    };
  }
  const side = diff > 0 ? 'sağına' : 'soluna';
  return {
    available: true,
    sun,
    text: `Yüzünüzü Güneş'e (${Math.round(sun.azimuth)}°) döndüğünüzde Kıble ${absDiff}° ${side} düşer.`
  };
}
