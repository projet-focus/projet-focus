// Message adapté à la raison du blocage.
const q = new URLSearchParams(location.search);
const texts = {
  deny: ["Site bloqué", "Ce site est dans ta liste noire Projet Focus."],
  games: ["Les jeux sont bloqués", "Tu as choisi de bloquer les sites de jeux. Fais autre chose de ta soirée 🙂"],
  filter: ["Site filtré", "Ce site est refusé par ton filtre web (contenu adulte ou ta liste NextDNS)."],
  time: ["Temps écoulé", `Tu as utilisé tes ${q.get("m")} minutes du jour sur ${q.get("d")}. À demain !`],
};
const [title, message] = texts[q.get("r")] || texts.deny;
document.getElementById("t").textContent = title;
document.getElementById("m").textContent = message;
