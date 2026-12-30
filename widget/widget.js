// Last Done: how long since the last time, and when each thing is due next.
const M = Modifier, P = ColorProvider;
const DAY = 86400000;
const dayAt = (year, month, day) => Date.UTC(year, month - 1, day) / DAY;                                           // month: 1 to 12. dayAt(2026, 11, 31) is Dec 1

// What is tracked on day 1: name, last time, repeat (d, w, m, y), note. The dates here are examples.
const THINGS = [
  ["Fertilize plant", dayAt(2026, 12, 1), "3m", "0.5ml/4L of water"],
  ["Clean coffee machine", dayAt(2026, 12, 1), "1m"],
  ["Water plant", dayAt(2026, 12, 1), "1w"],
  ["Go to gym", dayAt(2026, 12, 1), "3d"],
  ["Change Zerowater filter", dayAt(2026, 12, 1), "1m"],
  ["Haircut", dayAt(2026, 12, 1), "4w"],
  ["A/C filter", dayAt(2026, 12, 1), "3m"],
  ["Water heater maintenance", dayAt(2026, 12, 1), "2y"],
];
const STEPS = ["1d", "2d", "3d", "4d", "5d", "1w", "10d", "2w", "3w", "4w", "1m", "6w", "2m", "3m", "4m", "6m", "9m", "1y", "18m", "2y", "3y", "5y"];

const K = { ground: P("#03642B", "#01421A"), ink: P("#FFFFFF", "#FFFFFF"), soft: P("#C8DDD0", "#B8CABF"), muted: P("#C0D8CA", "#9EB7A8"), box: P("#015122", "#003011"), line: P("#639F7C", "#628A71"),
  accent: P("#EFDD71", "#EFDD71"), onAccent: P("#01421A", "#01421A"), track: P("#2E7E4F", "#3E6F51") };

// DATES, from start.js
const FORMATS = new Map(), formatOf = (locale, options) => { const key = locale + JSON.stringify(options); if (!FORMATS.has(key)) FORMATS.set(key, new Intl.DateTimeFormat(locale, options)); return FORMATS.get(key); };
const dayOf = (when, zone) => {
  if (typeof when === "string" && /^\d{4}-\d{2}-\d{2}([T ][\d:.]+)?$/.test(when)) return dayAt(+when.slice(0, 4), +when.slice(5, 7), +when.slice(8, 10));
  if (typeof when === "number" && Math.abs(when) < 1e7) return when;   // a day already
  const date = new Date(typeof when === "number" && when >= 1e9 && when < 4e9 ? when * 1000 : when ?? NaN), p = {};
  if (isNaN(date)) return NaN;
  for (const { type, value } of formatOf("en-US", { timeZone: zone, year: "numeric", month: "numeric", day: "numeric" }).formatToParts(date)) p[type] = +value;
  return dayAt(p.year, p.month, p.day);
};
const partsOf = day => { const d = new Date(day * DAY); return { year: d.getUTCFullYear(), month: d.getUTCMonth() + 1, n: d.getUTCDate(), weekday: d.getUTCDay() }; };
const sayDay = (day, locale, options = { weekday: "short", month: "short", day: "numeric" }) => formatOf(locale, { ...options, timeZone: "UTC" }).format(new Date(day * DAY));
const daysFrom = (first, n) => Array.from({ length: n }, (_, i) => first + i);
const daysInMonth = (year, month) => partsOf(dayAt(year, month + 1, 0)).n;
const midnights = (now, n = 3) => Array.from({ length: n }, (_, i) => { const d = new Date(now); return { at: new Date(d.getFullYear(), d.getMonth(), d.getDate() + i + 1).getTime() + 1000, state: {} }; });

