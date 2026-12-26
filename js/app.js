/**
 * Mîkat — Ana Uygulama Kontrolcüsü
 * Gerçek GPS (watchPosition) + 3B eğim telafili donanım pusulası + canlı su terazisi + namaz vakitleri.
 */

import { CITIES, searchCities, findNearestCity } from './cities.js';
import {
  calculateQiblaBearing,
  calculateDistanceToKaaba,
  getCardinalDirection,
  getQiblaGuidance,
  getSolarQiblaHint,
  normalizeAngle,
  signedAngleDiff
} from './qibla.js';
import {
  CALCULATION_METHODS,
  PRAYER_META,
  calculatePrayerTimes,
  fetchPrayerTimesWithFallback,
  getNowInTimezone,
  getPrayerStatus,
  formatCountdown,
  formatGregorianTr,
  formatHijriTr
} from './prayer-calc.js';
import {
  LiveGPSController,
  HardwareCompassController,
  estimateMagneticDeclination
} from './sensors.js';

const STORAGE_KEY = 'mikat_state_v2';

const DEFAULT_STATE = {
  location: CITIES.find(c => c.name === 'İstanbul') || CITIES[0],
  methodId: 'DIYANET',
  asrSchool: 'SHAFI',
  useOnlineApi: true,
  trueNorthCorrection: true,
  soundEnabled: true,
  theme: 'light',
  compassMode: 'qibla',
  alarms: {
    imsak: true,
    gunes: false,
    ogle: true,
    ikindi: true,
    aksam: true,
    yatsi: true
  }
};

function loadState() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY) || localStorage.getItem('mikat_state_v1');
    if (!raw) return structuredClone(DEFAULT_STATE);
    const parsed = JSON.parse(raw);
    return {
      ...DEFAULT_STATE,
      ...parsed,
      location: { ...DEFAULT_STATE.location, ...(parsed.location || {}) },
      alarms: { ...DEFAULT_STATE.alarms, ...(parsed.alarms || {}) }
    };
  } catch {
    return structuredClone(DEFAULT_STATE);
  }
}

function saveState(st) {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(st));
  } catch {
    // ignore storage errors
  }
}

const state = loadState();
let selectedDate = new Date();
let currentPrayerPayload = null;
let qiblaBearing = 151.6;
let kaabaDistance = 2405;
let lastPrayerFixCoord = null;

// Pusula ve eğim durumu
let targetHeading = 0;
let displayHeading = 0;
let wasAligned = false;
let lastNotifiedKey = '';

const $ = id => document.getElementById(id);

const els = {
  workspace: $('workspace-grid'),
  btnLiveGps: $('btn-live-gps'),
  gpsDot: $('gps-dot'),
  gpsBtnLabel: $('gps-btn-label'),
  locLabel: $('current-location-label'),
  btnOpenLocation: $('btn-open-location'),
  btnOpenImsakiye: $('btn-open-imsakiye'),
  btnOpenSettings: $('btn-open-settings'),
  btnToggleTheme: $('btn-toggle-theme'),
  themeIconMoon: $('theme-icon-moon'),
  themeIconSun: $('theme-icon-sun'),

  // Namaz Vakitleri
  prayerMethodSub: $('prayer-method-subtitle'),
  btnToday: $('btn-today'),
  btnPrevDay: $('btn-prev-day'),
  btnNextDay: $('btn-next-day'),
  dateGregorian: $('date-gregorian'),
  dateHijri: $('date-hijri'),
  heroNextName: $('hero-next-name'),
  heroCountdown: $('hero-countdown'),
  heroCountdownSub: $('hero-countdown-sub'),
  heroCurrentInfo: $('hero-current-info'),
  prayerSourceTag: $('prayer-source-tag'),
  solarArcProgress: $('solar-arc-progress'),
  solarOrb: $('solar-orb'),
  kerahatBanner: $('kerahat-banner'),
  kerahatText: $('kerahat-text'),
  prayerList: $('prayer-list'),

  // Pusula, Kıble & Donanım Sensörleri
  compassCoordSub: $('compass-coord-subtitle'),
  modeQibla: $('mode-qibla'),
  modeClassic: $('mode-classic'),
  guidanceStrip: $('guidance-strip'),
  guidanceMain: $('guidance-main'),
  guidanceSub: $('guidance-sub'),
  headingDeg: $('heading-deg'),
  headingDir: $('heading-dir'),
  compassContainer: $('compass-dial-container'),
  compassRotor: $('compass-rotor'),
  compassTicks: $('compass-ticks'),
  qiblaNeedle: $('qibla-needle-group'),
  classicNeedle: $('classic-needle-group'),
  sunMarker: $('sun-marker-group'),
  levelBubble: $('level-bubble'),
  levelTargetRing: $('level-target-ring'),
  sensorStatusBanner: $('sensor-status-banner'),
  sensorStatusDot: $('sensor-status-dot'),
  sensorStatusText: $('sensor-status-text'),
  metricQibla: $('metric-qibla-angle'),
  metricDist: $('metric-kaaba-dist'),
  metricDecl: $('metric-declination'),
  telemetryGps: $('telemetry-gps'),
  telemetryCompass: $('telemetry-compass'),
  telemetryLevel: $('telemetry-level'),
  btnEnableSensor: $('btn-enable-sensor'),
  btnSensorLabel: $('btn-sensor-label'),
  btnOpenCalibration: $('btn-open-calibration'),
  manualTestDetails: $('manual-test-details'),
  simSlider: $('sim-heading-slider'),
  btnSnapQibla: $('btn-snap-qibla'),
  solarQiblaText: $('solar-qibla-text'),

  // Mobil Alt Menü
  navVakitler: $('nav-vakitler'),
  navPusula: $('nav-pusula'),
  navImsakiye: $('nav-imsakiye'),

  // Modallar
  modalLocation: $('modal-location'),
  modalImsakiye: $('modal-imsakiye'),
  modalSettings: $('modal-settings'),
  modalCalibration: $('modal-calibration'),
  btnDetectGps: $('btn-detect-gps'),
  citySearch: $('city-search-input'),
  cityResults: $('city-results'),
  manualLat: $('manual-lat'),
  manualLng: $('manual-lng'),
  btnApplyCoords: $('btn-apply-coords'),
  imsakiyeSub: $('imsakiye-subtitle'),
  imsakiyeTbody: $('imsakiye-tbody'),
  selectMethod: $('select-method'),
  selectAsr: $('select-asr'),
  toggleOnlineApi: $('toggle-online-api'),
  toggleTrueNorth: $('toggle-true-north'),
  toggleSound: $('toggle-sound'),
  btnTestChime: $('btn-test-chime'),
  toast: $('toast')
};

