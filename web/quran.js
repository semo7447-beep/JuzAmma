// ===== بيانات جزء عم والأدوات المشتركة (نفس منطق تطبيق الأندرويد) =====

const JUZ_AMMA = [
  [78,"النبأ",40],[79,"النازعات",46],[80,"عبس",42],[81,"التكوير",29],[82,"الانفطار",19],[83,"المطففين",36],
  [84,"الانشقاق",25],[85,"البروج",22],[86,"الطارق",17],[87,"الأعلى",19],[88,"الغاشية",26],[89,"الفجر",30],
  [90,"البلد",20],[91,"الشمس",15],[92,"الليل",21],[93,"الضحى",11],[94,"الشرح",8],[95,"التين",8],
  [96,"العلق",19],[97,"القدر",5],[98,"البينة",8],[99,"الزلزلة",8],[100,"العاديات",11],[101,"القارعة",11],
  [102,"التكاثر",8],[103,"العصر",3],[104,"الهمزة",9],[105,"الفيل",5],[106,"قريش",4],[107,"الماعون",7],
  [108,"الكوثر",3],[109,"الكافرون",6],[110,"النصر",3],[111,"المسد",5],[112,"الإخلاص",4],[113,"الفلق",5],
  [114,"الناس",6]
].map(([number, name, count]) => ({ number, name, count }));

const RECITERS = [
  { name: "إسلام صبحي", folder: "", surahServer: "https://cdn.mp3quran.net/audio/islam-sobhi/r1/" },
  { name: "عبد الله بصفر", folder: "Abdullah_Basfar_192kbps" },
  { name: "علي الحذيفي", folder: "Hudhaify_128kbps" },
  { name: "الحصري المعلّم", folder: "Husary_Muallim_128kbps" }
];

const BASMALA = "بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ";
const pad3 = n => String(n).padStart(3, "0");
const ayahUrl = (r, s, a) => `https://everyayah.com/data/${r.folder}/${pad3(s)}${pad3(a)}.mp3`;
const surahUrl = (server, s) => `${server}${pad3(s)}.mp3`;
const wordAudioUrls = (s, a, w) => {
  const f = `${pad3(s)}_${pad3(a)}_${pad3(w)}.mp3`;
  return [`https://audio.qurancdn.com/wbw/${f}`, `https://verses.quran.com/wbw/${f}`];
};
const arabicDigits = n => String(n).replace(/\d/g, d => "٠١٢٣٤٥٦٧٨٩"[d]);

// ===== ألوان التجويد اللي اختارها وسيم =====
const TAJWEED = {
  m: ["مد لازم", "#8B0000"], o: ["مد واجب", "#E74C3C"], p: ["مد جائز", "#E67E22"], n: ["مد طبيعي", "#D4AC0D"],
  q: ["قلقلة", "#3498DB"], i: ["إقلاب", "#1F3A93"], a: ["إدغام بغنة", "#E91E8C"], u: ["إدغام بغير غنة", "#7F8C8D"],
  f: ["إخفاء", "#9B59B6"], g: ["غنة", "#16A085"],
  w: ["إدغام شفوي", "#795548"], c: ["إخفاء شفوي", "#808000"], d: ["إدغام متجانسين", "#34495E"], b: ["إدغام متقاربين", "#A1887F"],
  h: ["حرف لا يُنطق", "#BDC3C7"], s: ["حرف لا يُنطق", "#BDC3C7"], l: ["حرف لا يُنطق", "#BDC3C7"]
};
const TAJWEED_LEGEND = "mopnqiaufgwcdbh".split("");

// ===== توحيد الكتابة =====
function normalizeArabic(s) {
  let out = "";
  for (const c of s) {
    if ("أإآٱ".includes(c)) out += "ا";
    else if (c === "ة") out += "ه";
    else if (c === "ى") out += "ي";
    else if (c >= "٠" && c <= "٩") out += String(c.charCodeAt(0) - 0x660);
    else if ((c >= "ً" && c <= "ٟ") || c === "ٰ" || c === "ـ") { /* تشكيل */ }
    else out += c;
  }
  return out;
}
const quranKey = w => [...normalizeArabic(w).replace(/ؤ/g, "و").replace(/ئ/g, "ي").replace(/ء/g, "")]
  .filter(c => c >= "ا" && c <= "ي").join("");

