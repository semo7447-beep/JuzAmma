// ===== تطبيق جزء عم (نسخة الويب للآيفون والأندرويد) =====
const $ = id => document.getElementById(id);
const esc = s => String(s).replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

const S = {
  surah: JUZ_AMMA.find(s => s.number === 114),
  reciter: 1, from: 1, to: 6, loop: true, tajweed: false, zoom: 1, panelOpen: window.innerHeight > 760,
  playing: false, current: -1, playingKey: "", playError: false, lastHeard: "", listening: false,
  taj: null, tajError: false,
  // التسميع
  tOn: false, tWords: [], tMatched: 0, tStart: 0, tErr: null, tWrong: "", tSpoken: "", tPaused: false,
  tSpeaking: false, tRetries: 0, tMistakes: [],
  // تسجيل صوتي أثناء التسميع
  clips: {}, playAyah: 0, recNote: "", nowPlaying: "",
  // عدة سور
  multiOn: false, mFrom: JUZ_AMMA.find(s => s.number === 114), mFromAyah: 1,
  mTo: JUZ_AMMA.find(s => s.number === 109), mToAyah: 6, announce: true, multiKey: ""
};
try { const z = parseFloat(localStorage.getItem("zoom")); if (z) S.zoom = z; } catch (e) {}

const whole = () => !!RECITERS[S.reciter].surahServer;
const rangeKey = () => S.multiOn
  ? `m|${S.reciter}|${S.mFrom.number}|${S.mFromAyah}|${S.mTo.number}|${S.mToAyah}|${S.announce}`
  : `${S.reciter}|${S.surah.number}|${S.from}|${S.to}`;

// ===== الصوت =====
const audio = new Audio();
audio.preload = "auto";
let playlist = [], plIndex = 0;

function stopPlaying() {
  clearTimeout(sayTimer); sayTimer = null;
  playlist = [];
  try { speechSynthesis.cancel(); } catch (e) {}
  audio.pause(); audio.removeAttribute("src"); audio.load();
  playlist = []; plIndex = 0; S.playing = false; S.current = -1; S.playingKey = "";
}
function playIndex(i) {
  plIndex = i;
  const item = playlist[i];
  if (!item) return;
  // عدة سور: الصفحة تتبع السورة اللي تنقرأ
  if (item.surah && item.surah.number !== S.surah.number) {
    S.surah = item.surah; S.from = item.from; S.to = item.to; S.taj = null; lastTarget = null;
    if (S.tajweed) loadTaj();
  } else if (item.surah) { S.from = item.from; S.to = item.to; }
  S.current = item.id;
  if (item.say) { announceSurah(item.say); render(true); return; }
  audio.src = item.url;
  audio.loop = !S.multiOn && whole() && S.loop;
  audio.play().catch(() => { S.playError = true; render(); });
  render(true);
}
// نطق اسم السورة قبل قراءتها
let sayTimer = null;
function announceSurah(text) {
  const next = () => { clearTimeout(sayTimer); sayTimer = null; if (playlist[plIndex]?.say === text) nextItem(); };
  try {
    if (!window.speechSynthesis) throw 0;
    speechSynthesis.cancel();
    const u = new SpeechSynthesisUtterance(text);
    u.lang = "ar-SA"; u.rate = 0.85;
    // أوضح صوت عربي: نفضّل الأصوات المحسّنة (Enhanced / Premium) والطبيعية
    const ar = speechSynthesis.getVoices().filter(v => v.lang && v.lang.startsWith("ar"));
    const rank = v => (/premium/i.test(v.name) ? 3 : /enhanced|natural|neural/i.test(v.name) ? 2 : 0) + (v.localService ? 0 : 1);
    const v = ar.sort((a, b) => rank(b) - rank(a))[0];
    if (v) u.voice = v;
    u.onend = next; u.onerror = next;
    S.playing = true;
    speechSynthesis.speak(u);
    sayTimer = setTimeout(next, 6000); // احتياط لو ما رجع الصوت
  } catch (e) { next(); }
}
function nextItem() {
  if (plIndex + 1 < playlist.length) playIndex(plIndex + 1);
  else if (S.loop && (S.multiOn || !whole())) playIndex(0);
  else { S.playing = false; S.current = -1; render(); }
}
function startPlaying() {
  S.playError = false;
  const r = RECITERS[S.reciter], s = S.surah.number;
  if (r.surahServer) playlist = [{ url: surahUrl(r.surahServer, s), id: -1 }];
  else {
    playlist = [];
    if (S.from === 1) playlist.push({ url: ayahUrl(r, 1, 1), id: 0 }); // البسملة
    for (let a = S.from; a <= S.to; a++) playlist.push({ url: ayahUrl(r, s, a), id: a });
  }
  S.playingKey = rangeKey();
  playIndex(0);
}
function startMulti() {
  S.playError = false;
  endTasmee(true);
  stopPlaying();
  const r = RECITERS[S.reciter];
  playlist = [];
  for (const s of multiOrder(S.mFrom, S.mTo)) {
    const [f, t] = multiRangeFor(s, S.mFrom, S.mFromAyah, S.mTo, S.mToAyah);
    const base = { surah: s, from: f, to: t };
    if (S.announce) playlist.push({ ...base, say: announceText(s), id: -1 });
    if (r.surahServer) playlist.push({ ...base, url: surahUrl(r.surahServer, s.number), id: -1 });
    else {
      if (f === 1) playlist.push({ ...base, url: ayahUrl(r, 1, 1), id: 0 });
      for (let a = f; a <= t; a++) playlist.push({ ...base, url: ayahUrl(r, s.number, a), id: a });
    }
  }
  S.playingKey = rangeKey();
  playIndex(0);
}
audio.addEventListener("ended", nextItem);
audio.addEventListener("playing", () => { S.playing = true; render(); });
audio.addEventListener("pause", () => { S.playing = false; render(); });
audio.addEventListener("error", () => { if (audio.getAttribute("src")) { S.playError = true; render(); } });
// إسلام صبحي: التحديد تقريبي حسب مكان التشغيل وطول كل آية
audio.addEventListener("timeupdate", () => {
  if (!whole() || !audio.duration) return;
  const ayat = AYAT[S.surah.number] || [];
  const weights = [19, ...ayat.map(a => Math.max(3, a.keys.reduce((n, k) => n + k.length, 0)))];
  const total = weights.reduce((a, b) => a + b, 0);
  const frac = audio.currentTime / audio.duration * total;
  let acc = 0, idx = weights.length - 1;
  for (let i = 0; i < weights.length; i++) { acc += weights[i]; if (frac < acc) { idx = i; break; } }
  if (idx !== S.current) { S.current = idx; render(true); }
});
function onPlayPause() {
  if (S.playing) { audio.pause(); try { speechSynthesis.cancel(); } catch (e) {} S.playing = false; render(); }
  else if (S.playingKey === rangeKey() && audio.getAttribute("src")) audio.play().catch(() => {});
  else if (S.multiOn) startMulti();
  else startPlaying();
}
function addNextAyah() {
  if (S.multiOn || whole() || S.to >= S.surah.count) return;
  S.to++;
  if (S.playingKey) {
    playlist.push({ url: ayahUrl(RECITERS[S.reciter], S.surah.number, S.to), id: S.to });
    S.playingKey = rangeKey();
  }
  render();
}

