/**
 * İkra — Ana Web/PWA Uygulama Kontrolcüsü (v2.0.0)
 * 3x2 kompakt vakitler, Günün Ayeti/Hadisi, Gerçek GPS + 3B pusula + Harita Üzerinde Kıble Hattı,
 * Zikirmatik/Tesbihat, Kaza Namazı Takibi, Dini Günler ve gelişmiş ön uyarılar.
 */

import { CITIES, searchCities, findNearestCity } from './cities.js';
import {
  KAABA,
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
import {
  ZIKIR_PRESETS,
  KAZA_KEYS,
  getVerseForDate,
  getHadithForDate,
  getUpcomingReligiousDays
} from './islamic-content.js';

const STORAGE_KEY = 'ikra_state_v2';

const SOUND_CATEGORIES = [
  { id: 'ezan_uzun', label: '5 Vakit İstanbul Makamı (Uzun Ezanlar)' },
  { id: 'ezan_kisa', label: 'Kısa Ezanlar (Tekbir + Lâ ilâhe illallâh)' },
  { id: 'creative', label: 'Yaratıcı & Duygusal Bildirim Sesleri' },
  { id: 'system', label: 'Sistem Modları' }
];

const SOUND_OPTIONS = [
  // 5 Vakit İstanbul Makamı Uzun Ezanlar (Onaylı Stüdyo)
  { id: 'ezan_ist_sabah_uzun', label: 'İstanbul Sabah Ezanı (Saba • 5:27)', shortLabel: 'İst. Saba', cat: 'ezan_uzun', file: './audio/ezan_ist_sabah_uzun.mp3' },
  { id: 'ezan_ist_ogle_uzun', label: 'İstanbul Öğle Ezanı (Uşşak • 4:09)', shortLabel: 'İst. Uşşak', cat: 'ezan_uzun', file: './audio/ezan_ist_ogle_uzun.mp3' },
  { id: 'ezan_ist_ikindi_uzun', label: 'İstanbul İkindi Ezanı (Rast • 4:16)', shortLabel: 'İst. Rast', cat: 'ezan_uzun', file: './audio/ezan_ist_ikindi_uzun.mp3' },
  { id: 'ezan_ist_aksam_uzun', label: 'İstanbul Akşam Ezanı (Segâh • 2:24)', shortLabel: 'İst. Segâh', cat: 'ezan_uzun', file: './audio/ezan_ist_aksam_uzun.mp3' },
  { id: 'ezan_ist_yatsi_uzun', label: 'İstanbul Yatsı Ezanı (Hicaz • 4:54)', shortLabel: 'İst. Hicaz', cat: 'ezan_uzun', file: './audio/ezan_ist_yatsi_uzun.mp3' },
  // Kısa Ezanlar ("Allâhü Ekber Allâhü Ekber … Lâ ilâhe illallâh")
  { id: 'ezan_kisa_segah', label: 'İstanbul Segâh Kısa Ezan (19 sn)', shortLabel: 'Kısa Segâh', cat: 'ezan_kisa', file: './audio/ezan_kisa_segah.mp3' },
  { id: 'ezan_kisa_mishary', label: 'Mişari el-Afasi Kısa Ezan (24 sn)', shortLabel: 'Kısa Mişari', cat: 'ezan_kisa', file: './audio/ezan_kisa_mishary.mp3' },
  { id: 'ezan_kisa_sobhi', label: 'Şeyh İslam Subhi Kısa Ezan (23 sn)', shortLabel: 'Kısa İ. Subhi', cat: 'ezan_kisa', file: './audio/ezan_kisa_sobhi.mp3' },
  // Yaratıcı & Duygusal Bildirim Sesleri
  { id: 'ton_tekbir_mishary', label: 'Mişari Kısa Tekbir (“Allâhü Ekber”)', shortLabel: 'Mişari Tekbir', cat: 'creative', file: './audio/ton_tekbir_mishary.mp3' },
  { id: 'ton_tekbir_mekke', label: 'Kâbe Kısa Tekbir (“Allâhü Ekber”)', shortLabel: 'Kâbe Tekbir', cat: 'creative', file: './audio/ton_tekbir_mekke.mp3' },
  { id: 'ton_ney_saba', label: 'Gerçek Türk Neyi (Saba Taksimi)', shortLabel: 'Türk Neyi', cat: 'creative', file: './audio/ton_ney_saba.mp3' },
  { id: 'ton_ud_taksim', label: 'Gerçek Türk Udu Taksimi', shortLabel: 'Türk Udu', cat: 'creative', file: './audio/ton_ud_taksim.mp3' },
  { id: 'ton_kanun_seher', label: 'Osmanlı Kanun Arpeji (Hicaz)', shortLabel: 'Kanun Arpej', cat: 'creative', file: './audio/ton_kanun_seher.mp3' },
  { id: 'ton_bendir_kanun', label: 'Tasavvuf Bendir & Kanun', shortLabel: 'Bendir & Kanun', cat: 'creative', file: './audio/ton_bendir_kanun.mp3' },
  { id: 'ton_santur_seher', label: 'Osmanlı Santur (Seher)', shortLabel: 'Santur Seher', cat: 'creative', file: './audio/ton_santur_seher.mp3' },
  { id: 'ton_su_kase', label: 'Su Damlası & Huzur Kâsesi', shortLabel: 'Su & Kâse', cat: 'creative', file: './audio/ton_su_kase.mp3' },
  { id: 'ton_sadirvan_huzur', label: 'Avlu Şadırvanı & Kubbe Çanı', shortLabel: 'Şadırvan', cat: 'creative', file: './audio/ton_sadirvan_huzur.mp3' },
  // Sistem Modları
  { id: 'vibrate', label: 'Sadece Titreşim', shortLabel: 'Titreşim', cat: 'system', file: null },
  { id: 'silent', label: 'Sessiz (Sadece Bildirim)', shortLabel: 'Sessiz', cat: 'system', file: null }
];

const PRAYER_SOUND_ROWS = [
  { key: 'imsak', label: 'Sabah' },
  { key: 'gunes', label: 'Güneş' },
  { key: 'ogle', label: 'Öğle' },
  { key: 'ikindi', label: 'İkindi' },
  { key: 'aksam', label: 'Akşam' },
  { key: 'yatsi', label: 'Yatsı' }
];

const DEFAULT_PRAYER_SOUNDS = {
  imsak: 'ezan_ist_sabah_uzun',
  gunes: 'ton_ney_saba',
  ogle: 'ezan_ist_ogle_uzun',
  ikindi: 'ezan_ist_ikindi_uzun',
  aksam: 'ezan_ist_aksam_uzun',
  yatsi: 'ezan_ist_yatsi_uzun'
};

function findSoundOption(id, fallbackId = 'ezan_ist_sabah_uzun') {
  return SOUND_OPTIONS.find(o => o.id === id) || SOUND_OPTIONS.find(o => o.id === fallbackId) || SOUND_OPTIONS[0];
}

function getSoundForPrayer(prayerKey) {
  const id = (state.prayerSounds && state.prayerSounds[prayerKey]) || DEFAULT_PRAYER_SOUNDS[prayerKey] || 'ezan_ist_sabah_uzun';
  return findSoundOption(id, DEFAULT_PRAYER_SOUNDS[prayerKey]);
}

const DEFAULT_STATE = {
  location: CITIES.find(c => c.name === 'İstanbul') || CITIES[0],
  methodId: 'DIYANET',
  asrSchool: 'SHAFI',
  useOnlineApi: true,
  trueNorthCorrection: true,
  soundEnabled: true,
  prayerSounds: { ...DEFAULT_PRAYER_SOUNDS },
  smartAlertSound: 'ton_ud_taksim',
  preAlertMinutes: 0,
  kerahatExitAlert: true,
  fridayReminder: true,
  fridaySilentHint: true,
  theme: 'light',
  compassMode: 'qibla', // 'qibla' | 'map' | 'classic'
  alarms: {
    imsak: true,
    gunes: false,
    ogle: true,
    ikindi: true,
    aksam: true,
    yatsi: true
  },
  zikir: {
    presetIdx: 0,
    count: 0,
    target: 33,
    total: 0,
    tesbihat: true
  },
  kaza: {
    counts: { sabah: 0, ogle: 0, ikindi: 0, aksam: 0, yatsi: 0, vitir: 0 },
    dailyGoal: 5,
    todayDone: 0,
    todayDate: new Date().toDateString()
  }
};

function loadState() {
  try {
    const raw =
      localStorage.getItem(STORAGE_KEY) ||
      localStorage.getItem('mikat_state_v2') ||
      localStorage.getItem('mikat_state_v1');
    if (!raw) return structuredClone(DEFAULT_STATE);
    const parsed = JSON.parse(raw);
    const todayStr = new Date().toDateString();
    const kaza = {
      ...DEFAULT_STATE.kaza,
      ...(parsed.kaza || {}),
      counts: { ...DEFAULT_STATE.kaza.counts, ...(parsed.kaza?.counts || {}) }
    };
    if (kaza.todayDate !== todayStr) {
      kaza.todayDate = todayStr;
      kaza.todayDone = 0;
    }
    const mergedSounds = { ...DEFAULT_PRAYER_SOUNDS };
    if (parsed.prayerSounds) {
      for (const k of Object.keys(DEFAULT_PRAYER_SOUNDS)) {
        if (SOUND_OPTIONS.some(o => o.id === parsed.prayerSounds[k])) {
          mergedSounds[k] = parsed.prayerSounds[k];
        }
      }
    }
    const smartSound = SOUND_OPTIONS.some(o => o.id === parsed.smartAlertSound)
      ? parsed.smartAlertSound
      : DEFAULT_STATE.smartAlertSound;
    return {
      ...DEFAULT_STATE,
      ...parsed,
      location: { ...DEFAULT_STATE.location, ...(parsed.location || {}) },
      alarms: { ...DEFAULT_STATE.alarms, ...(parsed.alarms || {}) },
      prayerSounds: mergedSounds,
      smartAlertSound: smartSound,
      zikir: { ...DEFAULT_STATE.zikir, ...(parsed.zikir || {}) },
      kaza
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
let verseOffset = 0;
let hadithOffset = 0;
let mapSatellite = true;
let lastMapKey = '';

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
  btnOpenZikir: $('btn-open-zikir'),
  btnOpenImsakiye: $('btn-open-imsakiye'),
  btnOpenSettings: $('btn-open-settings'),
  btnToggleTheme: $('btn-toggle-theme'),
  themeIconMoon: $('theme-icon-moon'),
  themeIconSun: $('theme-icon-sun'),

  // Namaz Vakitleri & Günün Ayeti / Hadisi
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
  verseText: $('daily-verse-text'),
  verseSource: $('daily-verse-source'),
  btnNextVerse: $('btn-next-verse'),
  hadithText: $('daily-hadith-text'),
  hadithSource: $('daily-hadith-source'),
  btnNextHadith: $('btn-next-hadith'),

  // Pusula, Kıble & Harita
  compassCoordSub: $('compass-coord-subtitle'),
  modeQibla: $('mode-qibla'),
  modeMap: $('mode-map'),
  modeClassic: $('mode-classic'),
  compassDialStage: $('compass-dial-stage'),
  qiblaMapStage: $('qibla-map-stage'),
  qiblaMapIframe: $('qibla-map-iframe'),
  btnToggleSat: $('btn-toggle-sat'),
  btnNearbyMosques: $('btn-nearby-mosques'),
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
  simSlider: $('sim-heading-slider'),
  btnSnapQibla: $('btn-snap-qibla'),
  solarQiblaText: $('solar-qibla-text'),

  // Mobil Alt Menü
  navVakitler: $('nav-vakitler'),
  navPusula: $('nav-pusula'),
  navZikir: $('nav-zikir'),
  navImsakiye: $('nav-imsakiye'),

  // Modallar
  modalLocation: $('modal-location'),
  modalImsakiye: $('modal-imsakiye'),
  modalZikir: $('modal-zikir'),
  modalSettings: $('modal-settings'),
  modalCalibration: $('modal-calibration'),
  btnDetectGps: $('btn-detect-gps'),
  citySearch: $('city-search-input'),
  cityResults: $('city-results'),
  manualLat: $('manual-lat'),
  manualLng: $('manual-lng'),
  btnApplyCoords: $('btn-apply-coords'),

  // Takvim / İmsakiye & Dini Günler
  imsakiyeSub: $('imsakiye-subtitle'),
  tabImsakiye30: $('tab-imsakiye-30'),
  tabReligiousDays: $('tab-religious-days'),
  viewImsakiye30: $('view-imsakiye-30'),
  viewReligiousDays: $('view-religious-days'),
  imsakiyeTbody: $('imsakiye-tbody'),

  // Zikir & Kaza
  tabZikir: $('tab-zikir'),
  tabKaza: $('tab-kaza'),
  viewZikir: $('view-zikir'),
  viewKaza: $('view-kaza'),
  zikirPresets: $('zikir-presets'),
  zikirArabic: $('zikir-arabic'),
  zikirTitle: $('zikir-title'),
  zikirMeaning: $('zikir-meaning'),
  btnZikirTap: $('btn-zikir-tap'),
  zikirRingProg: $('zikir-ring-prog'),
  zikirCountVal: $('zikir-count-val'),
  zikirTargetVal: $('zikir-target-val'),
  toggleTesbihat: $('toggle-tesbihat'),
  btnZikirUndo: $('btn-zikir-undo'),
  btnZikirReset: $('btn-zikir-reset'),
  zikirTotalLabel: $('zikir-total-label'),
  kazaTotalDebt: $('kaza-total-debt'),
  kazaTodayVal: $('kaza-today-val'),
  kazaGrid: $('kaza-grid'),
  kazaAddYears: $('kaza-add-years'),
  kazaAddMonths: $('kaza-add-months'),
  btnKazaBulk: $('btn-kaza-bulk'),

  // Ayarlar
  btnAllShortEzan: $('btn-all-short-ezan'),
  btnAllLongEzan: $('btn-all-long-ezan'),
  muezzinList: $('muezzin-list'),
  selectSmartAlertSound: $('select-smart-alert-sound'),
  btnPlaySmartAlert: $('btn-play-smart-alert'),
  selectPreAlert: $('select-pre-alert'),
  toggleKerahatExit: $('toggle-kerahat-exit'),
  toggleFridayReminder: $('toggle-friday-reminder'),
  toggleFridaySilent: $('toggle-friday-silent'),
  selectMethod: $('select-method'),
  selectAsr: $('select-asr'),
  toggleOnlineApi: $('toggle-online-api'),
  toggleTrueNorth: $('toggle-true-north'),
  toggleSound: $('toggle-sound'),
  btnTestChime: $('btn-test-chime'),
  btnCheckWebUpdate: $('btn-check-web-update'),
  updateBanner: $('update-banner'),
  btnApplyWebUpdate: $('btn-apply-web-update'),
  btnDismissWebUpdate: $('btn-dismiss-web-update'),
  toast: $('toast')
};

/* ==========================================================================
   Toast, Stüdyo Ezanları, Yaratıcı Bildirim Sesleri, İkonlar
   ========================================================================== */
let toastTimer = null;
function showToast(msg) {
  els.toast.textContent = msg;
  els.toast.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => els.toast.classList.remove('show'), 3200);
}

let activeEzanAudio = null;
let playingPreviewTag = null;

function stopEzanAudio() {
  if (activeEzanAudio) {
    try {
      activeEzanAudio.pause();
      activeEzanAudio.currentTime = 0;
    } catch {}
    activeEzanAudio = null;
  }
  playingPreviewTag = null;
  if (els.btnTestChime) els.btnTestChime.textContent = 'Sabah Ezanını Dinle';
  renderMuezzinSelector();
  renderSmartAlertSoundSelector();
}

function playSoundOption(optionId, tag = 'preview') {
  const opt = findSoundOption(optionId);
  stopEzanAudio();
  if (opt.id === 'silent') {
    showToast('Sessiz mod seçili.');
    return;
  }
  if (opt.id === 'vibrate') {
    if (navigator.vibrate) navigator.vibrate([220, 120, 220, 120, 320]);
    showToast('Titreşim uyarısı test edildi.');
    return;
  }
  if (!opt.file) return;
  try {
    const audio = new Audio(opt.file);
    activeEzanAudio = audio;
    playingPreviewTag = tag;
    if (els.btnTestChime) els.btnTestChime.textContent = 'Sesi Durdur';
    renderMuezzinSelector();
    renderSmartAlertSoundSelector();
    audio.addEventListener('ended', stopEzanAudio);
    audio.addEventListener('error', () => {
      stopEzanAudio();
      playChime('prayer');
    });
    audio.play().catch(() => {
      stopEzanAudio();
      playChime('prayer');
    });
  } catch {
    playChime('prayer');
  }
}

function playChime(type = 'prayer') {
  if (!state.soundEnabled) return;
  const AudioCtx = window.AudioContext || window.webkitAudioContext;
  if (!AudioCtx) return;
  try {
    const ctx = new AudioCtx();
    const now = ctx.currentTime;
    const notes = type === 'align' ? [528, 660] : [392, 440, 523.25, 659.25];
    notes.forEach((freq, i) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'sine';
      osc.frequency.setValueAtTime(freq, now + i * 0.14);
      gain.gain.setValueAtTime(0.0001, now + i * 0.14);
      gain.gain.exponentialRampToValueAtTime(type === 'align' ? 0.08 : 0.11, now + i * 0.14 + 0.04);
      gain.gain.exponentialRampToValueAtTime(0.0001, now + i * 0.14 + (type === 'align' ? 0.45 : 0.9));
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(now + i * 0.14);
      osc.stop(now + i * 0.14 + 1.0);
    });
  } catch {}
}

function buildSoundOptionsHtml(selectedId, allowedCats = null) {
  return SOUND_CATEGORIES
    .filter(c => !allowedCats || allowedCats.includes(c.id))
    .map(c => {
      const items = SOUND_OPTIONS.filter(o => o.cat === c.id);
      if (!items.length) return '';
      const opts = items
        .map(o => `<option value="${o.id}" ${o.id === selectedId ? 'selected' : ''}>${o.label}</option>`)
        .join('');
      return `<optgroup label="${c.label}">${opts}</optgroup>`;
    })
    .join('');
}

function renderMuezzinSelector() {
  if (!els.muezzinList) return;
  els.muezzinList.innerHTML = PRAYER_SOUND_ROWS.map(p => {
    const selectedId = (state.prayerSounds && state.prayerSounds[p.key]) || DEFAULT_PRAYER_SOUNDS[p.key];
    const tag = `prayer_${p.key}`;
    const isPlaying = playingPreviewTag === tag && Boolean(activeEzanAudio);
    return `
      <div class="muezzin-row ${isPlaying ? 'is-playing' : ''}">
        <span class="muezzin-prayer-tag">${p.label}</span>
        <select class="muezzin-select" data-muezzin-prayer="${p.key}" aria-label="${p.label} sesi">
          ${buildSoundOptionsHtml(selectedId)}
        </select>
        <button class="muezzin-play-btn ${isPlaying ? 'playing' : ''}" type="button" data-muezzin-play="${p.key}">
          ${isPlaying ? '■ Dur' : '▶ Dinle'}
        </button>
      </div>
    `;
  }).join('');
}

function renderSmartAlertSoundSelector() {
  if (!els.selectSmartAlertSound) return;
  const selectedId = state.smartAlertSound || 'ton_ney_saba';
  els.selectSmartAlertSound.innerHTML = buildSoundOptionsHtml(selectedId, ['creative', 'system']);
  const isPlaying = playingPreviewTag === 'smart_alert' && Boolean(activeEzanAudio);
  if (els.btnPlaySmartAlert) {
    els.btnPlaySmartAlert.textContent = isPlaying ? '■ Dur' : '▶ Dinle';
    els.btnPlaySmartAlert.classList.toggle('playing', isPlaying);
  }
}

function bellSvg(enabled) {
  return enabled
    ? `<svg width="13" height="13" viewBox="0 0 24 24" fill="currentColor" stroke="currentColor" stroke-width="2"><path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0" fill="none"/></svg>`
    : `<svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/><line x1="2" y1="2" x2="22" y2="22"/></svg>`;
}

function applyTheme() {
  document.documentElement.setAttribute('data-theme', state.theme);
  const isDark = state.theme === 'dark';
  els.themeIconMoon.style.display = isDark ? 'none' : 'block';
  els.themeIconSun.style.display = isDark ? 'block' : 'none';
}

/* ==========================================================================
   Günün Ayeti (Diyanet Meali) & Günün Hadis-i Şerifi (Kütüb-i Sitte)
   ========================================================================== */
function renderDailyQuote() {
  const v = getVerseForDate(selectedDate, verseOffset);
  const h = getHadithForDate(selectedDate, hadithOffset);
  if (els.verseText) els.verseText.textContent = `“${v.text}”`;
  if (els.verseSource) els.verseSource.textContent = `— ${v.source}`;
  if (els.hadithText) els.hadithText.textContent = `“${h.text}”`;
  if (els.hadithSource) els.hadithSource.textContent = `— ${h.source}`;
}

/* ==========================================================================
   Harita Üzerinde Kıble Hattı & Yakındaki Camiler
   ========================================================================== */
function renderQiblaMap(force = false) {
  const { lat, lng } = state.location;
  els.btnNearbyMosques.href = `https://www.google.com/maps/search/cami/@${lat.toFixed(5)},${lng.toFixed(5)},15z`;
  const key = `${lat.toFixed(4)}_${lng.toFixed(4)}_${mapSatellite}`;
  if (!force && key === lastMapKey) return;
  lastMapKey = key;

  const tileUrl = mapSatellite
    ? 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}'
    : 'https://basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}@2x.png';

  const html = `<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"/>
  <link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/leaflet@1.9.4/dist/leaflet.min.css"/>
  <style>html,body,#m{margin:0;padding:0;width:100%;height:100%;background:#153d34;font-family:sans-serif}
  .b{position:fixed;bottom:8px;left:8px;z-index:999;background:rgba(21,61,52,.88);color:#f6e2a5;padding:4px 10px;border-radius:99px;font-size:11px;font-weight:600}</style>
  </head><body><div id="m"></div><div id="s" class="b">Kıble hattı çizildi • Camiler aranıyor...</div>
  <script src="https://cdn.jsdelivr.net/npm/leaflet@1.9.4/dist/leaflet.min.js"><\/script>
  <script>
  const lat1=${lat.toFixed(6)},lng1=${lng.toFixed(6)},lat2=${KAABA.lat},lng2=${KAABA.lng};
  const map=L.map('m',{attributionControl:false}).setView([lat1,lng1],17);
  L.tileLayer('${tileUrl}',{maxZoom:19}).addTo(map);
  function geo(a,b,c,d,n){const D=Math.PI/180,R=180/Math.PI,p1=a*D,l1=b*D,p2=c*D,l2=d*D;
    const dist=2*Math.asin(Math.sqrt(Math.sin((p2-p1)/2)**2+Math.cos(p1)*Math.cos(p2)*Math.sin((l2-l1)/2)**2));
    const pts=[];for(let i=0;i<=n;i++){const f=i/n,A=Math.sin((1-f)*dist)/Math.sin(dist),B=Math.sin(f*dist)/Math.sin(dist);
    const x=A*Math.cos(p1)*Math.cos(l1)+B*Math.cos(p2)*Math.cos(l2),y=A*Math.cos(p1)*Math.sin(l1)+B*Math.cos(p2)*Math.sin(l2),z=A*Math.sin(p1)+B*Math.sin(p2);
    pts.push([Math.atan2(z,Math.hypot(x,y))*R,Math.atan2(y,x)*R]);}return pts;}
  const line=geo(lat1,lng1,lat2,lng2,64);
  L.polyline(line,{color:'#f3d078',weight:4,opacity:0.95}).addTo(map);
  L.circleMarker([lat1,lng1],{radius:8,color:'#fff',fillColor:'#1d5447',fillOpacity:1,weight:2.5}).addTo(map).bindPopup('<b>Konumunuz</b>');
  L.circleMarker([lat2,lng2],{radius:8,color:'#f3d078',fillColor:'#181b1a',fillOpacity:1,weight:2.5}).addTo(map).bindPopup('<b>Kâbe-i Muazzama</b>');
  const q='[out:json][timeout:6];(node["amenity"="place_of_worship"]["religion"="muslim"](around:1500,'+lat1+','+lng1+');way["amenity"="place_of_worship"]["religion"="muslim"](around:1500,'+lat1+','+lng1+'););out center 18;';
  fetch('https://overpass-api.de/api/interpreter?data='+encodeURIComponent(q)).then(r=>r.json()).then(d=>{
    let cnt=0;for(const el of (d.elements||[])){const ml=el.lat||(el.center&&el.center.lat),mg=el.lon||(el.center&&el.center.lon);if(!ml||!mg)continue;cnt++;
    const nm=(el.tags&&el.tags.name)||'Cami';const dm=Math.round(Math.hypot((ml-lat1)*111320,(mg-lng1)*111320*Math.cos(lat1*Math.PI/180)));
    L.circleMarker([ml,mg],{radius:6,color:'#fff',fillColor:'#2ea06f',fillOpacity:.95,weight:1.8}).addTo(map).bindPopup('<b>'+nm+'</b><br>~'+dm+' m');}
    document.getElementById('s').textContent=cnt>0?'Kıble hattı • '+cnt+' yakın cami':'Altın çizgi Kâbe yönünü gösterir';
  }).catch(()=>{document.getElementById('s').textContent='Altın çizgi Kâbe yönünü gösterir';});
  <\/script></body></html>`;

  els.qiblaMapIframe.srcdoc = html;
}