function distance(a, b) {
  const dp = Array.from({ length: b.length + 1 }, (_, i) => i);
  for (let i = 1; i <= a.length; i++) {
    let prev = dp[0]; dp[0] = i;
    for (let j = 1; j <= b.length; j++) {
      const tmp = dp[j];
      dp[j] = Math.min(dp[j] + 1, dp[j - 1] + 1, prev + (a[i - 1] === b[j - 1] ? 0 : 1));
      prev = tmp;
    }
  }
  return dp[b.length];
}
// فروق كتابة بس (مو نطق)
const SOUND_ALIKE = { "ة": "ه", "ى": "ي" };
// حروف مخارجها قريبة: لو قلت وحدة مكان الثانية فهذا غلط في النطق (مثل أعوز بدل أعوذ)
const LETTER_NAMES = { "ذ": "الذال", "ز": "الزاي", "ظ": "الظاء", "ض": "الضاد", "د": "الدال", "ث": "الثاء", "س": "السين",
  "ص": "الصاد", "ت": "التاء", "ط": "الطاء", "ق": "القاف", "ك": "الكاف", "ح": "الحاء", "ه": "الهاء" };
const CLOSE_LETTERS = new Set(["ذز", "ذد", "ظز", "ظض", "ضد", "ذظ", "ثس", "ثت", "صس", "طت", "قك", "حه"].flatMap(p => [p, p[1] + p[0]]));
function pronunciationSlip(said, correct) {
  if (said.length !== correct.length || said === correct) return null;
  const diffs = [...said].map((c, i) => i).filter(i => said[i] !== correct[i]);
  if (!diffs.length || diffs.length > 2 || !diffs.every(i => CLOSE_LETTERS.has(correct[i] + said[i]))) return null;
  return diffs.map(i => `${LETTER_NAMES[correct[i]]} نطقتها ${LETTER_NAMES[said[i]]}`).join("، ");
}
const soundKey = k => [...k].map(c => SOUND_ALIKE[c] || c).join("");
// هيكل الكلمة: بدون حروف المد في وسطها (الرحمان = الرحمن)
const skeleton = k => k.length <= 2 ? k : k[0] + [...k.slice(1)].filter(c => c !== "ا" && c !== "و" && c !== "ي").join("");
// تشابه أوسع: بس لما يكون فيه دليل من اللي بعدها إنك قرأت صح
function looseSimilar(a, b) {
  if (similar(a, b)) return true;
  if (!a || !b) return false;
  const x = soundKey(a), y = soundKey(b);
  const len = Math.max(x.length, y.length);
  if (len < 4) return false;
  if (distance(skeleton(x), skeleton(y)) <= 1) return true;
  return (x[0] === y[0] || x.at(-1) === y.at(-1)) && distance(x, y) <= Math.floor(len / 3);
}
const FILLERS = new Set(["اه", "ام", "امم", "ااه", "هم", "اا", "ء"]);
function similar(a, b) {
  if (a === b) return true;
  if (!a || !b) return false;
  const x = soundKey(a), y = soundKey(b);
  if (x === y || (x.length >= 4 && skeleton(x) === skeleton(y))) return true;
  const d = distance(x, y), len = Math.max(x.length, y.length);
  // فرق حرف لكل ٣ حروف تقريبًا (بعد ما نساوي الحروف المتشابهة بالصوت)
  return len <= 3 ? d <= 1 : d <= Math.max(1, Math.round(len * 0.3));
}
const closeMatch = (a, b) => a === b || (a && b && distance(a, b) <= 1);