// ===== تغيير السورة والقارئ =====
function changeSurah(s) {
  if (s.number === S.surah.number) return;
  stopPlaying(); endTasmee(true); S.multiOn = false;
  S.surah = s; S.from = 1; S.to = s.count; S.taj = null;
  if (S.tajweed) loadTaj();
  render(); scrollTop();
}
function changeReciter(i) {
  if (i === S.reciter) return;
  stopPlaying(); S.reciter = i; render();
}
async function loadTaj() {
  S.taj = null; S.tajError = false; render();
  const n = S.surah.number;
  try { const t = await loadTajweed(n); if (n === S.surah.number) { S.taj = t; render(); } }
  catch (e) { S.tajError = true; render(); }
}

// ===== التعرّف على الصوت =====
const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
let rec = null, recMode = null;

function newRec(mode) {
  if (!SR) return null;
  try { rec && rec.abort(); } catch (e) {}
  const r = new SR();
  r.lang = "ar-SA";
  r.continuous = mode === "tasmee";
  r.interimResults = mode === "tasmee";
  r.maxAlternatives = mode === "tasmee" ? 3 : 5;
  recMode = mode;
  r.onstart = () => { S.listening = true; render(); };
  r.onend = () => {
    S.listening = false;
    if (mode === "cmd") audio.volume = 1;
    if (mode === "tasmee" && S.tOn && !S.tPaused && !S.tSpeaking && S.tMatched < S.tWords.length && rec === r) {
      // يرجع يسمع تلقائيًا، من آخر كلمة صح
      S.tStart = S.tErr ?? S.tMatched;
      if (S.tRetries++ < 8) setTimeout(() => listenTasmee(S.tErr === null), 50);
      else S.tSpoken = "توقف الاستماع، اضغط متابعة";
    }
    render();
  };
  r.onerror = e => {
    if (e.error === "not-allowed" || e.error === "service-not-allowed") {
      S.lastHeard = "اسمح للتطبيق باستخدام الميكروفون من إعدادات سفاري";
      S.tSpoken = S.lastHeard; S.tRetries = 99;
    } else if (mode === "tasmee" && e.error === "audio-capture" && Rec.stream && S.tMatched === 0) {
      // الجوال ما يسمح بالتسجيل والتعرّف مع بعض: نكمّل بدون تسجيل
      recRelease(); S.recNote = "جوالك ما يسمح بالتسجيل مع التسميع، فكمّلنا بدون تسجيل";
    } else if (mode === "cmd") S.lastHeard = "ما سمعتك، اضغط الميكروفون وحاول مرة ثانية";
    render();
  };
  r.onresult = e => {
    if (mode === "cmd") {
      const res = e.results[e.results.length - 1];
      const options = [...res].map(a => a.transcript);
      onCommandResults(options);
    } else {
      // كل اللي انقال في هذي الجلسة
      // لكل جزء نهائي ناخذ الاحتمال اللي يطابق القرآن أكثر
      let text = "", final = true;
      for (const res of e.results) {
        let best = res[0].transcript;
        if (res.isFinal && res.length > 1) {
          const score = t => { const r = alignRecitation(S.tWords, S.tStart, (text + " " + t).trim(), true); return r.matched * 2 + (r.errorAt === null ? 1 : 0); };
          for (const alt of res) if (score(alt.transcript) > score(best)) best = alt.transcript;
        }
        text += " " + best; final = res.isFinal;
      }
      onTasmeeSpeech(text.trim(), final);
    }
  };
  rec = r;
  return r;
}

// ===== الأوامر الصوتية =====
function onMicClick() {
  if (!SR) { S.lastHeard = "المتصفح ما يدعم التعرّف على الصوت. استخدم سفاري أو كروم"; render(); return; }
  if (S.playing) audio.volume = 0.2;
  const r = newRec("cmd");
  try { r.start(); } catch (e) {}
}
function onCommandResults(options) {
  for (const o of options) {
    const c = parseVoiceCommand(o, S.surah);
    if (Object.keys(c).length) { S.lastHeard = "فهمت: " + describeCommand(c); applyCommand(c); render(); return; }
  }
  S.lastHeard = "ما فهمت: " + (options[0] || "");
  render();
}
function applyCommand(c) {
  if (c.multiFrom) {
    if (c.reciter != null) S.reciter = c.reciter;
    if (c.loop != null) S.loop = c.loop;
    Object.assign(S, { multiOn: true, mFrom: c.multiFrom, mFromAyah: c.multiFromAyah, mTo: c.multiTo, mToAyah: c.multiToAyah });
    startMulti();
    return;
  }
  if (c.surah || c.from != null || c.tasmee) S.multiOn = false;
  const newSurah = c.surah || S.surah;
  const surahChanged = newSurah.number !== S.surah.number;
  let newRec = S.reciter;
  if (c.reciter != null) newRec = c.reciter;
  if (c.nextReciter) newRec = (S.reciter + 1) % RECITERS.length;
  const recChanged = newRec !== S.reciter;
  let f = S.from, t = S.to;
  if (c.from != null) { f = c.from; t = c.to ?? f; }
  else if (surahChanged) { f = 1; t = newSurah.count; }
  if (c.addAyah && t < newSurah.count) t++;
  const rangeChanged = f !== S.from || t !== S.to;

  if (surahChanged || recChanged) stopPlaying();
  if (surahChanged) { endTasmee(true); S.surah = newSurah; S.taj = null; if (S.tajweed) loadTaj(); }
  S.reciter = newRec; S.from = f; S.to = t;
  if (c.loop != null) { S.loop = c.loop; audio.loop = whole() && S.loop; }
  if (c.tajweed != null) setTajweed(c.tajweed);
  if (c.zoom) setZoom(S.zoom + c.zoom * 0.15);

  if (c.tasmee) { if (!surahChanged) startTasmeeAuto(); }
  else if (c.pause) audio.pause();
  else if (c.play || surahChanged || recChanged || (rangeChanged && !c.addAyah) || c.loop === true) startPlaying();
  else if (c.addAyah && S.playingKey) {
    playlist.push({ url: ayahUrl(RECITERS[S.reciter], S.surah.number, S.to), id: S.to });
    S.playingKey = rangeKey();
  }
}

