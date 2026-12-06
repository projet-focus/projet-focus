// Mêmes principes que l'appli Android : durcir est immédiat, assouplir coûte 30 s,
// et rien ne peut être assoupli tant qu'un verrou est actif.
const DELAY = 30;
const DAY = 86400000;
let state = {};

const $ = (id) => document.getElementById(id);
document.getElementById("version").textContent = "Version " + chrome.runtime.getManifest().version;

const save = (patch) => chrome.storage.local.set(patch);
const lockUntil = (key) => (state.locks || {})[key] || 0;
const isLocked = (key) => lockUntil(key) === -1 || lockUntil(key) > Date.now();
const lockText = (key) =>
  lockUntil(key) === -1 ? "🔒 Verrou définitif"
  : isLocked(key) ? "🔒 Verrouillé jusqu'au " + new Date(lockUntil(key)).toLocaleDateString("fr-FR") : "";

function dialog(text, buttons) {
  $("dlgText").textContent = text;
  const box = $("dlgButtons"); box.innerHTML = "";
  for (const [label, fn, wait] of buttons) {
    const b = document.createElement("button");
    b.textContent = label;
    box.appendChild(b);
    b.onclick = () => { $("dlg").close(); fn && fn(); };
    if (wait) {
      let left = wait; b.disabled = true; b.textContent = label + " (" + left + " s)";
      const t = setInterval(() => {
        left--; b.textContent = left > 0 ? label + " (" + left + " s)" : label;
        if (left <= 0) { b.disabled = false; clearInterval(t); }
      }, 1000);
    }
  }
  $("dlg").showModal();
}

function friction(what, then) {
  dialog("Tu veux vraiment " + what + " ?\nPrends ces 30 secondes pour y réfléchir.",
    [["Annuler"], ["Oui", then, DELAY]]);
}

function lockDialog(key) {
  $("dlgText").textContent = "Verrouiller pour combien de jours ?";
  const box = $("dlgButtons"); box.innerHTML = "";
  const input = document.createElement("input");
  input.type = "number"; input.min = "1"; input.value = "7";
  input.style.cssText = "width:70px;margin:0 8px 12px 0;padding:6px;border-radius:6px;border:0";
  box.append(input, document.createTextNode("jours"), document.createElement("br"));
  const add = (label, fn) => { const b = document.createElement("button"); b.textContent = label; b.onclick = fn; box.appendChild(b); };
  const locks = Object.assign({}, state.locks);
  add("Annuler", () => $("dlg").close());
  add("Verrouiller", () => {
    const n = parseInt(input.value, 10);
    if (!(n > 0)) return;
    const until = Date.now() + n * DAY;
    $("dlg").close();
    if (lockUntil(key) === -1 || lockUntil(key) >= until)
      return dialog("Le verrou actuel dure déjà plus longtemps.", [["OK"]]);
    locks[key] = until; save({ locks });
  });
  add("Définitif…", () => {
    $("dlg").close();
    dialog("⚠️ ATTENTION\n\nCe réglage sera verrouillé DÉFINITIVEMENT.\nTu ne pourras plus le désactiver ni l'assouplir depuis l'extension. Il n'y a pas de retour en arrière.",
      [["Annuler"], ["Verrouiller définitivement", () => { locks[key] = -1; save({ locks }); }]]);
  });
  $("dlg").showModal();
}

