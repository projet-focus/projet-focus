// Arrière-plan de l'extension : mêmes règles que l'appli Android.
//  - liste noire, liste blanche, sites de jeux (règles du navigateur, instantanées) ;
//  - filtre web anti-adulte (Cloudflare for Families) ou profil NextDNS — Firefox seulement ;
//  - temps passé par site, limites, niveaux et friction.

const api = globalThis.browser || globalThis.chrome;

const GAMES = [
  // Plateformes et boutiques de jeux
  "steampowered.com", "steamcommunity.com", "epicgames.com", "fortnite.com",
  "gog.com", "itch.io", "battle.net", "blizzard.com", "ea.com", "ubisoft.com",
  "rockstargames.com", "riotgames.com", "leagueoflegends.com", "playvalorant.com",
  "minecraft.net", "roblox.com", "rbxcdn.com", "supercell.com", "king.com",
  "garena.com", "xbox.com", "playstation.com", "nintendo.com",
  // Jeux en ligne dans le navigateur
  "poki.com", "crazygames.com", "miniclip.com", "y8.com", "friv.com",
  "kongregate.com", "armorgames.com", "addictinggames.com", "coolmathgames.com",
  "agame.com", "jeux.fr", "jeu.fr", "jeuxvideo.com", "gameflare.com",
  // Streaming de jeux
  "twitch.tv",
];

const SESSION_GAP = 5 * 60 * 1000;   // comme sur Android : 5 min d'absence = nouvelle session
const TICK = 15 * 1000;              // le temps est compté par tranches de 15 s

const matches = (host, domain) => host === domain || host.endsWith("." + domain);
const today = () => new Date().toLocaleDateString("sv-SE");   // AAAA-MM-JJ, heure locale

// ---------- Listes : règles du navigateur ----------

async function syncLists() {
  const { deny = [], allow = [], games = false } = await api.storage.local.get(["deny", "allow", "games"]);
  const old = await api.declarativeNetRequest.getDynamicRules();
  const redirect = (reason) => ({
    type: "redirect", redirect: { extensionPath: "/blocked.html?r=" + reason },
  });
  const rules = [];
  let id = 1;
  // Priorité, comme sur NextDNS : liste blanche > liste noire > sites de jeux.
  if (allow.length) rules.push({ id: id++, priority: 3, action: { type: "allow" },
    condition: { requestDomains: allow, resourceTypes: ["main_frame"] } });
  if (deny.length) rules.push({ id: id++, priority: 2, action: redirect("deny"),
    condition: { requestDomains: deny, resourceTypes: ["main_frame"] } });
  if (games) rules.push({ id: id++, priority: 1, action: redirect("games"),
    condition: { requestDomains: GAMES, resourceTypes: ["main_frame"] } });
  await api.declarativeNetRequest.updateDynamicRules({
    removeRuleIds: old.map((r) => r.id), addRules: rules,
  });
}
api.runtime.onInstalled.addListener(syncLists);
api.runtime.onStartup.addListener(syncLists);
api.storage.onChanged.addListener((c) => {
  if (c.deny || c.allow || c.games) syncLists();
  if (c.web || c.nextdns || c.allow) dnsCache.clear();
});

// ---------- Filtre web (Firefox) : on demande au serveur filtrant si le site est bloqué ----------

const dnsCache = new Map();   // domaine -> { blocked, until }