// ===== التسميع =====
const wordAudio = new Audio();
let wordUrls = [];
wordAudio.addEventListener("ended", resumeAfterWord);
wordAudio.addEventListener("error", playNextWordUrl);
function playNextWordUrl() {
  if (!wordUrls.length) { resumeAfterWord(); return; }
  wordAudio.src = wordUrls.shift();
  wordAudio.play().catch(() => playNextWordUrl());
}
function resumeAfterWord() {
  S.tSpeaking = false;
  if (S.tOn) { S.tStart = S.tErr ?? S.tMatched; S.tRetries = 0; listenTasmee(); }
  render();
}
function sayCorrectWord(i) {
  const w = S.tWords[i]; if (!w) return;
  try { rec && rec.abort(); } catch (e) {}
  recPause();
  S.tSpeaking = true;
  wordUrls = w.ayah === 0
    ? [...wordAudioUrls(1, 1, w.word), ayahUrl(RECITERS[3], 1, 1)]
    : [...wordAudioUrls(S.surah.number, w.ayah, w.word), ayahUrl(RECITERS[3], S.surah.number, w.ayah)];
  playNextWordUrl();
}
// ===== تسجيل صوتك أثناء التسميع =====
// نسجل تسجيل واحد متصل، ونحفظ متى خلصت كل آية، وبعدين نقسمه على الآيات عند الوقفات
const Rec = { stream: null, mr: null, ok: false, starting: null, take: null, takes: {}, nextId: 1, finishing: Promise.resolve() };
function recSupported() { return !!(navigator.mediaDevices && navigator.mediaDevices.getUserMedia && window.MediaRecorder); }
async function recInit() {
  if (Rec.stream || !recSupported()) return !!Rec.stream;
  if (!Rec.starting) Rec.starting = navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } })
    .then(st => { Rec.stream = st; Rec.ok = true; return true; })
    .catch(() => { Rec.ok = false; return false; })
    .finally(() => { Rec.starting = null; });
  return Rec.starting;
}
// وقت التسجيل الحالي (بدون الأوقات اللي كان فيها موقوف)
function takeMs(t) { return performance.now() - t.t0 - t.pausedMs - (t.pausedAt ? performance.now() - t.pausedAt : 0); }
function recBegin() {
  if (!Rec.stream || !S.tOn || Rec.mr) return;
  try {
    const mr = new MediaRecorder(Rec.stream);
    const t = { id: Rec.nextId++, t0: performance.now(), pausedMs: 0, pausedAt: 0, done: [], chunks: [], blob: null, buffer: null, split: false };
    mr.ondataavailable = e => { if (e.data && e.data.size) t.chunks.push(e.data); };
    mr.start(1000);
    Rec.mr = mr; Rec.take = t; Rec.takes[t.id] = t;
  } catch (e) { Rec.mr = null; Rec.take = null; }
}
// يقفل التسجيل الحالي عشان ينسمع
function recFinish() {
  const mr = Rec.mr, t = Rec.take; if (!mr) return Rec.finishing;
  Rec.mr = null; Rec.take = null;
  Rec.finishing = new Promise(res => {
    mr.onstop = () => {
      if (t.chunks.length) t.blob = new Blob(t.chunks, { type: t.chunks[0].type || mr.mimeType || "audio/mp4" });
      res();
    };
    try { mr.state !== "inactive" ? mr.stop() : mr.onstop(); } catch (e) { res(); }
  });
  return Rec.finishing;
}
function recPause() {
  const t = Rec.take;
  try { if (Rec.mr && Rec.mr.state === "recording") { Rec.mr.pause(); t.pausedAt = performance.now(); } } catch (e) {}
}
function recResume() {
  const t = Rec.take;
  try { if (Rec.mr && Rec.mr.state === "paused") { Rec.mr.resume(); t.pausedMs += performance.now() - t.pausedAt; t.pausedAt = 0; } } catch (e) {}
}
function recRelease() {
  recFinish();
  if (Rec.stream) { Rec.stream.getTracks().forEach(t => t.stop()); Rec.stream = null; }
}
// آيات خلصت: نحفظ الوقت
function recMark(before, after) {
  const t = Rec.take;
  for (let i = before; i < after; i++) {
    const w = S.tWords[i];
    if (i === S.tWords.length - 1 || S.tWords[i + 1].ayah !== w.ayah) {
      if (t) { t.done.push([w.ayah, takeMs(t)]); S.clips[w.ayah] = { take: t.id }; t.split = false; }
      if (!S.nowPlaying && S.clips[w.ayah]) S.playAyah = w.ayah;
    }
  }
}
function recFollow() {
  if (!S.tOn || S.tPaused || S.tSpeaking) return;
  if (S.tMatched >= S.tWords.length && S.tErr === null) { recFinish(); return; }
  if (Rec.mr) recResume(); else recBegin();
}

// ===== صوتي / الشيخ =====
const clipAudio = new Audio();
clipAudio.addEventListener("ended", () => { S.nowPlaying = ""; render(true); });
clipAudio.addEventListener("error", () => { if (S.nowPlaying === "sheikh") { S.nowPlaying = ""; S.recNote = "تعذر تشغيل المقطع"; render(true); } });
let actx = null, clipSrc = null;
function stopClip() {
  clipAudio.pause();
  try { clipSrc && clipSrc.stop(); } catch (e) {}
  clipSrc = null; S.nowPlaying = "";
}
// نفك التسجيل ونقسمه على الآيات
async function prepareTake(t) {
  if (!t.blob) return false;
  if (!t.buffer) t.buffer = await actx.decodeAudioData(await t.blob.arrayBuffer());
  if (!t.split) {
    const d = t.buffer.getChannelData(0), fr = Math.round(t.buffer.sampleRate * 0.02);
    const rms = new Float32Array(Math.floor(d.length / fr));
    for (let f = 0; f < rms.length; f++) { let q = 0; for (let k = f * fr; k < (f + 1) * fr; k++) q += d[k] * d[k]; rms[f] = Math.sqrt(q / fr) * 32768; }
    const letters = {};
    for (const w of S.tWords) letters[w.ayah] = (letters[w.ayah] || 0) + w.key.length;
    const res = splitAyahs(rms, 20, t.done, letters, t.buffer.duration * 1000);
    for (const [a, [s0, e0]] of Object.entries(res)) S.clips[a] = { take: t.id, s: s0, e: e0 };
    t.split = true;
  }
  return true;
}
async function playClip(kind) {
  if (S.nowPlaying === kind) { stopClip(); render(true); return; }
  stopClip();
  if (S.tOn && !S.tPaused && S.tMatched < S.tWords.length) pauseTasmee();
  const a = S.playAyah;
  if (kind === "sheikh") {
    clipAudio.src = a === 0 ? ayahUrl(RECITERS[3], 1, 1) : ayahUrl(RECITERS[3], S.surah.number, a);
    S.nowPlaying = kind;
    clipAudio.play().catch(() => { S.nowPlaying = ""; render(true); });
    render(true); return;
  }
  if (!S.clips[a]) return;
  try {
    if (!actx) actx = new (window.AudioContext || window.webkitAudioContext)();
    actx.resume();
    S.nowPlaying = "me"; render(true);
    await recFinish();
    const t = Rec.takes[S.clips[a].take];
    if (!t || !(await prepareTake(t))) throw 0;
    const c = S.clips[a];
    if (S.nowPlaying !== "me") return;
    const src = actx.createBufferSource();
    src.buffer = t.buffer; src.connect(actx.destination);
    src.onended = () => { if (clipSrc === src) { clipSrc = null; S.nowPlaying = ""; render(true); } };
    clipSrc = src;
    src.start(0, (c.s || 0) / 1000, Math.max(0.3, ((c.e || t.buffer.duration * 1000) - (c.s || 0)) / 1000));
  } catch (e) { S.nowPlaying = ""; S.recNote = "تعذر تشغيل تسجيلك"; render(true); }
}
function stepPlayAyah(d) {
  const list = [...S.tAyahsAll];
  let i = list.indexOf(S.playAyah) + d;
  if (i < 0 || i >= list.length) return;
  stopClip(); S.playAyah = list[i]; render(true);
}

