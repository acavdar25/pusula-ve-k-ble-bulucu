/**
 * Mîkat Donanım Sensör Motoru (js/sensors.js)
 * - Gerçek GPS canlı izleme (navigator.geolocation.watchPosition) + ters coğrafi kodlama
 * - Gerçek pusula sensörleri:
 *   1) W3C AbsoluteOrientationSensor (Android Chrome - 3B kuaterniyon, eğim telafili)
 *   2) iOS Safari webkitCompassHeading + webkitCompassAccuracy
 *   3) deviceorientationabsolute / deviceorientation (3B Euler rotasyon matrisi ile eğim telafili)
 * - Jeomanyetik sapma (Magnetic Declination) yaklaşımı ile Gerçek Kuzey (True North) düzeltmesi
 * - Dairesel sin/cos alçak geçiren filtre (0°/360° geçişinde sarsıntısız)
 * - Canlı eğim (beta/gamma) verisi ile dahili su terazisi desteği
 */

import { normalizeAngle } from './qibla.js';

const DEG = Math.PI / 180;
const RAD = 180 / Math.PI;

/**
 * Verilen enlem/boylam için yaklaşık jeomanyetik sapma açısını (derece, Doğu pozitif / Batı negatif) hesaplar.
 * WMM2025 manyetik kuzey kutbu (86.0°K, 142.0°D civarı) + bölgesel düzeltme yaklaşımı.
 * Türkiye için ~+5.8° ile +6.8° Doğu aralığında tutarlı sonuç verir.
 */
export function estimateMagneticDeclination(lat, lng) {
  const poleLat = 86.0 * DEG;
  const poleLng = 142.0 * DEG;
  const phi = lat * DEG;
  const dLam = poleLng - lng * DEG;

  const y = Math.sin(dLam) * Math.cos(poleLat);
  const x = Math.cos(phi) * Math.sin(poleLat) - Math.sin(phi) * Math.cos(poleLat) * Math.cos(dLam);
  const dipoleDecl = Math.atan2(y, x) * RAD;

  // Avrupa / Orta Doğu / Amerika bölgesel kuadrupol ince ayarı (yaklaşık ±1° hassasiyet)
  const regionalAdjust =
    2.4 * Math.sin((lng - 10) * DEG) * Math.cos(phi) +
    1.1 * Math.cos((lng - 40) * DEG) * Math.sin(phi);

  return Math.max(-35, Math.min(35, dipoleDecl + regionalAdjust));
}

/**
 * 3B Euler açılarından (alpha, beta, gamma) tam eğim telafili pusula açısı (0°-360°) hesaplar.
 * W3C DeviceOrientation spesifikasyonundaki Z-X'-Y'' rotasyon matrisini kullanır.
 */
function computeTiltCompensatedHeading(alphaDeg, betaDeg, gammaDeg) {
  const alpha = alphaDeg * DEG;
  const beta = (betaDeg || 0) * DEG;
  const gamma = (gammaDeg || 0) * DEG;

  const cA = Math.cos(alpha), sA = Math.sin(alpha);
  const cB = Math.cos(beta), sB = Math.sin(beta);
  const cG = Math.cos(gamma), sG = Math.sin(gamma);

  // Telefonun üst kenarının (ekran +Y ekseni) yatay düzlemdeki kuzey/doğu bileşenleri
  const vx = -cA * sG - sA * sB * cG;
  const vy = -sA * sG + cA * sB * cG;

  // Alternatif olarak cihaz düz tutuluyorsa ekran +Y vektörünün projeksiyonu:
  // R12 = -sA * cB, R22 = cA * cB -> heading = atan2(-R12, R22) = alpha (ters işaretli)
  const r12 = -sA * cB;
  const r22 = cA * cB;

  let heading;
  // Cihaz neredeyse dikeyse (beta > 55° veya < -55°) -Z (arka kamera) eksenini kullan
  if (Math.abs(betaDeg || 0) > 55) {
    heading = Math.atan2(vx, vy) * RAD;
  } else {
    // Ekran üst kenarının gerçek yönü (0 = Kuzey, 90 = Doğu)
    heading = Math.atan2(-r12, r22) * RAD;
    // Saat yönünde azimuta çevir
    heading = 360 - heading;
  }

  return normalizeAngle(heading);
}

