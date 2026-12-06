// Liste des blocages avancés : même logique que l'appli Android.
// Chaque blocage garde la fonction utile du site et coupe ce qui capte l'attention.
// host : site concerné. redirect(url) : renvoie une adresse de remplacement si la page est interdite.
// hide : éléments masqués dans les pages autorisées.
var PF_BLOCKS = [
  {
    id: "youtube_no_shorts",
    host: "youtube.com",
    title: "YouTube sans Shorts",
    why: "Les Shorts et leurs rayons sont masqués ; un lien vers un Short ouvre la vidéo en lecteur classique.",
    redirect: (u) => {
      const m = u.pathname.match(/^\/shorts\/([\w-]+)/);
      return m ? "/watch?v=" + m[1] : null;
    },
    hide: [
      "ytd-reel-shelf-renderer",
      "ytd-rich-shelf-renderer[is-shorts]",
      "ytd-rich-section-renderer:has(ytd-rich-shelf-renderer[is-shorts])",
      "ytd-guide-entry-renderer:has(a[title='Shorts'])",
      "ytd-mini-guide-entry-renderer[aria-label='Shorts']",
      "yt-chip-cloud-chip-renderer:has(yt-formatted-string[title='Shorts'])",
      "ytd-video-renderer:has(a[href^='/shorts/'])",
      "ytd-grid-video-renderer:has(a[href^='/shorts/'])",
      "ytd-rich-item-renderer:has(a[href^='/shorts/'])",
      "grid-shelf-view-model",
      "ytm-shorts-lockup-view-model",
      // site mobile (m.youtube.com, Firefox sur téléphone)
      "ytm-reel-shelf-renderer",
      "ytm-pivot-bar-item-renderer:has(.pivot-shorts)",
      "ytm-rich-item-renderer:has(a[href^='/shorts/'])",
      "ytm-video-with-context-renderer:has(a[href^='/shorts/'])",
      "ytm-rich-section-renderer:has(ytm-shorts-lockup-view-model)",
    ],
  },
  {
    id: "youtube_no_home",
    host: "youtube.com",
    title: "YouTube sans recommandations",
    why: "Page d'accueil, vidéos suggérées à côté du lecteur et écran de fin masqués. La recherche et les abonnements restent.",
    redirect: () => null,
    hide: [
      "ytd-browse[page-subtype='home'] #contents",
      "#related",
      ".ytp-endscreen-content",
      ".ytp-ce-element",
      "ytm-browse:has(ytm-feed-filter-chip-bar-renderer) ytm-rich-grid-renderer",
      "ytm-item-section-renderer[section-identifier='related-items']",
    ],
  },
  {
    id: "youtube_long_only",
    host: "youtube.com",
    title: "YouTube : vidéos de 20 minutes et plus",
    why: "Une vidéo de moins de 20 minutes est arrêtée et renvoie vers les abonnements. Active aussi « YouTube sans Shorts ».",
    redirect: () => null,
    hide: [],
    check: () => {
      if (location.pathname !== "/watch") return null;
      const v = document.querySelector("video");
      if (!v || !isFinite(v.duration) || v.duration === 0) return null;
      // Les publicités ont leur propre durée : on attend la fin de la pub.
      if (document.querySelector(".ad-showing")) return null;
      return v.duration < 20 * 60 ? "/feed/subscriptions" : null;
    },
  },
  {
    id: "linkedin_useful_only",
    host: "linkedin.com",
    title: "LinkedIn : utile seulement",
    why: "Fil d'accueil, vidéos et jeux bloqués : renvoi vers les offres d'emploi. Réseau, messages, notifications et profils restent.",
    redirect: (u) =>
      /^\/(feed\/?$|feed\/\?|video|games)/.test(u.pathname) || u.pathname === "/" ? "/jobs/" : null,
    hide: ["a[href*='/feed/'].global-nav__primary-link", "li:has(> a[href*='/games'])"],
  },
  {
    id: "instagram_messages_only",
    host: "instagram.com",
    title: "Instagram : messagerie seulement",
    why: "Fil, Reels et Explorer renvoient vers les messages. Les profils restent accessibles pour s'abonner ou se désabonner, sans leurs publications.",
    redirect: (u) =>
      u.pathname === "/" || /^\/(explore|reels)(\/|$)/.test(u.pathname) ? "/direct/inbox/" : null,
    hide: [
      "a[href='/explore/']",
      "a[href='/reels/']",
      "a[href='/']:has(svg[aria-label='Home'])",
      "a[href='/']:has(svg[aria-label='Accueil'])",
      // grille des publications sur un profil
      "main header ~ div:has(a[href*='/p/'])",
      "main header ~ div:has(a[href*='/reel/'])",
    ],
  },
  {
    id: "tiktok_inbox_only",
    host: "tiktok.com",
    title: "TikTok : messages seulement",
    why: "Le fil « Pour toi », Explorer et Abonnements renvoient vers les messages.",
    redirect: (u) =>
      u.pathname === "/" || /^\/(foryou|explore|following|live)(\/|$)/.test(u.pathname) ? "/messages" : null,
    hide: [],
  },
  {
    id: "facebook_messages_only",
    host: "facebook.com",
    title: "Facebook : messages seulement",
    why: "Le fil, Watch, Reels et Marketplace renvoient vers Messenger.",
    redirect: (u) =>
      u.pathname === "/" || /^\/(watch|reel|reels|marketplace|gaming)(\/|$)/.test(u.pathname) ? "/messages/" : null,
    hide: [],
  },
  {
    id: "discord_servers_no_media",
    host: "discord.com",
    title: "Discord : serveurs sans médias",
    why: "Dans les salons des serveurs, images, GIF, vidéos et aperçus de liens sont masqués. Le texte reste lisible ; les messages privés gardent leurs médias.",
    redirect: () => null,
    // Seulement dans un serveur : /channels/<serveur>/… (les messages privés sont /channels/@me/…).
    when: () => /^\/channels\/(?!@me)[^/]+/.test(location.pathname),
    hide: [
      "[id^='message-accessories-'] [class*='imageWrapper']",
      "[id^='message-accessories-'] [class*='mosaicItem']",
      "[id^='message-accessories-'] [class*='imageContent']",
      "[id^='message-accessories-'] video",
      "[id^='message-accessories-'] [class*='embedImage']",
      "[id^='message-accessories-'] [class*='embedThumbnail']",
      "[id^='message-accessories-'] [class*='embedVideo']",
      "[id^='message-accessories-'] [class*='gifVideo']",
      "[id^='message-accessories-'] [class*='stickerAsset']",
    ],
  },
  {
    id: "telegram_channels_text_only",
    host: "web.telegram.org",
    title: "Telegram : chaînes sans médias",
    why: "Dans les chaînes, photos, vidéos et aperçus sont masqués ; le texte reste lisible. Conversations privées et groupes gardent leurs médias.",
    redirect: () => null,
    // Une chaîne affiche « abonnés » / « subscribers » sous son nom.
    when: () => /subscriber|abonné/i.test(
      (document.querySelector(".chat-info, .ChatInfo, .MiddleHeader") || {}).textContent || ""),
    hide: [
      ".bubble .attachment", ".bubble .media-container", ".bubble video", ".bubble .webpage .preview",
      ".bubble .album-item",
      ".message-content .media-inner", ".message-content .Album", ".message-content video",
      ".message-content .WebPage .media-inner",
    ],
  },
  {
    id: "telegram_text_only",
    host: "web.telegram.org",
    title: "Telegram : texte seul",
    why: "Photos, vidéos et aperçus sont masqués partout. Les messages restent lisibles.",
    redirect: () => null,
    hide: [
      ".bubble .attachment", ".bubble .media-container", ".bubble video", ".bubble .webpage .preview",
      ".bubble .album-item",
      ".message-content .media-inner", ".message-content .Album", ".message-content video",
      ".message-content .WebPage .media-inner",
    ],
  },
  {
    id: "whatsapp_no_updates",
    host: "web.whatsapp.com",
    title: "WhatsApp sans Actus",
    why: "Les boutons Actus, Statut et Chaînes disparaissent. Discussions et appels restent.",
    redirect: () => null,
    hide: [
      "[aria-label='Actus']", "[aria-label='Updates']",
      "[aria-label='Statut']", "[aria-label='Status']",
      "[aria-label='Chaînes']", "[aria-label='Channels']",
      "button:has([data-icon^='status'])", "button:has([data-icon^='newsletter'])",
      "div[role='button']:has([data-icon^='status'])", "div[role='button']:has([data-icon^='newsletter'])",
    ],
  },
  {
    id: "snapchat_chat_only",
    host: "snapchat.com",
    title: "Snapchat : chat seulement",
    why: "Spotlight, Discover et les Stories publiques renvoient vers le chat (web.snapchat.com).",
    redirect: (u) =>
      u.hostname !== "web.snapchat.com" && /^\/(spotlight|discover|stories|explore)(\/|$)/.test(u.pathname)
        ? "https://web.snapchat.com/" : null,
    hide: [],
  },
];