// auto = رجع يسمع تلقائيًا بعد ما خلصت الجلسة اللي قبل
function listenTasmee(auto = false) {
  if (!S.tOn || S.tPaused || S.tSpeaking) return;
  S.tAuto = auto === true;
  const r = newRec("tasmee");
  if (!r) return;
  try { r.start(); } catch (e) {}
  recFollow();
}
// زر التسميع: سورة وحدة، أو عدة سور إذا اخترت «عدة سور» (نفس تحديد القراءة)
function startTasmeeAuto() {
  stopPlaying();
  if (!S.multiOn) { S.tQueue = []; S.tTotal = 1; S.tTitle = ""; startTasmee(); return; }
  const order = multiOrder(S.mFrom, S.mTo).map(s => [s, ...multiRangeFor(s, S.mFrom, S.mFromAyah, S.mTo, S.mToAyah)]);
  S.tTotal = order.length; S.tQueue = order.slice(1);
  startTasmeeSegment(...order[0], 1, false);
}
function startTasmeeSegment(s, f, t, idx, keepLog) {
  if (s.number !== S.surah.number) { S.surah = s; S.taj = null; if (S.tajweed) loadTaj(); lastTarget = null; }
  S.from = f; S.to = t;
  S.tTitle = `سورة ${s.name} (${arabicDigits(idx)} من ${arabicDigits(S.tTotal)}) · آية ${arabicDigits(f)} إلى ${arabicDigits(t)}`;
  startTasmee(keepLog);
}
function startTasmee(keepLog) {
  const ayat = AYAT[S.surah.number];
  if (!ayat) return;
  stopPlaying();
  const prevMistakes = keepLog === true ? S.tMistakes : [];
  const words = [];
  if (S.from === 1) BASMALA.split(" ").forEach((w, i) =>
    words.push({ ayah: 0, word: i + 1, display: w, key: quranKey(["بسم", "الله", "الرحمن", "الرحيم"][i]) }));
  for (const a of ayat) if (a.number >= S.from && a.number <= S.to)
    a.words.forEach((w, i) => { const key = a.keys[i] || quranKey(w); if (key) words.push({ ayah: a.number, word: i + 1, display: w, key }); });
  recFinish();
  Rec.takes = {};
  stopClip();
  Object.assign(S, { tOn: true, tWords: words, tMatched: 0, tStart: 0, tErr: null, tWrong: "", tSpoken: "",
    tPaused: false, tSpeaking: false, tRetries: 0, tMistakes: prevMistakes, clips: {}, playAyah: words[0]?.ayah ?? 0, recNote: "" });
  if (!SR) S.tSpoken = "المتصفح ما يدعم التعرّف على الصوت. في الآيفون استخدم سفاري وفعّل الإملاء من الإعدادات";
  render(); scrollTop();
  if (!recSupported()) S.recNote = "المتصفح ما يدعم تسجيل صوتك، التسميع شغّال بدون تسجيل";
  listenTasmee(); // مثل أول نسخة: بدون تسجيل صوت
}
function endTasmee(silent) {
  S.tQueue = [];
  if (S.tOn) recRelease();
  stopClip();
  S.tOn = false; S.tSpeaking = false; S.tPaused = false;
  try { rec && rec.abort(); } catch (e) {}
  wordAudio.pause();
  if (!silent) render();
}
function pauseTasmee() {
  S.tPaused = true; S.tSpeaking = false; wordAudio.pause(); recFinish();
  try { rec && rec.abort(); } catch (e) {}
  render();
}
function continueTasmee() {
  stopClip();
  S.tPaused = false; S.tStart = S.tErr ?? S.tMatched; S.tMatched = S.tStart; S.tSpoken = ""; S.tRetries = 0;
  listenTasmee(); render();
}
function backTasmee() {
  if (!S.tWords.length) return;
  try { rec && rec.abort(); } catch (e) {}
  wordAudio.pause(); S.tSpeaking = false;
  const pos = Math.min(S.tErr ?? S.tMatched, S.tWords.length - 1);
  const ayah = S.tWords[pos].ayah;
  const start = S.tWords.findIndex(w => w.ayah === ayah);
  let target = start;
  if (pos <= start) { const p = S.tWords.findIndex(w => w.ayah === ayah - 1); target = p >= 0 ? p : 0; }
  Object.assign(S, { tMatched: target, tStart: target, tErr: null, tWrong: "", tSpoken: "", tRetries: 0, tPaused: false });
  stopClip(); recFinish();
  listenTasmee(); render();
}
function onTasmeeSpeech(text, final) {
  if (!S.tOn || S.tSpeaking || S.tPaused) return;
  S.tSpoken = text; S.tRetries = 0;
  // بعد الغلط: تعيد من الكلمة اللي قبل أو من أول الآية، ونكمل معك بدون ما تضغط شي
  if (S.tErr !== null) {
    const err = S.tErr;
    const ayahStart = S.tWords.findIndex(w => w.ayah === S.tWords[err].ayah);
    const prevAyah = S.tWords[ayahStart - 1]?.ayah;
    const prevStart = prevAyah === undefined ? ayahStart : S.tWords.findIndex(w => w.ayah === prevAyah);
    const lo = Math.max(0, Math.min(prevStart, err - 12));
    let best = null, bestStart = err;
    for (let s0 = err; s0 >= lo; s0--) {
      const rr = alignRecitation(S.tWords, s0, text, final);
      if (!best || rr.matched > best.matched) { best = rr; bestStart = s0; }
    }
    if (best && best.matched > err) { S.tErr = null; S.tWrong = ""; S.tStart = bestStart; }
    else {
      // لسا ما وصلت للكلمة الصحيحة: نخلي الغلط ظاهر ونرجع نسمع
      if (final) { S.tStart = err; try { rec && rec.abort(); } catch (e) {} }
      render(true); return;
    }
  }
  let r = alignRecitation(S.tWords, S.tStart, text, final);
  // بدأ بالآية الأولى بدون البسملة: نقبلها
  if (r.errorAt === 0 && S.tStart === 0 && S.tWords[0]?.ayah === 0) {
    const skip = S.tWords.findIndex(w => w.ayah !== 0);
    const r2 = alignRecitation(S.tWords, skip, text, final);
    if (r2.errorAt === null || r2.errorAt > skip) { S.tStart = skip; r = r2; }
  }
  // الجهاز رجع يسمع متأخر وما لحق أول كلمة، وأنت كمّلت صح بعدها: ما نحسبها غلط
  if (r.errorAt !== null && r.cutStart && S.tAuto && S.tErr === null) {
    const r2 = alignRecitation(S.tWords, r.errorAt + 1, text, final);
    if (r2.errorAt === null || r2.errorAt > r.errorAt + 1) { S.tStart = r.errorAt + 1; r = r2; }
  }
  if (S.tErr !== null && r.matched > S.tErr) { S.tErr = null; S.tWrong = ""; }
  if (r.matched > S.tMatched) recMark(S.tMatched, r.matched);
  S.tMatched = r.matched;
  if (r.errorAt !== null) {
    S.tErr = r.errorAt; S.tWrong = r.wrong || "";
    // نسجل الغلط مرة وحدة لكل كلمة
    if (S.tMistakes.at(-1)?.index !== r.errorAt) {
      const w = S.tWords[r.errorAt];
      S.tMistakes.push({ index: r.errorAt, ayah: w.ayah, correct: w.display, said: S.tWrong, surah: S.tTotal > 1 ? S.surah.name : "" });
    }
    // غلط: نوضح الصح ونرجع نسمع على طول؛ تعيد من قبلها وتكمل بدون ما تضغط تشغيل
    S.tStart = r.errorAt;
    try { rec && rec.abort(); } catch (e) {}
  }
  else if (r.matched >= S.tWords.length) {
    try { rec.abort(); } catch (e) {}
    // خلصت السورة: ننتقل للسورة الجاية
    if (S.tQueue && S.tQueue.length) {
      const [ns, nf, nt] = S.tQueue[0], idx = S.tTotal - S.tQueue.length + 1;
      S.tQueue = S.tQueue.slice(1);
      setTimeout(() => { if (S.tOn) { startTasmeeSegment(ns, nf, nt, idx, true); scrollTop(); } }, 900);
    }
  }
  recFollow();
  render(true);
}