// نقارن اللي قاله المستخدم بالكلمات المتوقعة. ما نتخطى أي كلمة.
function alignRecitation(expected, start, spokenRaw, final) {
  const rawWords = spokenRaw.split(/\s+/);
  const spoken = rawWords.map(quranKey).filter(Boolean);
  const limit = final ? spoken.length : spoken.length - 1;
  let p = start, i = 0;
  while (i < limit && p < expected.length) {
    const w = spoken[i], e0 = expected[p].key, e1 = expected[p + 1]?.key;
    // الكلمة صح بس حرف منها انقال بمخرج ثاني (أعوز بدل أعوذ): غلط نطق
    const slip = pronunciationSlip(soundKey(w), soundKey(e0));
    if (slip) {
      if (!final && i > spoken.length - 3) return { matched: p, errorAt: null, wrong: null };
      return { matched: p, errorAt: p, wrong: `${rawWords.filter(x => quranKey(x))[i] || w} (${slip})` };
    }
    if (similar(w, e0)) { p++; i++; }
    else if (i + 1 < spoken.length && closeMatch(w + spoken[i + 1], e0)) { p++; i += 2; }
    else if (e1 && closeMatch(w, e0 + e1)) { p += 2; i++; }
    // أول الجلسة: الجهاز قص أول حرف أو حرفين من الكلمة
    else if (i === 0 && w.length < e0.length && e0.length - w.length <= 2 && e0.endsWith(w)) { p++; i++; }
    // أول الجلسة: آخر كلمة من اللي قبل انسمعت مرة ثانية
    else if (i === 0 && p > 0 && similar(w, expected[p - 1].key)) i++;
    // صوت جانبي ("اه"، "امم"): نتجاهله
    else if (FILLERS.has(w)) i++;
    // الجهاز سمع الكلمة غلط شوي، لكن اللي بعدها مطابقة: يعني قرأتها صح
    else if (e1 && i + 1 < spoken.length && looseSimilar(w, e0) && similar(spoken[i + 1], e1)) { p++; i++; }
    // آخر كلمة وما بعدها شي نتأكد منه: نقبلها إذا قريبة
    else if (final && i === spoken.length - 1 && looseSimilar(w, e0)) { p++; i++; }
    // صححت نفسك على طول
    else if (i + 1 < limit && similar(spoken[i + 1], e0) && !similar(spoken[i + 1], e1 || "")) i++;
    // النتيجة المؤقتة تتغير كثير: ما نحكم بغلط إلا إذا الجهاز كمّل بعدها كلمتين
    else if (!final && i > spoken.length - 3) return { matched: p, errorAt: null, wrong: null };
    else return { matched: p, errorAt: p, wrong: rawWords.filter(x => quranKey(x))[i] || w,
      cutStart: i === 0 && !!e1 && similar(w, e1) };
  }
  return { matched: p, errorAt: null, wrong: null };
}

// ===== الأرقام المنطوقة =====
const UNITS = { "واحد":1,"وحده":1,"اول":1,"الاولي":1,"اثنين":2,"اثنان":2,"اتنين":2,"ثنتين":2,"الثانيه":2,
  "ثلاثه":3,"ثلاث":3,"تلاته":3,"تلات":3,"الثالثه":3,"اربعه":4,"اربع":4,"الرابعه":4,"خمسه":5,"خمس":5,"الخامسه":5,
  "سته":6,"ست":6,"السادسه":6,"سبعه":7,"سبع":7,"السابعه":7,"ثمانيه":8,"ثمان":8,"ثمنيه":8,"تمنيه":8,"الثامنه":8,
  "تسعه":9,"تسع":9,"التاسعه":9,"عشره":10,"عشر":10,"العاشره":10 };
const TENS = { "عشرين":20,"ثلاثين":30,"تلاتين":30,"اربعين":40 };
const TEENS = { "احدعش":11,"حداش":11,"اثنعش":12,"اطناش":12,"ثلطعش":13,"تلتاش":13,"اربعطعش":14,"اربعتاش":14,
  "خمسطعش":15,"خمستاش":15,"ستطعش":16,"ستاش":16,"سبعطعش":17,"سبعتاش":17,"ثمنطعش":18,"تمنتاش":18,"تسعطعش":19,"تسعتاش":19 };
function wordsToDigits(text) {
  const words = text.split(/\s+/).filter(Boolean), out = [];
  const forms = w => [w, w.replace(/^و/, ""), w.replace(/^ل/, ""), w.replace(/^لل/, "")];
  const look = (m, w) => { for (const f of forms(w)) if (m[f] !== undefined) return m[f]; };
  for (let i = 0; i < words.length;) {
    const w = words[i], next = words[i + 1], u = look(UNITS, w);
    if (look(TEENS, w) !== undefined) { out.push(look(TEENS, w)); i++; }
    else if (look(TENS, w) !== undefined) { out.push(look(TENS, w)); i++; }
    else if (u !== undefined && next && look(TENS, next) !== undefined) { out.push(u + look(TENS, next)); i += 2; }
    else if (u !== undefined && u < 10 && (next === "عشر" || next === "عشره")) { out.push(u + 10); i += 2; }
    else if (u !== undefined) { out.push(u); i++; }
    else { out.push(w); i++; }
  }
  return out.join(" ");
}