/**
 * Kuaterniyon [x, y, z, w] değerinden tam eğim telafili pusula açısı ve eğim (pitch/roll) hesaplar.
 */
function headingFromQuaternion(q) {
  const [x, y, z, w] = q;
  // Cihaz +Y ekseninin (ekran üst kenarı) dünya koordinat sistemindeki yönü (X=Doğu, Y=Kuzey, Z=Yukarı)
  const east = 2 * (x * y - w * z);
  const north = 1 - 2 * (x * x + z * z);

  // Cihaz -Z ekseni (arka kamera yönü, dikey tutuş için)
  const camEast = -2 * (x * z + w * y);
  const camNorth = -2 * (y * z - w * x);

  // Eğim (pitch ve roll)
  const sinP = Math.max(-1, Math.min(1, 2 * (w * x + y * z)));
  const pitch = Math.asin(sinP) * RAD;
  const roll = Math.atan2(2 * (w * y - z * x), 1 - 2 * (x * x + y * y)) * RAD;

  // Cihaz dikey tutuluyorsa arka kamera yönünü, yatay tutuluyorsa ekran üst kenarını kullan
  const heading =
    Math.abs(pitch) > 55
      ? normalizeAngle(Math.atan2(camEast, camNorth) * RAD)
      : normalizeAngle(Math.atan2(east, north) * RAD);

  return { heading, pitch, roll };
}

/**
 * Canlı GPS İzleyici (watchPosition + ters coğrafi kodlama)
 */
export class LiveGPSController {
  constructor({ onUpdate, onStatus, onError }) {
    this.onUpdate = onUpdate;
    this.onStatus = onStatus;
    this.onError = onError;
    this.watchId = null;
    this.active = false;
    this.lastGeocodeCoord = null;
    this.lastGeocodeName = null;
  }

  isSupported() {
    return typeof navigator !== 'undefined' && 'geolocation' in navigator;
  }

  start() {
    if (!this.isSupported()) {
      this.onStatus?.({ state: 'unsupported', message: 'Bu tarayıcıda GPS sensörü desteklenmiyor.' });
      return false;
    }
    if (!window.isSecureContext && location.hostname !== 'localhost' && location.hostname !== '127.0.0.1') {
      this.onStatus?.({ state: 'insecure', message: 'Gerçek GPS için HTTPS bağlantısı gereklidir.' });
      return false;
    }

    this.stop();
    this.active = true;
    this.onStatus?.({ state: 'searching', message: 'GPS uydularına bağlanılıyor...' });

    this.watchId = navigator.geolocation.watchPosition(
      async pos => {
        const { latitude, longitude, accuracy, altitude, heading, speed } = pos.coords;
        const fix = {
          lat: latitude,
          lng: longitude,
          accuracy: typeof accuracy === 'number' ? Math.round(accuracy) : null,
          altitude: typeof altitude === 'number' ? Math.round(altitude) : null,
          gpsHeading: typeof heading === 'number' && !Number.isNaN(heading) ? heading : null,
          speed: typeof speed === 'number' && !Number.isNaN(speed) ? speed : null,
          timestamp: pos.timestamp || Date.now(),
          placeName: this.lastGeocodeName
        };

        this.onStatus?.({
          state: 'locked',
          accuracy: fix.accuracy,
          message: fix.accuracy ? `GPS Kilitli (±${fix.accuracy} m)` : 'GPS Kilitli'
        });
        this.onUpdate?.(fix);

        // Kullanıcı 500m'den fazla hareket ettiyse veya henüz yer adı alınmadıysa ters coğrafi kodlama yap
        if (this._shouldReverseGeocode(latitude, longitude)) {
          this.lastGeocodeCoord = { lat: latitude, lng: longitude };
          const place = await this._reverseGeocode(latitude, longitude);
          if (place && this.active) {
            this.lastGeocodeName = place;
            this.onUpdate?.({ ...fix, placeName: place });
          }
        }
      },
      err => {
        let state = 'error';
        let message = 'GPS konumu alınamadı.';
        if (err.code === 1) {
          state = 'denied';
          message = 'GPS konum izni reddedildi. Tarayıcı ayarlarından izin verebilirsiniz.';
          this.stop();
        } else if (err.code === 2) {
          message = 'GPS sinyali zayıf — açık alana geçin veya manuel şehir seçin.';
        } else if (err.code === 3) {
          message = 'GPS zaman aşımına uğradı, yeniden deneniyor...';
        }
        this.onStatus?.({ state, message });
        this.onError?.(err, message);
      },
      {
        enableHighAccuracy: true,
        maximumAge: 4000,
        timeout: 15000
      }
    );

    return true;
  }

