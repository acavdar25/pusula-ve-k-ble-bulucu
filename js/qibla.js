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
 * WGS-84 elipsoidi üzerinde Vincenty ters jeodezik formülüyle yüksek hassasiyetli
 * Kıble açısı (0.001°) ve Kâbe mesafesi (km) hesaplar.
 */
function vincentyToKaaba(lat, lng) {
  const a = 6378137.0;
  const f = 1 / 298.257223563;
  const b = (1 - f) * a;

  const phi1 = lat * DEG;
  const phi2 = KAABA.lat * DEG;
  const L = (KAABA.lng - lng) * DEG;

  const U1 = Math.atan((1 - f) * Math.tan(phi1));
  const U2 = Math.atan((1 - f) * Math.tan(phi2));
  const sinU1 = Math.sin(U1), cosU1 = Math.cos(U1);
  const sinU2 = Math.sin(U2), cosU2 = Math.cos(U2);

  let lambda = L;
  let sinSigma = 0, cosSigma = 0, sigma = 0, cosSqAlpha = 0, cos2SigmaM = 0;
  let converged = false;

  for (let i = 0; i < 60; i++) {
    const sinL = Math.sin(lambda), cosL = Math.cos(lambda);
    const t1 = cosU2 * sinL;
    const t2 = cosU1 * sinU2 - sinU1 * cosU2 * cosL;
    sinSigma = Math.hypot(t1, t2);
    if (sinSigma === 0) return { bearing: 0, distanceKm: 0 };
    cosSigma = sinU1 * sinU2 + cosU1 * cosU2 * cosL;
    sigma = Math.atan2(sinSigma, cosSigma);
    const sinAlpha = (cosU1 * cosU2 * sinL) / sinSigma;
    cosSqAlpha = 1 - sinAlpha * sinAlpha;
    cos2SigmaM = cosSqAlpha !== 0 ? cosSigma - (2 * sinU1 * sinU2) / cosSqAlpha : 0;
    const C = (f / 16) * cosSqAlpha * (4 + f * (4 - 3 * cosSqAlpha));
    const prev = lambda;
    lambda = L + (1 - C) * f * sinAlpha * (
      sigma + C * sinSigma * (cos2SigmaM + C * cosSigma * (-1 + 2 * cos2SigmaM * cos2SigmaM))
    );
    if (Math.abs(lambda - prev) < 1e-12) {
      converged = true;
      break;
    }
  }

  if (!converged) {
    const y = Math.sin(L) * Math.cos(phi2);
    const x = Math.cos(phi1) * Math.sin(phi2) - Math.sin(phi1) * Math.cos(phi2) * Math.cos(L);
    const dPhi = phi2 - phi1;
    const h = Math.sin(dPhi / 2) ** 2 + Math.cos(phi1) * Math.cos(phi2) * Math.sin(L / 2) ** 2;
    return {
      bearing: normalizeAngle(Math.atan2(y, x) * RAD),
      distanceKm: 6371.0088 * 2 * Math.atan2(Math.sqrt(h), Math.sqrt(1 - h))
    };
  }

  const uSq = cosSqAlpha * (a * a - b * b) / (b * b);
  const A = 1 + (uSq / 16384) * (4096 + uSq * (-768 + uSq * (320 - 175 * uSq)));
  const B = (uSq / 1024) * (256 + uSq * (-128 + uSq * (74 - 47 * uSq)));
  const dSigma = B * sinSigma * (
    cos2SigmaM + (B / 4) * (
      cosSigma * (-1 + 2 * cos2SigmaM * cos2SigmaM) -
      (B / 6) * cos2SigmaM * (-3 + 4 * sinSigma * sinSigma) * (-3 + 4 * cos2SigmaM * cos2SigmaM)
    )
  );
  const alpha1 = Math.atan2(cosU2 * Math.sin(lambda), cosU1 * sinU2 - sinU1 * cosU2 * Math.cos(lambda));
  return {
    bearing: normalizeAngle(alpha1 * RAD),
    distanceKm: (b * A * (sigma - dSigma)) / 1000
  };
}

export function calculateQiblaBearing(lat, lng) {
  return vincentyToKaaba(lat, lng).bearing;
}

export function calculateDistanceToKaaba(lat, lng) {
  return vincentyToKaaba(lat, lng).distanceKm;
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
 * Kullanıcının mevcut bakış yönüne göre hassas Kıble hizalanma rehberi üretir.
 */
export function getQiblaGuidance(heading, qiblaBearing, tolerance = 2.5) {
  const diff = signedAngleDiff(qiblaBearing, heading);
  const absDiff = Math.abs(diff);

  if (absDiff <= tolerance) {
    return {
      aligned: true,
      diff,
      absDiff,
      label: 'Kıble Doğru Yönde ✓',
      sublabel: `Hassas Hiza (±${absDiff.toFixed(1)}°)`,
      direction: 'aligned'
    };
  }
  if (diff > 0) {
    return {
      aligned: false,
      diff,
      absDiff,
      label: `Sağa ${absDiff.toFixed(1)}° dönün`,
      sublabel: 'Kıble işaretini üst çizgiye getirin',
      direction: 'right'
    };
  }
  return {
    aligned: false,
    diff,
    absDiff,
    label: `Sola ${absDiff.toFixed(1)}° dönün`,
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