// ===== الأوامر الصوتية: جملة وحدة ممكن فيها أكثر من أمر =====
const OFF = ["وقف", "بطل", "الغ", "شيل", "طف", "سكر", "بلاش", "بدون", "اقفل"];
function parseVoiceCommand(raw, current) {
  const n = normalizeArabic(raw).replace(/صوره/g, "سوره").replace(/صورت/g, "سورت");
  const t = wordsToDigits(n);
  const words = n.split(/\s+/).filter(Boolean);
  const has = (...w) => w.some(x => n.includes(x));
  const word = (...w) => words.some(ww => w.some(x => [x, "و" + x, "ب" + x, "ل" + x, "ال" + x].includes(ww)));
  const c = {};

  let best = null;
  for (const s of JUZ_AMMA) {
    const key = normalizeArabic(s.name).replace(/^ال/, "");
    if (words.some(w => w === key || (w.endsWith(key) && w.length <= key.length + 3)))
      if (!best || s.name.length > best.name.length) best = s;
  }
  if (best) c.surah = best;
  const count = (best || current).count;

  // ===== عدة سور: أول سورة في الجملة = البداية، والثانية = النهاية =====
  const tWords = t.split(/\s+/).filter(Boolean);
  const surahAt = w => {
    let b = null;
    for (const s of JUZ_AMMA) {
      const key = normalizeArabic(s.name).replace(/^ال/, "");
      if ((w === key || (w.endsWith(key) && w.length <= key.length + 3)) && (!b || s.name.length > b.name.length)) b = s;
    }
    return b;
  };
  const found = [];
  tWords.forEach((w, i) => { const s = surahAt(w); if (s && !found.some(f => f.s === s)) found.push({ i, s }); });
  if ((has("الجزء", "جزء عم", "جزء عمه") || words.includes("جزء")) && has("كامل", "كله", "كلها")) {
    const reverse = has("الناس الي", "من الناس", "عكس", "بالعكس", "من الاخر");
    c.multiFrom = reverse ? JUZ_AMMA.at(-1) : JUZ_AMMA[0];
    c.multiTo = reverse ? JUZ_AMMA[0] : JUZ_AMMA.at(-1);
    c.multiFromAyah = 1; c.multiToAyah = c.multiTo.count;
  } else if (found.length >= 2) {
    const [a, b] = found;
    const nums = (x, y) => tWords.slice(x, y).filter(w => /^\d+$/.test(w)).map(Number);
    c.multiFrom = a.s; c.multiTo = b.s;
    const fa = nums(a.i + 1, b.i)[0], ta = nums(b.i + 1)[0];
    c.multiFromAyah = fa ? Math.min(Math.max(fa, 1), a.s.count) : 1;
    c.multiToAyah = ta ? Math.min(Math.max(ta, 1), b.s.count) : b.s.count;
  }
  if (c.multiFrom) delete c.surah;

  if (has("بصفر", "بصفار", "باصفر")) c.reciter = 1;
  else if (has("حذيفي", "حذافي", "حذيفه", "حذيف")) c.reciter = 2;
  else if (has("صبحي", "اسلام")) c.reciter = 0;
  else if (has("حصري", "المعلم", "معلم")) c.reciter = 3;
  else if (has("قارئ", "قاري", "الشيخ", "شيخ ثاني") && has("غير", "ثاني", "بعده", "التالي", "بدل")) c.nextReciter = true;

  const half = Math.floor((count + 1) / 2);
  const second = has("الثاني", "التاني", "الثانيه", "الاخير", "الاخر", "الباقي");
  let from = null, to = null;
  if (word("نص", "نصف", "نصها", "نصفها", "النص", "النصف")) { if (second) { from = half + 1; to = count; } else { from = 1; to = half; } }
  else if (word("ربع", "ربعها", "الربع")) { from = 1; to = Math.floor((count + 3) / 4); }
  else if (word("ثلث", "ثلثها", "الثلث")) { from = 1; to = Math.floor((count + 2) / 3); }
  else if (has("كامل", "كلها", "كله", "اولها لاخرها", "اولها الي اخرها", "من البدايه")) { from = 1; to = count; }
  let m = t.match(/من\s*(?:الايه|ايه|الايات|ايات)?\s*(?:رقم)?\s*(\d+)/); if (m) from = +m[1];
  m = t.match(/(?:الي|لين|لحد|لغايه|حتي|لعند)\s*(?:الايه|ايه)?\s*(?:رقم)?\s*(\d+)/); if (m) to = +m[1];
  if (from === null && to === null && has("ايه", "ايات", "ايتين")) {
    const nums = (t.match(/\d+/g) || []).map(Number);
    if (nums.length) { from = Math.min(...nums); to = Math.max(...nums); }
  }
  if (!c.multiFrom && (from !== null || to !== null)) {
    const f = Math.min(Math.max(from ?? 1, 1), count);
    c.from = f; c.to = Math.min(Math.max(to ?? f, f), count);
  }

  if (has("تجويد")) c.tajweed = !has(...OFF);
  if (has("تسميع", "اختبرني", "سمع لي", "اختبار")) c.tasmee = true;
  const loopWord = has("كرر", "تكرار", "كررها", "عيد", "اعد", "عاود", "ردد");
  if (loopWord) c.loop = !has(...OFF);
  if (has("كبر", "وضح")) c.zoom = 1; else if (has("صغر")) c.zoom = -1;
  if (!c.nextReciter && (has("زد", "زيد", "زود", "زيدني", "زودني", "اضف", "ضيف", "التاليه", "الجايه") ||
    (has("اللي بعدها", "الي بعدها") && has("ايه")))) c.addAyah = true;
  if (c.loop === undefined && c.tajweed === undefined &&
    (has("وقف", "ايقاف", "اسكت", "خلاص", "استني", "اصبر", "ستوب", "توقف") || word("بس", "قف"))) c.pause = true;
  if (!c.pause && c.tajweed === undefined && !c.tasmee &&
    has("اقرا", "قراه", "شغل", "ابدا", "كمل", "واصل", "يلا", "تابع", "سمعني", "اسمع", "تلاوه")) c.play = true;
  return c;
}

