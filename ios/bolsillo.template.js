// Bolsillo para iPhone (Scriptable)
// Este script se llama "Bolsillo". Como widget muestra la quincena; al tocarlo abre la app para registrar.
// Los datos se guardan en iCloud Drive › Scriptable › bolsillo-datos.json (quedan en tu iCloud, no salen a ningún servidor).
// Se actualiza solo desde GitHub: solo descarga el código de la app, nunca envía tus datos.

const VERSION = __VERSION__;
const RAW = "https://raw.githubusercontent.com/identikadesigns-commits/bolsillo/main/";
const HTML = __HTML__;

/* El mismo lector de avisos de bancos que usa la app (bloque DETECT de app.html, copiado por build_ios.py). */
__DETECT__

const INK = "#111318", LIME = "#C8F03C", GREY = "#A3A9B5", DIM = "#6C7280";
const MES = ["ene","feb","mar","abr","may","jun","jul","ago","sep","oct","nov","dic"];
const CAT = {comida:"Comida",mercado:"Mercado",transporte:"Transporte",hogar:"Hogar",servicios:"Servicios",salud:"Salud",ocio:"Ocio",compras:"Compras",otros:"Otros"};
const REM_ID = "bolsillo-recordatorio";

/* ---------- datos ---------- */
let fm;
try { fm = FileManager.iCloud(); fm.documentsDirectory(); } catch (e) { fm = FileManager.local(); }
const DIR = fm.documentsDirectory();
const DATA = fm.joinPath(DIR, "bolsillo-datos.json");
const REM = fm.joinPath(DIR, "bolsillo-aviso.json");
const PEND = fm.joinPath(DIR, "bolsillo-pendientes.json"); // avisos de bancos por confirmar (llegan desde Atajos)

async function readJSON(path, fallback) {
  try {
    if (!fm.fileExists(path)) return fallback;
    if (fm.isFileStoredIniCloud && fm.isFileStoredIniCloud(path) && !fm.isFileDownloaded(path)) await fm.downloadFileFromiCloud(path);
    return JSON.parse(fm.readString(path)) || fallback;
  } catch (e) { return fallback; }
}
function writeText(path, text) {
  // copia de seguridad diaria, por si algo sale mal
  if (path === DATA && fm.fileExists(path)) {
    const bak = fm.joinPath(DIR, "bolsillo-datos-respaldo.json");
    try { if (!fm.fileExists(bak) || Date.now() - fm.modificationDate(bak).getTime() > 86400000) fm.writeString(bak, fm.readString(path)); } catch (e) {}
  }
  fm.writeString(path, text);
}

const pad = n => String(n).padStart(2, "0");
const iso = d => d.getFullYear() + "-" + pad(d.getMonth() + 1) + "-" + pad(d.getDate());
const money = n => (n < 0 ? "− $ " : "$ ") + String(Math.round(Math.abs(n))).replace(/\B(?=(\d{3})+(?!\d))/g, ".");

function summary(D) {
  const now = new Date(), day = now.getDate();
  const last = new Date(now.getFullYear(), now.getMonth() + 1, 0).getDate();
  const qs = day <= 15 ? 1 : 16, qe = day <= 15 ? 15 : last;
  const month = iso(now).slice(0, 7);
  const s = { label: `Quincena · ${qs}–${qe} ${MES[now.getMonth()]}`, q: 0, mes: 0, inc: 0, per: new Array(qe - qs + 1).fill(0),
    today: day - qs, cats: [], hasBanks: !!(D.banks && D.banks.length) };
  const byC = {};
  for (const x of D.tx || []) {
    if (!x.d || x.d.slice(0, 7) !== month) continue;
    if (x.t === "i") { s.inc += x.a; continue; }
    s.mes += x.a;
    byC[x.c] = (byC[x.c] || 0) + x.a;
    const dd = +x.d.slice(8);
    if (dd >= qs && dd <= qe) { s.q += x.a; s.per[dd - qs] += x.a; }
  }
  s.cats = Object.entries(byC).sort((a, b) => b[1] - a[1]).map(([c, a]) => [CAT[c] || "Otros", a]);
  return s;
}

