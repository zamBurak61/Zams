// Zam's — bildirim sunucusu (Supabase Edge Function adı: bildirim)
//
// Uygulama bu fonksiyonu şu işler için çağırır:
//   {action:'key'}                       → bildirim anahtarının açık kısmı (ilk çağrıda anahtarlar üretilir)
//   {action:'subscribe', sub, device}    → bu cihazı giriş yapan kullanıcıya bağla
//   {action:'unsubscribe', endpoint}     → bu cihazı çıkar
//   {action:'test', endpoint}            → bu cihaza deneme bildirimi gönder
// Supabase zamanlayıcısı her dakika {action:'run'} ile çağırır (x-cron-secret başlığıyla):
//   herkesin ayarlarına ve takvimine bakıp zamanı gelen bildirimleri gönderir.

import { createClient } from "npm:@supabase/supabase-js@2";
import webpush from "npm:web-push@3.6.7";

const APP_URL = "https://zamburak61.github.io/Zams/";
const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

// ---------------------------------------------------------------- ayarlar
export type Settings = {
  ders: { on: boolean; once: number };
  is: { on: boolean; once: number };
  sabah: { on: boolean; saat: string };
  son: { on: boolean; ne: "gun" | "once" | "ikisi"; saat: string };
  tz: string;
};
export const DEFAULTS: Settings = {
  ders: { on: true, once: 15 },
  is: { on: true, once: 10 },
  sabah: { on: true, saat: "07:30" },
  son: { on: true, ne: "ikisi", saat: "09:00" },
  tz: "Europe/Istanbul",
};
export function settingsOf(raw: any): Settings {
  const r = raw || {};
  const s: Settings = {
    ders: { ...DEFAULTS.ders, ...(r.ders || {}) },
    is: { ...DEFAULTS.is, ...(r.is || {}) },
    sabah: { ...DEFAULTS.sabah, ...(r.sabah || {}) },
    son: { ...DEFAULTS.son, ...(r.son || {}) },
    tz: typeof r.tz === "string" && r.tz ? r.tz : DEFAULTS.tz,
  };
  try { new Intl.DateTimeFormat("en", { timeZone: s.tz }); } catch { s.tz = DEFAULTS.tz; }
  return s;
}

