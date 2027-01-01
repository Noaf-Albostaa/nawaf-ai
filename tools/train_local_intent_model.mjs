#!/usr/bin/env node
/**
 * Reproducible zero-dependency trainer for noaf.ai's on-device Arabic + English intent classifier.
 *
 * Model: Multinomial Logistic Regression (Softmax) over word + char-ngram TF-IDF features.
 * Data: 100% synthetic examples (MSA, Levantine, Gulf, English) with strict train/test split
 *       by template family to prevent near-duplicate leakage.
 *
 * Run:
 *   node tools/train_local_intent_model.mjs
 * Outputs:
 *   android/app/src/main/assets/local_intent_model.json
 */

import fs from "node:fs";
import path from "node:path";

const OUT_PATH = path.resolve("android/app/src/main/assets/local_intent_model.json");

function normalizeArabic(raw) {
  let s = raw.toLowerCase();
  // Arabic-Indic & Persian digits -> ASCII
  const map = "٠١٢٣٤٥٦٧٨٩";
  const pers = "۰۱۲۳۴۵۶۷۸۹";
  s = s.replace(/[٠-٩]/g, (c) => String(map.indexOf(c)));
  s = s.replace(/[۰-۹]/g, (c) => String(pers.indexOf(c)));
  // Strip tashkeel & tatweel
  s = s.replace(/[\u064B-\u065F\u0670\u0640]/g, "");
  // Unify Arabic letter forms
  s = s.replace(/[أإآٱ]/g, "ا").replace(/ى/g, "ي").replace(/ة/g, "ه").replace(/ؤ/g, "و").replace(/ئ/g, "ي");
  // Strip punctuation
  s = s.replace(/[^\p{L}\p{N}\s]/gu, " ");
  return s.replace(/\s+/g, " ").trim();
}

function extractFeatures(raw) {
  const n = normalizeArabic(raw);
  const feats = new Map();
  if (!n) return feats;
  const words = n.split(" ").filter(Boolean);
  for (const w of words) {
    const key = `w:${w}`;
    feats.set(key, (feats.get(key) || 0) + 1);
    // Word boundary character 3-4 grams (handles Arabic prefixes/suffixes و/ال/ب/ل)
    const pw = `<${w}>`;
    if (pw.length >= 3) {
      for (let len = 3; len <= 4; len++) {
        for (let i = 0; i <= pw.length - len; i++) {
          const cg = `c:${pw.slice(i, i + len)}`;
          feats.set(cg, (feats.get(cg) || 0) + 0.5);
        }
      }
    }
  }
  for (let i = 0; i < words.length - 1; i++) {
    const bg = `b:${words[i]}_${words[i + 1]}`;
    feats.set(bg, (feats.get(bg) || 0) + 1);
  }
  return feats;
}