// THINGS AND THEIR DAYS. Every day is a whole number, as above. `last` is the last time, `log` holds the times before it, the newest first.
const todayOf = ctx => dayOf(ctx.now, ctx.timeZone);
const plusMonths = (day, n) => { const p = partsOf(day), first = partsOf(dayAt(p.year, p.month + n, 1)); return dayAt(first.year, first.month, Math.min(p.n, daysInMonth(first.year, first.month))); };
const plus = (day, every, sign = 1) => { const n = sign * parseInt(every, 10), u = every.slice(-1); return u === "d" ? day + n : u === "w" ? day + 7 * n : plusMonths(day, u === "m" ? n : 12 * n); };
const dueOf = it => it.due ?? (!it.every ? null : it.last == null ? it.made : plus(it.last, it.every));
const isDone = (it, today) => it.last != null && it.last >= today;
const isHot = (it, today) => { const due = dueOf(it); return !isDone(it, today) && due != null && due <= today; };
const partOf = (it, today) => { const due = dueOf(it), from = it.last ?? it.made; return due == null || isDone(it, today) ? 0 : due <= today ? 1 : Math.max(0, (today - from) / (due - from)); };
const span = (from, to) => {   // "5d", "4w 4d", "3m 1w", "1y 1m"
  const n = Math.max(0, to - from), two = (a, x, b, y) => a + x + (b ? " " + b + y : "");
  if (n < 7) return n + "d";
  if (n < 35) return two(Math.floor(n / 7), "w", n % 7, "d");
  const a = partsOf(from), b = partsOf(to), months = (b.year - a.year) * 12 + b.month - a.month - (plusMonths(from, (b.year - a.year) * 12 + b.month - a.month) > to ? 1 : 0);
  return months < 12 ? two(months, "m", Math.floor((to - plusMonths(from, months)) / 7), "w") : two(Math.floor(months / 12), "y", months % 12, "m");
};
const sinceOf = (it, today) => (it.last == null ? "New" : isDone(it, today) ? "Today" : span(it.last, today));
const dateOf = (day, ctx, whole) => sayDay(day, ctx.locale, { month: "short", ...(Math.abs(day - todayOf(ctx)) > 300 ? { year: "numeric", ...(whole ? { day: "numeric" } : {}) } : { day: "numeric" }) });
const dueWords = (it, ctx, long) => {
  const due = dueOf(it), today = todayOf(ctx), n = due - today;
  if (due == null) return long ? "No due date" : "No date";
  if (n < 0) return span(due, today) + " late";
  if (n === 0) return long ? "Due today" : "Due";
  return long ? (n === 1 ? "Due tomorrow" : n < 7 ? "Due in " + n + " days" : "Due " + dateOf(due, ctx)) : n < 7 ? "in " + n + "d" : dateOf(due, ctx);
};
const UNIT = { d: "day", w: "week", m: "month", y: "year" };
const lengthOf = every => { const n = parseInt(every, 10); return n + " " + UNIT[every.slice(-1)] + (n === 1 ? "" : "s"); };
const everyWords = every => (every ? "every " + lengthOf(every).replace(/^1 /, "") : null);
const roughly = every => parseInt(every, 10) * { d: 1, w: 7, m: 30.4, y: 365 }[every.slice(-1)];
const nextStep = (every, by) => (by > 0 ? STEPS.find(s => !every || roughly(s) > roughly(every)) ?? every : STEPS.filter(s => roughly(s) < roughly(every)).pop() ?? null);
// New today, then due, then over 2 weeks late, then to come, then without a date. A tick today moves no row.
const rankOf = (it, today) => { const was = isDone(it, today) && it.was ? { ...it, ...it.was } : it, due = dueOf(was), n = due - today; return it.made === today ? -1e7 + it.id : due == null ? 9e6 - (today - (was.last ?? today)) : n > 0 ? 3e6 + n : n < -14 ? 2e6 + n : n; };
const sorted = (s, today) => s.items.filter(it => !it.gone).sort((a, b) => rankOf(a, today) - rankOf(b, today));

