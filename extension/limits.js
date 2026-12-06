// Sur chaque site : limites de temps et friction (niveaux 2 à 5), comme l'appli Android.
(() => {
  if (window.top !== window) return;          // seulement la page principale, pas les cadres
  const api = globalThis.browser || globalThis.chrome;
  const host = location.hostname;
  if (!host) return;

  let frictionShown = false;

  function ask(type) {
    return new Promise((resolve) => {
      try { api.runtime.sendMessage({ type, host }, (r) => resolve(r || { action: "ok" })); }
      catch (e) { resolve({ action: "ok" }); }
    });
  }

  function handle(r) {
    if (r.action === "block") {
      location.replace(api.runtime.getURL(
        "blocked.html?r=time&d=" + encodeURIComponent(r.domain) + "&m=" + r.minutes));
    } else if (r.action === "friction") {
      showFriction(r);
    }
  }

  function showFriction(r) {
    if (frictionShown) return;
    frictionShown = true;
    document.querySelectorAll("video, audio").forEach((m) => m.pause());
    const host = document.createElement("div");
    host.style.cssText = "position:fixed;inset:0;z-index:2147483647";
    const shadow = host.attachShadow({ mode: "closed" });
    const minutes = Math.round((r.used || 0) / 60000);
    shadow.innerHTML = `
      <style>
        .bg{position:fixed;inset:0;background:#14181f;color:#e6e6e6;display:flex;align-items:center;
            justify-content:center;font:17px/1.5 system-ui,sans-serif;text-align:center;padding:24px}
        h1{font-size:26px;margin:0 0 8px} p{color:#9aa3ad;margin:0 0 24px;max-width:420px}
        button{font:inherit;border:0;border-radius:10px;padding:12px 18px;margin:6px;cursor:pointer;
               background:#2b3440;color:#e6e6e6}
        button.go{background:#3a7bd5} button:disabled{opacity:.5;cursor:default}
      </style>
      <div class="bg"><div>
        <h1></h1>
        <p></p>
        <button class="no">Non, je ferme</button>
        <button class="go" disabled>Oui, ouvrir (10 s)</button>
      </div></div>`;
    shadow.querySelector("h1").textContent = `Tu veux vraiment ouvrir ${r.domain} ?`;
    shadow.querySelector("p").textContent =
      `Déjà ${minutes} min aujourd'hui. Prends ces 10 secondes pour y réfléchir.`;
    (document.body || document.documentElement).appendChild(host);
    const go = shadow.querySelector(".go");
    let left = 10;
    const t = setInterval(() => {
      left--;
      go.textContent = left > 0 ? `Oui, ouvrir (${left} s)` : "Oui, ouvrir";
      if (left <= 0) { go.disabled = false; clearInterval(t); }
    }, 1000);
    go.onclick = async () => { await ask("approve"); host.remove(); frictionShown = false; };
    shadow.querySelector(".no").onclick = () => {
      if (history.length > 1) history.back(); else location.replace("about:blank");
    };
    // Tant que la friction est affichée, rien ne joue derrière.
    const mute = setInterval(() => {
      if (!host.isConnected) return clearInterval(mute);
      document.querySelectorAll("video, audio").forEach((m) => m.pause());
    }, 500);
  }

  ask("status").then(handle);
  // Toutes les 15 s, si la page est vraiment regardée : on compte le temps et on revérifie la limite.
  setInterval(() => {
    if (document.hidden || frictionShown) return;
    ask("tick").then(handle);
  }, 15000);
})();