  stop() {
    if (this.watchId !== null && this.isSupported()) {
      navigator.geolocation.clearWatch(this.watchId);
      this.watchId = null;
    }
    this.active = false;
  }

  _shouldReverseGeocode(lat, lng) {
    if (!this.lastGeocodeCoord) return true;
    const dLat = lat - this.lastGeocodeCoord.lat;
    const dLng = lng - this.lastGeocodeCoord.lng;
    return Math.hypot(dLat, dLng) > 0.005; // ~500m
  }

  async _reverseGeocode(lat, lng) {
    try {
      const ctrl = new AbortController();
      const tid = setTimeout(() => ctrl.abort(), 4000);
      const url = `https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${lat.toFixed(5)}&lon=${lng.toFixed(5)}&zoom=12&accept-language=tr`;
      const resp = await fetch(url, { signal: ctrl.signal });
      clearTimeout(tid);
      if (!resp.ok) return null;
      const data = await resp.json();
      const a = data.address || {};
      const district = a.town || a.suburb || a.city_district || a.county || a.village;
      const city = a.city || a.province || a.state;
      const country = a.country || '';
      if (district && city && district !== city) {
        return { name: district, country: `${city}, ${country}`.replace(/,\s*$/, '') };
      }
      if (city) {
        return { name: city, country };
      }
      return null;
    } catch {
      return null;
    }
  }
}

/**
 * Gerçek Donanım Pusula Kontrolcüsü
 */
export class HardwareCompassController {
  constructor({ onReading, onStatus }) {
    this.onReading = onReading;
    this.onStatus = onStatus;
    this.active = false;
    this.source = 'none'; // 'absolute-sensor' | 'webkit' | 'absolute-event' | 'relative-event'
    this.declination = 0;
    this.applyTrueNorth = true;

    // Dairesel yumuşatma vektörleri
    this.smoothSin = 0;
    this.smoothCos = 1;
    this.hasFirstSample = false;

    this._sensor = null;
    this._boundOrient = this._handleDeviceOrientation.bind(this);
    this._noDataTimer = null;
  }

  setLocationForDeclination(lat, lng) {
    this.declination = estimateMagneticDeclination(lat, lng);
  }

  setTrueNorthCorrection(enabled) {
    this.applyTrueNorth = Boolean(enabled);
  }

  needsExplicitPermission() {
    return (
      typeof DeviceOrientationEvent !== 'undefined' &&
      typeof DeviceOrientationEvent.requestPermission === 'function'
    );
  }