// WORDS THAT ARE TYPED: "Water plant, every 2 weeks, last Dec 3, due Jan 9 (half a cup)"
const MON = "(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?";
const WHEN = "(today|yesterday|tomorrow|\\d{4}-\\d\\d-\\d\\d|" + MON + " \\d{1,2}(?:,? \\d{4})?\\b|\\d{1,2} " + MON + "(?: \\d{4})?\\b|(?:in )?\\d{1,3} (?:day|week|month|year)s?(?: ago)?)";
const readDay = (text, today, past) => {
  const t = text.toLowerCase(), near = { yesterday: -1, today: 0, tomorrow: 1 }[t], step = t.match(/(\d+) (d|w|m|y)(?:ay|eek|onth|ear)/), month = t.match(/[a-z]{3}/), year = t.match(/\d{4}/);
  if (near != null) return today + near;
  if (/^\d{4}-/.test(t)) return dayOf(t);
  if (step) return plus(today, step[1] + step[2], past ? -1 : 1);
  const m = "janfebmaraprmayjunjulaugsepoctnovdec".indexOf(month[0]) / 3 + 1, n = +t.replace(/\d{4}/, "").match(/\d+/)[0], y = partsOf(today).year, day = dayAt(year ? +year[0] : y, m, n);
  return year ? day : past && day > today ? dayAt(y - 1, m, n) : !past && day < today ? dayAt(y + 1, m, n) : day;
};
const read = (text, today) => {
  let rest = text;
  const take = (re, make) => { const m = rest.match(re); if (!m) return undefined; rest = rest.replace(m[0], " "); return make(m); };
  const trim = t => t.replace(/\s+/g, " ").replace(/( ?, ?)+/g, ", ").replace(/^[\s,;:-]+|[\s,;:-]+$/g, "");
  const every = take(/\bevery (?:(\d{1,3}|other) )?(day|week|month|year)s?\b/i, m => (m[1] ? Math.max(1, parseInt(m[1], 10) || 2) : 1) + m[2][0].toLowerCase());
  const last = take(new RegExp("\\blast(?: done)?(?: on)?:? " + WHEN, "i"), m => Math.min(today, readDay(m[1], today, true)));
  const due = take(new RegExp("\\b(?:due|by)(?: on)?:? " + WHEN, "i"), m => readDay(m[1], today, false));
  const note = take(/\(([^()]*)\)/, m => trim(m[1]) || undefined);
  return { name: trim(rest), change: Object.fromEntries(Object.entries({ every, last, due, note }).filter(([, v]) => v !== undefined && !Number.isNaN(v))) };
};
const bytesOf = s => unescape(encodeURIComponent(JSON.stringify(s))).length, isFull = s => s.items.length >= 100 || bytesOf(s) > 60000;

// SYSTEM, from start.js
const edge = ctx => (ctx.width < 150 || ctx.height < 130 ? 16 : 20);
const say = (text, size, weight, color, m = M, more) => Text(String(text), m, { fontSize: size, fontWeight: weight, color, letterSpacing: 0, maxLines: 1, overflow: TextOverflow.Ellipsis, ...(more?.maxLines > 1 && size < 20 ? { lineHeight: size * 1.3 } : {}), ...more });
const label = (K, text, icon, m = M) => Row(m, { verticalAlignment: Alignment.CenterVertically, horizontalArrangement: Arrangement.spacedBy(6) }, icon ? Icon(icon, M.size(20), { tint: K.ink }) : null, say(text, 15, FontWeight.Normal, K.soft));
const heroSize = (value, room, most = 34) => [48, 34, 28].find(s => s <= most && [...String(value)].reduce((w, c) => w + (/[a-z .,:]/.test(c) ? 0.52 : c > '\u2E7F' ? 1 : 0.6), 0) * s <= room * 0.92) ?? 20;
const disc = (icon, says, onClick, fill, ink, m = M, size = 40, enabled = true) => FilledIconButton(m.size(size), { onClick, enabled, colors: IconButtonDefaults.filledIconButtonColors({ containerColor: fill, contentColor: ink }) }, Icon(icon, M.size(20), { bold: true, contentDescription: says }));
const pill = (text, onClick, fill, ink, m = M, high = 40, icon, enabled = true) => Button(m.height(high), { onClick, enabled, shape: CircleShape, colors: ButtonDefaults.buttonColors({ containerColor: fill, contentColor: ink }), contentPadding: PaddingValues({ start: icon ? 12 : 14, end: icon ? 16 : 14 }) }, icon ? [Icon(icon, M.size(20), { bold: true }), Spacer(M.width(6))] : null, say(text, 15, FontWeight.SemiBold));
const quiet = (K, text, onClick, size = 15, m = M, high = 32) => OutlinedButton(m.height(high), { onClick, shape: CircleShape, border: BorderStroke(1, K.line), colors: ButtonDefaults.outlinedButtonColors({ contentColor: K.ink }), contentPadding: PaddingValues({ horizontal: 12 }) }, say(text, size, FontWeight.Medium));
const tick = (done, ring, fill, mark, says) => Box((done ? M.size(22).background(fill, CircleShape) : M.size(22).border(2, ring, CircleShape)).semantics({ contentDescription: says }), { contentAlignment: Alignment.Center }, done ? Icon("check", M.size(14), { tint: mark, bold: true }) : null);
const fits = (room, pitch, ctx) => Math.max(1, Math.floor(room / (pitch * Math.min(ctx.fontScale, 1.2)) + (ctx.fontScale > 1 ? 0.15 : 0)));
const middle = (gap = 8) => ({ verticalAlignment: Alignment.CenterVertically, horizontalArrangement: Arrangement.spacedBy(gap) });
const BOLD = FontWeight.SemiBold, PLAIN = FontWeight.Normal;