// Strict split: train examples and held-out test examples use distinct phrasing families.
const TRAIN = [
  // set_timer
  ["set_timer", "مؤقت خمس دقائق"],
  ["set_timer", "حط مؤقت عشر دقايق"],
  ["set_timer", "اضبط مؤقت لمدة 15 دقيقة"],
  ["set_timer", "تايمر 5 دقايق"],
  ["set_timer", "شغل التايمر دقيقتين"],
  ["set_timer", "اريد مؤقت نص ساعة"],
  ["set_timer", "خلي تايمر ساعة كاملة"],
  ["set_timer", "مؤقت 30 ثانية"],
  ["set_timer", "عد تنازلي عشرين دقيقة"],
  ["set_timer", "بدي مؤقت ربع ساعة"],
  ["set_timer", "اضبط تايمر خمس عشرة دقيقة"],
  ["set_timer", "موقت 3 دقائق"],
  ["set_timer", "set a timer for 5 minutes"],
  ["set_timer", "start timer 10 min"],
  ["set_timer", "countdown for 20 seconds"],

  // set_alarm
  ["set_alarm", "افتح المنبه"],
  ["set_alarm", "اضبط منبه الساعة سبعة الصبح"],
  ["set_alarm", "صحيني بكرا الساعة 6"],
  ["set_alarm", "فيقني الساعة ثمانية"],
  ["set_alarm", "حط منبه الفجر"],
  ["set_alarm", "شغل المنبهات"],
  ["set_alarm", "بدي منبه الساعة 9 مساء"],
  ["set_alarm", "اضبط المنبه على السابعة صباحا"],
  ["set_alarm", "ذكرني بمنبه الساعة 4"],
  ["set_alarm", "منبه بعد ساعة"],
  ["set_alarm", "set an alarm for 7 am"],
  ["set_alarm", "wake me up at 6:30"],
  ["set_alarm", "open alarm clock"],

  // open_app
  ["open_app", "افتح واتساب"],
  ["open_app", "شغل الكاميرا"],
  ["open_app", "افتح الالة الحاسبة"],
  ["open_app", "افتح تطبيق الملاحظات"],
  ["open_app", "روح على انستغرام"],
  ["open_app", "شغل تيليجرام"],
  ["open_app", "افتح كروم"],
  ["open_app", "بطل تطبيق البريد"],
  ["open_app", "ادخل على متجر التطبيقات"],
  ["open_app", "افتح ملفاتي"],
  ["open_app", "open whatsapp"],
  ["set_alarm", "open the clock alarms"],
  ["open_app", "launch calculator"],
  ["open_app", "start chrome browser"],

  // open_settings
  ["open_settings", "افتح اعدادات الواي فاي"],
  ["open_settings", "شغل اعدادات البلوتوث"],
  ["open_settings", "افتح وضع الطيران"],
  ["open_settings", "روح على اعدادات الشاشة"],
  ["open_settings", "اعدادات السطوع"],
  ["open_settings", "بدي اعدادات الشبكة"],
  ["open_settings", "افتح الضبط"],
  ["open_settings", "اعدادات الصوت والاهتزاز"],
  ["open_settings", "اعدادات البطارية"],
  ["open_settings", "open wifi settings"],
  ["open_settings", "go to bluetooth settings"],
  ["open_settings", "display brightness settings"],

  // search_maps
  ["search_maps", "ابحث في الخرائط عن مطعم"],
  ["search_maps", "وين اقرب صيدلية"],
  ["search_maps", "دلني على محطة بنزين"],
  ["search_maps", "افتح خرائط جوجل على عمان"],
  ["search_maps", "خريطة المستشفى القريب"],
  ["search_maps", "طريق الجامعة الاردنية"],
  ["search_maps", "كيف اروح على وسط البلد"],
  ["search_maps", "ابحث عن كافيه قريب"],
  ["search_maps", "موقعي على الخريطة"],
  ["search_maps", "find nearest pharmacy on maps"],
  ["search_maps", "directions to airport"],
  ["search_maps", "search google maps for coffee"],

  // search_youtube
  ["search_youtube", "ابحث في يوتيوب عن شرح برمجة"],
  ["search_youtube", "شغل فيديو قران على يوتيوب"],
  ["search_youtube", "دور باليوتيوب على طبخ"],
  ["search_youtube", "افتح يوتيوب وشوف اخبار"],
  ["search_youtube", "فيديو تعليم انجليزي يوتيوب"],
  ["search_youtube", "طلع لي مقطع في يوتيوب"],
  ["search_youtube", "ابحث باليوتيوب عن بودكاست"],
  ["search_youtube", "youtube search python tutorial"],
  ["search_youtube", "find videos on youtube about space"],
  ["search_youtube", "play documentary on youtube"],

  // dial_number
  ["dial_number", "اتصل على الرقم 0791234567"],
  ["dial_number", "دق على 0509876543"],
  ["dial_number", "افتح لوحة الاتصال للرقم 0785551234"],
  ["dial_number", "جهز مكالمة على +962791112223"],
  ["dial_number", "رقم الهاتف 0770001122"],
  ["dial_number", "اتصال بالرقم 0554443322"],
  ["dial_number", "call 0791234567"],
  ["dial_number", "dial number +15551234567"],
  ["dial_number", "open dialer with 0789998877"],

  // calendar_draft
  ["calendar_draft", "سجل موعد في التقويم"],
  ["calendar_draft", "اضف اجتماع بكرا بالتقويم"],
  ["calendar_draft", "مسودة حدث يوم الاحد"],
  ["calendar_draft", "اضف موعد دكتور الاسنان"],
  ["calendar_draft", "حدث جديد على الرزنامة"],
  ["calendar_draft", "اكتب موعد اللقاء في الكالندر"],
  ["calendar_draft", "انشئ حدث في التقويم الاسبوع الجاي"],
  ["calendar_draft", "create calendar event tomorrow"],
  ["calendar_draft", "add meeting draft to calendar"],
  ["calendar_draft", "schedule appointment in calendar"],

  // share_text
  ["share_text", "شارك هذا النص"],
  ["share_text", "ابعت الرسالة لتطبيق ثاني"],
  ["share_text", "افتح قائمة المشاركة"],
  ["share_text", "سوي شير للملاحظة"],
  ["share_text", "مشاركة النص مع صديق"],
  ["share_text", "share this text"],
  ["share_text", "open share sheet with message"],
  ["share_text", "send text to another app"],

  // whatsapp_draft
  ["whatsapp_draft", "اكتب مسودة واتساب لاحمد"],
  ["whatsapp_draft", "جهز رسالة واتس لسارة"],
  ["whatsapp_draft", "افتح واتساب وابعت لخالد"],
  ["whatsapp_draft", "راسل امي على الواتس"],
  ["whatsapp_draft", "مسودة رسالة واتساب مرحبا"],
  ["whatsapp_draft", "دردشة جديدة في واتساب مع عمر"],
  ["whatsapp_draft", "prepare whatsapp message to ali"],
  ["whatsapp_draft", "draft a whatsapp to sara"],
  ["whatsapp_draft", "open whatsapp chat with message"],

  // flashlight
  ["flashlight", "شغل الفلاش"],
  ["flashlight", "طفي الفلاش"],
  ["flashlight", "شغل الكشاف"],
  ["flashlight", "سكر الكشاف"],
  ["flashlight", "افتح ضوء الهاتف"],
  ["flashlight", "اطفئ المصباح"],
  ["flashlight", "turn on flashlight"],
  ["flashlight", "turn off torch"],
  ["flashlight", "switch on the light"],

  // volume
  ["volume", "علي الصوت"],
  ["volume", "وطي الصوت"],
  ["volume", "كبر الصوت"],
  ["volume", "خفف الصوت"],
  ["volume", "ارفع صوت الهاتف"],
  ["volume", "نزل الصوت شوي"],
  ["volume", "كتم الصوت"],
  ["volume", "اسكت الصوت"],
  ["volume", "volume up"],
  ["volume", "volume down"],
  ["volume", "mute media audio"],

  // scam_check
  ["scam_check", "هل هذه الرسالة احتيال"],
  ["scam_check", "افحص هذا الرابط المشبوه"],
  ["scam_check", "رسالة تطلب رمز التحقق"],
  ["scam_check", "تحقق من امان الموقع"],
  ["scam_check", "رابط مختصر وصلني من رقم غريب"],
  ["scam_check", "هل هذا نصب الكتروني"],
  ["scam_check", "check if this link is phishing"],
  ["scam_check", "is this message a scam"],
  ["scam_check", "verify suspicious url"],

  // out_of_scope
  ["out_of_scope", "احكيلي نكتة حلوة"],
  ["out_of_scope", "اكتب لي قصيدة عن البحر"],
  ["out_of_scope", "كم سعر الذهب اليوم"],
  ["out_of_scope", "شو طقس باريس بكرا"],
  ["out_of_scope", "من فاز بكاس العالم"],
  ["out_of_scope", "ترجم هذه الفقرة الطويلة للفرنسية"],
  ["out_of_scope", "اشرح لي نظرية النسبية"],
  ["out_of_scope", "ما هي عاصمة اليابان"],
  ["out_of_scope", "لخص كتاب العادات الذرية"],
  ["out_of_scope", "اعطيني وصفة منسف"],
  ["out_of_scope", "tell me a bedtime story"],
  ["out_of_scope", "what is the weather in tokyo"],
  ["out_of_scope", "who won the match yesterday"],
];