/* ==========================================================================
   Toast, Sesli Uyarı, İkonlar
   ========================================================================== */
let toastTimer = null;
function showToast(msg) {
  els.toast.textContent = msg;
  els.toast.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => els.toast.classList.remove('show'), 3000);
}

function playChime(type = 'prayer') {
  if (!state.soundEnabled) return;
  const AudioCtx = window.AudioContext || window.webkitAudioContext;
  if (!AudioCtx) return;
  try {
    const ctx = new AudioCtx();
    const now = ctx.currentTime;
    const notes = type === 'align' ? [528, 660] : [392, 493.88, 587.33];

    notes.forEach((freq, i) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'sine';
      osc.frequency.setValueAtTime(freq, now + i * 0.12);
      gain.gain.setValueAtTime(0.0001, now + i * 0.12);
      gain.gain.exponentialRampToValueAtTime(type === 'align' ? 0.08 : 0.12, now + i * 0.12 + 0.04);
      gain.gain.exponentialRampToValueAtTime(0.0001, now + i * 0.12 + (type === 'align' ? 0.45 : 1.1));
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(now + i * 0.12);
      osc.stop(now + i * 0.12 + 1.2);
    });
  } catch {
    // ignore autoplay restriction
  }
}

const PRAYER_ICONS = {
  imsak: `<svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"/></svg>`,
  gunes: `<svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M12 2v4M4.93 10.93l1.41 1.41M2 18h2M20 18h2M19.07 10.93l-1.41 1.41M22 22H2M8 18a4 4 0 0 1 8 0"/></svg>`,
  ogle: `<svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"/></svg>`,
  ikindi: `<svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="13" r="4"/><path d="M12 5v2M5.6 8.6l1.4 1.4M18.4 8.6 17 10M3 17h18"/></svg>`,
  aksam: `<svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M12 10V2M4.93 10.93l1.41 1.41M2 18h2M20 18h2M19.07 10.93l-1.41 1.41M22 22H2M16 18a4 4 0 0 0-8 0"/></svg>`,
  yatsi: `<svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"/><path d="M19 3v4M21 5h-4"/></svg>`
};

function bellSvg(enabled) {
  return enabled
    ? `<svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0" fill="none"/></svg>`
    : `<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/><line x1="2" y1="2" x2="22" y2="22"/></svg>`;
}

function applyTheme() {
  document.documentElement.setAttribute('data-theme', state.theme);
  const isDark = state.theme === 'dark';
  els.themeIconMoon.style.display = isDark ? 'none' : 'block';
  els.themeIconSun.style.display = isDark ? 'block' : 'none';
}

/* ==========================================================================
   Gerçek Donanım Sensör Kontrolcüleri (GPS + 3B Pusula)
   ========================================================================== */
const gpsController = new LiveGPSController({
  onUpdate(fix) {
    const fallbackCity = findNearestCity(fix.lat, fix.lng);
    const place = fix.placeName || { name: fallbackCity.name, country: fallbackCity.country };
    const nextLoc = {
      name: place.name,
      country: place.country || 'GPS',
      lat: fix.lat,
      lng: fix.lng,
      tz: fallbackCity.tz || Intl.DateTimeFormat().resolvedOptions().timeZone || 'Europe/Istanbul',
      isGps: true,
      accuracy: fix.accuracy,
      altitude: fix.altitude
    };

    state.location = nextLoc;
    saveState(state);

    els.locLabel.textContent = `${nextLoc.name}${nextLoc.country && !nextLoc.country.includes(nextLoc.name) ? ', ' + nextLoc.country.split(',')[0] : ''}`;

    const accTxt = fix.accuracy !== null ? `±${fix.accuracy} m` : 'Kilitli';
    const altTxt = fix.altitude !== null ? ` • ${fix.altitude} m rakım` : '';
    els.telemetryGps.textContent = `GPS: ${accTxt}${altTxt}`;
    els.gpsBtnLabel.textContent = `GPS ${accTxt}`;

    updateQiblaGeometry();

    // Namaz vakitlerini yalnızca ilk kilitlenmede veya 1 km'den fazla hareket edildiğinde yenile
    const movedEnough =
      !lastPrayerFixCoord ||
      Math.hypot(fix.lat - lastPrayerFixCoord.lat, fix.lng - lastPrayerFixCoord.lng) > 0.01;
    if (movedEnough) {
      lastPrayerFixCoord = { lat: fix.lat, lng: fix.lng };
      refreshPrayerTimes();
    }
  },

  onStatus({ state: gpsState, message, accuracy }) {
    els.gpsDot.className = 'status-dot';
    els.btnLiveGps.classList.remove('is-live');

    if (gpsState === 'searching') {
      els.gpsDot.classList.add('searching');
      els.gpsBtnLabel.textContent = 'GPS Aranıyor...';
      els.telemetryGps.textContent = 'GPS: Aranıyor...';
    } else if (gpsState === 'locked') {
      els.gpsDot.classList.add('live');
      els.btnLiveGps.classList.add('is-live');
      els.gpsBtnLabel.textContent = accuracy ? `GPS ±${accuracy} m` : 'GPS Aktif';
    } else if (gpsState === 'denied' || gpsState === 'insecure' || gpsState === 'unsupported') {
      els.gpsDot.classList.add('warn');
      els.gpsBtnLabel.textContent = 'GPS Kapalı';
      els.telemetryGps.textContent = 'GPS: Kapalı';
    } else {
      els.gpsDot.classList.add('warn');
      els.gpsBtnLabel.textContent = 'Canlı GPS';
      els.telemetryGps.textContent = `GPS: ${message}`;
    }
  },

  onError(_err, message) {
    showToast(message);
  }
});