// The lane runs from the last time to the due day.
const lane = (part, hot, high = 8) => Box(M.fillMaxWidth().height(high).clip(CircleShape).background(K.track), { contentAlignment: Alignment.CenterStart },
  part > 0 ? Box(M.fillMaxWidth(Math.max(0.05, part)).fillMaxHeight().background(hot ? K.accent : K.soft, CircleShape)) : null);

// One thing: its name, its lane that ends at the ring to tick, and the days.
const thing = (ctx, it, k, o) => {
  const today = todayOf(ctx), done = isDone(it, today), hot = isHot(it, today), size = o.room >= 200 ? 15 : 13, since = sinceOf(it, today), when = dueWords(it, ctx, o.room >= 200);
  const both = o.big || (since.length + when.length + 1) * size * 0.56 <= o.room - 40, slot = M.fillMaxWidth().fillParentMaxHeight(1 / k), act = action("tick", { id: it.id });
  const mark = tick(done, K.soft, K.accent, K.onAccent, (done ? "Done today" : "Not done today") + (o.opens ? ", " + it.name : ""));
  const days = o.big ? [say(when, size, hot ? BOLD : PLAIN, hot ? K.accent : K.soft, M.weight(1)), o.room > 260 ? say(it.note ?? everyWords(it.every) ?? "", 15, PLAIN, K.soft) : null]
    : [say(since, size, BOLD, hot && !both ? K.accent : K.ink, M.weight(1)), both ? say(when, size, PLAIN, hot ? K.accent : K.soft) : null];
  return Column(o.opens ? slot.clickable(action("open", { id: it.id })) : slot.toggleable(done, act, { role: Role.Checkbox }), { verticalArrangement: Arrangement.spacedBy(o.gap ?? 3, Alignment.CenterVertically) },
    Row(M.fillMaxWidth(), middle(), say(it.name, size, BOLD, K.ink, M.weight(1), { maxLines: o.lines, lineHeight: size * 1.18 }), o.big ? say(since, size, BOLD, K.ink) : null),
    Row(M.fillMaxWidth(), middle(), Column(M.weight(1), { verticalArrangement: Arrangement.spacedBy(4) }, lane(partOf(it, today), hot), Row(M.fillMaxWidth(), middle(4), days)),
      Box(o.opens ? M.size(32).toggleable(done, act, { role: Role.Checkbox }) : M.size(32, 26), { contentAlignment: Alignment.CenterEnd }, mark)));
};
const list = (ctx, its, m, o) => {
  if (!its.length) return Column(m.fillMaxWidth().background(K.box, RoundedCornerShape(16)).padding(12), { verticalArrangement: Arrangement.Center, horizontalAlignment: Alignment.CenterHorizontally },
    Icon("history", M.size(20), { tint: K.ink }), o.room >= 180 && o.high >= 100 ? [Spacer(M.height(8)), say("Last time and next due", 13, PLAIN, K.soft)] : null);
  const lines = its.some(it => it.name.length * (o.room >= 200 ? 7.9 : 6.8) > o.room - (o.big ? 60 : 0)) ? 2 : 1;
  const k = Math.min(Math.max(its.length, 2), fits(o.high, lines * (o.room >= 200 ? 15 : 13) * 1.18 + 3 + (o.opens ? 33.5 : 28) + (o.airy ?? (o.opens ? 8 : 0)), ctx));
  return LazyColumn(m, items(its, { key: it => "" + it.id }, it => thing(ctx, it, k, { ...o, lines })));
};