/* ==========================================================================
   Zikirmatik & Kaza Takibi
   ========================================================================== */
function renderZikir() {
  const z = state.zikir;
  const preset = ZIKIR_PRESETS[z.presetIdx] || ZIKIR_PRESETS[0];

  els.zikirPresets.innerHTML = ZIKIR_PRESETS.map(
    (p, idx) => `<button type="button" class="zikir-chip ${idx === z.presetIdx ? 'active' : ''}" data-preset-idx="${idx}">${p.title}</button>`
  ).join('');

  els.zikirArabic.textContent = preset.arabic;
  els.zikirTitle.textContent = preset.title;
  els.zikirMeaning.textContent = preset.meaning;
  els.zikirCountVal.textContent = String(z.count);
  els.zikirTargetVal.textContent = z.target > 0 ? `/ ${z.target}` : 'Sınırsız';
  els.zikirTotalLabel.textContent = `Toplam: ${z.total}`;
  els.toggleTesbihat.checked = z.tesbihat;

  const circ = 326.7;
  const prog = z.target > 0 ? Math.min(1, z.count / z.target) : 0;
  els.zikirRingProg.style.strokeDashoffset = String(circ * (1 - prog));

  document.querySelectorAll('.zikir-target-btn').forEach(btn => {
    btn.classList.toggle('primary', Number(btn.dataset.target) === z.target);
  });
}