/* ---------- aviso diario: solo si ese día no registraste nada ---------- */
async function scheduleReminder(D, rem) {
  try {
    Notification.removePending([REM_ID]);
    if (!rem.on) return;
    const now = new Date(), today = iso(now);
    const any = (D.tx || []).some(x => x.d === today);
    const at = new Date(now.getFullYear(), now.getMonth(), now.getDate(), rem.h, rem.m, 0);
    if (any || at <= now) at.setDate(at.getDate() + 1);
    const n = new Notification();
    n.identifier = REM_ID;
    n.title = "¿Gastaste algo hoy?";
    n.body = "Anótalo ahora, son 5 segundos. Así la quincena te cuadra.";
    n.openURL = runURL("gasto");
    n.setTriggerDate(at);
    await n.schedule();
  } catch (e) { console.log("Aviso: " + e); }
}

function runURL(mode) {
  return "scriptable:///run/" + encodeURIComponent(Script.name()) + (mode ? "?mode=" + mode : "");
}

/* ---------- avisos del banco que llegan desde Atajos (SMS o correo) ----------
   Automatización: Mensaje/Correo que contiene «<banco>» → Scriptable · Run Script «Bolsillo» con Parameter = el mensaje.
   Solo se guarda si parece un movimiento; nada se anota sin que la persona lo confirme en la app. */
async function addPending(raw) {
  const text = String(raw || "").replace(/\s+/g, " ").trim().slice(0, 600);
  const m = DETECT.parse(text);
  if (!m) return "Bolsillo: no parece un movimiento, no guardé nada.";
  const now = Date.now();
  let list = (await readJSON(PEND, [])).filter(p => now - p.ts < 14 * 86400000);
  if (list.some(p => p.text === text && now - p.ts < 10 * 60000)) return "Bolsillo: ese aviso ya estaba.";
  list.push({ id: now.toString(36) + Math.random().toString(36).slice(2, 5), pkg: "atajos", app: "Mensaje", title: "", text, ts: now, a: m.a });
  if (list.length > 40) list = list.slice(-40);
  fm.writeString(PEND, JSON.stringify(list));
  const label = (m.t === "i" ? "+ " : "− ") + money(m.a);
  try {
    const n = new Notification();
    n.title = "Bolsillo · " + label + " por confirmar";
    n.body = (m.who ? m.who + " · " : "") + "Toca para elegir la categoría y guardarlo.";
    n.openURL = runURL("pend");
    await n.schedule();
  } catch (e) {}
  return "Bolsillo: " + label + " por confirmar";
}

function shortcutText() {
  const p = args.shortcutParameter;
  if (p !== undefined && p !== null && p !== "") return typeof p === "string" ? p : JSON.stringify(p);
  if (args.plainTexts && args.plainTexts.length) return args.plainTexts.join(" ");
  return null;
}

/* ---------- widget ---------- */
function bars(s, w, h) {
  const dc = new DrawContext();
  dc.size = new Size(w, h); dc.opaque = false; dc.respectScreenScale = true;
  const n = Math.max(1, s.per.length), gap = n > 14 ? 2 : 3, bw = (w - gap * (n - 1)) / n;
  const max = Math.max(1, ...s.per);
  for (let i = 0; i < n; i++) {
    const v = s.per[i] || 0, fut = i > s.today;
    const bh = fut || !v ? 3 : Math.max(4, h * v / max);
    dc.setFillColor(new Color(i === s.today ? LIME : fut ? "#2A2E37" : v ? "#E9EBEF" : "#3A3F4A"));
    const p = new Path();
    p.addRoundedRect(new Rect(i * (bw + gap), h - bh, bw, bh), Math.min(2, bw / 2), Math.min(2, bw / 2));
    dc.addPath(p); dc.fillPath();
  }
  return dc.getImage();
}

function text(stack, str, size, color, weight) {
  const t = stack.addText(str);
  t.font = weight === "bold" ? Font.boldSystemFont(size) : weight === "medium" ? Font.mediumSystemFont(size) : Font.systemFont(size);
  t.textColor = new Color(color);
  t.lineLimit = 1;
  t.minimumScaleFactor = 0.6;
  return t;
}