// The days to come. A day on which something is due is lit.
const calendar = (ctx, its, cols, rows) => {
  const today = todayOf(ctx), lit = new Set(its.map(dueOf).filter(d => d != null).map(d => Math.max(d, today)));
  const spot = M.size(23), cell = day => { const on = lit.has(day); return Box(on ? spot.background(K.accent, CircleShape) : day === today ? spot.background(K.box, CircleShape) : spot, { contentAlignment: Alignment.Center }, say(partsOf(day).n, 13, on ? BOLD : PLAIN, on ? K.onAccent : K.soft)); };
  return Row(M.fillMaxWidth(), daysFrom(today, cols).map(day => Column(M.weight(1), { verticalArrangement: Arrangement.spacedBy(4), horizontalAlignment: Alignment.CenterHorizontally },
    say(sayDay(day, ctx.locale, { weekday: "narrow" }), 13, PLAIN, K.muted), daysFrom(0, rows).map(r => cell(day + r * cols)))));
};

// One thing, opened: its last time, repeat and due date to set.
const detail = (ctx, it) => {
  const W = ctx.width, H = ctx.height, E = edge(ctx), inner = W - 2 * E, small = ctx.size === "small", wide = ctx.size === "wide", big = ctx.size === "large", today = todayOf(ctx), due = dueOf(it), done = isDone(it, today), hot = isHot(it, today);
  const side = wide ? Math.max(92, Math.round(inner * 0.38)) : inner, room = wide ? inner - side - 16 : inner, slim = room < 188;
  const key = (icon, says, act, pad = 4) => IconButton(M.padding({ vertical: pad }).size(32), { onClick: act }, Icon(icon, M.size(20), { tint: K.ink, contentDescription: says }));
  const back = key("arrowLeft", "Back", action("close")), snug = inner < 112, bin = key(it.gone ? "arrowBendUpLeft" : "trash", (it.gone ? "Restore " : "Delete ") + it.name, action("drop", { id: it.id })), edit = disc("edit", "Edit " + it.name, action("add", { id: it.id }), K.box, K.ink);
  const tight = side < 125, name = m => say(it.name, tight ? 13 : 15, BOLD, K.ink, m, { ...(tight ? { maxLines: 3, lineHeight: 15 } : { maxLines: 2 }), textDecoration: it.gone ? TextDecoration.LineThrough : undefined }), note = it.note && !wide ? say(it.note, 13, PLAIN, K.soft) : null;
  const past = !tight && !!ctx.state.open?.past, view = tight ? null : key(past ? "sliders" : "history", (past ? "Dates of " : "History of ") + it.name, action("view"), 0);
  const since = it.gone ? "Deleted" : sinceOf(it, today), hero = Row(M.fillMaxWidth().height(wide ? 36 : 40), middle(4), say(since, heroSize(since, side - 36, wide ? 28 : 34), FontWeight.Bold, K.ink, M.weight(1)), view), named = m => Row(m.fillMaxWidth(), middle(4), name(M.weight(1)), view), finish = pill(done ? "Undo" : wide || tight ? "Done" : "Done today", action("tick", { id: it.id, value: !done }), done ? K.box : K.accent, done ? K.ink : K.onAccent, wide ? M.weight(1) : M.fillMaxWidth(), 40, null, !it.gone);
  const move = (what, by, says, on) => disc(by < 0 ? "minus" : "add", says, action("move", { id: it.id, what, by }), K.box, K.ink, M, slim ? 32 : 36, on && !it.gone);
  const step = (k, title, value, less, more) => { const words = m => Column(m, { verticalArrangement: Arrangement.spacedBy(2) }, say(title, 13, PLAIN, K.soft), say(value, 15, BOLD, K.ink)), slot = M.fillMaxWidth().fillParentMaxHeight(1 / k);
    return slim ? Column(slot, { verticalArrangement: Arrangement.spacedBy(4, Alignment.CenterVertically) }, words(M.fillMaxWidth()), Row(middle(12), less, more)) : Row(slot, middle(), words(M.weight(1)), less, more); };
  // Every time that it was done, the newest first, with the time that lay before it.
  const times = [it.last, ...it.log].filter(d => d != null), line = (part, a, b) => Row(M.fillMaxWidth().fillParentMaxHeight(part), middle(), say(a, slim ? 13 : 15, b == null ? PLAIN : BOLD, b == null ? K.soft : K.ink, M.weight(1)), b == null ? null : say(b, slim ? 13 : 15, PLAIN, K.soft));
  const log = part => [item({ key: "times" }, line(part, !times.length ? "Not done yet" : times.length === 1 ? "Done once" : "Done " + times.length + " times")), times.slice(0, 90).map((d, i) => item({ key: "t" + d + "-" + i }, line(part,
    slim || today - d > 300 ? dateOf(d, ctx, true) : sayDay(d, ctx.locale), i + 1 < times.length ? (slim ? "+" : "after ") + span(times[i + 1], d) : slim ? "" : "first")))];
  const steps = high => { if (past) return LazyColumn(M.weight(1), log(1 / fits(high, 36, ctx))); const k = Math.min(snug ? 4 : 3, fits(high, slim ? 76 : 46, ctx)); return LazyColumn(M.weight(1),
    item({ key: "due" }, step(k, "Due", due == null ? "No date" : dateOf(due, ctx, true), move("due", -1, "Due a day earlier", due != null && due > today), move("due", 1, "Due a day later", true))),
    item({ key: "every" }, step(k, "Repeat every", it.every ? lengthOf(it.every) : "No repeat", move("every", -1, "Repeat more often", !!it.every), move("every", 1, "Repeat less often", it.every !== "5y"))),
    item({ key: "last" }, step(k, "Last done", it.last == null ? "Not yet" : dateOf(it.last, ctx, true), move("last", -1, "Last done, a day earlier", true), move("last", 1, "Last done, a day later", !done))),
    snug ? item({ key: "drop" }, Row(M.fillMaxWidth().fillParentMaxHeight(1 / k), middle(12), quiet(K, it.gone ? "Restore" : "Delete", action("drop", { id: it.id })))) : null, tight ? log(1 / k / (slim ? 2 : 1)) : null); };
  if (wide) return Row(M.fillMaxSize().padding(E), { horizontalArrangement: Arrangement.spacedBy(16) },
    Column(M.width(side).fillMaxHeight(), Row(M.fillMaxWidth(), { horizontalArrangement: Arrangement.SpaceBetween }, back, bin), !tight && H >= 200 ? [name(M.weight(1)), hero, Spacer(M.height(4))] : [named(M.weight(1))], Row(M.fillMaxWidth(), tight ? { horizontalArrangement: Arrangement.SpaceBetween } : middle(), edit, tight ? disc(done ? "arrowBendUpLeft" : "check", done ? "Undo" : "Done today", action("tick", { id: it.id, value: !done }), done ? K.box : K.accent, done ? K.ink : K.onAccent, M, 40, !it.gone) : finish)), steps(H - 2 * E));
  const roomy = big && inner >= 280, top = roomy ? [Row(M.fillMaxWidth(), { horizontalArrangement: Arrangement.spacedBy(8) }, back, Column(M.weight(1).heightIn({ min: 40 }), { verticalArrangement: Arrangement.Center }, name(M), note), bin, edit), Spacer(M.height(4)), hero] : [Row(M.fillMaxWidth(), { horizontalArrangement: Arrangement.spacedBy(8) }, back, Spacer(M.weight(1)), snug ? null : bin, edit), Spacer(M.height(4)), H >= 340 ? [name(M.heightIn({ min: tight ? 46 : 40 })), hero] : named(M.heightIn({ min: tight ? 46 : 40 }))];
  if (small) return Column(M.fillMaxSize().padding(E), top, steps(H - 2 * E - 84));
  const bar = H >= 340 ? [Spacer(M.height(8)), lane(partOf(it, today), hot, 12)] : null, days = big && H >= 480;
  return Column(M.fillMaxSize().padding(E), top, bar, days ? [Spacer(M.height(16)), calendar(ctx, [it], 7, 4)] : null, Spacer(M.height(8)), steps(H - 2 * E - (roomy ? 84 : H >= 340 ? 124 : 84) - (H >= 340 ? 20 : 0) - (days ? 142 : 0) - 56), Spacer(M.height(8)), finish);
};

