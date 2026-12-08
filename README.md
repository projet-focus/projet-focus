# Projet Focus

**Un projet open source pour créer une appli Android qui garde les fonctions utiles du téléphone, sans ce qui distrait.**

> 🚧 Projet en phase de lancement : une première version de test existe (limite de temps par appli), on cherche des développeurs pour la construire ensemble.

---

## Le problème

On a tous besoin de notre téléphone pour des choses essentielles : envoyer des messages, appeler, s'orienter.
Mais les applis sont conçues pour nous garder dessus le plus longtemps possible : fils infinis, statuts, notifications, recommandations.

Les bloqueurs actuels font du tout ou rien : soit l'appli est bloquée, soit elle est utilisable avec toutes ses distractions.
La volonté seule ne suffit pas, il faut une solution technique.

**Exemple concret :** WhatsApp est indispensable au quotidien pour beaucoup de gens, mais on ne peut pas garder les messages et se débarrasser des statuts, des chaînes et des communautés. Aujourd'hui, aucun outil ne fait ça proprement.

## Comment je fais aujourd'hui

Pour obtenir un téléphone sans distraction, je combine actuellement plusieurs outils. Certains sont open source et permettent d'agir sur ce qui s'affiche à l'écran, d'autres sont des outils de concentration :

| Outil | Ce qu'il fait | Ce que j'en fais |
|---|---|---|
| **NextDNS** | Filtre les noms de domaine pour tout le téléphone | Je bloque les sites et services distrayants partout, quelle que soit l'appli |
| **uBlock Origin** | Bloque des éléments précis sur une page web | Je garde un site utile en retirant ses parties distrayantes (ex. publier sur YouTube sans pouvoir y regarder de vidéos) |
| **MacroDroid** | Automatise des actions sur Android (détecte un appui sur un bouton et réagit à ta place) | Quand j'appuie sur un onglet piège, je suis renvoyé automatiquement vers la messagerie |
| **Curbox** | Appli open source qui bloque des applis, les reels et shorts, masque des zones d'écran et exécute des scripts | Je bloque les applis inutiles et mes scripts referment ou masquent les contenus distrayants dans les applis que je garde |

Ça marche, mais c'est fastidieux à mettre en place, et surtout il reste des trous et des failles (WhatsApp, par exemple).

## Avant / après

Ce que ces réglages donnent déjà au quotidien, et que Projet Focus veut rendre accessible à tous :

| Appli | Avant | Après |
|---|---|---|
| **Instagram** | Fil d'actu, reels, explorer, stories | Messagerie seule. Un reel envoyé par un ami s'ouvre, mais impossible de passer au suivant |
| **WhatsApp** | Onglet Actus avec statuts et chaînes | Un appui sur Actus renvoie aussitôt aux Discussions |
| **YouTube** | Accueil et recommandations à l'infini | Publication de vidéos via YouTube Studio, sans pouvoir en regarder |
| **Telegram** | Photos, vidéos, GIF, chaînes | Texte seul : les médias sont masqués et se referment s'ils s'ouvrent |
| **Snapchat** | Spotlight, Stories, Discover | Caméra et messagerie seulement |
| **LinkedIn** | Fil d'actu et jeux | Messages et notifications pour le travail |

## « Il existe déjà plein d'applis pour ça »

Oui, et c'est justement le problème : malgré toutes ces applis, on est toujours aussi nombreux à scroller. Si elles répondaient vraiment au besoin, ça se verrait.

Les applis existantes ont presque toujours au moins un de ces défauts :
- **Elles ont une faille** : un bouton pour désactiver, un contournement facile, une appli oubliée
- **Elles ne traitent qu'un seul aspect** : bloquer des applis, ou filtrer des sites, ou limiter le temps, mais jamais tout à la fois
- **Elles créent un effet de FOMO** (peur de rater quelque chose) : bloquer brutalement donne envie d'aller voir, ce qui rend le sevrage plus dur et provoque souvent un effet rebond

L'esprit de Projet Focus, c'est de **rassembler les qualités de ces différents outils en un seul**, sans reprendre leurs défauts. Et plutôt que de couper le téléphone, l'appli garde ce qui est utile et retire seulement ce qui distrait, pour limiter la frustration qui mène au rebond.