// ===== التكبير والتجويد =====
function setZoom(z) {
  S.zoom = Math.min(2.4, Math.max(0.6, Math.round(z * 100) / 100));
  try { localStorage.setItem("zoom", S.zoom); } catch (e) {}
  render(true);
}
function setTajweed(on) {
  S.tajweed = on;
  if (on && !S.taj) loadTaj();
  render();
}

// ===== الرسم =====
const page = $("page");
function scrollTop() { page.scrollTop = 0; }

function wordLook(w) {
  const a = w.ayah;
  if (S.tOn) {
    const inT = S.tAyahs.has(a);
    if (!inT) return { color: "transparent" };
    if (w.type === "w") {
      const k = a + ":" + w.pos;
      if (k === S.tErrKey) return { color: "var(--wrong)" };
      return { color: S.tRevealed.has(k) ? "var(--correct)" : "transparent" };
    }
    if (w.type === "e") return { color: S.tDone.has(a) ? "var(--gold)" : "transparent" };
    return { color: "var(--faded)" };
  }
  const inRange = whole() || (a >= S.from && a <= S.to);
  const color = !inRange ? "var(--faded)" : w.type === "e" ? "var(--gold)" : "var(--ink)";
  return { color, hl: a === S.current };
}

function reflow(lines, widthEm) {
  const out = []; const gap = 0.3;
  let row = [], rowW = 0, units = [];
  const flush = j => { if (row.length) out.push({ words: row, justify: j && row.length > 1 }); row = []; rowW = 0; };
  const flushUnits = () => {
    for (const u of units) {
      const uw = u.reduce((a, w) => a + w.adv, 0) + gap * (u.length - 1);
      if (row.length && rowW + gap + uw > widthEm) flush(true);
      row.push(...u); rowW += (rowW ? gap : 0) + uw;
    }
    units = []; flush(false);
  };
  for (const l of lines) {
    if (l.isHeader || l.isBasmala) { flushUnits(); out.push({ words: l.words, header: l.isHeader, basmala: l.isBasmala }); continue; }
    for (const w of l.words) {
      if ((w.type === "e" || w.type === "q") && units.length) units[units.length - 1].push(w);
      else units.push([w]);
    }
  }
  flushUnits();
  return out;
}

function renderMushaf() {
  const all = MUSHAF[S.surah.number] || [];
  let lines = all;
  // التسميع: نعرض الأسطر لين الكلمة الجاية بس
  if (S.tOn && S.tWords.length) {
    const done = S.tErr === null && S.tMatched >= S.tWords.length;
    const at = S.tWords[Math.min(S.tErr ?? S.tMatched, S.tWords.length - 1)];
    const last = S.tWords[S.tWords.length - 1].ayah;
    let end = done ? all.findLastIndex(l => l.words.some(w => w.type === "w" && w.ayah === last))
      : at.ayah === 0 ? all.findIndex(l => l.isBasmala)
      : all.findIndex(l => l.words.some(w => w.type === "w" && w.ayah === at.ayah && w.pos === at.word));
    if (end < 0) end = all.length - 1;
    const bCount = S.tWords.filter(w => w.ayah === 0).length;
    lines = all.filter((l, i) => i <= end && (l.isHeader || (l.isBasmala && bCount > 0 && S.tMatched >= bCount) ||
      l.words.some(w => w.type === "w" && S.tAyahs.has(w.ayah))));
  }
  const width = page.clientWidth - 12;
  const widest = Math.max(12, ...all.filter(l => !l.isHeader && !l.isBasmala).map(l => l.width));
  const fitPx = width / (widest * 1.04);
  const scale = S.zoom * 1.25;
  const reflowOn = scale > 1.01;
  const fontPx = fitPx * Math.max(scale, 1);
  const lineH = fontPx * 1.8;
  const rows = reflowOn ? reflow(lines, width / fontPx * 0.98)
    : lines.map(l => ({ words: l.words, header: l.isHeader, basmala: l.isBasmala, justify: l.words.length >= 6, center: l.words.length < 6 }));

  const seen = new Set();
  let html = "";
  for (const r of rows) {
    const first = r.words[0];
    if (r.header) {
      html += `<div class="frame"><div class="frame-in"><span class="orn">۞</span>
        <span class="frame-name" style="font-size:${fitPx * 1.6}px">${String.fromCodePoint(first.code)}</span>
        <span class="orn">۞</span></div></div>`;
      continue;
    }
    if (r.basmala) {
      const hidden = S.tOn && !(S.tMatched >= S.tWords.filter(w => w.ayah === 0).length);
      const hl = !S.tOn && S.current === 0;
      const color = S.tOn ? (hidden ? "transparent" : "var(--correct)") : "var(--ink)";
      html += `<div class="basmala${hl ? " hl" : ""}" data-ayah="0" style="height:${lineH * 1.1}px;font-size:${fontPx}px;color:${color}">${String.fromCodePoint(first.code)}</div>`;
      continue;
    }
    const cls = r.justify ? "justify" : r.center ? "center" : "start";
    let attr = "";
    for (const w of r.words) if (w.type === "w" && !seen.has(w.ayah)) { seen.add(w.ayah); attr = ` data-ayah="${w.ayah}"`; break; }
    html += `<div class="row ${cls}"${attr} style="height:${lineH}px;${r.justify ? "" : `gap:${fontPx * 0.3}px;`}">`;
    for (const w of r.words) {
      const l = wordLook(w);
      const grow = r.justify ? `flex:${w.adv} 1 0;` : "";
      html += `<span class="w${l.hl ? " hl" : ""}" style="${grow}font-family:q${w.font};font-size:${fontPx}px;color:${l.color}">${String.fromCodePoint(w.code)}</span>`;
    }
    html += "</div>";
  }
  if (S.tOn && S.tMatched === 0 && S.tErr === null) {
    html += `<div class="hint"><span class="hmic">🎤</span>ابدأ القراءة من حفظك${S.from === 1 ? "، من البسملة" : ""}<br>وكل كلمة تقولها صح تنكتب هنا في مكانها</div>`;
  }
  return html;
}