// ترتيب السور: من الأكبر للأصغر لو البداية بعد النهاية
function multiOrder(from, to) {
  return from.number >= to.number
    ? JUZ_AMMA.filter(s => s.number <= from.number && s.number >= to.number).sort((a, b) => b.number - a.number)
    : JUZ_AMMA.filter(s => s.number >= from.number && s.number <= to.number);
}
// أول سورة تبدأ من آيتها، وآخر سورة تنتهي عند آيتها، والباقي كامل
function multiRangeFor(s, from, fromAyah, to, toAyah) {
  const f = s === from ? Math.min(Math.max(fromAyah || 1, 1), s.count) : 1;
  const t = s === to ? Math.min(Math.max(toAyah || s.count, f), s.count) : s.count;
  return [f, t];
}

function describeCommand(c) {
  const p = [];
  if (c.multiFrom) p.push(`من ${c.multiFrom.name} ${arabicDigits(c.multiFromAyah)} إلى ${c.multiTo.name} ${arabicDigits(c.multiToAyah)}`);
  if (c.surah) p.push("سورة " + c.surah.name);
  if (c.from != null) p.push(c.from === c.to ? "آية " + arabicDigits(c.from) : `من ${arabicDigits(c.from)} إلى ${arabicDigits(c.to)}`);
  if (c.reciter != null) p.push(RECITERS[c.reciter].name);
  if (c.nextReciter) p.push("القارئ التالي");
  if (c.loop != null) p.push(c.loop ? "تكرار" : "بدون تكرار");
  if (c.tajweed != null) p.push(c.tajweed ? "تجويد" : "بدون تجويد");
  if (c.tasmee) p.push("تسميع");
  if (c.zoom > 0) p.push("تكبير"); if (c.zoom < 0) p.push("تصغير");
  if (c.addAyah) p.push("زيادة آية");
  if (c.pause) p.push("إيقاف");
  if (c.play) p.push("تشغيل");
  return p.join(" · ");
}

