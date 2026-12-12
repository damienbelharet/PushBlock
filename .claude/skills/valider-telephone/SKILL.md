---
name: valider-telephone
description: Installe PushBlock DEV sur le Pixel 8 Pro de Damien, vérifie le service d'accessibilité et fait les captures (et vidéos si demandé) de validation à ×1,3. À utiliser à chaque validation sur téléphone.
---

# Validation sur le téléphone

Téléphone : Pixel 8 Pro, Android 17, police déjà à ×1,3. On la LIT, on ne la change jamais.

Validation allégée : seulement ce qui arrive vraiment aux utilisateurs (séance guidée courte + usage normal). Les cas rares, la triche et les cas limites se testent en JVM, pas sur le téléphone.

INTERDIT : `font_scale`, `wm density`, `wm size`, réglages d'accessibilité par adb, `appops`, force-stop / kill de PushBlock, `uiautomator dump`, `KEYCODE_BACK` / `KEYCODE_HOME`.

1. adb devices. Vide ou « offline » : suivre le paragraphe ci-dessous (téléphone sans fil).

   Téléphone connecté sans fil via son partage de connexion (`adb tcpip 5555` fait en USB, valable jusqu’au redémarrage du téléphone). Si `adb devices` est vide ou « offline » : demande à Damien de réactiver le partage de connexion (ne cherche pas d’autre moyen), puis lance :
   `adb connect $(ip route | awk '/default/ {print $3; exit}'):5555 && adb devices`
   (équivalent de l’alias `adbhot` de Damien). Après un redémarrage du téléphone : Damien doit rebrancher l’USB et refaire `adb tcpip 5555`.
2. Installer : `./gradlew installDebug --max-workers=1` (`./gradlew --stop` avant si une suite de tests vient de tourner).
3. Attendre 10 s, puis `adb shell dumpsys accessibility` : PushBlock DEV doit être dans « Bound services » et « Crashed services » doit être vide. S'il n'est pas lié après 10 s de plus : s'arrêter et dire « réactive l'accessibilité ».
4. Lire (sans modifier) `adb shell settings get system font_scale` et le noter dans le rapport.
5. Ouvrir PushBlock DEV si besoin avec `am start` (jamais de force-stop). Avant CHAQUE tap : `adb shell dumpsys window | grep mCurrentFocus` doit montrer PushBlock DEV. Sinon, s'arrêter et comprendre pourquoi.
6. Si la séance demande un scénario d'usage normal difficile à provoquer (XP, montée de niveau, écran de fin…), passer par le panneau développeur (7 appuis sur « PushBlock ») : ses boutons de scénario n'écrivent pas l'XP réelle. Ne jamais modifier l'XP réelle sans que Damien l'ait demandé.
7. Captures : `adb exec-out screencap -p > docs/ref/<chantier>/telephone/<nom>_x1_3.png`. Vidéos (si demandées) : `adb shell screenrecord --time-limit 15 /sdcard/<nom>.mp4`, puis `adb pull` vers `docs/ref/<chantier>/telephone/` (les .mp4 sont ignorés par git).
8. Regarder chaque capture avant de la déclarer conforme. Pour une vidéo : planche de vignettes (5 à 6 images par seconde).
9. Refaire la vérification du point 3 à la fin de la séance.
10. Rapport : ce qui est vu et conforme, ce qui ne l'est pas, ce que Damien doit vérifier à la main (TalkBack, vibrations, ressenti), liste des fichiers produits.
