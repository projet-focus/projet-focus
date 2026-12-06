// S'exécute sur les sites concernés : redirige les pages interdites et masque les zones à éviter.
(() => {
  const host = location.hostname;
  const mine = PF_BLOCKS.filter((b) => host === b.host || host.endsWith("." + b.host));
  if (!mine.length) return;

  let active = [];
  const style = document.createElement("style");

  function apply(state) {
    active = mine.filter((b) => state.blocks && state.blocks[b.id]);
    if (active.some((b) => b.id === "youtube_long_only")) {
      const shorts = mine.find((b) => b.id === "youtube_no_shorts");
      if (shorts && !active.includes(shorts)) active.push(shorts);
    }
    attach();
    check();
  }

  // La page peut ne pas exister encore (tout début du chargement) : on réessaie.
  function attach() {
    const parent = document.head || document.documentElement;
    if (!parent) return setTimeout(attach, 10);
    if (!style.isConnected) parent.appendChild(style);
  }

  // Les zones à masquer peuvent dépendre de la page (ex. Discord : serveurs seulement).
  function updateStyle() {
    const sel = active.filter((b) => !b.when || b.when()).flatMap((b) => b.hide);
    const css = sel.length ? sel.join(",\n") + " { display: none !important; }" : "";
    if (style.textContent !== css) style.textContent = css;
  }

  function check() {
    attach();
    updateStyle();
    for (const b of active) {
      const to = b.redirect(new URL(location.href)) || (b.check && b.check());
      if (to) {
        const v = document.querySelector("video");
        if (v) v.pause();
        location.replace(to);
        return;
      }
    }
  }

  chrome.storage.local.get(null, apply);
  chrome.storage.onChanged.addListener(() => chrome.storage.local.get(null, apply));
  // Ces sites changent de page sans recharger : on revérifie régulièrement.
  setInterval(check, 500);
})();