function button(row, label, bg, fg, url) {
  const b = row.addStack();
  b.size = new Size(0, 36);
  b.cornerRadius = 12;
  b.backgroundColor = new Color(bg);
  b.centerAlignContent();
  b.addSpacer();
  text(b, label, 14, fg, "bold");
  b.addSpacer();
  b.url = url;
}

/* "Te queda": ingresos del mes menos gastos del mes (lo mismo que muestra la app). */
function leftLine(stack, s, size) {
  if (!s.hasBanks || (!s.mes && !s.inc)) return false;
  const left = s.inc - s.mes;
  const r = stack.addStack(); r.layoutHorizontally(); r.bottomAlignContent();
  text(r, left < 0 ? "Te pasaste " : "Te queda ", size, GREY);
  text(r, money(Math.abs(left)), size, left < 0 ? "#FF9B8A" : "#C8F03C", "bold");
  return true;
}

function buildWidget(D, family, np) {
  const s = summary(D);
  const w = new ListWidget();
  w.backgroundColor = new Color(INK);
  w.setPadding(14, 16, 14, 16);
  w.refreshAfterDate = new Date(Date.now() + 15 * 60000);
  w.url = runURL(np ? "pend" : family === "small" ? "gasto" : "");

  if (family === "small") {
    text(w, s.label.replace("Quincena · ", ""), 12, GREY);
    w.addSpacer(2);
    const a = text(w, money(s.q), 24, "#FFFFFF", "bold");
    a.minimumScaleFactor = 0.5;
    w.addSpacer();
    const img = w.addImage(bars(s, 130, 34)); img.imageSize = new Size(130, 34);
    w.addSpacer(6);
    if (np && s.hasBanks) text(w, "● " + np + " por confirmar", 11, LIME, "medium");
    else if (!leftLine(w, s, 11)) text(w, s.hasBanks ? "Nada este mes todavía" : "Toca para empezar", 11, GREY);
    else { w.addSpacer(1); text(w, "Mes " + money(s.mes), 11, GREY); }
    return w;
  }

  const top = w.addStack(); top.layoutHorizontally(); top.topAlignContent();
  const left = top.addStack(); left.layoutVertically();
  text(left, s.label, 12, GREY);
  left.addSpacer(2);
  text(left, money(s.q), 28, "#FFFFFF", "bold");
  left.addSpacer(4);
  if (leftLine(left, s, 13)) left.addSpacer(2);
  let info;
  if (!s.hasBanks) info = "Toca para empezar";
  else if (!s.mes && !s.inc) info = "Nada este mes todavía";
  else if (family === "large") info = "Mes " + money(s.mes) + (s.inc ? "  ·  Ingresos " + money(s.inc) : "");
  else info = "Mes " + money(s.mes) + (s.cats.length ? "  ·  Más en " + s.cats[0][0] : "");
  if (np && s.hasBanks) text(left, "● " + np + (np === 1 ? " movimiento por confirmar" : " movimientos por confirmar"), 12, LIME, "medium");
  else text(left, info, 12, GREY);
  top.addSpacer();
  const img = top.addImage(bars(s, 96, 52)); img.imageSize = new Size(96, 52);

  if (family === "large") {
    w.addSpacer(12);
    text(w, "En qué se te fue este mes", 12, DIM, "medium");
    w.addSpacer(6);
    const rows = s.cats.slice(0, 4);
    if (!rows.length) text(w, "Aún no hay gastos este mes", 14, GREY);
    for (const [name, amt] of rows) {
      const r = w.addStack(); r.layoutHorizontally(); r.centerAlignContent();
      text(r, name, 15, "#FFFFFF", "medium");
      r.addSpacer();
      text(r, money(amt) + "  " + Math.round(amt / s.mes * 100) + "%", 15, GREY);
      w.addSpacer(6);
    }
  }

  w.addSpacer();
  const row = w.addStack(); row.layoutHorizontally(); row.spacing = 8;
  button(row, "−  Gasto", "#FFFFFF", INK, runURL("gasto"));
  button(row, "+  Ingreso", LIME, "#1A2200", runURL("ingreso"));
  return w;
}

/* ---------- la app (la misma interfaz que en Android) ---------- */
const sleep = ms => new Promise(r => Timer.schedule(ms, false, r));