const compassController = new HardwareCompassController({
  onReading(reading) {
    targetHeading = reading.heading;
    els.simSlider.value = String(Math.round(reading.heading));

    // Merkez su terazisini gerçek pitch/roll verisiyle güncelle
    const maxOffset = 12; // 19px daire içinde 5px baloncuk hareket alanı
    const dx = Math.max(-maxOffset, Math.min(maxOffset, (reading.roll / 35) * maxOffset));
    const dy = Math.max(-maxOffset, Math.min(maxOffset, (reading.pitch / 35) * maxOffset));
    els.levelBubble.setAttribute('cx', (160 + dx).toFixed(1));
    els.levelBubble.setAttribute('cy', (160 + dy).toFixed(1));
    els.levelBubble.setAttribute('fill', reading.isLevel ? 'var(--aligned)' : 'var(--warn)');
    els.levelTargetRing.setAttribute('stroke', reading.isLevel ? 'var(--aligned)' : 'var(--brass)');

    els.telemetryLevel.textContent = reading.isLevel
      ? 'Eğim: Yatay ✓'
      : `Eğim: ${Math.round(reading.tiltDeg)}° (Yatay tutun)`;

    if (typeof reading.accuracy === 'number' && reading.accuracy > 25) {
      setSensorBanner('warn', `Manyetik parazit algılandı (±${reading.accuracy}°). Telefonla havada 8 çizin.`);
    }
  },

  onStatus(info) {
    if (info.state === 'live') {
      setSensorBanner('live', `${info.message} — Gerçek Kuzey düzeltmeli`);
      els.telemetryCompass.textContent = `Pusula: ${info.sourceLabel || 'Canlı'}`;
      els.btnSensorLabel.textContent = 'Sensörleri Durdur';
    } else if (info.state === 'listening') {
      setSensorBanner('searching', info.message);
      els.telemetryCompass.textContent = 'Pusula: Dinleniyor';
      els.btnSensorLabel.textContent = 'Sensörleri Durdur';
    } else if (info.state === 'needs-permission') {
      setSensorBanner('idle', info.message);
      els.telemetryCompass.textContent = 'Pusula: İzin Gerekli';
      els.btnSensorLabel.textContent = 'Gerçek GPS & Pusulayı Başlat';
    } else if (info.state === 'no-hardware' || info.state === 'unavailable') {
      setSensorBanner('warn', 'Bu cihazda manyetometre algılanmadı. Aşağıdan manuel test veya Güneş doğrulaması kullanabilirsiniz.');
      els.telemetryCompass.textContent = 'Pusula: Donanım Yok';
      els.btnSensorLabel.textContent = 'Sensörü Tekrar Dene';
    } else if (info.state === 'denied' || info.state === 'insecure') {
      setSensorBanner('warn', info.message);
      els.telemetryCompass.textContent = 'Pusula: Kapalı';
      els.btnSensorLabel.textContent = 'Gerçek GPS & Pusulayı Başlat';
    } else {
      setSensorBanner('idle', info.message || 'Gerçek sensör bekleniyor.');
      els.telemetryCompass.textContent = 'Pusula: Kapalı';
      els.btnSensorLabel.textContent = 'Gerçek GPS & Pusulayı Başlat';
    }
  }
});

function setSensorBanner(kind, text) {
  els.sensorStatusText.textContent = text;
  els.sensorStatusBanner.classList.remove('is-live', 'is-warn');
  els.sensorStatusDot.className = 'status-dot';

  if (kind === 'live') {
    els.sensorStatusBanner.classList.add('is-live');
    els.sensorStatusDot.classList.add('live');
  } else if (kind === 'warn') {
    els.sensorStatusBanner.classList.add('is-warn');
    els.sensorStatusDot.classList.add('warn');
  } else if (kind === 'searching') {
    els.sensorStatusDot.classList.add('searching');
  }
}

async function activateRealSensors({ userInitiated = false } = {}) {
  compassController.setLocationForDeclination(state.location.lat, state.location.lng);
  compassController.setTrueNorthCorrection(state.trueNorthCorrection);

  const compassStarted = await compassController.start({ userInitiated });
  if (userInitiated) {
    gpsController.start();
    if (compassStarted) {
      showToast('Gerçek GPS ve pusula sensörleri başlatıldı.');
    }
  }
}