function renderKaza() {
  const k = state.kaza;
  const totalDebt = Object.values(k.counts).reduce((a, b) => a + b, 0);
  els.kazaTotalDebt.textContent = `${totalDebt} vakit`;
  els.kazaTodayVal.textContent = `${k.todayDone} / ${k.dailyGoal}`;

  els.kazaGrid.innerHTML = KAZA_KEYS.map(item => {
    const val = k.counts[item.key] || 0;
    return `
      <div class="kaza-tile">
        <div style="font-weight:600;font-size:0.84rem">${item.label}</div>
        <div class="kaza-num">${val}</div>
        <div class="kaza-actions">
          <button class="pill-btn primary" type="button" data-kaza-dec="${item.key}" ${val === 0 ? 'disabled style="opacity:.45"' : ''}>-1 Kıldım</button>
          <button class="pill-btn" type="button" data-kaza-inc="${item.key}">+1</button>
        </div>
      </div>
    `;
  }).join('');
}

/* ==========================================================================
   Dini Günler Takvimi
   ========================================================================== */
function renderReligiousDays() {
  const events = getUpcomingReligiousDays(new Date());
  const fmt = new Intl.DateTimeFormat('tr-TR', { day: 'numeric', month: 'long', year: 'numeric', weekday: 'short' });
  els.viewReligiousDays.innerHTML = events
    .map(ev => `
      <div class="rel-item">
        <div>
          <div style="font-weight:600;font-size:0.88rem">${ev.name}</div>
          <div style="font-size:0.76rem;color:var(--text-muted)">${fmt.format(ev.date)} • <span style="color:var(--brass)">${ev.hijriLabel}</span></div>
        </div>
        <span class="rel-days-pill">${ev.daysUntil === 0 ? 'Bugün!' : `${ev.daysUntil} gün`}</span>
      </div>
    `)
    .join('');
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
    if (state.compassMode === 'map') renderQiblaMap();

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
    } else {
      els.gpsDot.classList.add('warn');
      els.gpsBtnLabel.textContent = gpsState === 'denied' ? 'GPS Kapalı' : 'Canlı GPS';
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

    const maxOffset = 12;
    const dx = Math.max(-maxOffset, Math.min(maxOffset, (reading.roll / 35) * maxOffset));
    const dy = Math.max(-maxOffset, Math.min(maxOffset, (reading.pitch / 35) * maxOffset));
    els.levelBubble.setAttribute('cx', (160 + dx).toFixed(1));
    els.levelBubble.setAttribute('cy', (160 + dy).toFixed(1));
    els.levelBubble.setAttribute('fill', reading.isLevel ? 'var(--aligned)' : 'var(--warn)');
    els.levelTargetRing.setAttribute('stroke', reading.isLevel ? 'var(--aligned)' : 'var(--brass)');
    els.telemetryLevel.textContent = reading.isLevel
      ? 'Eğim: Yatay ✓'
      : `Eğim: ${Math.round(reading.tiltDeg)}° (Yatay tutun)`;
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
    } else {
      setSensorBanner('warn', info.message || 'Manyetometre algılanmadı — Harita sekmesinden Kıble hattını görebilirsiniz.');
      els.telemetryCompass.textContent = 'Pusula: Donanım Yok';
      els.btnSensorLabel.textContent = 'Sensörü Tekrar Dene';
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
  const ok = await compassController.start({ userInitiated });
  if (userInitiated) {
    gpsController.start();
    if (ok) showToast('Gerçek GPS ve pusula sensörleri başlatıldı.');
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
   Pusula Kadranı & Mod Geçişi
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
  const m = state.compassMode;
  els.modeQibla.classList.toggle('active', m === 'qibla');
  els.modeMap.classList.toggle('active', m === 'map');
  els.modeClassic.classList.toggle('active', m === 'classic');

  els.qiblaMapStage.style.display = m === 'map' ? 'flex' : 'none';
  els.compassDialStage.style.display = m === 'map' ? 'none' : 'flex';

  if (m === 'map') {
    renderQiblaMap();
  } else {
    els.qiblaNeedle.style.display = m === 'qibla' ? 'block' : 'none';
    els.classicNeedle.style.display = m === 'classic' ? 'block' : 'none';
    renderCompassFrame();
  }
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
  const getAngle = e => {
    const r = els.compassContainer.getBoundingClientRect();
    return (Math.atan2(e.clientY - (r.top + r.height / 2), e.clientX - (r.left + r.width / 2)) * 180) / Math.PI;
  };
  els.compassContainer.addEventListener('pointerdown', e => {
    dragging = true;
    lastPointerAngle = getAngle(e);
    els.compassContainer.setPointerCapture(e.pointerId);
    if (compassController.active) {
      compassController.stop();
      els.telemetryCompass.textContent = 'Pusula: Manuel Test';
      els.btnSensorLabel.textContent = 'Gerçek GPS & Pusulayı Başlat';
    }
  });
  els.compassContainer.addEventListener('pointermove', e => {
    if (!dragging) return;
    const ang = getAngle(e);
    let delta = ang - lastPointerAngle;
    if (delta > 180) delta -= 360;
    if (delta < -180) delta += 360;
    lastPointerAngle = ang;
    targetHeading = normalizeAngle(targetHeading - delta);
    els.simSlider.value = String(Math.round(targetHeading));
  });
  const end = () => { dragging = false; };
  els.compassContainer.addEventListener('pointerup', end);
  els.compassContainer.addEventListener('pointercancel', end);
}

/* ==========================================================================
   Namaz Vakitleri (3x2 Kompakt Izgara + Canlı Geri Sayım + Ön Uyarı)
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
  renderDailyQuote();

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
    const snd = getSoundForPrayer(item.key);

    const foot = isCurrent
      ? '<span class="prayer-badge current">Şu an</span>'
      : isNext
        ? '<span class="prayer-badge next">Sıradaki</span>'
        : `<span style="font-size:0.62rem;color:var(--text-muted);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:100%">${snd.shortLabel}</span>`;

    return `
      <div class="prayer-row ${isCurrent ? 'is-current' : ''} ${isNext ? 'is-next' : ''}" role="listitem" data-alarm-key="${item.key}" title="Hatırlatıcıyı aç/kapat">
        <div class="prayer-tile-top">
          <span class="prayer-name">${item.name}</span>
          <span class="alarm-toggle ${alarmOn ? 'enabled' : ''}" aria-hidden="true">${bellSvg(alarmOn)}</span>
        </div>
        <div class="prayer-time">${t.formatted}</div>
        <div class="prayer-tile-foot">${foot}</div>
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

function richPrayerBody(prayerKey, city, formatted) {
  const snd = getSoundForPrayer(prayerKey);
  switch (prayerKey) {
    case 'imsak': return `Hayye ale's-salâh! ${city} için Sabah (İmsak) vakti girdi (${formatted}) • ${snd.label}`;
    case 'gunes': return `${city} için Güneş doğdu (${formatted}). İşrak vaktine yaklaşık 45 dk var.`;
    case 'ogle': return `${city} için Öğle namazı vakti girdi (${formatted}) • ${snd.label}`;
    case 'ikindi': return `${city} için İkindi (Orta Namaz) vakti girdi (${formatted}) • ${snd.label}`;
    case 'aksam': return `${city} için Akşam vakti girdi (${formatted}) • ${snd.label}`;
    case 'yatsi': return `${city} için Yatsı vakti girdi (${formatted}) • ${snd.label}`;
    default: return `${city} için vakit girdi (${formatted}).`;
  }
}

function fireNotification(title, body, isMainPrayer = false, prayerKey = 'imsak') {
  if (state.soundEnabled) {
    const soundId = isMainPrayer
      ? getSoundForPrayer(prayerKey).id
      : (state.smartAlertSound || 'ton_ney_saba');
    if (soundId !== 'silent') {
      playSoundOption(soundId, isMainPrayer ? `prayer_${prayerKey}` : 'smart_alert');
    }
  }
  showToast(title);
  if ('Notification' in window && Notification.permission === 'granted') {
    new Notification(title, { body });
  }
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
  els.heroCountdownSub.textContent = `${state.location.name} ${String(nowObj.hours).padStart(2, '0')}:${String(nowObj.minutes).padStart(2, '0')}`;
  els.heroCurrentInfo.textContent = `Şu an: ${status.current.meta.name} (${status.current.formatted})`;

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

  // Ana vakit girişi bildirimi
  const nowDate = new Date();
  const dayKey = nowDate.toDateString();
  const mainStamp = `${dayKey}_main_${status.current.key}`;
  if (nowObj.totalSeconds === status.current.sec && lastNotifiedKey !== mainStamp) {
    lastNotifiedKey = mainStamp;
    if (state.alarms[status.current.key]) {
      fireNotification(
        `İkra — ${status.current.meta.name} Vakti Girdi`,
        richPrayerBody(status.current.key, state.location.name, status.current.formatted),
        true,
        status.current.key
      );
    }
    renderPrayerList();
  }

  // Vakit öncesi ön uyarı (10 / 15 / 30 dk kala)
  if (state.preAlertMinutes > 0 && state.alarms[status.next.key]) {
    const preStamp = `${dayKey}_pre_${status.next.key}`;
    if (status.remainingSec === state.preAlertMinutes * 60 && lastNotifiedKey !== preStamp) {
      lastNotifiedKey = preStamp;
      fireNotification(
        `İkra — ${status.next.meta.name} Vaktine ${state.preAlertMinutes} dk Kaldı`,
        `${state.location.name} • Abdest ve hazırlık için hatırlatma (${status.next.formatted}).`,
        false
      );
    }
  }

  // Vakit çıkış / Kerahat uyarısı (20 dk kala)
  if (state.kerahatExitAlert && ['gunes', 'ikindi', 'aksam', 'yatsi'].includes(status.next.key)) {
    const exitStamp = `${dayKey}_exit_${status.next.key}`;
    if (status.remainingSec === 20 * 60 && lastNotifiedKey !== exitStamp) {
      lastNotifiedKey = exitStamp;
      fireNotification(
        `İkra — ${status.current.meta.name} Vakti Çıkıyor`,
        `${status.current.meta.name} vaktinin çıkmasına 20 dakika kaldı (${state.location.name}).`,
        false
      );
    }
  }

  // Cuma günü hatırlatıcısı (45 dk kala) ve sessize alma hatırlatması (15 dk kala)
  if (nowDate.getDay() === 5 && status.next.key === 'ogle') {
    if (state.fridayReminder && status.remainingSec === 45 * 60) {
      const friStamp = `${dayKey}_fri45`;
      if (lastNotifiedKey !== friStamp) {
        lastNotifiedKey = friStamp;
        fireNotification(
          'Hayırlı Cumalar — İkra',
          `${state.location.name} için Cuma namazına 45 dakika kaldı (${status.next.formatted}).`,
          false
        );
      }
    }
    if (state.fridaySilentHint && status.remainingSec === 15 * 60) {
      const friSilStamp = `${dayKey}_fri_silent`;
      if (lastNotifiedKey !== friSilStamp) {
        lastNotifiedKey = friSilStamp;
        fireNotification(
          'Cuma Vakti — Telefonu Sessize Alın',
          `Cuma namazına 15 dk kaldı. Lütfen telefonunuzu sessize almayı unutmayın.`,
          false
        );
      }
    }
  }
}

/* ==========================================================================
   Modallar: Konum, İmsakiye/Dini Günler, Zikir/Kaza, Ayarlar, Kalibrasyon
   ========================================================================== */
function openModal(modalEl) { modalEl.classList.add('open'); }
function closeAllModals() {
  [els.modalLocation, els.modalImsakiye, els.modalZikir, els.modalSettings, els.modalCalibration].forEach(m =>
    m.classList.remove('open')
  );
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
  if (state.compassMode === 'map') renderQiblaMap(true);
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
            date: d, lat, lng, timeZone: tz, methodId: state.methodId, asrSchool: state.asrSchool
          }).times;
    const dateStr = new Intl.DateTimeFormat('tr-TR', { day: '2-digit', month: 'short', weekday: 'short' }).format(d);
    rows.push(`
      <tr class="${i === 0 ? 'is-today' : ''}">
        <td style="font-family:var(--font-sans)">${dateStr}</td>
        <td>${times.imsak.formatted}</td><td>${times.gunes.formatted}</td>
        <td>${times.ogle.formatted}</td><td>${times.ikindi.formatted}</td>
        <td>${times.aksam.formatted}</td><td>${times.yatsi.formatted}</td>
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
  if (els.btnNextVerse) {
    els.btnNextVerse.addEventListener('click', () => {
      verseOffset += 1;
      renderDailyQuote();
    });
  }
  if (els.btnNextHadith) {
    els.btnNextHadith.addEventListener('click', () => {
      hadithOffset += 1;
      renderDailyQuote();
    });
  }

  // 3x2 Vakit kutucuğuna tıklayarak alarm aç/kapat
  els.prayerList.addEventListener('click', async e => {
    const row = e.target.closest('[data-alarm-key]');
    if (!row) return;
    const key = row.dataset.alarmKey;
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

  // Pusula / Harita / Klasik Modlar
  els.modeQibla.addEventListener('click', () => { state.compassMode = 'qibla'; saveState(state); updateCompassModeUI(); });
  els.modeMap.addEventListener('click', () => { state.compassMode = 'map'; saveState(state); updateCompassModeUI(); });
  els.modeClassic.addEventListener('click', () => { state.compassMode = 'classic'; saveState(state); updateCompassModeUI(); });

  els.btnToggleSat.addEventListener('click', () => {
    mapSatellite = !mapSatellite;
    renderQiblaMap(true);
  });

  // Sensör & Simülasyon
  els.btnEnableSensor.addEventListener('click', () => {
    if (compassController.active) stopAllRealSensors();
    else activateRealSensors({ userInitiated: true });
  });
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

  const openTakvim = () => {
    renderImsakiye();
    renderReligiousDays();
    openModal(els.modalImsakiye);
  };
  els.btnOpenImsakiye.addEventListener('click', openTakvim);
  els.tabImsakiye30.addEventListener('click', () => {
    els.tabImsakiye30.classList.add('active');
    els.tabReligiousDays.classList.remove('active');
    els.viewImsakiye30.style.display = 'block';
    els.viewReligiousDays.style.display = 'none';
  });
  els.tabReligiousDays.addEventListener('click', () => {
    els.tabReligiousDays.classList.add('active');
    els.tabImsakiye30.classList.remove('active');
    els.viewImsakiye30.style.display = 'none';
    els.viewReligiousDays.style.display = 'flex';
  });

  const openZikirModal = () => {
    renderZikir();
    renderKaza();
    openModal(els.modalZikir);
  };
  els.btnOpenZikir.addEventListener('click', openZikirModal);
  els.tabZikir.addEventListener('click', () => {
    els.tabZikir.classList.add('active');
    els.tabKaza.classList.remove('active');
    els.viewZikir.style.display = 'block';
    els.viewKaza.style.display = 'none';
  });
  els.tabKaza.addEventListener('click', () => {
    els.tabKaza.classList.add('active');
    els.tabZikir.classList.remove('active');
    els.viewZikir.style.display = 'none';
    els.viewKaza.style.display = 'block';
  });

  // Zikirmatik etkileşimleri
  els.zikirPresets.addEventListener('click', e => {
    const btn = e.target.closest('[data-preset-idx]');
    if (!btn) return;
    const idx = Number(btn.dataset.presetIdx);
    state.zikir.presetIdx = idx;
    state.zikir.count = 0;
    state.zikir.target = ZIKIR_PRESETS[idx].defaultTarget;
    saveState(state);
    renderZikir();
  });
  els.btnZikirTap.addEventListener('click', () => {
    const z = state.zikir;
    z.count += 1;
    z.total += 1;
    const reached = z.target > 0 && z.count >= z.target;
    if (navigator.vibrate) navigator.vibrate(reached ? [40, 60, 50] : 15);
    if (reached) {
      if (z.tesbihat && z.presetIdx >= 0 && z.presetIdx <= 1) {
        z.presetIdx += 1;
        z.count = 0;
        z.target = 33;
        showToast(`Tesbihat: ${ZIKIR_PRESETS[z.presetIdx].title}`);
      } else {
        z.count = 0;
        showToast('Hedef tamamlandı!');
      }
    }
    saveState(state);
    renderZikir();
  });
  document.querySelectorAll('.zikir-target-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      state.zikir.target = Number(btn.dataset.target);
      saveState(state);
      renderZikir();
    });
  });
  els.toggleTesbihat.addEventListener('change', e => {
    state.zikir.tesbihat = e.target.checked;
    saveState(state);
  });
  els.btnZikirUndo.addEventListener('click', () => {
    if (state.zikir.count > 0) {
      state.zikir.count -= 1;
      saveState(state);
      renderZikir();
    }
  });
  els.btnZikirReset.addEventListener('click', () => {
    state.zikir.count = 0;
    saveState(state);
    renderZikir();
  });

  // Kaza Takibi etkileşimleri
  els.kazaGrid.addEventListener('click', e => {
    const dec = e.target.closest('[data-kaza-dec]');
    if (dec) {
      const k = dec.dataset.kazaDec;
      if (state.kaza.counts[k] > 0) {
        state.kaza.counts[k] -= 1;
        state.kaza.todayDone += 1;
        state.kaza.todayDate = new Date().toDateString();
        if (navigator.vibrate) navigator.vibrate(15);
        saveState(state);
        renderKaza();
      }
      return;
    }
    const inc = e.target.closest('[data-kaza-inc]');
    if (inc) {
      const k = inc.dataset.kazaInc;
      state.kaza.counts[k] = (state.kaza.counts[k] || 0) + 1;
      saveState(state);
      renderKaza();
    }
  });
  els.btnKazaBulk.addEventListener('click', () => {
    const y = Math.max(0, Number(els.kazaAddYears.value) || 0);
    const m = Math.max(0, Number(els.kazaAddMonths.value) || 0);
    const add = y * 365 + m * 30;
    if (add <= 0) return;
    for (const item of KAZA_KEYS) {
      state.kaza.counts[item.key] = (state.kaza.counts[item.key] || 0) + add;
    }
    saveState(state);
    renderKaza();
    showToast(`Her vakte +${add} kaza eklendi.`);
  });

  els.btnOpenSettings.addEventListener('click', () => {
    els.selectPreAlert.value = String(state.preAlertMinutes);
    if (els.toggleKerahatExit) els.toggleKerahatExit.checked = state.kerahatExitAlert;
    els.toggleFridayReminder.checked = state.fridayReminder;
    if (els.toggleFridaySilent) els.toggleFridaySilent.checked = state.fridaySilentHint;
    els.selectMethod.value = state.methodId;
    els.selectAsr.value = state.asrSchool;
    els.toggleOnlineApi.checked = state.useOnlineApi;
    els.toggleTrueNorth.checked = state.trueNorthCorrection;
    els.toggleSound.checked = state.soundEnabled;
    els.btnTestChime.textContent = activeEzanAudio ? 'Sesi Durdur' : 'Sabah Ezanını Dinle';
    renderMuezzinSelector();
    renderSmartAlertSoundSelector();
    openModal(els.modalSettings);
  });
  els.btnOpenCalibration.addEventListener('click', () => openModal(els.modalCalibration));

  document.querySelectorAll('.modal-close').forEach(btn => btn.addEventListener('click', () => { stopEzanAudio(); closeAllModals(); }));
  document.querySelectorAll('.modal-backdrop').forEach(backdrop => {
    backdrop.addEventListener('click', e => { if (e.target === backdrop) { stopEzanAudio(); closeAllModals(); } });
  });
  window.addEventListener('keydown', e => { if (e.key === 'Escape') { stopEzanAudio(); closeAllModals(); } });

  // Konum modalı
  els.citySearch.addEventListener('input', e => renderCityResults(e.target.value));
  els.cityResults.addEventListener('click', e => {
    const item = e.target.closest('.city-item');
    if (!item) return;
    const found = CITIES.find(c => c.name === item.dataset.cityName && c.country === item.dataset.cityCountry);
    if (found) setManualLocation(found);
  });
  els.btnDetectGps.addEventListener('click', () => { closeAllModals(); gpsController.start(); });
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

  // Ayarlar: Her vakit için bağımsız ses seçici + hızlı Kısa/Uzun Ezan + Akıllı Bildirim Sesi
  if (els.btnAllShortEzan) {
    els.btnAllShortEzan.addEventListener('click', () => {
      stopEzanAudio();
      const next = { ...DEFAULT_PRAYER_SOUNDS, ...(state.prayerSounds || {}) };
      for (const k of ['imsak', 'ogle', 'ikindi', 'aksam', 'yatsi']) {
        next[k] = 'ezan_kisa_segah';
      }
      state.prayerSounds = next;
      saveState(state);
      renderMuezzinSelector();
      renderPrayerList();
      showToast('Tüm 5 vakit İstanbul Segâh Kısa Ezan olarak ayarlandı.');
    });
  }
  if (els.btnAllLongEzan) {
    els.btnAllLongEzan.addEventListener('click', () => {
      stopEzanAudio();
      const next = { ...DEFAULT_PRAYER_SOUNDS, ...(state.prayerSounds || {}) };
      for (const k of ['imsak', 'ogle', 'ikindi', 'aksam', 'yatsi']) {
        next[k] = DEFAULT_PRAYER_SOUNDS[k];
      }
      state.prayerSounds = next;
      saveState(state);
      renderMuezzinSelector();
      renderPrayerList();
      showToast('5 vakit İstanbul Makamı uzun ezanları (Saba, Uşşak, Rast, Segâh, Hicaz) ayarlandı.');
    });
  }
  if (els.muezzinList) {
    els.muezzinList.addEventListener('change', e => {
      const sel = e.target.closest('[data-muezzin-prayer]');
      if (!sel) return;
      const pKey = sel.dataset.muezzinPrayer;
      state.prayerSounds = { ...DEFAULT_PRAYER_SOUNDS, ...(state.prayerSounds || {}), [pKey]: sel.value };
      saveState(state);
      renderPrayerList();
      if (playingPreviewTag === `prayer_${pKey}`) stopEzanAudio();
    });
    els.muezzinList.addEventListener('click', e => {
      const btn = e.target.closest('[data-muezzin-play]');
      if (!btn) return;
      const pKey = btn.dataset.muezzinPlay;
      const tag = `prayer_${pKey}`;
      if (playingPreviewTag === tag && activeEzanAudio) {
        stopEzanAudio();
      } else {
        playSoundOption(getSoundForPrayer(pKey).id, tag);
      }
    });
  }
  if (els.selectSmartAlertSound) {
    els.selectSmartAlertSound.addEventListener('change', e => {
      state.smartAlertSound = e.target.value;
      saveState(state);
      if (playingPreviewTag === 'smart_alert') stopEzanAudio();
    });
  }
  if (els.btnPlaySmartAlert) {
    els.btnPlaySmartAlert.addEventListener('click', () => {
      if (playingPreviewTag === 'smart_alert' && activeEzanAudio) {
        stopEzanAudio();
      } else {
        playSoundOption(state.smartAlertSound || 'ton_ud_taksim', 'smart_alert');
      }
    });
  }
  els.selectPreAlert.addEventListener('change', e => {
    state.preAlertMinutes = Number(e.target.value);
    saveState(state);
    renderPrayerList();
  });
  if (els.toggleKerahatExit) {
    els.toggleKerahatExit.addEventListener('change', e => {
      state.kerahatExitAlert = e.target.checked;
      saveState(state);
    });
  }
  els.toggleFridayReminder.addEventListener('change', e => {
    state.fridayReminder = e.target.checked;
    saveState(state);
  });
  if (els.toggleFridaySilent) {
    els.toggleFridaySilent.addEventListener('change', e => {
      state.fridaySilentHint = e.target.checked;
      saveState(state);
    });
  }
  els.selectMethod.addEventListener('change', e => { state.methodId = e.target.value; saveState(state); refreshPrayerTimes(); });
  els.selectAsr.addEventListener('change', e => { state.asrSchool = e.target.value; saveState(state); refreshPrayerTimes(); });
  els.toggleOnlineApi.addEventListener('change', e => { state.useOnlineApi = e.target.checked; saveState(state); refreshPrayerTimes(); });
  els.toggleTrueNorth.addEventListener('change', e => {
    state.trueNorthCorrection = e.target.checked;
    compassController.setTrueNorthCorrection(state.trueNorthCorrection);
    saveState(state);
  });
  els.toggleSound.addEventListener('change', e => { state.soundEnabled = e.target.checked; saveState(state); });
  els.btnTestChime.addEventListener('click', () => {
    if (activeEzanAudio) {
      stopEzanAudio();
      return;
    }
    playSoundOption(getSoundForPrayer('imsak').id, 'prayer_imsak');
  });

  if (els.btnApplyWebUpdate) {
    els.btnApplyWebUpdate.addEventListener('click', () => {
      if (waitingSwWorker) {
        waitingSwWorker.postMessage('SKIP_WAITING');
      } else {
        location.reload();
      }
    });
  }
  if (els.btnDismissWebUpdate) {
    els.btnDismissWebUpdate.addEventListener('click', () => {
      if (els.updateBanner) els.updateBanner.hidden = true;
    });
  }
  if (els.btnCheckWebUpdate) {
    els.btnCheckWebUpdate.addEventListener('click', async () => {
      if (!swRegistration) {
        showToast('İkra en güncel sürümde çalışıyor.');
        return;
      }
      showToast('Güncellemeler denetleniyor…');
      try {
        await swRegistration.update();
        if (swRegistration.waiting) {
          showUpdateBanner(swRegistration.waiting);
        } else {
          setTimeout(() => {
            if (!waitingSwWorker) showToast('İkra zaten en güncel sürümde (v3.0.0).');
          }, 900);
        }
      } catch {
        showToast('Güncelleme kontrol edilemedi.');
      }
    });
  }

  // Dünya geneli şehir seçimi (Open-Meteo Geocoding -> js/ikra-v3.js)
  window.addEventListener('ikra:select-world-city', e => {
    const city = e.detail;
    if (!city || typeof city.lat !== 'number' || typeof city.lng !== 'number') return;
    selectLocation(city);
    closeModals();
  });

  // Mobil alt sekmeler
  const setMobileTab = tab => {
    els.workspace.setAttribute('data-mobile-tab', tab);
    els.navVakitler.classList.toggle('active', tab === 'vakitler');
    els.navPusula.classList.toggle('active', tab === 'pusula');
  };
  els.navVakitler.addEventListener('click', () => setMobileTab('vakitler'));
  els.navPusula.addEventListener('click', () => setMobileTab('pusula'));
  els.navZikir.addEventListener('click', openZikirModal);
  els.navImsakiye.addEventListener('click', openTakvim);
}

let swRegistration = null;
let waitingSwWorker = null;
let swReloading = false;

function showUpdateBanner(worker) {
  waitingSwWorker = worker;
  if (els.updateBanner) els.updateBanner.hidden = false;
}

function registerServiceWorkerUpdates() {
  if (!('serviceWorker' in navigator) || !location.protocol.startsWith('http')) return;
  navigator.serviceWorker.addEventListener('controllerchange', () => {
    if (swReloading) return;
    swReloading = true;
    location.reload();
  });
  navigator.serviceWorker.register('./sw.js').then(reg => {
    swRegistration = reg;
    if (reg.waiting) {
      showUpdateBanner(reg.waiting);
    }
    reg.addEventListener('updatefound', () => {
      const installing = reg.installing;
      if (!installing) return;
      installing.addEventListener('statechange', () => {
        if (installing.state === 'installed' && navigator.serviceWorker.controller) {
          showUpdateBanner(installing);
        }
      });
    });
  }).catch(() => {});
}

async function autoStartHardwareIfPermitted() {
  await activateRealSensors({ userInitiated: false });
  if (navigator.permissions?.query) {
    try {
      const perm = await navigator.permissions.query({ name: 'geolocation' });
      if (perm.state === 'granted') gpsController.start();
    } catch {}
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

  registerServiceWorkerUpdates();
}

init();