function renderTajweed() {
  const ayat = AYAT[S.surah.number] || [];
  let html = `<div class="frame"><div class="frame-in"><span class="orn">۞</span>
    <span class="frame-name" style="font-family:amiri;font-size:22px">سُورَةُ ${esc(S.surah.name)}</span><span class="orn">۞</span></div></div>`;
  const size = 26 * S.zoom;
  html += `<div class="taj" style="font-size:${size}px"><div data-ayah="0" class="${S.current === 0 ? "hl" : ""}">${BASMALA_TANZIL}</div>`;
  for (const a of ayat) {
    const segs = S.taj?.[a.number - 1];
    const inRange = whole() || (a.number >= S.from && a.number <= S.to);
    let inner = segs ? segs.map(s => s.rule && TAJWEED[s.rule] ? `<span style="color:${TAJWEED[s.rule][1]}">${esc(s.text)}</span>` : esc(s.text)).join("") : esc(a.text);
    html += `<span data-ayah="${a.number}" class="${a.number === S.current ? "hl" : ""}${inRange ? "" : " out"}">${inner}</span><span class="mark"> ﴿${arabicDigits(a.number)}﴾ </span>`;
  }
  return html + "</div>";
}
const BASMALA_TANZIL = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ";

// صف «صوتي» و«الشيخ» لسماع آية من التسميع
function voiceRow() {
  const a = S.playAyah, has = !!S.clips[a];
  const list = [...S.tAyahsAll], i = list.indexOf(a);
  const name = a === 0 ? "البسملة" : "آية " + arabicDigits(a);
  const rec = Rec.mr && Rec.ayah != null && !S.tPaused && !S.tSpeaking;
  return `<div class="voice-row">
      <button class="sq soft" data-a="vPrev" ${i <= 0 ? "disabled" : ""} aria-label="الآية السابقة">‹</button>
      <span class="v-ayah">${name}</span>
      <button class="sq soft" data-a="vNext" ${i < 0 || i >= list.length - 1 ? "disabled" : ""} aria-label="الآية التالية">›</button>
      <button class="btn v-btn ${S.nowPlaying === "me" ? "y" : ""}" data-a="vMe" ${has ? "" : "disabled"}>${S.nowPlaying === "me" ? "■ إيقاف" : "🎙 صوتي"}</button>
    </div>
    <div class="status small">${S.recNote ? esc(S.recNote) : rec ? `<span class="rec-dot"></span> يسجّل صوتك (${Rec.ayah === 0 ? "البسملة" : "آية " + arabicDigits(Rec.ayah)})`
      : has ? "اختر الآية واسمع صوتك" : "بعد ما تقرأ الآية تقدر تسمع صوتك"}</div>`;
}

function renderPanel() {
  const P = $("panel");
  if (S.tOn) {
    const done = S.tErr === null && S.tWords.length && S.tMatched >= S.tWords.length;
    const pct = S.tWords.length ? S.tMatched / S.tWords.length * 100 : 0;
    let msg;
    if (S.tErr !== null) msg = `<div class="err">${S.tSpeaking ? "غلط، اسمع الكلمة الصحيحة…" : "أعد من الكلمة اللي قبلها أو من أول الآية وكمّل… أسمعك"}</div>
      ${S.tWrong ? `<div>قلت: ${esc(S.tWrong)}</div>` : ""}<div class="right">الصحيح: ${esc(S.tWords[S.tErr].display)}</div>`;
    else if (done) msg = S.tMistakes.length
      ? `<div style="color:var(--yellow);font-weight:700">خلّصت المقطع، وعدد أخطائك ${arabicDigits(S.tMistakes.length)}</div>`
      : `<div style="color:var(--hl);font-weight:700">أحسنت! سمّعت المقطع كامل بدون خطأ</div>`;
    else msg = `<div class="status">${S.tPaused ? "موقوف مؤقتًا، اضغط متابعة وكمّل من مكانك" : S.listening ? "أسمعك… اقرأ من حفظك" : "جاري التجهيز…"}</div>`;
    const spoken = S.tSpoken && S.tErr === null && !done ? `<div class="status">${S.tSpoken.startsWith("المتصفح") || S.tSpoken.startsWith("اسمح") || S.tSpoken.startsWith("توقف") ? esc(S.tSpoken) : "سمعت: " + esc(S.tSpoken)}</div>` : "";
    const running = !S.tPaused && (S.listening || S.tSpeaking);
    const mistakes = `<div style="font-weight:800;color:${S.tMistakes.length ? "#FF8A80" : "var(--hl)"}">الأخطاء: ${arabicDigits(S.tMistakes.length)}</div>` +
      S.tMistakes.map((m, i) => `<div class="status">${arabicDigits(i + 1)}. ${m.surah ? esc(m.surah) + " " : ""}${m.ayah === 0 ? "البسملة" : "آية " + arabicDigits(m.ayah)}:
        ${m.said ? `قلت <span style="color:#FF8A80">«${esc(m.said)}»</span> ← ` : ""}الصحيح <span class="right" style="font-size:18px">${esc(m.correct)}</span></div>`).join("");
    P.innerHTML = `<div class="t-title"><button class="btn" data-a="tEnd" style="padding:0 12px">→ رجوع للقائمة</button>
        <b>${S.tTitle || `تسميع من آية ${arabicDigits(S.from)} إلى ${arabicDigits(S.to)}`}</b></div>
      <div class="progress"><div style="width:${pct}%"></div></div>${msg}${spoken}
      <div class="controls">
        ${done ? "" : `<div class="cap"><button class="circle play" data-a="${running ? "tPause" : "tCont"}">${running ? "❚❚" : "▶"}</button><span>${running ? "إيقاف مؤقت" : "تشغيل"}</span></div>`}
        <button class="btn" style="flex:1" data-a="tBack">الآية السابقة</button>
        <button class="btn" style="flex:1" data-a="tRestart">من البداية</button>
      </div>
      ${mistakes}`;
    return;
  }
  const w = whole();
  const status = S.playError ? "تعذر التشغيل، تأكد من الإنترنت"
    : S.multiOn ? `${multiOrder(S.mFrom, S.mTo).length > 1 ? "من " + S.mFrom.name + " إلى " + S.mTo.name : "سورة " + S.mFrom.name}${S.loop ? " · يكرر حتى توقفه" : ""}`
    : w ? (S.loop ? "يكرر السورة كاملة حتى توقفه" : "يقرأ السورة كاملة مرة واحدة")
    : (S.loop ? `يكرر ${arabicDigits(S.from)}–${arabicDigits(S.to)} حتى توقفه` : `يقرأ ${arabicDigits(S.from)}–${arabicDigits(S.to)} مرة واحدة`);
  P.innerHTML = `
    <button class="toggle" data-a="panel">${S.panelOpen ? "▾ تصغير الأزرار" : "▴ إظهار كل الأزرار"}</button>
    ${S.panelOpen ? `
    <div class="reciters">${RECITERS.map((r, i) => `<button data-a="rec" data-i="${i}" class="${i === S.reciter ? "on" : ""}">${r.name}</button>`).join("")}</div>
    <div class="btns">
      <button class="btn ${S.multiOn ? "" : "y"}" data-a="single">سورة وحدة</button>
      <button class="btn ${S.multiOn ? "y" : ""}" data-a="multi">عدة سور</button>
    </div>
    ${S.multiOn ? multiFields() : `
    <div class="fields">
      <label>من آية<input id="fromIn" inputmode="numeric" value="${S.from}" ${w ? "disabled" : ""}></label>
      <label>إلى آية<input id="toIn" inputmode="numeric" value="${S.to}" ${w ? "disabled" : ""}></label>
    </div>
    ${w ? `<div class="status">هذا القارئ يقرأ السورة كاملة، والتحديد تقريبي</div>` : ""}`}
    <div class="btns">
      <button class="btn ${S.loop ? "y" : "outline"}" data-a="loop">${S.loop ? "التكرار شغّال" : "تكرار"}</button>
      ${S.multiOn ? `<button class="btn ${S.announce ? "y" : "outline"}" data-a="announce">${S.announce ? "ينطق اسم السورة" : "بدون اسم السورة"}</button>`
        : `<button class="btn" data-a="add" ${w ? "disabled" : ""}>+ زِد آية</button>`}
    </div>` : ""}
    ${S.lastHeard ? `<div class="status">${esc(S.lastHeard)}</div>` : ""}
    <div class="controls">
      <button class="circle mic${S.listening ? " on" : ""}" data-a="mic" aria-label="أمر صوتي">🎤</button>
      <span class="status" style="flex:1">${status}</span>
      <div class="cap"><button class="circle stop" data-a="stop" aria-label="إيقاف">■</button><span>إيقاف</span></div>
      <div class="cap"><button class="circle play" data-a="play">${S.playing ? "❚❚" : "▶"}</button><span>${S.playing ? "إيقاف مؤقت" : "تشغيل"}</span></div>
    </div>`;
}