// Held-out evaluation set with distinct phrasings (NO verbatim copies from TRAIN)
const TEST = [
  ["set_timer", "ابدأ مؤقت لخمس عشرة دقيقة"],
  ["set_timer", "محتاج تايمر 45 ثانية للرياضة"],
  ["set_timer", "اضبط عداد زمني لمدة دقيقة ونص"],
  ["set_timer", "timer please for 12 minutes"],

  ["set_alarm", "حطلي تنبيه استيقاظ الساعة 7 ونص"],
  ["set_alarm", "نبهني بكرا الصبح الساعة خمسة"],
  ["set_alarm", "alarm for 8:15 in the morning"],

  ["open_app", "افتح لي تطبيق الكاميرا الان"],
  ["open_app", "شغل الحاسبة لو سمحت"],
  ["open_app", "open the notes app"],

  ["open_settings", "اريد فتح صفحة الواي فاي"],
  ["open_settings", "انتقل الى ضبط البلوتوث"],
  ["open_settings", "take me to display settings"],

  ["search_maps", "شوف لي اقرب مستشفى بالخرائط"],
  ["search_maps", "مسار الوصول لمطار الملكة علياء"],
  ["search_maps", "navigate to downtown"],

  ["search_youtube", "طلع مقاطع يوتيوب عن الذكاء الاصطناعي"],
  ["search_youtube", "دورلي فيديو صيانة هاتف على يوتيوب"],
  ["search_youtube", "search youtube for cooking recipe"],

  ["dial_number", "لو سمحت اطلب الرقم 0795554433"],
  ["dial_number", "اتصل بهاتف 0541112233"],
  ["dial_number", "ring 0778889900"],

  ["calendar_draft", "سويلي موعد جديد في الكالندر بكرا"],
  ["calendar_draft", "جهز مسودة اجتماع يوم الخميس"],
  ["calendar_draft", "put a draft meeting on calendar"],

  ["share_text", "بدي اشارك الكلام هذا مع تطبيق"],
  ["share_text", "افتح خيار الشير للنص"],
  ["share_text", "send this quote via share menu"],

  ["whatsapp_draft", "حضر رسالة على الواتس لرامي"],
  ["whatsapp_draft", "اكتب مسودة محادثة واتساب مع هبة"],
  ["whatsapp_draft", "compose whatsapp text for omar"],

  ["flashlight", "ولع كشاف الجوال"],
  ["flashlight", "اطفي ضوء الفلاش بسرعة"],
  ["flashlight", "switch the torch off"],

  ["volume", "زيد مستوى الصوت شوي"],
  ["volume", "اخفض صوت الموسيقى"],
  ["volume", "lower the volume"],

  ["scam_check", "تفقد لي اذا هذا الرابط امن ولا لا"],
  ["scam_check", "وصلتني رسالة بنك غريبة هل هي خداع"],
  ["scam_check", "scan this sms for phishing"],

  ["out_of_scope", "كم عدد الكواكب في المجموعة الشمسية"],
  ["out_of_scope", "قول لي قصة قصيرة للاطفال"],
  ["out_of_scope", "ما هو افضل فيلم خيال علمي"],
  ["out_of_scope", "give me stock market advice"],
];

