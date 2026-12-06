// Fabrique projet-focus.user.js (pour l'appli Userscripts sur iPhone, iPad et Mac)
// à partir du code de l'extension : mêmes blocages, mis à jour automatiquement.
// Usage : node apple/build-userscript.js > projet-focus.user.js
const fs = require("fs");
const path = require("path");
const ext = path.join(__dirname, "..", "extension");
const blocks = fs.readFileSync(path.join(ext, "blocks.js"), "utf8");
let content = fs.readFileSync(path.join(ext, "content.js"), "utf8");
const manifest = JSON.parse(fs.readFileSync(path.join(ext, "manifest.json"), "utf8"));

// Les réglages viennent du haut du script au lieu du stockage de l'extension.
content = content
  .replace(/chrome\.storage\.local\.get\(null, apply\);\s*\n\s*chrome\.storage\.onChanged\.addListener\([^\n]*\n/,
    "apply({ blocks: PF_ACTIVE });\n");
if (content.includes("chrome.")) throw new Error("content.js utilise encore chrome.* : adapter le générateur");

const hosts = [...new Set(manifest.content_scripts[0].matches)];
const header = [
  "// ==UserScript==",
  "// @name         Projet Focus",
  "// @version      " + manifest.version,
  "// @description  Garder la fonction utile des sites, couper ce qui capte l'attention.",
  "// @homepageURL  https://github.com/projet-focus/projet-focus",
  ...hosts.map((h) => "// @match        " + h),
  "// @run-at       document-start",
  "// ==/UserScript==",
].join("\n");

const config = `
// ----- RÉGLAGES : mets true pour activer un blocage, false pour le désactiver -----
const PF_ACTIVE = {
  youtube_no_shorts: true,            // YouTube sans Shorts
  youtube_no_home: true,              // YouTube sans recommandations
  youtube_long_only: false,           // YouTube : vidéos de 20 min et plus seulement
  linkedin_useful_only: true,         // LinkedIn sans fil, vidéos ni jeux
  instagram_messages_only: true,      // Instagram : messagerie seulement
  tiktok_inbox_only: true,            // TikTok : messages seulement
  facebook_messages_only: true,       // Facebook : messages seulement
  discord_servers_no_media: true,     // Discord : serveurs sans médias
  telegram_channels_text_only: true,  // Telegram : chaînes sans médias
  telegram_text_only: false,          // Telegram : texte seul partout
  whatsapp_no_updates: true,          // WhatsApp sans Actus
  snapchat_chat_only: true,           // Snapchat : chat seulement
};
// ---------------------------------------------------------------------------------
`;
process.stdout.write(header + "\n" + config + "\n" + blocks + "\n" + content);