function multiFields() {
  const opts = sel => JUZ_AMMA.map(s => `<option value="${s.number}" ${s === sel ? "selected" : ""}>${arabicDigits(s.number)}. ${s.name}</option>`).join("");
  const n = multiOrder(S.mFrom, S.mTo).length;
  return `<div class="fields multi">
      <label>من سورة<select id="mFromIn">${opts(S.mFrom)}</select></label>
      <label>آية<input id="mFromAyahIn" inputmode="numeric" value="${S.mFromAyah}"></label>
      <label>إلى سورة<select id="mToIn">${opts(S.mTo)}</select></label>
      <label>آية<input id="mToAyahIn" inputmode="numeric" value="${S.mToAyah}"></label>
    </div>
    <div class="msum">${S.mFrom === S.mTo ? "سورة " + S.mFrom.name : `من سورة ${S.mFrom.name} إلى سورة ${S.mTo.name}`}</div>
    <div class="btns">
      <button class="btn" data-a="juz">الجزء كامل</button>
      <button class="btn" data-a="flip">عكس الترتيب</button>
    </div>
    <div class="mlist">${multiOrder(S.mFrom, S.mTo).map(ms => {
      const [f, t] = multiRangeFor(ms, S.mFrom, S.mFromAyah, S.mTo, S.mToAyah);
      return `<div class="mrow"><b>سورة ${ms.name}</b><span class="${f === 1 && t === ms.count ? "" : "part"}">من آية ${arabicDigits(f)} إلى ${arabicDigits(t)}</span></div>`;
    }).join("")}</div>
    <div class="status">${arabicDigits(n)} ${n > 10 ? "سورة" : n > 2 ? "سور" : "سورة"} · ${S.mFrom.number > S.mTo.number ? "من الأخير للأول" : "بالترتيب"}</div>`;
}

let lastTarget = null;
function render(keepPanel) {
  if (!MUSHAF) return;
  $("surahTitle").textContent = `سورة ${S.surah.name} ▾`;
  $("surahSub").textContent = `جزء عمّ · ${arabicDigits(S.surah.count)} آية`;
  $("zoomLabel").textContent = `${arabicDigits(Math.round(S.zoom * 100))}٪`;
  $("tajweedBtn").classList.toggle("on", S.tajweed);
  $("tasmeeBtn").classList.toggle("on", S.tOn);
  $("tasmeeBtn").textContent = S.tOn ? "إنهاء التسميع" : "تسميع";

  // حالة التسميع
  const shown = S.tErr !== null ? S.tErr + 1 : S.tMatched;
  S.tRevealed = new Set(S.tWords.slice(0, shown).filter((_, i) => i !== S.tErr).map(w => w.ayah + ":" + w.word));
  S.tErrKey = S.tErr !== null ? S.tWords[S.tErr].ayah + ":" + S.tWords[S.tErr].word : null;
  S.tAyahs = new Set(S.tWords.map(w => w.ayah).filter(a => a > 0));
  S.tAyahsAll = new Set(S.tWords.map(w => w.ayah));
  S.tDone = new Set([...S.tAyahs].filter(a => S.tWords.every((w, i) => w.ayah !== a || i < S.tMatched)));

  const useTaj = S.tajweed && !S.tOn;
  const legend = $("legend");
  legend.hidden = !useTaj;
  if (useTaj) legend.innerHTML = (S.taj ? "" : `<span style="--c:transparent" onclick="loadTaj()">${S.tajError ? "التجويد يحتاج إنترنت، اضغط للمحاولة" : "جاري تحميل ألوان التجويد…"}</span>`) +
    TAJWEED_LEGEND.map(k => `<span style="--c:${TAJWEED[k][1]}">${TAJWEED[k][0]}</span>`).join("");

  // نحافظ على الكتابة في خانات الأرقام لو كان المستخدم يكتب
  const focused = document.activeElement && document.activeElement.id;
  page.innerHTML = useTaj ? renderTajweed() : renderMushaf();
  if (!(keepPanel && ["fromIn", "toIn", "mFromAyahIn", "mToAyahIn", "mFromIn", "mToIn"].includes(focused))) renderPanel();

  // النزول للآية اللي تنقرأ
  const target = S.tOn ? (S.tWords[Math.min(S.tErr ?? S.tMatched, S.tWords.length - 1)]?.ayah ?? 0)
    : S.current >= 0 ? S.current : S.from;
  if (target !== lastTarget) {
    lastTarget = target;
    if (target <= 1 && !S.tOn) page.scrollTo({ top: 0, behavior: "smooth" });
    else {
      const el = page.querySelector(`[data-ayah="${target}"]`);
      if (el) page.scrollTo({ top: Math.max(0, el.offsetTop - 70), behavior: "smooth" });
    }
  }
}

