// Liste noire personnelle : chaque domaine (et ses sous-domaines) renvoie vers la page de blocage.
async function syncDenyList() {
  const { deny = [] } = await chrome.storage.local.get("deny");
  const old = await chrome.declarativeNetRequest.getDynamicRules();
  const rules = deny.map((domain, i) => ({
    id: i + 1,
    priority: 1,
    action: { type: "redirect", redirect: { extensionPath: "/blocked.html" } },
    condition: { requestDomains: [domain], resourceTypes: ["main_frame"] },
  }));
  await chrome.declarativeNetRequest.updateDynamicRules({
    removeRuleIds: old.map((r) => r.id),
    addRules: rules,
  });
}
chrome.runtime.onInstalled.addListener(syncDenyList);
chrome.runtime.onStartup.addListener(syncDenyList);
chrome.storage.onChanged.addListener((c) => { if (c.deny) syncDenyList(); });
