const $ = (s) => document.querySelector(s);
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

async function api(path, body, method) {
  const res = await fetch("/api" + path, {
    method: method || (body ? "POST" : "GET"),
    headers: body ? { "Content-Type": "application/json" } : {},
    body: body ? JSON.stringify(body) : undefined,
  });
  if (!res.ok) throw new Error((await res.text()) || res.statusText);
  const text = await res.text();
  return text ? JSON.parse(text) : null;
}

const VERDICT = {
  ORIGINAL: { label: "Original", cls: "good" },
  PARTIAL_OVERLAP: { label: "Shared phrases", cls: "warn" },
  COPIED: { label: "Copied, uncited", cls: "bad" },
  CITED_LINK: { label: "Cited (link)", cls: "info" },
  CITED_TITLE: { label: "Cited (title)", cls: "info" },
  QUOTE_ATTRIBUTED: { label: "Attributed quote", cls: "info" },
};

let scenarios = [];
let activeScenario = null;

function pickScenario(id) {
  const s = scenarios.find((x) => x.id === id);
  if (!s) return;
  activeScenario = s;
  $("#title").value = s.title;
  $("#html").value = s.html.trim();
  $("#author").value = `${s.authorId}|${s.authorName}`;
  $("#scenarioDesc").innerHTML = `${esc(s.description)} <span class="badge ${s.expect === "PLAGIARISED" ? "bad" : "good"}">expect: ${s.expect === "PLAGIARISED" ? "flagged" : "passes"}</span>`;
  document.querySelectorAll("#scenarios .btn").forEach((b) => b.classList.toggle("active", b.dataset.id === id));
  check();
}

function submission() {
  const [authorId, authorName] = $("#author").value.split("|");
  return { title: $("#title").value, authorId, authorName, html: $("#html").value };
}

async function check() {
  const btn = $("#checkBtn");
  btn.disabled = true;
  try {
    renderReport(await api("/check", submission()));
  } catch (e) {
    $("#results").innerHTML = `<div class="empty">${esc(e.message)}</div>`;
  } finally {
    btn.disabled = false;
  }
}

function renderReport(r) {
  const s = r.stats;
  $("#timing").textContent = `${(s.elapsedMicros / 1000).toFixed(2)} ms`;
  const pct = Math.min(100, (r.uncitedCopiedWords / Math.max(r.minCopiedWords * 2, 1)) * 100);
  const tick = 50; // threshold sits at the midpoint of the meter
  const verdict = r.plagiarised
    ? `<div class="verdict no fade-up"><div class="icon">✕</div><div><b>Flagged: uncited copying</b>
         <span>${r.uncitedCopiedWords} copied words in uncited paragraphs, threshold ${r.minCopiedWords}.</span></div></div>`
    : `<div class="verdict ok fade-up"><div class="icon">✓</div><div><b>Passes</b>
         <span>${r.uncitedCopiedWords} uncited copied words, threshold ${r.minCopiedWords}.</span></div></div>`;

  const stats = `<div class="stats">
      <div class="stat"><div class="k">Words</div><div class="v">${s.words}</div></div>
      <div class="stat"><div class="k">Shingles</div><div class="v">${s.shingles}</div></div>
      <div class="stat"><div class="k">Fingerprints</div><div class="v">${s.fingerprints}</div></div>
      <div class="stat"><div class="k">Candidates</div><div class="v">${s.candidates}</div></div>
    </div>`;

  const meter = `<div class="meter"><div class="labels"><span>Uncited copied words</span><span>${r.uncitedCopiedWords} / ${r.minCopiedWords}</span></div>
      <div class="bar"><i class="${r.plagiarised ? "bad" : ""}" style="width:${pct}%"></i><span class="tick" style="left:${tick}%"></span></div></div>`;

  const sources = r.matches.length
    ? `<h4 class="small">Copied from</h4><div class="sources">${r.matches.map((m) => `
        <div class="source"><span class="badge bad">${m.copiedWords} words</span>
          <div class="grow"><div class="t">${esc(m.title)} <span class="faint">by ${esc(m.authorName)}</span></div>
          <div class="x">“${esc(m.excerpt)}”</div></div>
          <span class="faint mono">${m.sharedFingerprints} fp</span></div>`).join("")}</div>`
    : "";

  const skipped = r.skipped.length
    ? `<h4 class="small">Matched but not counted</h4><div class="sources">${r.skipped.map((k) => `
        <div class="source"><span class="badge">skipped</span><div class="grow"><div class="t">${esc(k.title)}</div>
        <div class="x">${esc(k.reason)}</div></div></div>`).join("")}</div>`
    : "";

  const blocks = `<h4 class="small">Paragraph breakdown</h4><div class="blocks">${r.blocks.map((b, i) => {
      const v = VERDICT[b.verdict];
      const text = highlightRuns(b.tokens);
      const src = b.sourceTitle ? `<span class="faint">↳ ${esc(b.sourceTitle)}</span>` : "";
      return `<div class="block ${b.verdict} ${b.quoted ? "quoted" : ""} fade-up" style="animation-delay:${i * 40}ms">
          <div class="meta"><span class="badge ${v.cls}">${v.label}</span>
          <span class="cov">${Math.round(b.coverage * 100)}% copied · ${b.wordCount} words</span>${src}</div>
          <div class="text">${text}</div></div>`;
    }).join("")}</div>`;

  $("#results").innerHTML = verdict + meter + stats + sources + skipped + blocks;
}