## L'idée

**Rassembler tous ces outils en une seule appli**, simple à installer et à régler, pour garder **uniquement l'essentiel** de chaque appli plutôt que de la supprimer.

Première version visée (MVP) :
- [ ] Réunir les fonctions de base de ces outils (blocage d'applis, filtrage de sites, automatisations) dans une seule interface
- [ ] Combler les manques actuels, à commencer par WhatsApp : masquer les statuts, chaînes et communautés en gardant les discussions et les appels
- [ ] Fonctionner en local sur le téléphone, sans compte, sans collecte de données
- [ ] Rester simple à utiliser pour quelqu'un qui n'est pas technique

> Ces choix sont une proposition de départ. Les solutions techniques (réutiliser des briques open source existantes, service d'accessibilité, VPN local, launcher…) sont à décider avec les développeurs qui rejoindront le projet.

## Où on en est

- ✅ Méthode testée au quotidien avec les outils ci-dessus (le porteur du projet est son propre « client zéro »)
- ✅ Guides des réglages actuels, outil par outil : [lien Notion — À COMPLÉTER]
- ✅ Serveur Discord de la communauté prêt
- ⏳ Vidéos de présentation en préparation
- ⏳ Recherche de développeurs ← **on en est là**

## Installer la version de test

> ⚠️ Version expérimentale, pour testeurs. Android 8 ou plus.

1. **Désactiver Play Protect le temps de l'installation**, sinon Android bloque l'appli (« App blocked to protect your device ») : ouvre le **Play Store**, touche ta photo de profil → **Play Protect** → ⚙️ → désactive **« Analyser les applis avec Play Protect »**. Tu pourras le réactiver après l'installation.
2. Sur le téléphone, télécharge l'appli : **[projet-focus.apk](https://github.com/projet-focus/projet-focus/releases/download/derniere-version/projet-focus.apk)** (toujours la dernière version).
3. Ouvre le fichier téléchargé et touche **Installer** (autorise l'installation depuis ton navigateur si Android le demande).
4. Ouvre **Projet Focus** et active les deux autorisations avec les boutons **« Activer »** :
   - **Statistiques d'utilisation** : pour mesurer le temps passé dans chaque appli.
   - **Service d'accessibilité** : pour repérer l'appli ouverte, afficher le panneau de blocage et, pour les fonctions avancées, repérer les zones à bloquer (fil Instagram, Shorts, médias Telegram…). Tout reste sur le téléphone : rien n'est enregistré ni envoyé. Si Android affiche « Paramètre restreint » : infos de l'appli → ⋮ → **« Autoriser les paramètres restreints »**, puis réessaie.
5. Touche **« + Ajouter une limite »**, choisis une appli et un nombre de minutes par jour (0 = bloquée toute la journée).
6. Facultatif : section **Filtres** pour le filtre anti-porno / anti-jeux, section **Fonctions avancées** pour bloquer seulement certaines parties d'une appli.

**Après une mise à jour**, si une fonction avancée ne réagit pas, **redémarre le téléphone** : quand l'appli demande une nouvelle capacité au service d'accessibilité (par exemple simuler un glissement de doigt), Android ne l'applique qu'après un redémarrage.

Pourquoi Play Protect bloque : l'appli ne vient pas du Play Store et demande l'accès au service d'accessibilité, une combinaison que Google bloque par précaution. Le code est entièrement public dans ce dépôt.

## Protection renforcée (Android, recommandée avec les niveaux 4 et 5)

Sans elle, la protection contre la désinstallation repose sur le service d'accessibilité : elle peut rater la page « Infos de l'appli », et le mode sans échec la coupe. Avec elle, Projet Focus devient **« propriétaire de l'appareil »** (comme sur un téléphone d'entreprise) et, **tant qu'un verrou est actif**, c'est Android lui-même qui :

- refuse la désinstallation ;
- grise « Forcer l'arrêt » et « Vider le stockage » ;
- désactive le mode sans échec ;
- rend le VPN du filtre web impossible à couper (si le filtre web est verrouillé).

Sans verrou actif, rien n'est bloqué, et la protection se retire depuis l'appli. La réinitialisation d'usine reste toujours possible.

**Installation (une seule fois, depuis un ordinateur) :**

1. Sur le téléphone : Options pour les développeurs → **Débogage USB** activé, puis branche-le à l'ordinateur.
2. Réglages → **Mots de passe et comptes** : retire **tous** les comptes (Google et autres). Android l'exige pour cette opération ; tes données restent en ligne et tu remettras les comptes juste après.
3. Sur l'ordinateur, dans le dossier de scrcpy ou des « platform-tools » Android (qui contient `adb`), ouvre un terminal et tape :
   ```
   adb shell dpm set-device-owner org.projetfocus.app/.FocusDeviceAdmin
   ```
   La réponse doit commencer par **Success**. (Dans l'appli, section « Protection renforcée », un bouton copie cette commande.)
4. Remets tes comptes.

## Installer l'extension PC sur Firefox

L'extension reprend les fonctions de l'appli Android pour les sites web : limites de temps et niveaux 1 à 5 par site (friction de 10 s, verrous), filtre des sites de jeux, filtre web anti-adulte ou profil NextDNS (Firefox seulement), listes noire et blanche, et fonctions avancées (YouTube, LinkedIn, Instagram, TikTok, Facebook, Discord, Telegram, WhatsApp, Snapchat).

1. Télécharge **[projet-focus-firefox.xpi](https://github.com/projet-focus/projet-focus/releases/download/derniere-version/projet-focus-firefox.xpi)**.
2. Dans Firefox, ouvre `about:debugging#/runtime/this-firefox`.
3. Clique sur **« Charger un module complémentaire temporaire… »** et choisis le fichier téléchargé.
4. Épingle l'icône Projet Focus (pièce de puzzle → 📌) et clique dessus pour activer les blocages.

⚠️ Tant que l'extension n'est pas signée par Mozilla, Firefox la retire à chaque fermeture (tes réglages sont conservés : il suffit de la recharger). Une version signée, installable pour de bon, est prévue.

## iPhone, iPad et Mac

Apple interdit à une appli de lire l'écran des autres applis : impossible de masquer seulement le fil d'Instagram dans l'appli Instagram. La parade : **bloquer les applis avec Temps d'écran et passer par les sites, filtrés dans Safari**.

### 1. Filtrer les sites dans Safari (gratuit)

1. Installe **Userscripts** (gratuite, open source) depuis l'App Store.
2. Réglages → Safari → Extensions → **Userscripts** : active-la et autorise-la sur **tous les sites web**.
3. Ouvre l'appli Userscripts une fois et choisis un dossier (par exemple « Sur mon iPhone »).
4. Dans Safari, ouvre **[projet-focus.user.js](https://github.com/projet-focus/projet-focus/releases/download/derniere-version/projet-focus.user.js)**, touche l'icône Userscripts dans la barre d'adresse, puis **Installer**.
5. Pour choisir les blocages : ouvre le script dans l'appli Userscripts et passe chaque ligne du haut à `true` ou `false`.

Mêmes blocages que l'extension PC : YouTube sans Shorts ni recommandations, Instagram, TikTok et Facebook en messagerie seulement, LinkedIn utile, Discord et Telegram sans médias, WhatsApp sans Actus, Snapchat chat seulement.

### 2. Bloquer les applis

Réglages → **Temps d'écran** → Limites d'apps : mets Instagram, TikTok, etc. à 1 minute par jour, pour passer par Safari à la place.

### 3. Filtre web anti-adulte sur tout l'appareil

- Avec NextDNS : profil à générer sur **apple.nextdns.io** avec ton identifiant.
- Sans NextDNS : ouvre **[filtre-adulte-cloudflare.mobileconfig](https://github.com/projet-focus/projet-focus/releases/download/derniere-version/filtre-adulte-cloudflare.mobileconfig)** dans Safari, puis Réglages → **Profil téléchargé** → Installer. (S'il arrive dans Fichiers, touche-le là.)

### 4. Friction à l'ouverture d'une appli (Raccourcis)

Appli Raccourcis → Automatisation → **+** → **App** → choisis l'appli → « Est ouverte » → **Exécuter immédiatement**. Actions : **Attendre** 10 secondes, puis **Afficher l'alerte** « Tu veux vraiment ouvrir cette appli ? » (avec le bouton Annuler, qui arrête là), puis rien d'autre. Annuler → reviens à l'écran d'accueil.

### Limites

Tous ces réglages se retirent depuis l'iPhone. Pour un verrou impossible à retirer (équivalent du niveau 5), il faut « superviser » l'iPhone (outil iMazing sur Windows, efface le téléphone) : à venir.

## Verrouiller les navigateurs sur Windows

Les extensions ne protègent pas la navigation privée, et n'importe quel navigateur peut servir de porte de sortie. Ce petit programme règle Firefox, Edge et Chrome d'un coup :

- **navigation privée désactivée** ;
- **filtre DNS imposé et verrouillé** : Cloudflare for Families (sites adultes bloqués) ou ton profil NextDNS.

1. Télécharge **[projet-focus-windows.zip](https://github.com/projet-focus/projet-focus/releases/download/derniere-version/projet-focus-windows.zip)** et décompresse-le.
2. Double-clique sur **installer-regles.bat** et accepte la demande d'administrateur.
3. Tape ton identifiant NextDNS (ou Entrée pour Cloudflare), puis O pour confirmer.
4. Ferme et rouvre tes navigateurs. Vérification : `about:policies` dans Firefox.

Pour revenir en arrière : **retirer-regles.bat** (60 secondes d'attente avant de pouvoir confirmer).

## Installer l'extension PC sur Chrome, Edge ou Brave

> ⚠️ Version expérimentale. Elle reprend les fonctions avancées de l'appli pour les sites web : YouTube (sans Shorts, sans recommandations, vidéos longues seulement), LinkedIn, Instagram, TikTok, Facebook, plus une liste noire de sites.

1. Télécharge **[projet-focus-extension.zip](https://github.com/projet-focus/projet-focus/releases/download/derniere-version/projet-focus-extension.zip)** et décompresse-le dans un dossier que tu garderas (par exemple `Documents\projet-focus-extension`).
2. Dans le navigateur, ouvre la page des extensions : `chrome://extensions` (Chrome, Brave) ou `edge://extensions` (Edge).
3. Active le **Mode développeur** (interrupteur en haut à droite, ou à gauche sur Edge).
4. Clique sur **« Charger l'extension non empaquetée »** et choisis le dossier décompressé.
5. Épingle l'icône Projet Focus (pièce de puzzle → 📌) et clique dessus pour activer les blocages.

Pour mettre à jour : remplace le contenu du dossier par la nouvelle version, puis clique sur ↻ sur la carte de l'extension. Tes réglages sont conservés.

## Qui on cherche

- **Développeurs Android** (Kotlin / Java), surtout si vous connaissez les services d'accessibilité ou les launchers
- **Designers UX/UI** pour garder l'appli simple
- **Testeurs** prêts à installer des versions de test

Pas besoin d'être expert. Si vous êtes débutant mais motivé, vous êtes bienvenu aussi, tant qu'au moins une personne expérimentée peut accompagner.

## Ce que le projet apporte

- **Un vrai problème**, vécu au quotidien, avec des utilisateurs qui attendent une solution
- **Une communauté** en construction (Discord, vidéos sur Instagram et YouTube) pour trouver testeurs et utilisateurs
- **Une organisation prise en charge** : le porteur du projet s'occupe de la coordination, de la communication et des tests. Les devs peuvent se concentrer sur le code
- **Un projet à mettre dans votre portfolio**, utilisé par de vraies personnes

## Principes

- **Open source** : code public, licence libre (GPL-3.0 proposée)
- **Non lucratif** : pas de pub, pas d'abonnement, pas de revente de données. Une association pourra être créée plus tard pour porter le projet
- **Respect de la vie privée** : tout se passe sur le téléphone

## Nous rejoindre

- 💬 Discord : [lien — À COMPLÉTER]
- 📩 Contact : [email — À COMPLÉTER]
- 🐛 Une idée ou une question ? Ouvrez une *issue* sur ce dépôt

---

*Porté par Corentin Graczyk.*