const again = (it, day) => ({ ...it, last: day, log: it.last == null ? it.log : [it.last, ...it.log] });   // done once more: the time before goes into the log
const trim = s => { while (bytesOf(s) > 56000) { const it = s.items.reduce((a, b) => (b.log.length > a.log.length ? b : a)); if (!it.log.length) return; change(s, it.id, one => ({ ...one, log: one.log.slice(0, -20) })); } };   // the oldest times go first, after some 8,000
const change = (s, id, fn) => { s.items = s.items.map(it => (it.id === id ? fn(it) : it)); };
widget = {
  initialState: { items: THINGS.map(([name, last, every, note], id) => ({ id, name, last, every, note: note ?? null, log: [], due: null, made: last, was: null })), next: THINGS.length, open: null },
  refreshMinutes: 720,
  timeline(ctx) { return midnights(ctx.now); },
  actions: {
    tick(ctx, a) {
      const today = todayOf(ctx);
      change(ctx.state, a.id, it => (a.value === isDone(it, today) ? it : a.value ? { ...again(it, today), was: { last: it.last, due: it.due }, due: null } : { ...it, ...(it.was?.moved ? { last: it.was.last } : { last: it.log[0] ?? null, log: it.log.slice(1) }), due: it.was?.due ?? null, was: null }));
      trim(ctx.state);
    },
    add(ctx, a) {   // a new thing. With an id, or a name that is there, a change of that thing
      const s = ctx.state, today = todayOf(ctx), { name, change: c } = read(a.text, today);
      const same = name && s.items.find(it => !it.gone && it.name.toLowerCase() === name.toLowerCase()), id = a.id ?? same?.id;
      if (id != null) { change(s, id, it => ({ ...(c.last > it.last && it.last != null ? again(it, c.last) : { ...it, log: c.last != null ? it.log.filter(d => d < c.last) : it.log }), ...(c.every || c.last != null ? { due: null, was: null } : {}), ...c, ...(name ? { name } : {}) })); trim(s); return; }
      if (!name || isFull(s)) throw new Error(name ? "full" : "no name");
      s.items = [...s.items.filter(it => !it.gone), { id: s.next, name, last: null, every: null, note: null, log: [], due: null, made: today, was: null, ...c }];
      s.open = { id: s.next++, size: ctx.size, day: today };
    },
    open(ctx, a) { const s = ctx.state; s.items = s.items.filter(it => !it.gone); s.open = { id: a.id, size: ctx.size, day: todayOf(ctx) }; },
    close(ctx) { const s = ctx.state; s.items = s.items.filter(it => !it.gone); s.open = null; },
    view(ctx) { if (ctx.state.open) ctx.state.open = { ...ctx.state.open, past: !ctx.state.open.past }; },
    drop(ctx, a) { change(ctx.state, a.id, it => ({ ...it, gone: !it.gone })); },
    move(ctx, a) {
      const today = todayOf(ctx);
      change(ctx.state, a.id, it => {
        if (a.what === "every") return { ...it, every: nextStep(it.every, a.by), due: null };
        if (a.what === "due") return { ...it, due: Math.max(today, dueOf(it) ?? today) + a.by };
        const last = Math.min(today, Math.max((it.log[0] ?? -1e6) + 1, it.last == null ? (a.by < 0 ? today - 1 : today) : it.last + a.by));
        return last === it.last ? it : { ...it, last, was: last === today ? { last: it.last, due: it.due, moved: true } : null };
      });
    },
  },
  lockScreen: {
    circular: ctx => { const n = sorted(ctx.state, todayOf(ctx)).filter(it => isHot(it, todayOf(ctx))).length; return Column(M.fillMaxSize().padding(10), { verticalArrangement: Arrangement.Center, horizontalAlignment: Alignment.CenterHorizontally }, say(n, 20, FontWeight.Bold, Color.White), say("due", 12, PLAIN, Color.White)); },
    rectangular: ctx => { const its = sorted(ctx.state, todayOf(ctx)), it = its.find(i => !isDone(i, todayOf(ctx))); return Column(M.fillMaxSize().padding({ horizontal: 18, vertical: 4 }), { verticalArrangement: Arrangement.Center }, say(it ? dueWords(it, ctx, true) : "Last done", 12, PLAIN, Color.White), say(it ? it.name : its.length ? "None due" : "Nothing yet", 13, FontWeight.Bold, Color.White, M, { maxLines: 2, lineHeight: 15 })); },
  },
  render(ctx) {
    const s = ctx.state, today = todayOf(ctx), W = ctx.width, H = ctx.height, E = edge(ctx), small = ctx.size === "small", wide = ctx.size === "wide", big = ctx.size === "large", flat = H < 160, inner = W - 2 * E, opens = small ? W >= 160 && H >= 184 : !flat;
    const root = node => MaterialTheme({ colorScheme: { primary: K.accent, onPrimary: K.onAccent } }, Surface({ color: K.ground, contentColor: K.ink }, node));
    const it = opens && s.open && s.open.size === ctx.size && s.open.day === today ? s.items.find(i => i.id === s.open.id) : null;
    if (it) return root(detail(ctx, it));
    const its = sorted(s, today), n = its.filter(i => isHot(i, today)).length, value = !its.length ? "Nothing yet" : n ? n + " due" : "None due", full = isFull(s);
    const add = disc("add", full ? "Full" : "Add", action("add"), K.accent, K.onAccent, M, 40, !full), title = room => say(value, heroSize(value, room), FontWeight.Bold, K.ink, M, { maxLines: heroSize(value, room) === 20 ? 2 : 1 });
    if (wide) {
      const side = Math.max(flat ? 72 : 84, Math.round(inner * 0.28)), room = inner - side - 16 - (flat ? 48 : 0);
      if (flat) return root(Row(M.fillMaxSize().padding(E), middle(8), Box(M.width(side), title(side)), list(ctx, its, M.weight(1), { room, high: H - 2 * E }), add));
      return root(Row(M.fillMaxSize().padding(E), { horizontalArrangement: Arrangement.spacedBy(16) }, Column(M.width(side).fillMaxHeight(), label(K, "Last done", side > 110 ? "history" : null), Spacer(M.height(4)), title(side), Spacer(M.weight(1)), add), list(ctx, its, M.weight(1).fillMaxHeight(), { room, high: H - 2 * E, opens, airy: 20 })));
    }
    const rows = H >= 480 ? 4 : 1, cols = rows > 1 || inner < 320 ? 7 : 14, head = small ? 40 : 60, days = big ? 20 + rows * 27 + 16 : 0;
    return root(Column(M.fillMaxSize().padding({ start: E, end: E, top: E, bottom: E - 8 }), Row(M.fillMaxWidth().heightIn({ min: head }), { horizontalArrangement: Arrangement.spacedBy(8) }, Column(M.weight(1), { verticalArrangement: Arrangement.spacedBy(4) }, inner < 122 ? null : small ? null : label(K, "Last done", inner > 160 ? "history" : null), title(inner - 48)), add),
      big ? [Spacer(M.height(12)), calendar(ctx, its, cols, rows)] : null, Spacer(M.height(small ? 4 : 8)), list(ctx, its, M.weight(1), { room: inner, high: H - 2 * E - head - days + (small ? 4 : 0), big, opens, ...(small && opens ? { gap: 1, airy: -3.8 } : {}) })));
  },
};