// Build vocabulary and IDF from TRAIN only (no test leakage)
const labels = [...new Set(TRAIN.map(([l]) => l))].sort();
const labelIdx = new Map(labels.map((l, i) => [l, i]));

const docFreq = new Map();
const trainFeats = TRAIN.map(([label, text]) => {
  const f = extractFeatures(text);
  for (const k of f.keys()) docFreq.set(k, (docFreq.get(k) || 0) + 1);
  return { label, y: labelIdx.get(label), f };
});

// Keep all features appearing >= 1 time in TRAIN (compact vocab)
const N = TRAIN.length;
const vocab = [...docFreq.keys()].sort();
const vocabIdx = new Map(vocab.map((k, i) => [k, i]));
const idf = vocab.map((k) => Math.log((N + 1) / ((docFreq.get(k) || 0) + 1)) + 1.0);

function toVector(featMap) {
  const pairs = [];
  let normSq = 0;
  for (const [k, tf] of featMap.entries()) {
    const idx = vocabIdx.get(k);
    if (idx === undefined) continue;
    const v = tf * idf[idx];
    pairs.push([idx, v]);
    normSq += v * v;
  }
  const norm = Math.sqrt(normSq) || 1;
  for (const p of pairs) p[1] /= norm;
  return pairs;
}

const trainVecs = trainFeats.map((d) => ({ y: d.y, x: toVector(d.f) }));
const K = labels.length;
const V = vocab.length;

// Initialize weights (K x V) and bias (K)
const W = Array.from({ length: K }, () => new Float64Array(V));
const b = new Float64Array(K);

function predictProbs(vec) {
  const logits = new Float64Array(K);
  let maxLogit = -Infinity;
  for (let c = 0; c < K; c++) {
    let s = b[c];
    const wc = W[c];
    for (const [idx, val] of vec) s += wc[idx] * val;
    logits[c] = s;
    if (s > maxLogit) maxLogit = s;
  }
  const probs = new Float64Array(K);
  let sum = 0;
  for (let c = 0; c < K; c++) {
    const e = Math.exp(logits[c] - maxLogit);
    probs[c] = e;
    sum += e;
  }
  for (let c = 0; c < K; c++) probs[c] /= sum;
  return probs;
}