/** Wraps each contiguous run of copied tokens in a single <mark>. */
function highlightRuns(tokens) {
  const out = [];
  let run = null;
  for (const t of tokens) {
    if (t.copied) {
      (run ||= []).push(esc(t.text));
    } else {
      if (run) { out.push(`<mark>${run.join(" ")}</mark>`); run = null; }
      out.push(esc(t.text));
    }
  }
  if (run) out.push(`<mark>${run.join(" ")}</mark>`);
  return out.join(" ");
}

async function publish() {
  try {
    const item = await api("/corpus", submission());
    $("#hint").textContent = `Published as ${item.id}. Later submissions are now checked against it.`;
    await loadCorpus();
  } catch (e) {
    $("#hint").textContent = e.message;
  }
}

async function loadCorpus() {
  const items = await api("/corpus");
  $("#corpusCount").textContent = `· ${items.length} articles`;
  $("#corpus").innerHTML = items.map((a) => {
    const plain = new DOMParser().parseFromString(a.html, "text/html").body.textContent.trim();
    const date = a.publishedOn ? new Date(a.publishedOn).toLocaleDateString(undefined, { month: "short", day: "numeric", year: "numeric" }) : "";
    return `<div class="card fade-up">
        <div class="t">${esc(a.title)}</div>
        <div class="m">${esc(a.authorName)} · ${date}</div>
        <div class="p">${esc(plain)}</div>
        <div class="foot2"><span class="badge">${a.words} words</span><span class="badge info">${a.fingerprints} fingerprints</span>
        ${a.seed ? "" : `<button class="btn sm ghost" data-del="${esc(a.id)}">Remove</button>`}</div></div>`;
  }).join("");
  document.querySelectorAll("[data-del]").forEach((b) => (b.onclick = async () => {
    await api("/corpus/" + encodeURIComponent(b.dataset.del), null, "DELETE");
    loadCorpus();
  }));
}

let explainTimer;
async function explain() {
  const r = await api("/explain", { text: $("#explainText").value });
  $("#explainSub").textContent = `${r.words.length} words → ${r.shingles.length} shingles → ${r.fingerprints} fingerprints (${Math.round(r.density * 100)}% kept)`;
  $("#guarantee").textContent = `k = ${r.shingleWords} words per shingle, window w = ${r.window}: any shared run of ≥ ${r.guaranteeWords} words is guaranteed to be caught.`;
  $("#explain").innerHTML = r.shingles.length
    ? r.shingles.map((s) => `<div class="sh ${s.selected ? "sel" : ""}"><div class="h"><span>#${s.index}</span><span>${s.hash}</span></div><div class="w">${esc(s.words)}</div></div>`).join("")
    : `<div class="empty">Type at least ${r.shingleWords} words.</div>`;
}

async function init() {
  scenarios = await api("/scenarios");
  $("#scenarios").innerHTML = scenarios.map((s) => `<button class="btn sm" data-id="${s.id}">${esc(s.label)}</button>`).join("");
  document.querySelectorAll("#scenarios .btn").forEach((b) => (b.onclick = () => pickScenario(b.dataset.id)));
  $("#checkBtn").onclick = check;
  $("#publishBtn").onclick = publish;
  $("#resetBtn").onclick = async () => { await api("/corpus/reset", {}); $("#hint").textContent = ""; loadCorpus(); };
  $("#explainText").oninput = () => { clearTimeout(explainTimer); explainTimer = setTimeout(explain, 200); };
  await loadCorpus();
  explain();
  pickScenario("copy-paste");
}

init();