// ---------------------------------------------------------------- tarih yardımcıları
const pad = (n: number) => String(n).padStart(2, "0");
export const toMin = (t: string) => {
  const [h, m] = String(t || "0:0").split(":").map(Number);
  return (h || 0) * 60 + (m || 0);
};
const fromMin = (m: number) => `${pad(Math.floor(m / 60))}:${pad(m % 60)}`;
const dayNum = (ds: string) => { const [y, m, d] = ds.split("-").map(Number); return Math.round(Date.UTC(y, m - 1, d) / 864e5); };
const numDay = (n: number) => { const d = new Date(n * 864e5); return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}`; };
const dowOf = (ds: string) => (new Date(dayNum(ds) * 864e5).getUTCDay() + 6) % 7; // 0 = Pazartesi
const weekStartOf = (ds: string) => numDay(dayNum(ds) - dowOf(ds));

/** Kullanıcının saat dilimindeki "şimdi": gün ve gün içindeki dakika. */
export function localNow(at: Date, tz: string) {
  const f = new Intl.DateTimeFormat("en-CA", { timeZone: tz, year: "numeric", month: "2-digit", day: "2-digit", hour: "2-digit", minute: "2-digit", hourCycle: "h23" });
  const p: Record<string, string> = {};
  for (const x of f.formatToParts(at)) p[x.type] = x.value;
  const ds = `${p.year}-${p.month}-${p.day}`;
  return { ds, min: Number(p.hour) * 60 + Number(p.minute) };
}

const CAMPUS: Record<string, string> = { G: "↓ Güney", K: "↑ Kuzey", H: "– Hisar" };
const place = (loc?: string, c?: string) => [loc, c && CAMPUS[c]].filter(Boolean).join(" ");

// ---------------------------------------------------------------- takvim (uygulamadaki itemsForDate ile aynı)
type Doc = { coll: string; id: string; data: any };
type Item = { kind: "fixed" | "event" | "todo"; id: string; title: string; start: string; end: string; location?: string; campus?: string };

export function model(docs: Doc[]) {
  const tpls: any[] = [], evs: any[] = [], todos: any[] = [];
  const ovs: Record<string, any> = {};
  let raw: any = null;
  for (const d of docs) {
    if (!d.data) continue;
    if (d.coll === "templates") tpls.push({ id: d.id, ...d.data });
    else if (d.coll === "events") evs.push({ id: d.id, ...d.data });
    else if (d.coll === "todos") todos.push({ id: d.id, ...d.data });
    else if (d.coll === "overrides") ovs[d.id] = d.data;
    else if (d.coll === "settings" && d.id === "notif") raw = d.data;
  }
  return { tpls, evs, todos, ovs, settings: settingsOf(raw) };
}
type Model = ReturnType<typeof model>;

export function itemsOn(m: Model, ds: string): Item[] {
  const out: Item[] = [];
  const wk = weekStartOf(ds), di = dowOf(ds);
  for (const t of m.tpls) {
    const o = m.ovs[`${wk}_${t.id}`];
    if (o && o.cancelled) continue;
    const day = o && o.day != null ? o.day : t.day;
    if (day !== di) continue;
    const start = (o && o.start) || t.start;
    let end = (o && o.end) || t.end;
    if (toMin(end) <= toMin(start)) end = fromMin(Math.min(toMin(start) + Math.max(toMin(t.end) - toMin(t.start), 15), 1439));
    out.push({ kind: "fixed", id: t.id, title: t.title, start, end,
      location: o && o.location != null ? o.location : t.location, campus: o && o.campus != null ? o.campus : t.campus });
  }
  for (const e of m.evs) if (e.date === ds && e.start)
    out.push({ kind: "event", id: e.id, title: e.title, start: e.start, end: e.end, location: e.location, campus: e.campus });
  for (const t of m.todos) if (!t.done && t.sched && t.sched.date === ds && t.sched.start)
    out.push({ kind: "todo", id: t.id, title: t.title, start: t.sched.start, end: fromMin(Math.min(toMin(t.sched.start) + (t.dur || 60), 1439)) });
  return out.filter(i => i.start).sort((a, b) => toMin(a.start) - toMin(b.start));
}

// ---------------------------------------------------------------- hangi bildirim ne zaman
export type Note = { key: string; at: number; title: string; body: string; url: string; tag: string };
const dk = (n: number) => n >= 60 && n % 60 === 0 ? `${n / 60} saat` : `${n} dk`;
const cnt = (n: number, w: string) => `${n} ${w}`;

/** Bugün ve yarın için kurulabilecek bütün bildirimler; `at` = gün*1440 + dakika (kullanıcının saatine göre). */
export function plan(m: Model, today: string): Note[] {
  const s = m.settings, out: Note[] = [];
  const t0 = dayNum(today);
  for (const ds of [numDay(t0 - 1), today, numDay(t0 + 1)]) {
    const base = dayNum(ds) * 1440, url = `${APP_URL}?d=${ds}`;
    const items = itemsOn(m, ds);
    for (const it of items) {
      const isTodo = it.kind === "todo";
      const cfg = isTodo ? s.is : s.ders;
      if (!cfg.on) continue;
      const before = Math.max(0, Number(cfg.once) || 0);
      const where = place(it.location, it.campus);
      out.push({
        key: `${isTodo ? "is" : "ders"}:${it.id}:${ds}:${it.start}:${before}`,
        at: base + toMin(it.start) - before,
        title: before ? `${it.title} · ${dk(before)} sonra` : `${it.title} şimdi`,
        body: [`${it.start}–${it.end}`, where].filter(Boolean).join(" · "),
        url, tag: `${it.kind}-${it.id}-${ds}`,
      });
    }
    if (s.sabah.on) {
      const fixed = items.filter(i => i.kind === "fixed").length, evs = items.filter(i => i.kind === "event").length;
      const timedTodos = items.filter(i => i.kind === "todo").length;
      const dayTodos = m.todos.filter(t => !t.done && !t.sched && t.due === ds).length;
      const parts = [fixed && cnt(fixed, "ders"), evs && cnt(evs, "etkinlik"), (timedTodos + dayTodos) && cnt(timedTodos + dayTodos, "iş")].filter(Boolean);
      if (parts.length) {
        const lines = items.slice(0, 5).map(i => `${i.start} ${i.title}`);
        if (items.length > 5) lines.push(`ve ${items.length - 5} tane daha`);
        if (dayTodos) lines.push(`Gün içinde: ${dayTodos} iş`);
        out.push({ key: `sabah:${ds}:${s.sabah.saat}`, at: base + toMin(s.sabah.saat), title: `Günaydın! Bugün ${parts.join(", ")}`,
          body: lines.join("\n"), url, tag: `sabah-${ds}` });
      }
    }
    if (s.son.on) {
      const open = (d: string) => m.todos.filter(t => !t.done && !t.sched && t.due === d);
      const list = (a: any[]) => a.slice(0, 4).map(t => t.title).join(", ") + (a.length > 4 ? ` ve ${a.length - 4} tane daha` : "");
      if (s.son.ne !== "once") {
        const a = open(ds);
        if (a.length) out.push({ key: `son-gun:${ds}:${s.son.saat}`, at: base + toMin(s.son.saat),
          title: a.length === 1 ? "Bugün son gün" : `Bugün son gün: ${a.length} iş`, body: list(a), url, tag: `son-gun-${ds}` });
      }
      if (s.son.ne !== "gun") {
        const nd = numDay(dayNum(ds) + 1), a = open(nd);
        if (a.length) out.push({ key: `son-once:${nd}:${s.son.saat}`, at: base + toMin(s.son.saat),
          title: a.length === 1 ? "Yarın son gün" : `Yarın son gün: ${a.length} iş`, body: list(a), url: `${APP_URL}?d=${nd}`, tag: `son-once-${nd}` });
      }
    }
  }
  return out;
}

/** Şu an gönderilmesi gerekenler: zamanı gelmiş, en fazla 10 dakika geçmiş olanlar. */
export function due(m: Model, at: Date): Note[] {
  const { ds, min } = localNow(at, m.settings.tz);
  const now = dayNum(ds) * 1440 + min;
  return plan(m, ds).filter(n => n.at <= now && n.at > now - 10);
}

// ---------------------------------------------------------------- sunucu
function serviceKey(): string {
  const k = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (k) return k;
  try { const j = JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS") || "{}"); return j.default || Object.values(j)[0] as string; } catch { return ""; }
}

const json = (b: unknown, status = 200) => new Response(JSON.stringify(b), { status, headers: { ...CORS, "Content-Type": "application/json" } });

async function main() {
  const db = createClient(Deno.env.get("SUPABASE_URL")!, serviceKey(), { auth: { persistSession: false, autoRefreshToken: false } });

  async function config() {
    let { data: c, error } = await db.from("push_config").select("*").eq("id", 1).maybeSingle();
    if (error) throw error;
    if (!c) throw new Error("push_config satırı yok: kurulum SQL'i çalıştırılmamış");
    if (!c.public_key) {
      const k = webpush.generateVAPIDKeys();
      await db.from("push_config").update({ public_key: k.publicKey, private_key: k.privateKey }).eq("id", 1).is("public_key", null);
      ({ data: c } = await db.from("push_config").select("*").eq("id", 1).single());
    }
    webpush.setVapidDetails(APP_URL, c.public_key, c.private_key);
    return c;
  }

  async function userOf(req: Request) {
    const t = (req.headers.get("Authorization") || "").replace(/^Bearer\s+/i, "");
    if (!t || !t.includes(".")) return null;
    const { data } = await db.auth.getUser(t);
    return data && data.user ? data.user : null;
  }

  async function send(sub: any, n: Omit<Note, "key" | "at">) {
    try {
      await webpush.sendNotification({ endpoint: sub.endpoint, keys: { p256dh: sub.p256dh, auth: sub.auth } },
        JSON.stringify({ title: n.title, body: n.body, url: n.url, tag: n.tag }), { TTL: 3600, urgency: "high" });
      return true;
    } catch (e: any) {
      if (e && (e.statusCode === 404 || e.statusCode === 410)) await db.from("push_subs").delete().eq("endpoint", sub.endpoint);
      console.error("gönderilemedi", e && e.statusCode, e && (e.body || e.message));
      return false;
    }
  }

  async function docsOf(uid: string): Promise<Doc[]> {
    const all: Doc[] = [];
    for (let from = 0; ; from += 1000) {
      const { data, error } = await db.from("planner_docs").select("coll,id,data").eq("user_id", uid)
        .in("coll", ["settings", "templates", "overrides", "events", "todos"]).range(from, from + 999);
      if (error) throw error;
      all.push(...(data as Doc[]));
      if (!data || data.length < 1000) break;
    }
    return all;
  }

  async function run() {
    const { data: subs, error } = await db.from("push_subs").select("user_id,endpoint,p256dh,auth");
    if (error) throw error;
    const byUser = new Map<string, any[]>();
    for (const s of subs || []) { if (!byUser.has(s.user_id)) byUser.set(s.user_id, []); byUser.get(s.user_id)!.push(s); }
    const at = new Date();
    let sent = 0;
    for (const [uid, list] of byUser) {
      try {
        const notes = due(model(await docsOf(uid)), at);
        for (const n of notes) {
          // Önce "gönderildi" diye işaretle; aynı bildirim iki kez gitmesin.
          const { error: dup } = await db.from("push_log").insert({ user_id: uid, key: n.key });
          if (dup) continue;
          for (const s of list) if (await send(s, n)) sent++;
        }
      } catch (e) { console.error("kullanıcı atlandı", uid, e); }
    }
    if (at.getUTCMinutes() === 0) await db.from("push_log").delete().lt("sent_at", new Date(Date.now() - 3 * 864e5).toISOString());
    return { users: byUser.size, sent };
  }

  Deno.serve(async req => {
    if (req.method === "OPTIONS") return new Response("ok", { headers: CORS });
    try {
      const body = await req.json().catch(() => ({}));
      const action = body.action || "run";
      const cfg = await config();

      if (action === "key") return json({ publicKey: cfg.public_key });

      if (action === "run") {
        if (!cfg.cron_secret || req.headers.get("x-cron-secret") !== cfg.cron_secret) return json({ error: "yetkisiz" }, 401);
        return json(await run());
      }

      const user = await userOf(req);
      if (!user) return json({ error: "giriş gerekli" }, 401);

      if (action === "subscribe") {
        const s = body.sub || {};
        if (!s.endpoint || !s.keys || !s.keys.p256dh || !s.keys.auth) return json({ error: "eksik abonelik" }, 400);
        const { error } = await db.from("push_subs").upsert({ endpoint: s.endpoint, user_id: user.id, p256dh: s.keys.p256dh, auth: s.keys.auth,
          device: String(body.device || "").slice(0, 60), updated_at: new Date().toISOString() }, { onConflict: "endpoint" });
        if (error) throw error;
        return json({ ok: true });
      }
      if (action === "unsubscribe") {
        await db.from("push_subs").delete().eq("endpoint", String(body.endpoint || "")).eq("user_id", user.id);
        return json({ ok: true });
      }
      if (action === "test") {
        let q = db.from("push_subs").select("endpoint,p256dh,auth").eq("user_id", user.id);
        if (body.endpoint) q = q.eq("endpoint", body.endpoint);
        const { data: list } = await q;
        if (!list || !list.length) return json({ error: "Bu cihaz kayıtlı değil" }, 404);
        let ok = 0;
        for (const s of list) if (await send(s, { title: "Zam's bildirimleri çalışıyor 🎉", body: "Hatırlatmalar artık bu cihaza gelecek.", url: APP_URL, tag: "test" })) ok++;
        return json({ ok: ok > 0, sent: ok });
      }
      return json({ error: "bilinmeyen işlem" }, 400);
    } catch (e: any) {
      console.error(e);
      return json({ error: String((e && e.message) || e) }, 500);
    }
  });
}

if (!(globalThis as any).__ZAMS_TEST__) main();
