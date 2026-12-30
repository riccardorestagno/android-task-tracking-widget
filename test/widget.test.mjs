// Runs the widget's actions outside the phone: node --test
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import vm from "node:vm";

// Stands in for the host's colors, fonts and layout nodes, which the actions never use.
const anything = new Proxy(function () {}, { get: () => anything, apply: () => anything });
const hostNames = ["Modifier", "ColorProvider", "FontWeight", "Alignment", "Arrangement"];
const source = readFileSync(new URL("../widget/widget.js", import.meta.url), "utf8");
const host = vm.createContext({ widget: null, Intl, ...Object.fromEntries(hostNames.map(name => [name, anything])) });
const { read, dueOf, span, sorted, dayAt } = vm.runInContext(source + "\n;({ read, dueOf, span, sorted, dayAt })", host);

const iso = day => (day == null ? null : new Date(day * 86400000).toISOString().slice(0, 10));
const plain = value => JSON.parse(JSON.stringify(value));

function start(year, month, day) {
  const ctx = { state: { items: [], next: 0, open: null }, timeZone: "UTC", locale: "en-CA", size: "large" };
  const phone = {
    ctx,
    goTo: (y, m, d) => { ctx.now = Date.UTC(y, m - 1, d, 12); },
    run: (name, args) => host.widget.actions[name](ctx, args),
    item: (id = 0) => ctx.state.items.find(it => it.id === id),
    dates: (id = 0) => { const it = phone.item(id); return { last: iso(it.last), log: Array.from(it.log, iso), due: iso(dueOf(it)) }; },
  };
  phone.goTo(year, month, day);
  return phone;
}

test("typed words become a name, a repeat, dates and a note", () => {
  const today = dayAt(2026, 12, 30);
  const cases = [
    ["Water plant, every 2 weeks, last Dec 3", "Water plant", { every: "2w", last: "2026-12-03" }],
    ["Fertilize plant (0.5ml/4L of water - every 3 months)", "Fertilize plant", { every: "3m", note: "0.5ml/4L of water" }],
    ["Dentist due Jan 15", "Dentist", { due: "2027-01-15" }],
    ["Renew passport by 14 March 2028", "Renew passport", { due: "2028-03-14" }],
    ["Oil change every 6 months last 3 weeks ago", "Oil change", { every: "6m", last: "2026-12-09" }],
    ["every other week", "", { every: "2w" }],
    ["Last call", "Last call", {}],
  ];
  for (const [text, name, change] of cases) {
    const got = read(text, today);
    const days = Object.fromEntries(["last", "due"].filter(k => k in got.change).map(k => [k, iso(got.change[k])]));
    assert.deepEqual({ name: got.name, ...plain(got.change), ...days }, { name, ...change }, text);
  }
});

test("time since reads in two units", () => {
  const today = dayAt(2026, 12, 30);
  assert.equal(span(dayAt(2026, 12, 27), today), "3d");
  assert.equal(span(dayAt(2026, 12, 21), today), "1w 2d");
  assert.equal(span(dayAt(2026, 9, 26), today), "3m");
  assert.equal(span(dayAt(2025, 11, 14), today), "1y 1m");
});

test("a repeat keeps to the end of a short month", () => {
  assert.equal(iso(dueOf({ last: dayAt(2026, 11, 30), every: "3m", due: null })), "2027-02-28");
  assert.equal(iso(dueOf({ last: dayAt(2024, 2, 29), every: "1y", due: null })), "2025-02-28");
});

test("each reset goes into the history, and undo takes it out", () => {
  const phone = start(2026, 12, 22);
  phone.run("add", { text: "Water plant every week last today" });
  phone.goTo(2026, 12, 30);
  phone.run("tick", { id: 0, value: true });
  phone.run("tick", { id: 0, value: true });
  assert.deepEqual(phone.dates(), { last: "2026-12-30", log: ["2026-12-22"], due: "2027-01-06" });
  phone.run("tick", { id: 0, value: false });
  assert.deepEqual(phone.dates(), { last: "2026-12-22", log: [], due: "2026-12-29" });
  phone.run("tick", { id: 0, value: true });
  phone.goTo(2027, 1, 6);
  phone.run("tick", { id: 0, value: true });
  assert.deepEqual(phone.dates().log, ["2026-12-30", "2026-12-22"]);
});

