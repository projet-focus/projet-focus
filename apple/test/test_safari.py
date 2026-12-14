# Teste le script Safari (projet-focus.user.js) dans le vrai Safari : Mac, puis iPhone (simulateur).
# Les vrais sites sont remplacés par des pages neutres (domaines .pftest), pour tester la logique
# sans dépendre d'internet ni des pages réelles.
import os, sys, time, json
from selenium import webdriver

target = sys.argv[1]            # "mac" ou "iphone"
script = open("projet-focus.user.js", encoding="utf-8").read()
# Les vrais domaines sont remplacés par leurs équivalents de test.
for d in ["youtube", "instagram", "discord", "linkedin", "tiktok"]:
    script = script.replace(f'host: "{d}.com"', f'host: "{d}.pftest"')

opts = webdriver.SafariOptions()
if target == "iphone":
    opts.set_capability("platformName", "iOS")
    opts.set_capability("safari:useSimulator", True)
    opts.set_capability("safari:deviceType", "iPhone")
driver = webdriver.Safari(options=opts)
os.makedirs("captures", exist_ok=True)
results = []

def run(name, url, check):
    driver.get(url)
    driver.execute_script(script)
    time.sleep(2.5)
    ok, detail = check()
    driver.save_screenshot(f"captures/{target}-{name}.png")
    results.append((name, ok, detail))

run("instagram-accueil-vers-messages", "http://www.instagram.pftest/",
    lambda: ("/direct/inbox" in driver.current_url, driver.current_url))
run("youtube-short-vers-lecteur", "http://www.youtube.pftest/shorts/abc123",
    lambda: ("/watch?v=abc123" in driver.current_url, driver.current_url))
run("linkedin-fil-vers-emplois", "http://www.linkedin.pftest/feed/",
    lambda: ("/jobs" in driver.current_url, driver.current_url))
run("discord-serveur-media-masque", "http://discord.pftest/channels/123/456",
    lambda: (driver.execute_script(
        "return getComputedStyle(document.querySelector('.imageWrapper_x')).display") == "none", "display"))
run("discord-prive-media-visible", "http://discord.pftest/channels/@me/456",
    lambda: (driver.execute_script(
        "return getComputedStyle(document.querySelector('.imageWrapper_x')).display") != "none", "display"))
driver.quit()

print(f"\n=== Résultats Safari {target} ===")
for name, ok, detail in results:
    print(("✅" if ok else "❌"), name, "·", detail)
json.dump(results, open(f"captures/{target}-resultats.json", "w"), ensure_ascii=False)
sys.exit(0 if all(r[1] for r in results) else 1)