// Train with L2-regularized SGD (reproducible fixed order per epoch)
const EPOCHS = 180;
const LR = 2.8;
const L2 = 0.0008;

for (let ep = 0; ep < EPOCHS; ep++) {
  const lr = LR * (1 - ep / (EPOCHS * 1.15));
  for (const { y, x } of trainVecs) {
    const p = predictProbs(x);
    for (let c = 0; c < K; c++) {
      const grad = p[c] - (c === y ? 1 : 0);
      b[c] -= lr * grad;
      const wc = W[c];
      for (const [idx, val] of x) {
        wc[idx] -= lr * (grad * val + L2 * wc[idx]);
      }
    }
  }
}

// Evaluate on held-out TEST set
let correct = 0;
const confByClass = new Map();
for (const l of labels) confByClass.set(l, { tp: 0, fp: 0, fn: 0 });
let oosTotal = 0;
let oosRejected = 0;

const details = [];
for (const [trueLabel, text] of TEST) {
  const vec = toVector(extractFeatures(text));
  const probs = predictProbs(vec);
  const ranked = [...probs].map((p, i) => ({ label: labels[i], p })).sort((a, b) => b.p - a.p);
  const top1 = ranked[0];
  const top2 = ranked[1];
  const margin = top1.p - top2.p;
  if (top1.label === trueLabel) {
    correct++;
    confByClass.get(trueLabel).tp++;
  } else {
    confByClass.get(trueLabel).fn++;
    confByClass.get(top1.label).fp++;
  }
  if (trueLabel === "out_of_scope") {
    oosTotal++;
    if (top1.label === "out_of_scope" || top1.p < 0.25) oosRejected++;
  }
  details.push({ text, trueLabel, pred: top1.label, p: Number(top1.p.toFixed(3)), margin: Number(margin.toFixed(3)) });
}

const accuracy = correct / TEST.length;
let f1Sum = 0;
for (const l of labels) {
  const { tp, fp, fn } = confByClass.get(l);
  const f1 = tp === 0 ? 0 : (2 * tp) / (2 * tp + fp + fn);
  f1Sum += f1;
}
const macroF1 = f1Sum / labels.length;

console.log(`Trained K=${K} intents, V=${V} features, N_train=${TRAIN.length}, N_test=${TEST.length}`);
console.log(`Held-out Accuracy: ${(accuracy * 100).toFixed(1)}% (${correct}/${TEST.length})`);
console.log(`Held-out Macro-F1: ${(macroF1 * 100).toFixed(1)}%`);
console.log(`OOS rejection: ${oosRejected}/${oosTotal}`);
const misses = details.filter((d) => d.trueLabel !== d.pred);
if (misses.length) {
  console.log("Misses:");
  for (const m of misses) console.log(`  [${m.trueLabel} -> ${m.pred} p=${m.p} m=${m.margin}] ${m.text}`);
}

// Sparse weight export (keep only |w| >= 0.08 to stay tiny for APK)
const sparseWeights = labels.map((_, c) => {
  const wc = W[c];
  const entries = [];
  for (let i = 0; i < V; i++) {
    if (Math.abs(wc[i]) >= 0.08) entries.push([i, Math.round(wc[i] * 1000) / 1000]);
  }
  return entries;
});

const model = {
  version: "1.0.0",
  type: "tfidf_logreg_softmax",
  languages: ["ar-MSA", "ar-Levantine", "ar-Gulf", "en"],
  license: "Apache-2.0 (synthetic self-trained weights, Manasa Digital)",
  minConfidence: 0.22,
  minMargin: 0.05,
  evaluation: {
    trainSize: TRAIN.length,
    testSize: TEST.length,
    heldOutAccuracy: Math.round(accuracy * 1000) / 1000,
    heldOutMacroF1: Math.round(macroF1 * 1000) / 1000,
    oosRejected: `${oosRejected}/${oosTotal}`,
  },
  labels,
  vocab,
  idf: idf.map((x) => Math.round(x * 1000) / 1000),
  bias: [...b].map((x) => Math.round(x * 1000) / 1000),
  weights: sparseWeights,
};

fs.mkdirSync(path.dirname(OUT_PATH), { recursive: true });
fs.writeFileSync(OUT_PATH, JSON.stringify(model), "utf8");
const kb = (fs.statSync(OUT_PATH).size / 1024).toFixed(1);
console.log(`Exported ${OUT_PATH} (${kb} KB)`);