function stopAllRealSensors() {
  compassController.stop();
  gpsController.stop();
  els.gpsDot.className = 'status-dot';
  els.btnLiveGps.classList.remove('is-live');
  els.gpsBtnLabel.textContent = 'Canlı GPS';
  els.telemetryGps.textContent = 'GPS: Durduruldu';
  els.telemetryCompass.textContent = 'Pusula: Durduruldu';
  els.btnSensorLabel.textContent = 'Gerçek GPS & Pusulayı Başlat';
  setSensorBanner('idle', 'Sensörler durduruldu. Yeniden başlatmak için dokunun.');
}

/* ==========================================================================
   Pusula Kadran Çizimi & Manuel Sürükleme
   ========================================================================== */
function buildCompassTicks() {
  const ns = 'http://www.w3.org/2000/svg';
  const frag = document.createDocumentFragment();
  for (let deg = 0; deg < 360; deg += 5) {
    const isMajor = deg % 30 === 0;
    const isMid = deg % 15 === 0 && !isMajor;
    const rad = ((deg - 90) * Math.PI) / 180;
    const rOuter = 131;
    const rInner = isMajor ? 119 : isMid ? 123 : 126;

    const line = document.createElementNS(ns, 'line');
    line.setAttribute('x1', (160 + rOuter * Math.cos(rad)).toFixed(2));
    line.setAttribute('y1', (160 + rOuter * Math.sin(rad)).toFixed(2));
    line.setAttribute('x2', (160 + rInner * Math.cos(rad)).toFixed(2));
    line.setAttribute('y2', (160 + rInner * Math.sin(rad)).toFixed(2));
    line.setAttribute('stroke', deg === 0 ? 'var(--dial-north)' : isMajor ? 'var(--dial-tick-major)' : 'var(--dial-tick)');
    line.setAttribute('stroke-width', isMajor ? '1.8' : '1');
    frag.appendChild(line);

    if (isMajor && deg % 90 !== 0) {
      const rTxt = 109;
      const txt = document.createElementNS(ns, 'text');
      txt.setAttribute('x', (160 + rTxt * Math.cos(rad)).toFixed(2));
      txt.setAttribute('y', (160 + rTxt * Math.sin(rad)).toFixed(2));
      txt.setAttribute('text-anchor', 'middle');
      txt.setAttribute('dominant-baseline', 'central');
      txt.setAttribute('font-size', '9');
      txt.setAttribute('font-family', 'var(--font-mono)');
      txt.setAttribute('fill', 'var(--text-muted)');
      txt.textContent = String(deg);
      frag.appendChild(txt);
    }
  }
  els.compassTicks.appendChild(frag);
}

function updateCompassModeUI() {
  const isQibla = state.compassMode === 'qibla';
  els.modeQibla.classList.toggle('active', isQibla);
  els.modeQibla.setAttribute('aria-selected', String(isQibla));
  els.modeClassic.classList.toggle('active', !isQibla);
  els.modeClassic.setAttribute('aria-selected', String(!isQibla));

  els.qiblaNeedle.style.display = isQibla ? 'block' : 'none';
  els.classicNeedle.style.display = isQibla ? 'none' : 'block';
  renderCompassFrame();
}

function updateQiblaGeometry() {
  const { lat, lng } = state.location;
  qiblaBearing = calculateQiblaBearing(lat, lng);
  kaabaDistance = calculateDistanceToKaaba(lat, lng);
  const qDir = getCardinalDirection(qiblaBearing);
  const decl = estimateMagneticDeclination(lat, lng);

  compassController.setLocationForDeclination(lat, lng);
  compassController.setTrueNorthCorrection(state.trueNorthCorrection);

  els.qiblaNeedle.setAttribute('transform', `rotate(${qiblaBearing.toFixed(2)} 160 160)`);
  els.metricQibla.textContent = `${qiblaBearing.toFixed(1)}° ${qDir.abbr}`;
  els.metricDist.textContent = `${Math.round(kaabaDistance).toLocaleString('tr-TR')} km`;
  els.metricDecl.textContent = `${decl >= 0 ? '+' : ''}${decl.toFixed(1)}° ${decl >= 0 ? 'D' : 'B'}`;

  const latHem = lat >= 0 ? 'K' : 'G';
  const lngHem = lng >= 0 ? 'D' : 'B';
  els.compassCoordSub.textContent = `${Math.abs(lat).toFixed(4)}°${latHem}, ${Math.abs(lng).toFixed(4)}°${lngHem}`;

  updateSolarHint();
  renderCompassFrame();
}

function updateSolarHint() {
  const { lat, lng } = state.location;
  const hint = getSolarQiblaHint(new Date(), lat, lng, qiblaBearing);
  els.solarQiblaText.textContent = hint.text;
  if (hint.available) {
    els.sunMarker.style.display = 'block';
    els.sunMarker.setAttribute('transform', `rotate(${hint.sun.azimuth.toFixed(1)} 160 160)`);
  } else {
    els.sunMarker.style.display = 'none';
  }
}

