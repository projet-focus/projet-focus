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

chrome.storage.local.get(null, (s) => { state = s; render(); });
chrome.storage.onChanged.addListener(() => chrome.storage.local.get(null, (s) => { state = s; render(); }));