  /**
   * Gerçek donanım pusulasını başlatır.
   * userInitiated=true ise iOS 13+ izin diyaloğunu da tetikler.
   */
  async start({ userInitiated = false } = {}) {
    if (!window.isSecureContext && location.hostname !== 'localhost' && location.hostname !== '127.0.0.1') {
      this.onStatus?.({
        state: 'insecure',
        source: 'none',
        message: 'Gerçek pusula sensörü için HTTPS bağlantısı gereklidir.'
      });
      return false;
    }

    this.stop();
    this.hasFirstSample = false;

    // 1) iOS 13+ izin akışı
    if (this.needsExplicitPermission()) {
      if (!userInitiated) {
        this.onStatus?.({
          state: 'needs-permission',
          source: 'none',
          message: 'Gerçek pusula sensörünü başlatmak için dokunun.'
        });
        return false;
      }
      try {
        const perm = await DeviceOrientationEvent.requestPermission();
        if (perm !== 'granted') {
          this.onStatus?.({
            state: 'denied',
            source: 'none',
            message: 'Pusula ve hareket sensörü izni verilmedi.'
          });
          return false;
        }
      } catch {
        this.onStatus?.({
          state: 'denied',
          source: 'none',
          message: 'Sensör izni alınamadı.'
        });
        return false;
      }
    }

    // 2) W3C AbsoluteOrientationSensor (Android Chrome/Edge — donanım füzyonlu 3B kuaterniyon)
    if (typeof window.AbsoluteOrientationSensor === 'function') {
      try {
        if (navigator.permissions?.query) {
          const [acc, mag, gyro] = await Promise.all([
            navigator.permissions.query({ name: 'accelerometer' }).catch(() => ({ state: 'granted' })),
            navigator.permissions.query({ name: 'magnetometer' }).catch(() => ({ state: 'granted' })),
            navigator.permissions.query({ name: 'gyroscope' }).catch(() => ({ state: 'granted' }))
          ]);
          if (acc.state === 'denied' || mag.state === 'denied' || gyro.state === 'denied') {
            throw new Error('sensor-denied');
          }
        }
        const sensor = new window.AbsoluteOrientationSensor({ frequency: 30, referenceFrame: 'screen' });
        sensor.addEventListener('reading', () => {
          if (!sensor.quaternion) return;
          const { heading, pitch, roll } = headingFromQuaternion(sensor.quaternion);
          this._emitSample({
            rawMagneticHeading: heading,
            isTrueNorthAlready: false,
            pitch,
            roll,
            accuracy: null,
            source: 'absolute-sensor'
          });
        });
        sensor.addEventListener('error', () => {
          // Fallback olarak DeviceOrientation olaylarına geç
          this._stopGenericSensor();
          this._startDeviceOrientationEvents();
        });
        sensor.start();
        this._sensor = sensor;
        this.active = true;
        this.source = 'absolute-sensor';
        this.onStatus?.({
          state: 'listening',
          source: 'absolute-sensor',
          message: '3B Manyetometre sensörü bekleniyor...'
        });
        this._armNoDataTimeout();
        return true;
      } catch {
        // Fallback: DeviceOrientation olayları
      }
    }

    // 3) DeviceOrientationAbsolute / DeviceOrientation (iOS Safari + Android Firefox/Chrome)
    return this._startDeviceOrientationEvents();
  }

  _startDeviceOrientationEvents() {
    if (typeof DeviceOrientationEvent === 'undefined') {
      this.onStatus?.({
        state: 'unavailable',
        source: 'none',
        message: 'Bu cihazda pusula sensörü bulunamadı.'
      });
      return false;
    }

    if ('ondeviceorientationabsolute' in window) {
      window.addEventListener('deviceorientationabsolute', this._boundOrient, true);
      this.source = 'absolute-event';
    } else {
      window.addEventListener('deviceorientation', this._boundOrient, true);
      this.source = 'relative-event';
    }

    this.active = true;
    this.onStatus?.({
      state: 'listening',
      source: this.source,
      message: 'Pusula sensör verisi bekleniyor...'
    });
    this._armNoDataTimeout();
    return true;
  }

  _armNoDataTimeout() {
    clearTimeout(this._noDataTimer);
    this._noDataTimer = setTimeout(() => {
      if (this.active && !this.hasFirstSample) {
        this.onStatus?.({
          state: 'no-hardware',
          source: 'none',
          message: 'Manyetometre verisi alınamadı (masaüstü veya sensörsüz cihaz).'
        });
      }
    }, 2400);
  }