async function openApp(D, rem, mode, pending) {
  const wv = new WebView();
  const init = JSON.stringify({ data: D, rem, mode, pending }).replace(/</g, "\\u003c");
  const page = HTML.split("<head>").join("<head><script>window.SC=" + init + ";</script>");
  await wv.loadHTML(page);
  let open = true;
  wv.present(true).then(() => { open = false; }, () => { open = false; });

  // La página deja en cola lo que hay que guardar; aquí se recoge cada 0,25 s con una llamada corta.
  // Nunca se termina el script mientras la ventana esté abierta (eso la dejaba en negro).
  const take = async () => {
    const out = await wv.evaluateJavaScript("window.SC_take ? SC_take() : ''", false);
    if (!out) return;
    for (const msg of JSON.parse(out)) {
      if (msg.k === "save") { writeText(DATA, msg.v); D = JSON.parse(msg.v); await scheduleReminder(D, rem); }
      if (msg.k === "rem") { writeText(REM, msg.v); rem = JSON.parse(msg.v); await scheduleReminder(D, rem); }
      if (msg.k === "pend") fm.writeString(PEND, msg.v);
    }
  };
  let fails = 0, warned = false;
  while (open) {
    await sleep(250);
    try { await take(); fails = 0; }
    catch (e) {
      fails++;
      if (fails >= 8 && !warned && open) {
        warned = true;
        const a = new Alert(); a.title = "Bolsillo: no puedo guardar"; a.message = String(e); a.addAction("OK"); await a.present();
      }
    }
  }
  try { await take(); } catch (e) {} // lo último que se guardó justo antes de cerrar
}

/* ---------- actualización automática (como Ciclo) ---------- */
const UPD = fm.joinPath(DIR, "bolsillo-actualizacion.json");
async function checkUpdate(minHours) {
  try {
    const st = await readJSON(UPD, { checked: 0 });
    if (Date.now() - st.checked < minHours * 3600000) return null;
    fm.writeString(UPD, JSON.stringify({ checked: Date.now() }));
    const r1 = new Request(RAW + "ios/version.json?t=" + Date.now()); r1.timeoutInterval = 8;
    const info = await r1.loadJSON();
    if (!info || !(info.version > VERSION)) return null;
    const r2 = new Request(RAW + "Bolsillo-iPhone.js?t=" + Date.now()); r2.timeoutInterval = 15;
    const code = await r2.loadString();
    // Solo se instala si de verdad es Bolsillo y es la versión anunciada (nunca una página de error).
    if (!code.startsWith("// Bolsillo para iPhone (Scriptable)") || !code.includes("const VERSION = " + info.version + ";")) return null;
    fm.writeString(module.filename, code);
    const n = new Notification();
    n.title = "Bolsillo se actualizó";
    n.body = info.notes || "Hay mejoras nuevas.";
    n.openURL = runURL("");
    await n.schedule();
    return info;
  } catch (e) { console.log("Actualización: " + e); return null; }
}

/* ---------- inicio ---------- */
let D = await readJSON(DATA, { v: 1, banks: [], tx: [], lastBank: null });
let rem = await readJSON(REM, { on: true, h: 20, m: 30 });

let pending = await readJSON(PEND, []);
const fromShortcut = config.runsInWidget ? null : shortcutText();

if (config.runsInWidget) {
  await scheduleReminder(D, rem);
  Script.setWidget(buildWidget(D, config.widgetFamily || "medium", pending.length));
  await checkUpdate(12);
} else if (fromShortcut !== null) {
  // llamado desde una automatización de Atajos: guardar el aviso y terminar, sin abrir nada
  Script.setShortcutOutput(await addPending(fromShortcut));
} else {
  const mode = (args.queryParameters && args.queryParameters.mode) || "";
  const upd = checkUpdate(0); // en paralelo: no retrasa la apertura; la versión nueva se usa la próxima vez
  try { await openApp(D, rem, mode, pending); }
  catch (e) { const a = new Alert(); a.title = "Bolsillo no pudo abrirse"; a.message = String(e) + "\n\nVersión " + VERSION; a.addAction("OK"); await a.present(); }
  await upd; // que una actualización a medio descargar termine antes de cerrar
}
Script.complete();