// ===== التجويد =====
function parseTajweed(text) {
  const out = []; let last = 0;
  for (const m of text.matchAll(/\[([a-z])(?::\d+)?\[([^\]]*)\]/g)) {
    if (m.index > last) out.push({ text: text.slice(last, m.index), rule: null });
    out.push({ text: m[2], rule: m[1] });
    last = m.index + m[0].length;
  }
  if (last < text.length) out.push({ text: text.slice(last), rule: null });
  return keepMarksWithLetters(out);
}
const isMark = c => /\p{Mn}/u.test(c);
// الحركة لازم تبقى مع حرفها في نفس اللون
function keepMarksWithLetters(segs) {
  const out = segs.slice();
  for (let i = 1; i < out.length; i++) {
    const cur = out[i];
    if (cur.text && isMark(cur.text[0])) {
      const prev = out[i - 1];
      let k = prev.text.length;
      while (k > 0 && isMark(prev.text[k - 1])) k--;
      if (k > 0) k--;
      out[i] = { text: prev.text.slice(k) + cur.text, rule: cur.rule || prev.rule };
      if (k === 0) { out.splice(i - 1, 1); i--; } else out[i - 1] = { text: prev.text.slice(0, k), rule: prev.rule };
    }
  }
  return out;
}
function basmalaCut(plain) {
  const words = plain.trim().split(/\s+/);
  if (words.length <= 4 || quranKey(words[0]) !== "بسم") return 0;
  let spaces = 0;
  for (let i = 0; i < plain.length; i++) if (plain[i] === " " && ++spaces === 4) return i + 1;
  return 0;
}
async function loadTajweed(surah) {
  const r = await fetch(`https://api.alquran.cloud/v1/surah/${surah}/quran-tajweed`);
  const j = await r.json();
  return j.data.ayahs.map((a, i) => {
    let segs = parseTajweed(a.text);
    if (i === 0) {
      let cut = basmalaCut(segs.map(s => s.text).join(""));
      const out = [];
      for (const s of segs) {
        if (cut <= 0) out.push(s);
        else if (s.text.length <= cut) cut -= s.text.length;
        else { out.push({ text: s.text.slice(cut), rule: s.rule }); cut = 0; }
      }
      segs = out;
    }
    return segs;
  });
}

// ===== تحميل البيانات =====
let MUSHAF = null, AYAT = null;
async function loadData() {
  const [pages, juz] = await Promise.all([
    fetch("data/mushaf30.json").then(r => r.json()),
    fetch("data/juz30.json").then(r => r.json())
  ]);
  MUSHAF = {};
  let current = 0;
  for (const pg of pages) for (const arr of pg.l) {
    const words = arr.map(w => ({ code: w[0], font: w[1], type: w[2], key: w[3] || "", pos: w[4] || 0, adv: w[5] || 0.6,
      ayah: (w[3] || "").includes(":") ? +w[3].split(":")[1] : 0 }));
    if (!words.length) continue;
    const f = words[0];
    if (f.type === "s" || f.type === "b") current = +f.key || current;
    else { const k = words.find(w => w.key.includes(":")); if (k) current = +k.key.split(":")[0]; }
    (MUSHAF[current] ||= []).push({ words, isHeader: f.type === "s", isBasmala: f.type === "b",
      width: words.reduce((a, w) => a + w.adv, 0) });
  }
  AYAT = {};
  const letter = /[ء-يٱ]/;
  for (const o of juz) {
    const text = o.t.replace(/[ \s]*[٠-٩]+\s*$/, "").trim();
    const words = text.split(/[ \t\n]+/).filter(w => letter.test(w));
    const plain = o.e.split(/\s+/).filter(Boolean);
    const keys = plain.length === words.length ? plain.map(quranKey) : words.map(quranKey);
    (AYAT[o.s] ||= []).push({ number: o.a, text, words, keys });
  }
}