test("moving the last time corrects it, and never passes the time before", () => {
  const phone = start(2026, 12, 25);
  phone.run("add", { text: "Haircut last today" });
  phone.goTo(2026, 12, 30);
  phone.run("tick", { id: 0, value: true });
  for (let i = 0; i < 9; i++) phone.run("move", { id: 0, what: "last", by: -1 });
  assert.deepEqual(phone.dates(), { last: "2026-12-26", log: ["2026-12-25"], due: null });
});

test("a due date of its own holds until the thing is done", () => {
  const phone = start(2026, 12, 30);
  phone.run("add", { text: "Water plant every week last Dec 22" });
  phone.run("move", { id: 0, what: "due", by: 1 });
  assert.equal(phone.dates().due, "2026-12-31");
  phone.run("tick", { id: 0, value: true });
  assert.equal(phone.dates().due, "2027-01-06");
  phone.run("tick", { id: 0, value: false });
  assert.equal(phone.dates().due, "2026-12-31");
});

test("edit changes only what is typed, and keeps the history", () => {
  const phone = start(2026, 12, 20);
  phone.run("add", { text: "Water plant every week last today" });
  phone.goTo(2026, 12, 30);
  phone.run("tick", { id: 0, value: true });
  phone.run("add", { id: 0, text: "every 10 days" });
  assert.equal(phone.item().name, "Water plant");
  phone.run("add", { id: 0, text: "Water the ferns" });
  assert.equal(phone.item().name, "Water the ferns");
  assert.deepEqual(phone.dates(), { last: "2026-12-30", log: ["2026-12-20"], due: "2027-01-09" });
});

test("a name that is there already is changed, not added twice", () => {
  const phone = start(2026, 12, 30);
  phone.run("add", { text: "Dentist due Jan 15" });
  phone.run("add", { text: "dentist due Feb 2" });
  assert.equal(phone.ctx.state.items.length, 1);
  assert.equal(phone.dates().due, "2027-02-02");
});

test("delete can be taken back until the item is closed", () => {
  const phone = start(2026, 12, 30);
  phone.run("add", { text: "Dentist" });
  phone.run("drop", { id: 0 });
  assert.equal(sorted(phone.ctx.state, dayAt(2026, 12, 30)).length, 0);
  phone.run("drop", { id: 0 });
  assert.equal(sorted(phone.ctx.state, dayAt(2026, 12, 30)).length, 1);
  phone.run("drop", { id: 0 });
  phone.run("close");
  assert.equal(phone.ctx.state.items.length, 0);
});

test("a tick today moves no row, and tomorrow the row takes its new place", () => {
  const phone = start(2026, 12, 1);
  phone.run("add", { text: "First every week last today" });
  phone.run("add", { text: "Second every 2 weeks last today" });
  const names = (...date) => Array.from(sorted(phone.ctx.state, dayAt(...date)), it => it.name);
  phone.goTo(2026, 12, 10);
  phone.run("tick", { id: 0, value: true });
  assert.deepEqual(names(2026, 12, 10), ["First", "Second"]);
  assert.deepEqual(names(2026, 12, 11), ["Second", "First"]);
});

test("the oldest history makes room before the phone's 64 KB are full", () => {
  const phone = start(2026, 12, 30);
  phone.run("add", { text: "Gym" });
  phone.item().last = 90000;
  phone.item().log = Array.from({ length: 12000 }, (_, i) => 89999 - i);
  phone.goTo(2300, 1, 1);
  phone.run("tick", { id: 0, value: true });
  assert.ok(JSON.stringify(phone.ctx.state).length <= 56000);
  assert.equal(phone.item().log[0], 90000);
});