function renderCompassFrame() {
  const h = normalizeAngle(displayHeading);
  els.compassRotor.setAttribute('transform', `rotate(${(-h).toFixed(2)} 160 160)`);

  const dir = getCardinalDirection(h);
  els.headingDeg.textContent = `${Math.round(h)}°`;
  els.headingDir.textContent = dir.name;

  if (state.compassMode === 'qibla') {
    const guidance = getQiblaGuidance(h, qiblaBearing, 4);
    els.guidanceMain.textContent = guidance.label;
    els.guidanceSub.textContent = guidance.sublabel;
    els.guidanceStrip.classList.toggle('aligned', guidance.aligned);
    els.compassContainer.classList.toggle('is-aligned', guidance.aligned);

    if (guidance.aligned && !wasAligned) {
      wasAligned = true;
      if (navigator.vibrate) navigator.vibrate(35);
      playChime('align');
    } else if (!guidance.aligned && guidance.absDiff > 7) {
      wasAligned = false;
    }
  } else {
    els.guidanceMain.textContent = `Yön: ${dir.name} (${dir.abbr})`;
    els.guidanceSub.textContent = `Gerçek Kuzeye sapma: ${Math.round(Math.abs(signedAngleDiff(0, h)))}°`;
    els.guidanceStrip.classList.remove('aligned');
    els.compassContainer.classList.remove('is-aligned');
    wasAligned = false;
  }
}

function animateCompassLoop() {
  const diff = signedAngleDiff(targetHeading, displayHeading);
  if (Math.abs(diff) > 0.08) {
    displayHeading = normalizeAngle(displayHeading + diff * 0.22);
    renderCompassFrame();
  }
  requestAnimationFrame(animateCompassLoop);
}

function setupDialDrag() {
  let dragging = false;
  let lastPointerAngle = 0;

  function getPointerAngle(e) {
    const rect = els.compassContainer.getBoundingClientRect();
    return (Math.atan2(e.clientY - (rect.top + rect.height / 2), e.clientX - (rect.left + rect.width / 2)) * 180) / Math.PI;
  }

  els.compassContainer.addEventListener('pointerdown', e => {
    dragging = true;
    lastPointerAngle = getPointerAngle(e);
    els.compassContainer.setPointerCapture(e.pointerId);
    if (compassController.active) {
      compassController.stop();
      els.telemetryCompass.textContent = 'Pusula: Manuel Test';
      els.btnSensorLabel.textContent = 'Gerçek GPS & Pusulayı Başlat';
    }
  });

  els.compassContainer.addEventListener('pointermove', e => {
    if (!dragging) return;
    const ang = getPointerAngle(e);
    let delta = ang - lastPointerAngle;
    if (delta > 180) delta -= 360;
    if (delta < -180) delta += 360;
    lastPointerAngle = ang;
    targetHeading = normalizeAngle(targetHeading - delta);
    els.simSlider.value = String(Math.round(targetHeading));
  });

  const endDrag = () => { dragging = false; };
  els.compassContainer.addEventListener('pointerup', endDrag);
  els.compassContainer.addEventListener('pointercancel', endDrag);
}

/* ==========================================================================
   Namaz Vakitleri Yükleme & Canlı Güncelleme
   ========================================================================== */
function isSameDay(a, b) {
  return a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
}

async function refreshPrayerTimes() {
  const { lat, lng, tz } = state.location;
  const method = CALCULATION_METHODS[state.methodId] || CALCULATION_METHODS.DIYANET;
  const asrLabel = state.asrSchool === 'HANAFI' ? 'Hanefî' : 'Standart';
  els.prayerMethodSub.textContent = `${method.name} • ${asrLabel}`;

  els.dateGregorian.textContent = formatGregorianTr(selectedDate);
  els.dateHijri.textContent = formatHijriTr(selectedDate);
  els.btnToday.style.display = isSameDay(selectedDate, new Date()) ? 'none' : 'inline-flex';

  currentPrayerPayload = calculatePrayerTimes({
    date: selectedDate,
    lat,
    lng,
    timeZone: tz,
    methodId: state.methodId,
    asrSchool: state.asrSchool
  });
  renderPrayerList();
  tickLiveClock();

  if (state.useOnlineApi) {
    const synced = await fetchPrayerTimesWithFallback({
      date: selectedDate,
      lat,
      lng,
      timeZone: tz,
      methodId: state.methodId,
      asrSchool: state.asrSchool,
      useOnlineApi: true
    });
    currentPrayerPayload = synced;
    renderPrayerList();
    tickLiveClock();
  }
}

function renderPrayerList() {
  if (!currentPrayerPayload) return;
  const { times, source, methodName } = currentPrayerPayload;
  els.prayerSourceTag.textContent = source === 'online' ? `${methodName} API` : `${methodName} (Çevrimdışı)`;

  const viewingToday = isSameDay(selectedDate, new Date());
  const nowObj = getNowInTimezone(state.location.tz);
  const status = viewingToday ? getPrayerStatus(times, nowObj.totalSeconds) : null;

  els.prayerList.innerHTML = PRAYER_META.map(item => {
    const t = times[item.key];
    const isCurrent = status && status.current.key === item.key;
    const isNext = status && status.next.key === item.key;
    const alarmOn = Boolean(state.alarms[item.key]);

    const badge = isCurrent
      ? '<span class="prayer-badge current">Şu an</span>'
      : isNext
        ? '<span class="prayer-badge next">Sıradaki</span>'
        : '';

    return `
      <div class="prayer-row ${isCurrent ? 'is-current' : ''} ${isNext ? 'is-next' : ''}" role="listitem" data-key="${item.key}">
        <div class="prayer-icon" aria-hidden="true">${PRAYER_ICONS[item.key]}</div>
        <div>
          <div class="prayer-name">${item.name} ${badge}</div>
          <div class="prayer-sub">${item.subtitle}</div>
        </div>
        <div class="prayer-time">${t.formatted}</div>
        <button class="alarm-toggle ${alarmOn ? 'enabled' : ''}" type="button" data-alarm-key="${item.key}"
          aria-label="${item.name} hatırlatıcısını ${alarmOn ? 'kapat' : 'aç'}"
          title="${alarmOn ? 'Hatırlatıcı açık' : 'Hatırlatıcı kapalı'}">
          ${bellSvg(alarmOn)}
        </button>
      </div>
    `;
  }).join('');
}