  _handleDeviceOrientation(event) {
    let rawHeading = null;
    let isTrueNorthAlready = false;
    let accuracy = null;
    let source = this.source;

    // iOS Safari gerçek pusula verisi
    if (typeof event.webkitCompassHeading === 'number' && !Number.isNaN(event.webkitCompassHeading)) {
      rawHeading = event.webkitCompassHeading;
      // iOS webkitCompassHeading Konum Servisleri açıksa genellikle True North verir
      isTrueNorthAlready = true;
      accuracy = typeof event.webkitCompassAccuracy === 'number' ? Math.round(event.webkitCompassAccuracy) : null;
      source = 'webkit';
    } else if (typeof event.alpha === 'number' && event.alpha !== null) {
      rawHeading = computeTiltCompensatedHeading(event.alpha, event.beta, event.gamma);
      isTrueNorthAlready = false;
      source = event.absolute ? 'absolute-event' : 'relative-event';
    }

    if (rawHeading === null) return;

    // Ekran döndürme telafisi (yatay/dikey mod)
    const screenAngle = window.screen?.orientation?.angle || window.orientation || 0;
    rawHeading = normalizeAngle(rawHeading + screenAngle);

    this._emitSample({
      rawMagneticHeading: rawHeading,
      isTrueNorthAlready,
      pitch: typeof event.beta === 'number' ? event.beta : 0,
      roll: typeof event.gamma === 'number' ? event.gamma : 0,
      accuracy,
      source
    });
  }

  _emitSample({ rawMagneticHeading, isTrueNorthAlready, pitch, roll, accuracy, source }) {
    clearTimeout(this._noDataTimer);

    const trueHeading =
      !isTrueNorthAlready && this.applyTrueNorth
        ? normalizeAngle(rawMagneticHeading + this.declination)
        : normalizeAngle(rawMagneticHeading);

    // Dairesel alçak geçiren filtre (sarsıntısız ama hızlı tepki)
    const rad = trueHeading * DEG;
    const alpha = this.hasFirstSample ? 0.24 : 1.0;
    this.smoothSin = this.smoothSin * (1 - alpha) + Math.sin(rad) * alpha;
    this.smoothCos = this.smoothCos * (1 - alpha) + Math.cos(rad) * alpha;

    const filteredHeading = normalizeAngle(Math.atan2(this.smoothSin, this.smoothCos) * RAD);

    if (!this.hasFirstSample) {
      this.hasFirstSample = true;
      const sourceLabel =
        source === 'absolute-sensor'
          ? '3B Manyetometre'
          : source === 'webkit'
            ? 'iOS Pusula'
            : source === 'absolute-event'
              ? 'Manyetik Sensör'
              : 'Göreli Sensör';

      this.onStatus?.({
        state: 'live',
        source,
        sourceLabel,
        accuracy,
        needsCalibration: typeof accuracy === 'number' && (accuracy < 0 || accuracy > 25),
        message:
          typeof accuracy === 'number' && accuracy > 0
            ? `${sourceLabel} Aktif (±${accuracy}°)`
            : `${sourceLabel} Aktif`
      });
    }

    // Düzlük kontrolü (Su terazisi: |pitch| <= 12 ve |roll| <= 12 ise ideal yatay)
    const tiltDeg = Math.hypot(pitch || 0, roll || 0);
    const isLevel = tiltDeg <= 14;

    this.onReading?.({
      heading: filteredHeading,
      magneticHeading: normalizeAngle(rawMagneticHeading),
      declination: this.declination,
      pitch: pitch || 0,
      roll: roll || 0,
      tiltDeg,
      isLevel,
      accuracy,
      source
    });
  }

  _stopGenericSensor() {
    if (this._sensor) {
      try {
        this._sensor.stop();
      } catch {
        // ignore
      }
      this._sensor = null;
    }
  }

  stop() {
    clearTimeout(this._noDataTimer);
    this._stopGenericSensor();
    window.removeEventListener('deviceorientationabsolute', this._boundOrient, true);
    window.removeEventListener('deviceorientation', this._boundOrient, true);
    this.active = false;
    this.hasFirstSample = false;
  }
}