function render() {
  const box = $("blocks"); box.innerHTML = "";
  for (const b of PF_BLOCKS) {
    const on = !!(state.blocks || {})[b.id];
    const key = "block:" + b.id;
    const row = document.createElement("div"); row.className = "row";
    row.innerHTML = `<b></b><small></small><div class="lock"></div>`;
    row.querySelector("b").textContent = b.title;
    row.querySelector("small").textContent = b.why;
    row.querySelector(".lock").textContent = on ? lockText(key) : "";
    const toggle = document.createElement("button");
    toggle.textContent = on ? "Activé" : "Activer";
    if (on) toggle.classList.add("on");
    toggle.onclick = () => {
      const blocks = Object.assign({}, state.blocks);
      if (!on) { blocks[b.id] = true; return save({ blocks }); }
      if (isLocked(key)) return dialog("Ce blocage est verrouillé.\n" + lockText(key), [["OK"]]);
      friction("désactiver « " + b.title + " »", () => { delete blocks[b.id]; save({ blocks }); });
    };
    row.appendChild(toggle);
    if (on) {
      const lock = document.createElement("button");
      lock.textContent = isLocked(key) ? "🔒 Prolonger" : "🔒 Verrouiller";
      lock.disabled = lockUntil(key) === -1;
      lock.onclick = () => lockDialog(key);
      row.appendChild(lock);
    }
    box.appendChild(row);
  }
  renderRules();
  renderFilters();
  if (document.activeElement !== $("allow")) $("allow").value = (state.allow || []).join("\n");
  if (document.activeElement !== $("deny")) $("deny").value = (state.deny || []).join("\n");
  $("denyLock").textContent = lockText("deny");
  $("lockDeny").textContent = isLocked("deny") ? "🔒 Prolonger" : "🔒 Verrouiller";
  $("lockDeny").disabled = lockUntil("deny") === -1;
}