function updateSolarArc(progress) {
  const t = Math.max(0, Math.min(1, progress));
  const mt = 1 - t;
  const x = mt * mt * 16 + 2 * mt * t * 180 + t * t * 344;
  const y = mt * mt * 48 + 2 * mt * t * -6 + t * t * 48;

  els.solarOrb.setAttribute('transform', `translate(${x.toFixed(1)}, ${y.toFixed(1)})`);
  const totalLen = els.solarArcProgress.getTotalLength ? els.solarArcProgress.getTotalLength() : 345;
  els.solarArcProgress.style.strokeDasharray = `${totalLen}`;
  els.solarArcProgress.style.strokeDashoffset = `${totalLen * (1 - t)}`;
}

function tickLiveClock() {
  if (!currentPrayerPayload) return;
  const viewingToday = isSameDay(selectedDate, new Date());
  const nowObj = getNowInTimezone(state.location.tz);

  const todayTimes = viewingToday
    ? currentPrayerPayload.times
    : calculatePrayerTimes({
        date: new Date(),
        lat: state.location.lat,
        lng: state.location.lng,
        timeZone: state.location.tz,
        methodId: state.methodId,
        asrSchool: state.asrSchool
      }).times;

  const status = getPrayerStatus(todayTimes, nowObj.totalSeconds);
  els.heroNextName.textContent = `${status.next.meta.name} (${status.next.formatted})`;
  els.heroCountdown.textContent = formatCountdown(status.remainingSec);
  els.heroCountdownSub.textContent = `${state.location.name} yerel saati ${String(nowObj.hours).padStart(2, '0')}:${String(nowObj.minutes).padStart(2, '0')}`;
  els.heroCurrentInfo.textContent = `Mevcut vakit: ${status.current.meta.name} (${status.current.formatted})`;

  const sunriseSec = todayTimes.gunes.totalMinutes * 60;
  const sunsetSec = todayTimes.aksam.totalMinutes * 60;
  let arcProgress = status.progress;
  if (nowObj.totalSeconds >= sunriseSec && nowObj.totalSeconds <= sunsetSec && sunsetSec > sunriseSec) {
    arcProgress = (nowObj.totalSeconds - sunriseSec) / (sunsetSec - sunriseSec);
  }
  updateSolarArc(arcProgress);

  if (status.kerahat) {
    els.kerahatText.textContent = status.kerahat;
    els.kerahatBanner.classList.remove('hidden');
  } else {
    els.kerahatBanner.classList.add('hidden');
  }

  const stamp = `${new Date().toDateString()}_${status.current.key}`;
  if (status.remainingSec > 0 && nowObj.totalSeconds === status.current.sec && lastNotifiedKey !== stamp) {
    lastNotifiedKey = stamp;
    if (state.alarms[status.current.key]) {
      playChime('prayer');
      showToast(`${status.current.meta.name} vakti girdi (${status.current.formatted})`);
      if ('Notification' in window && Notification.permission === 'granted') {
        new Notification(`İkra — ${status.current.meta.name} Vakti`, {
          body: `${state.location.name} için ${status.current.meta.name} vakti girdi (${status.current.formatted}).`
        });
      }
    }
    renderPrayerList();
  }
}

/* ==========================================================================
   Modallar: Konum, İmsakiye, Ayarlar, Kalibrasyon
   ========================================================================== */
function openModal(modalEl) { modalEl.classList.add('open'); }
function closeAllModals() {
  [els.modalLocation, els.modalImsakiye, els.modalSettings, els.modalCalibration].forEach(m => m.classList.remove('open'));
}

function renderCityResults(query = '') {
  const results = searchCities(query, 18);
  if (!results.length) {
    els.cityResults.innerHTML = `<div class="panel-subtitle" style="padding:12px;text-align:center">Eşleşen şehir bulunamadı. Aşağıdan özel koordinat girebilirsiniz.</div>`;
    return;
  }
  els.cityResults.innerHTML = results
    .map(c => {
      const selected = c.name === state.location.name && c.country === state.location.country;
      return `
        <button class="city-item ${selected ? 'selected' : ''}" type="button" data-city-name="${c.name}" data-city-country="${c.country}">
          <div>
            <div class="city-item-name">${c.name}</div>
            <div class="city-item-country">${c.country}</div>
          </div>
          <span class="mono" style="font-size:0.75rem;color:var(--text-muted)">${c.lat.toFixed(2)}°, ${c.lng.toFixed(2)}°</span>
        </button>
      `;
    })
    .join('');
}