// تقسيم تسجيل التسميع على الآيات عند الوقفات (نفس طريقة الأندرويد)
function splitAyahs(rms, frameMs, done, letters, totalMs) {
  const out = {};
  if (!done.length || !rms.length) return out;
  const sorted = Array.from(rms).sort((a, b) => a - b);
  const pick = q => sorted[Math.min(sorted.length - 1, Math.floor(sorted.length * q))];
  const noise = pick(0.15), loud = pick(0.9);
  const thr = Math.max(noise * 1.6, noise + (loud - noise) * 0.18);
  const ms = f => f * frameMs;
  const silences = [];
  let run = -1;
  for (let f = 0; f <= rms.length; f++) {
    const quiet = f < rms.length && rms[f] < thr;
    if (quiet && run < 0) run = f;
    if (!quiet && run >= 0) { if ((f - run) * frameMs >= 160) silences.push([ms(run), ms(f)]); run = -1; }
  }
  let firstLoud = rms.findIndex(v => v >= thr); if (firstLoud < 0) firstLoud = 0;
  const lastLoudBefore = t => { let f = Math.min(rms.length - 1, Math.floor(t / frameMs)); while (f > 0 && rms[f] < thr) f--; return ms(f + 1); };
  const groups = [];
  for (const d of done) {
    const g = groups.at(-1);
    if (g && d[1] - g.at(-1)[1] < 700) g.push(d); else groups.push([d]);
  }
  let prevCut = Math.max(0, ms(firstLoud) - 250);
  groups.forEach((g, gi) => {
    const isLast = gi === groups.length - 1, d = g.at(-1)[1];
    const needed = isLast ? g.length - 1 : g.length;
    const winStart = prevCut + 400, winEnd = Math.min(totalMs, d + 300);
    let cuts = silences.filter(([a, b]) => (a + b) / 2 >= winStart && (a + b) / 2 <= winEnd)
      .sort((x, y) => (y[1] - y[0]) - (x[1] - x[0])).slice(0, needed).map(([a, b]) => (a + b) / 2).sort((a, b) => a - b);
    const end = isLast ? Math.max(prevCut + 500, Math.min(totalMs, lastLoudBefore(Math.min(totalMs, d + 1200)) + 300)) : 0;
    if (cuts.length < needed) {
      cuts = [];
      const spanEnd = isLast ? end : Math.max(prevCut + 500, d);
      const w = g.map(x => Math.max(1, letters[x[0]] || 10)), total = w.reduce((a, b) => a + b, 0);
      let acc = 0;
      for (let k = 0; k < g.length - 1; k++) { acc += w[k]; cuts.push(prevCut + (spanEnd - prevCut) * acc / total); }
      if (!isLast) cuts.push(spanEnd);
    }
    g.forEach(([ayah], k) => {
      const e = k < cuts.length ? cuts[k] : end;
      out[ayah] = [Math.max(0, prevCut - 100), Math.min(totalMs, e + 100)];
      prevCut = e;
    });
  });
  return out;
}

// أسماء السور بالتشكيل، عشان النطق يقولها صح (مثل الهُمَزَة بضم الهاء)
const SURAH_VOWELLED = {78: "النَّبَأ", 79: "النَّازِعَات", 80: "عَبَسَ", 81: "التَّكْوِير", 82: "الانْفِطَار", 83: "المُطَفِّفِين", 84: "الانْشِقَاق", 85: "البُرُوج", 86: "الطَّارِق", 87: "الأَعْلَى", 88: "الغَاشِيَة", 89: "الفَجْر", 90: "البَلَد", 91: "الشَّمْس", 92: "اللَّيْل", 93: "الضُّحَى", 94: "الشَّرْح", 95: "التِّين", 96: "العَلَق", 97: "القَدْر", 98: "البَيِّنَة", 99: "الزَّلْزَلَة", 100: "العَادِيَات", 101: "القَارِعَة", 102: "التَّكَاثُر", 103: "العَصْر", 104: "الهُمَزَة", 105: "الفِيل", 106: "قُرَيْش", 107: "المَاعُون", 108: "الكَوْثَر", 109: "الكَافِرُون", 110: "النَّصْر", 111: "المَسَد", 112: "الإِخْلَاص", 113: "الفَلَق", 114: "النَّاس"};
const announceText = s => "سُورَةُ " + (SURAH_VOWELLED[s.number] || s.name);