function dnsQuery(name) {
  // Requête DNS « A » au format standard (RFC 1035), envoyée en DNS-over-HTTPS (RFC 8484).
  const bytes = [0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0];
  for (const label of name.split(".")) {
    const l = [...new TextEncoder().encode(label)];
    bytes.push(l.length, ...l);
  }
  bytes.push(0, 0, 1, 0, 1);
  return btoa(String.fromCharCode(...bytes)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function dnsBlocked(buf) {
  const b = new Uint8Array(buf);
  const rcode = b[3] & 0x0f;
  if (rcode === 3) return true;                      // NXDOMAIN : domaine refusé
  const answers = (b[6] << 8) | b[7];
  // On saute la question, puis on lit les réponses : une adresse 0.0.0.0 = bloqué.
  let i = 12;
  while (b[i] !== 0) i += b[i] + 1;
  i += 5;
  for (let n = 0; n < answers && i < b.length; n++) {
    if ((b[i] & 0xc0) === 0xc0) i += 2; else { while (b[i] !== 0) i += b[i] + 1; i++; }
    const type = (b[i] << 8) | b[i + 1];
    const len = (b[i + 8] << 8) | b[i + 9];
    i += 10;
    if (type === 1 && len === 4 && b[i] === 0 && b[i + 1] === 0 && b[i + 2] === 0 && b[i + 3] === 0) return true;
    i += len;
  }
  return false;
}

async function siteBlockedByFilter(host) {
  const hit = dnsCache.get(host);
  if (hit && hit.until > Date.now()) return hit.blocked;
  const { nextdns } = await api.storage.local.get("nextdns");
  const server = nextdns
    ? "https://dns.nextdns.io/" + nextdns
    : "https://family.cloudflare-dns.com/dns-query";
  let blocked = false;
  try {
    const ctrl = new AbortController();
    const t = setTimeout(() => ctrl.abort(), 3000);
    const res = await fetch(server + "?dns=" + dnsQuery(host), {
      headers: { accept: "application/dns-message" }, signal: ctrl.signal,
    });
    clearTimeout(t);
    blocked = res.ok && dnsBlocked(await res.arrayBuffer());
  } catch (e) {
    // Serveur injoignable : on laisse passer plutôt que de casser la navigation.
  }
  dnsCache.set(host, { blocked, until: Date.now() + 10 * 60 * 1000 });
  return blocked;
}

if (api.webRequest && api.webRequest.onBeforeRequest && globalThis.browser) {
  try {
    api.webRequest.onBeforeRequest.addListener(async (details) => {
      const { web = false, allow = [] } = await api.storage.local.get(["web", "allow"]);
      if (!web) return {};
      const host = new URL(details.url).hostname;
      if (!host || allow.some((d) => matches(host, d))) return {};
      if (await siteBlockedByFilter(host)) {
        return { redirectUrl: api.runtime.getURL("blocked.html?r=filter") };
      }
      return {};
    }, { urls: ["http://*/*", "https://*/*"], types: ["main_frame"] }, ["blocking"]);
  } catch (e) {
    // Navigateur sans filtrage bloquant (Chrome) : le filtre web passe par le DNS de l'ordinateur.
  }
}

// ---------- Temps passé, limites, niveaux, friction ----------

async function ruleFor(host) {
  const { rules = [] } = await api.storage.local.get("rules");
  return rules
    .filter((r) => matches(host, r.domain))
    .sort((a, b) => b.domain.length - a.domain.length)[0] || null;
}

function effectiveLevel(rule) {
  // Un verrou temporaire expiré se comporte comme la friction (niveau 3), comme sur Android.
  if (rule.level === 4 && !(rule.lockUntil > Date.now())) return 3;
  return rule.level;
}

async function usedToday(domain) {
  const { usage = {} } = await api.storage.local.get("usage");
  return (usage[today()] || {})[domain] || 0;
}

async function addUsage(domain, ms) {
  const { usage = {} } = await api.storage.local.get("usage");
  const day = today();
  const kept = { [day]: usage[day] || {} };   // on ne garde que la journée en cours
  kept[day][domain] = (kept[day][domain] || 0) + ms;
  await api.storage.local.set({ usage: kept });
}

// Sessions (pour ne pas refaire la friction à chaque page) : gardées jusqu'à la fermeture du navigateur.
const memorySessions = {};
async function getSessions() {
  try { return (await api.storage.session.get("sessions")).sessions || {}; }
  catch (e) { return memorySessions; }
}
async function sessionAlive(domain) {
  const sessions = await getSessions();
  return !!sessions[domain] && Date.now() - sessions[domain] < SESSION_GAP;
}
async function touchSession(domain) {
  const sessions = await getSessions();
  sessions[domain] = Date.now();
  memorySessions[domain] = sessions[domain];
  try { await api.storage.session.set({ sessions }); } catch (e) {}
}

api.runtime.onMessage.addListener((msg, sender, reply) => {
  (async () => {
    const rule = await ruleFor(msg.host || "");
    if (!rule) return reply({ action: "ok" });
    const level = effectiveLevel(rule);
    const used = await usedToday(rule.domain);
    const limit = rule.minutes * 60 * 1000;

    if (msg.type === "tick") {
      await addUsage(rule.domain, TICK);
      await touchSession(rule.domain);
    }
    if (msg.type === "approve") await touchSession(rule.domain);

    if (level >= 2 && used >= limit) {
      return reply({ action: "block", domain: rule.domain, minutes: rule.minutes });
    }
    if (level >= 3 && !(await sessionAlive(rule.domain))) {
      return reply({ action: "friction", domain: rule.domain, used });
    }
    reply({ action: "ok", domain: rule.domain, used });
  })();
  return true;   // réponse asynchrone
});