function setManualLocation(loc) {
  // Manuel şehir seçildiğinde canlı GPS izlemeyi durdur (kullanıcı seçimini ezmesin)
  if (gpsController.active) {
    gpsController.stop();
    els.gpsDot.className = 'status-dot';
    els.btnLiveGps.classList.remove('is-live');
    els.gpsBtnLabel.textContent = 'Canlı GPS';
    els.telemetryGps.textContent = 'GPS: Manuel Şehir';
  }
  state.location = { ...loc, isGps: false };
  lastPrayerFixCoord = { lat: loc.lat, lng: loc.lng };
  saveState(state);
  els.locLabel.textContent = `${loc.name}${loc.country && !loc.country.includes(loc.name) ? ', ' + loc.country.split(',')[0] : ''}`;
  updateQiblaGeometry();
  refreshPrayerTimes();
  closeAllModals();
  showToast(`Konum güncellendi: ${loc.name}`);
}

function renderImsakiye() {
  const { lat, lng, tz, name } = state.location;
  const method = CALCULATION_METHODS[state.methodId] || CALCULATION_METHODS.DIYANET;
  els.imsakiyeSub.textContent = `${name} • ${method.name}`;

  const today = new Date();
  const rows = [];
  for (let i = 0; i < 30; i++) {
    const d = new Date(today.getFullYear(), today.getMonth(), today.getDate() + i);
    const times =
      i === 0 && currentPrayerPayload && isSameDay(selectedDate, today)
        ? currentPrayerPayload.times
        : calculatePrayerTimes({
            date: d,
            lat,
            lng,
            timeZone: tz,
            methodId: state.methodId,
            asrSchool: state.asrSchool
          }).times;
    const dateStr = new Intl.DateTimeFormat('tr-TR', { day: '2-digit', month: 'short', weekday: 'short' }).format(d);
    rows.push(`
      <tr class="${i === 0 ? 'is-today' : ''}">
        <td style="font-family:var(--font-sans)">${dateStr}</td>
        <td>${times.imsak.formatted}</td>
        <td>${times.gunes.formatted}</td>
        <td>${times.ogle.formatted}</td>
        <td>${times.ikindi.formatted}</td>
        <td>${times.aksam.formatted}</td>
        <td>${times.yatsi.formatted}</td>
      </tr>
    `);
  }
  els.imsakiyeTbody.innerHTML = rows.join('');
}

/* ==========================================================================
   Olay Dinleyicileri & Başlatma
   ========================================================================== */