function parseDomains(text) {
  return [...new Set(text.split(/[\s,]+/)
    .map((d) => d.trim().toLowerCase().replace(/^https?:\/\//, "").replace(/^\*\./, "").replace(/^www\./, "").replace(/\/.*$/, ""))
    .filter((d) => /^[a-z0-9.-]+\.[a-z]{2,}$/.test(d)))];
}

$("saveDeny").onclick = () => {
  const next = parseDomains($("deny").value);
  const removed = (state.deny || []).filter((d) => !next.includes(d));
  if (!removed.length) return save({ deny: next });
  if (isLocked("deny")) {
    $("deny").value = (state.deny || []).join("\n");
    return dialog("La liste noire est verrouillée : on peut ajouter des sites, pas en retirer.\n" + lockText("deny"), [["OK"]]);
  }
  friction("retirer " + removed.join(", ") + " de la liste noire", () => save({ deny: next }));
};
$("lockDeny").onclick = () => lockDialog("deny");

// ---------- Limites par site (mêmes niveaux que l'appli Android) ----------

const LEVELS = {
  1: "Libre : rien n'est bloqué, le temps est affiché",
  2: "Blocage : page bloquée quand le temps du jour est écoulé",
  3: "Friction : 10 s d'attente à l'ouverture, puis blocage",
  4: "Verrou temporaire : friction, et règle impossible à assouplir jusqu'à une date",
  5: "Verrou définitif : friction, et règle impossible à assouplir, sans fin",
};
const today = () => new Date().toLocaleDateString("sv-SE");
const ruleLocked = (r) => r.level === 5 || (r.level === 4 && r.lockUntil > Date.now());
const ruleLevel = (r) => (r.level === 4 && !(r.lockUntil > Date.now()) ? 3 : r.level);
const loosenDelay = (r) => (ruleLevel(r) >= 3 ? 30 : ruleLevel(r) === 2 ? 10 : 0);
const lockLabel = (r) => r.level === 5 ? "🔒 Verrou définitif"
  : r.level === 4 && r.lockUntil > Date.now() ? "🔒 Verrouillé jusqu'au " + new Date(r.lockUntil).toLocaleDateString("fr-FR") : "";

function saveRules(rules) { save({ rules }); }

function renderRules() {
  const box = $("rules"); box.innerHTML = "";
  const used = (state.usage || {})[today()] || {};
  for (const r of state.rules || []) {
    const row = document.createElement("div"); row.className = "row";
    row.innerHTML = `<b></b><small></small><div class="lock"></div>`;
    row.querySelector("b").textContent = r.domain;
    row.querySelector("small").textContent =
      `${r.minutes} min/jour · niveau ${ruleLevel(r)} · ${Math.round((used[r.domain] || 0) / 60000)} min aujourd'hui`;
    row.querySelector(".lock").textContent = lockLabel(r);
    const edit = document.createElement("button"); edit.textContent = "Modifier";
    edit.onclick = () => ruleDialog(r);
    const del = document.createElement("button"); del.textContent = "Supprimer";
    del.onclick = () => {
      if (ruleLocked(r)) return dialog("Cette limite est verrouillée.\n" + lockLabel(r), [["OK"]]);
      const go = () => saveRules((state.rules || []).filter((x) => x.domain !== r.domain));
      const wait = loosenDelay(r);
      if (!wait) return go();
      dialog(`Tu veux vraiment supprimer la limite sur ${r.domain} ?\nPrends ces ${wait} secondes pour y réfléchir.`,
        [["Annuler"], ["Supprimer", go, wait]]);
    };
    row.append(edit, del);
    box.appendChild(row);
  }
}

function ruleDialog(old) {
  $("dlgText").textContent = old ? "Modifier la limite" : "Nouvelle limite";
  const box = $("dlgButtons"); box.innerHTML = "";
  const form = document.createElement("div");
  form.innerHTML = `
    <label>Site</label><input type="text" class="d" placeholder="youtube.com" style="width:100%;box-sizing:border-box">
    <label>Minutes par jour (0 = bloqué toute la journée)</label><input type="number" class="m" min="0" value="30" style="width:90px">
    <label>Niveau</label><select class="l" style="width:100%"></select>
    <div class="daysBox" style="display:none"><label>Verrouiller pendant (jours)</label><input type="number" class="days" min="1" value="7" style="width:90px"></div>
    <div style="height:12px"></div>`;
  box.appendChild(form);
  const d = form.querySelector(".d"), m = form.querySelector(".m"), l = form.querySelector(".l");
  const daysBox = form.querySelector(".daysBox"), days = form.querySelector(".days");
  for (const [n, txt] of Object.entries(LEVELS)) {
    const o = document.createElement("option"); o.value = n; o.textContent = n + " · " + txt;
    // Une règle verrouillée ne peut pas descendre de niveau.
    if (old && ruleLocked(old) && Number(n) < old.level) o.disabled = true;
    l.appendChild(o);
  }
  if (old) { d.value = old.domain; d.disabled = true; m.value = old.minutes; l.value = old.level; }
  else l.value = "2";
  const syncDays = () => { daysBox.style.display = l.value === "4" ? "" : "none"; };
  l.onchange = syncDays; syncDays();

  const add = (label, fn) => { const b = document.createElement("button"); b.textContent = label; b.onclick = fn; box.appendChild(b); };
  add("Annuler", () => $("dlg").close());
  add("Enregistrer", () => {
    const domain = parseDomains(d.value)[0];
    const minutes = Math.max(0, parseInt(m.value, 10) || 0);
    const level = Number(l.value);
    if (!domain) return;
    const rule = { domain, minutes, level };
    if (level === 4) {
      const n = Math.max(1, parseInt(days.value, 10) || 1);
      rule.lockUntil = Math.max(Date.now() + n * DAY, old && old.level === 4 ? old.lockUntil || 0 : 0);
    }
    $("dlg").close();
    const others = (state.rules || []).filter((x) => x.domain !== domain);
    const commit = () => saveRules([...others, rule]);

    if (old) {
      const looser = rule.minutes > old.minutes || rule.level < ruleLevel(old);
      if (looser && ruleLocked(old))
        return dialog("Cette limite est verrouillée : on peut seulement la durcir.\n" + lockLabel(old), [["OK"]]);
      if (old.level === 5) rule.level = 5;
      if (looser && loosenDelay(old))
        return dialog(`Tu veux vraiment assouplir la limite sur ${domain} ?\nPrends ces ${loosenDelay(old)} secondes pour y réfléchir.`,
          [["Annuler"], ["Oui", () => confirmLevel5(rule, old, commit), loosenDelay(old)]]);
    }
    confirmLevel5(rule, old, commit);
  });
  $("dlg").showModal();
}

function confirmLevel5(rule, old, commit) {
  if (rule.level !== 5 || (old && old.level === 5)) return commit();
  dialog(`⚠️ ATTENTION\n\nLa limite sur ${rule.domain} (${rule.minutes} min/jour) sera verrouillée DÉFINITIVEMENT.\nTu pourras seulement la durcir, jamais l'assouplir ni la supprimer depuis l'extension. Il n'y a pas de retour en arrière.`,
    [["Annuler"], ["Verrouiller définitivement", commit]]);
}

$("addRule").onclick = () => ruleDialog(null);

// ---------- Filtres ----------

const FILTERS = [
  { key: "games", lock: "filter:games", title: "Bloquer les sites de jeux",
    why: "Steam, Epic, Roblox, Poki, Twitch… (même liste que l'appli Android)." },
  { key: "web", lock: "filter:web", title: "Filtre web",
    why: "Refuse les sites adultes (Cloudflare for Families), ou applique ton profil NextDNS (tes listes et catégories)." },
];
const isFirefox = typeof browser !== "undefined";

function renderFilters() {
  const box = $("filters"); box.innerHTML = "";
  for (const f of FILTERS) {
    const on = !!state[f.key];
    const row = document.createElement("div"); row.className = "row";
    row.innerHTML = `<b></b><small></small><div class="lock"></div>`;
    row.querySelector("b").textContent = f.title;
    let why = f.why;
    if (f.key === "web") {
      why += " Serveur : " + (state.nextdns ? "profil NextDNS " + state.nextdns : "Cloudflare for Families") + ".";
      if (!isFirefox) why += " ⚠️ Disponible sur Firefox seulement : sur Chrome, règle le DNS de l'ordinateur.";
    }
    row.querySelector("small").textContent = why;
    row.querySelector(".lock").textContent = on ? lockText(f.lock) : "";
    const toggle = document.createElement("button");
    toggle.textContent = on ? "Activé" : "Activer";
    if (on) toggle.classList.add("on");
    toggle.onclick = () => {
      if (!on) return save({ [f.key]: true });
      if (isLocked(f.lock)) return dialog("Ce filtre est verrouillé.\n" + lockText(f.lock), [["OK"]]);
      friction("désactiver « " + f.title + " »", () => save({ [f.key]: false }));
    };
    row.appendChild(toggle);
    if (on) {
      const lock = document.createElement("button");
      lock.textContent = isLocked(f.lock) ? "🔒 Prolonger" : "🔒 Verrouiller";
      lock.disabled = lockUntil(f.lock) === -1;
      lock.onclick = () => lockDialog(f.lock);
      row.appendChild(lock);
    }
    if (f.key === "web") {
      const server = document.createElement("button");
      server.textContent = "Changer de serveur";
      server.onclick = serverDialog;
      row.appendChild(server);
    }
    box.appendChild(row);
  }
}

function serverDialog() {
  $("dlgText").textContent = "Identifiant de ton profil NextDNS (6 caractères, ex. a7be44). Laisse vide pour Cloudflare for Families.";
  const box = $("dlgButtons"); box.innerHTML = "";
  const input = document.createElement("input"); input.type = "text"; input.value = state.nextdns || "";
  input.style.cssText = "width:120px;margin-bottom:12px";
  box.append(input, document.createElement("br"));
  const add = (label, fn) => { const b = document.createElement("button"); b.textContent = label; b.onclick = fn; box.appendChild(b); };
  add("Annuler", () => $("dlg").close());
  add("Enregistrer", () => {
    const id = input.value.trim().toLowerCase();
    if (id && !/^[a-z0-9]{6}$/.test(id)) return;
    $("dlg").close();
    if (id === (state.nextdns || "")) return;
    if (state.web && isLocked("filter:web"))
      return dialog("Le filtre web est verrouillé : impossible de changer de serveur.\n" + lockText("filter:web"), [["OK"]]);
    const go = () => save({ nextdns: id || null });
    if (!state.web) return go();
    friction("changer le serveur du filtre web", go);
  });
  $("dlg").showModal();
}

$("saveAllow").onclick = () => {
  const next = parseDomains($("allow").value);
  const added = next.filter((d) => !(state.allow || []).includes(d));
  if (!added.length) return save({ allow: next });
  const locked = ["filter:web", "filter:games", "deny"].filter(isLocked);
  if (locked.length) {
    $("allow").value = (state.allow || []).join("\n");
    return dialog("Un filtre est verrouillé : impossible d'ajouter des sites à la liste blanche.", [["OK"]]);
  }
  friction("autoriser " + added.join(", "), () => save({ allow: next }));
};

chrome.storage.local.get(null, (s) => { state = s; render(); });
chrome.storage.onChanged.addListener(() => chrome.storage.local.get(null, (s) => { state = s; render(); }));

// Les navigateurs n'activent pas les extensions en navigation privée sans accord : on prévient.
try {
  chrome.extension.isAllowedIncognitoAccess((ok) => { if (!ok) $("privateWarn").style.display = ""; });
} catch (e) {}