// ===== الأزرار =====
$("panel").addEventListener("click", e => {
  const b = e.target.closest("[data-a]"); if (!b) return;
  switch (b.dataset.a) {
    case "panel": S.panelOpen = !S.panelOpen; break;
    case "rec": changeReciter(+b.dataset.i); return;
    case "loop": S.loop = !S.loop; audio.loop = whole() && S.loop; break;
    case "add": addNextAyah(); return;
    case "mic": onMicClick(); return;
    case "stop": stopPlaying(); break;
    case "play": onPlayPause(); return;
    case "tEnd": endTasmee(); return;
    case "tPause": pauseTasmee(); return;
    case "tCont": continueTasmee(); return;
    case "tBack": backTasmee(); return;
    case "tRestart": S.tTotal > 1 ? startTasmeeAuto() : startTasmee(); return;
    case "vPrev": stepPlayAyah(-1); return;
    case "vNext": stepPlayAyah(1); return;
    case "vMe": playClip("me"); return;
    case "vSheikh": playClip("sheikh"); return;
    case "single": if (S.multiOn) { S.multiOn = false; stopPlaying(); S.from = 1; S.to = S.surah.count; } break;
    case "multi": if (!S.multiOn) { S.multiOn = true; stopPlaying(); } break;
    case "announce": S.announce = !S.announce; break;
    case "juz": S.mFrom = JUZ_AMMA[0]; S.mFromAyah = 1; S.mTo = JUZ_AMMA.at(-1); S.mToAyah = S.mTo.count; break;
    case "flip": { const f = S.mFrom; S.mFrom = S.mTo; S.mTo = f; S.mFromAyah = 1; S.mToAyah = S.mTo.count; break; }
  }
  render();
});
$("panel").addEventListener("input", e => {
  const id = e.target.id; if (id !== "fromIn" && id !== "toIn") return;
  const v = parseInt(e.target.value.replace(/[٠-٩]/g, d => d.charCodeAt(0) - 0x660), 10);
  if (!v) return;
  if (id === "fromIn") { S.from = Math.min(Math.max(v, 1), S.surah.count); if (S.to < S.from) S.to = S.from; }
  else S.to = Math.min(Math.max(v, S.from), S.surah.count);
  lastTarget = null;
  render(true);
});
$("panel").addEventListener("change", e => {
  const id = e.target.id;
  const num = v => parseInt(String(v).replace(/[٠-٩]/g, d => d.charCodeAt(0) - 0x660), 10);
  if (id === "mFromIn") { S.mFrom = JUZ_AMMA.find(s => s.number === +e.target.value); S.mFromAyah = 1; }
  else if (id === "mToIn") { S.mTo = JUZ_AMMA.find(s => s.number === +e.target.value); S.mToAyah = S.mTo.count; }
  else if (id === "mFromAyahIn") S.mFromAyah = Math.min(Math.max(num(e.target.value) || 1, 1), S.mFrom.count);
  else if (id === "mToAyahIn") S.mToAyah = Math.min(Math.max(num(e.target.value) || S.mTo.count, 1), S.mTo.count);
  render();
});
$("zoomIn").onclick = () => setZoom(S.zoom + 0.15);
$("zoomOut").onclick = () => setZoom(S.zoom - 0.15);
$("tajweedBtn").onclick = () => setTajweed(!S.tajweed);
$("tasmeeBtn").onclick = () => S.tOn ? endTasmee() : startTasmeeAuto();
$("shareBtn").onclick = async () => {
  const data = { title: "جزء عم", text: "تطبيق جزء عم للحفظ والتكرار", url: location.href };
  try { if (navigator.share) await navigator.share(data); else { await navigator.clipboard.writeText(location.href); alert("انسخ الرابط: " + location.href); } } catch (e) {}
};
$("surahBtn").onclick = () => {
  $("surahItems").innerHTML = JUZ_AMMA.map(s => `<button data-n="${s.number}" class="${s.number === S.surah.number ? "on" : ""}">${arabicDigits(s.number)}. ${s.name}</button>`).join("");
  $("surahList").hidden = false;
};
$("surahItems").onclick = e => {
  const b = e.target.closest("[data-n]"); if (!b) return;
  $("surahList").hidden = true;
  changeSurah(JUZ_AMMA.find(s => s.number === +b.dataset.n));
};
$("sheetClose").onclick = () => { $("surahList").hidden = true; };
$("surahList").onclick = e => { if (e.target.id === "surahList") $("surahList").hidden = true; };

// تكبير بإصبعين
let pinch = null;
page.addEventListener("touchstart", e => {
  if (e.touches.length === 2) pinch = { d: Math.hypot(e.touches[0].clientX - e.touches[1].clientX, e.touches[0].clientY - e.touches[1].clientY), z: S.zoom };
}, { passive: true });
page.addEventListener("touchmove", e => {
  if (pinch && e.touches.length === 2) {
    const d = Math.hypot(e.touches[0].clientX - e.touches[1].clientX, e.touches[0].clientY - e.touches[1].clientY);
    const z = pinch.z * d / pinch.d;
    if (Math.abs(z - S.zoom) > 0.05) setZoom(z);
  }
}, { passive: true });
page.addEventListener("touchend", () => { pinch = null; });
window.addEventListener("resize", () => render(true));

// تلميح التثبيت على الآيفون
const isIOS = /iphone|ipad|ipod/i.test(navigator.userAgent);
const standalone = window.navigator.standalone || matchMedia("(display-mode: standalone)").matches;
let hintClosed = false; try { hintClosed = localStorage.getItem("hintClosed") === "1"; } catch (e) {}
if (isIOS && !standalone && !hintClosed) $("installHint").hidden = false;
$("installClose").onclick = () => { $("installHint").hidden = true; try { localStorage.setItem("hintClosed", "1"); } catch (e) {} };

if ("serviceWorker" in navigator) navigator.serviceWorker.register("sw.js").catch(() => {});

loadData().then(async () => {
  try { await document.fonts.load("20px q45"); await document.fonts.load("20px q46"); await document.fonts.load("20px qB"); } catch (e) {}
  render();
}).catch(() => { page.innerHTML = `<div class="hint">تعذر تحميل التطبيق، تأكد من الإنترنت وحدّث الصفحة</div>`; });