function bindEvents() {
  els.btnToggleTheme.addEventListener('click', () => {
    state.theme = state.theme === 'dark' ? 'light' : 'dark';
    saveState(state);
    applyTheme();
  });

  // Üst çubuk Canlı GPS düğmesi
  els.btnLiveGps.addEventListener('click', () => {
    if (gpsController.active) {
      gpsController.stop();
      els.gpsDot.className = 'status-dot';
      els.btnLiveGps.classList.remove('is-live');
      els.gpsBtnLabel.textContent = 'Canlı GPS';
      els.telemetryGps.textContent = 'GPS: Durduruldu';
      showToast('Canlı GPS takibi durduruldu.');
    } else {
      gpsController.start();
    }
  });

  // Tarih gezinme
  els.btnPrevDay.addEventListener('click', () => {
    selectedDate = new Date(selectedDate.getFullYear(), selectedDate.getMonth(), selectedDate.getDate() - 1);
    refreshPrayerTimes();
  });
  els.btnNextDay.addEventListener('click', () => {
    selectedDate = new Date(selectedDate.getFullYear(), selectedDate.getMonth(), selectedDate.getDate() + 1);
    refreshPrayerTimes();
  });
  els.btnToday.addEventListener('click', () => {
    selectedDate = new Date();
    refreshPrayerTimes();
  });

  // Vakit alarm butonları
  els.prayerList.addEventListener('click', async e => {
    const btn = e.target.closest('[data-alarm-key]');
    if (!btn) return;
    const key = btn.dataset.alarmKey;
    state.alarms[key] = !state.alarms[key];
    saveState(state);
    renderPrayerList();

    if (state.alarms[key]) {
      if ('Notification' in window && Notification.permission === 'default') {
        try { await Notification.requestPermission(); } catch {}
      }
      const meta = PRAYER_META.find(m => m.key === key);
      showToast(`${meta?.name || ''} vakti hatırlatıcısı açıldı.`);
    }
  });

  // Pusula modu
  els.modeQibla.addEventListener('click', () => {
    state.compassMode = 'qibla';
    saveState(state);
    updateCompassModeUI();
  });
  els.modeClassic.addEventListener('click', () => {
    state.compassMode = 'classic';
    saveState(state);
    updateCompassModeUI();
  });

  // Ana Gerçek GPS + Pusula başlatma düğmesi
  els.btnEnableSensor.addEventListener('click', () => {
    if (compassController.active) {
      stopAllRealSensors();
    } else {
      activateRealSensors({ userInitiated: true });
    }
  });

  // Manuel test kontrolleri
  els.simSlider.addEventListener('input', e => {
    if (compassController.active) compassController.stop();
    els.telemetryCompass.textContent = 'Pusula: Manuel Test';
    els.btnSensorLabel.textContent = 'Gerçek GPS & Pusulayı Başlat';
    targetHeading = Number(e.target.value);
  });

  els.btnSnapQibla.addEventListener('click', () => {
    if (compassController.active) compassController.stop();
    els.telemetryCompass.textContent = 'Pusula: Manuel Test';
    els.btnSensorLabel.textContent = 'Gerçek GPS & Pusulayı Başlat';
    targetHeading = Math.round(qiblaBearing);
    els.simSlider.value = String(targetHeading);
  });

  // Modallar
  els.btnOpenLocation.addEventListener('click', () => {
    els.citySearch.value = '';
    renderCityResults('');
    openModal(els.modalLocation);
    setTimeout(() => els.citySearch.focus(), 100);
  });
  els.btnOpenImsakiye.addEventListener('click', () => {
    renderImsakiye();
    openModal(els.modalImsakiye);
  });
  els.btnOpenSettings.addEventListener('click', () => {
    els.selectMethod.value = state.methodId;
    els.selectAsr.value = state.asrSchool;
    els.toggleOnlineApi.checked = state.useOnlineApi;
    els.toggleTrueNorth.checked = state.trueNorthCorrection;
    els.toggleSound.checked = state.soundEnabled;
    openModal(els.modalSettings);
  });
  els.btnOpenCalibration.addEventListener('click', () => openModal(els.modalCalibration));

  document.querySelectorAll('.modal-close').forEach(btn => btn.addEventListener('click', closeAllModals));
  document.querySelectorAll('.modal-backdrop').forEach(backdrop => {
    backdrop.addEventListener('click', e => {
      if (e.target === backdrop) closeAllModals();
    });
  });
  window.addEventListener('keydown', e => {
    if (e.key === 'Escape') closeAllModals();
  });

  // Konum modalı
  els.citySearch.addEventListener('input', e => renderCityResults(e.target.value));
  els.cityResults.addEventListener('click', e => {
    const item = e.target.closest('.city-item');
    if (!item) return;
    const found = CITIES.find(c => c.name === item.dataset.cityName && c.country === item.dataset.cityCountry);
    if (found) setManualLocation(found);
  });
  els.btnDetectGps.addEventListener('click', () => {
    closeAllModals();
    gpsController.start();
  });
  els.btnApplyCoords.addEventListener('click', () => {
    const lat = Number(els.manualLat.value);
    const lng = Number(els.manualLng.value);
    if (Number.isNaN(lat) || Number.isNaN(lng) || lat < -90 || lat > 90 || lng < -180 || lng > 180) {
      showToast('Geçerli bir enlem (-90..90) ve boylam (-180..180) girin.');
      return;
    }
    setManualLocation({
      name: `${lat.toFixed(3)}°, ${lng.toFixed(3)}°`,
      country: 'Özel Koordinat',
      lat,
      lng,
      tz: Intl.DateTimeFormat().resolvedOptions().timeZone || 'Europe/Istanbul'
    });
  });

  // Ayarlar
  els.selectMethod.addEventListener('change', e => {
    state.methodId = e.target.value;
    saveState(state);
    refreshPrayerTimes();
  });
  els.selectAsr.addEventListener('change', e => {
    state.asrSchool = e.target.value;
    saveState(state);
    refreshPrayerTimes();
  });
  els.toggleOnlineApi.addEventListener('change', e => {
    state.useOnlineApi = e.target.checked;
    saveState(state);
    refreshPrayerTimes();
  });
  els.toggleTrueNorth.addEventListener('change', e => {
    state.trueNorthCorrection = e.target.checked;
    compassController.setTrueNorthCorrection(state.trueNorthCorrection);
    saveState(state);
    showToast(state.trueNorthCorrection ? 'Gerçek Kuzey düzeltmesi açıldı.' : 'Manyetik Kuzey moduna geçildi.');
  });
  els.toggleSound.addEventListener('change', e => {
    state.soundEnabled = e.target.checked;
    saveState(state);
  });
  els.btnTestChime.addEventListener('click', () => playChime('prayer'));

  // Mobil alt sekmeler
  const setMobileTab = tab => {
    els.workspace.setAttribute('data-mobile-tab', tab);
    els.navVakitler.classList.toggle('active', tab === 'vakitler');
    els.navPusula.classList.toggle('active', tab === 'pusula');
  };
  els.navVakitler.addEventListener('click', () => setMobileTab('vakitler'));
  els.navPusula.addEventListener('click', () => setMobileTab('pusula'));
  els.navImsakiye.addEventListener('click', () => {
    renderImsakiye();
    openModal(els.modalImsakiye);
  });
}

async function autoStartHardwareIfPermitted() {
  // 1) Pusulayı sessizce başlat (Android'de hemen çalışır, iOS'ta izin düğmesini işaret eder)
  await activateRealSensors({ userInitiated: false });

  // 2) GPS izni zaten verilmişse otomatik olarak canlı GPS izlemeyi başlat
  if (navigator.permissions?.query) {
    try {
      const perm = await navigator.permissions.query({ name: 'geolocation' });
      if (perm.state === 'granted') {
        gpsController.start();
      }
    } catch {
      // Safari permissions API sınırlı olabilir; kullanıcı düğmeyle başlatır
    }
  }
}

function initSplash() {
  const splash = document.getElementById('ikra-splash');
  if (!splash) return;
  const dismiss = () => {
    splash.classList.add('is-hidden');
    setTimeout(() => splash.remove(), 700);
  };
  splash.addEventListener('click', dismiss, { once: true });
  setTimeout(dismiss, 2300);
}

function init() {
  initSplash();
  applyTheme();
  buildCompassTicks();
  setupDialDrag();
  bindEvents();

  els.locLabel.textContent = `${state.location.name}, ${state.location.country.split(',')[0]}`;
  updateCompassModeUI();
  updateQiblaGeometry();
  refreshPrayerTimes();

  autoStartHardwareIfPermitted();

  setInterval(tickLiveClock, 1000);
  setInterval(updateSolarHint, 60000);
  requestAnimationFrame(animateCompassLoop);

  if ('serviceWorker' in navigator && location.protocol.startsWith('http')) {
    navigator.serviceWorker.register('./sw.js').catch(() => {});
  }
}

init();
