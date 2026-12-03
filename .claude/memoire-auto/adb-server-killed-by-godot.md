---
name: adb-server-killed-by-godot
description: "Un test instrumenté en échec sans message (<failure></failure>) ou une instrumentation coupée sans statut = serveur adb tué par un import Godot d'une autre session, pas un test instable"
metadata:
  type: reference
---

Le serveur adb (tcp:5037) est unique sur la machine. Godot 4.7.2 lance `adb kill-server` en sortant (réglage d'éditeur `export/android/shutdown_adb_on_exit`, vrai par défaut, absent de `~/.config/godot/editor_settings-4.7.tres`), même en `--headless --import`. Toute instrumentation en cours perd alors sa connexion : Gradle écrit un `<failure></failure>` vide, `am instrument` s'arrête net sans `INSTRUMENTATION_CODE`.

Prouvé le 2026-12-03 (TODO-71, `SettingsDialogTest`) : 40 passes du test seul et 9 passes de la classe sur 10 vertes ; la 10ᵉ coupée à 20:09:53, quand l'import Godot de topdown-felony a tué adb. Le journal en garde environ 340 depuis le 2026-11-25.

**How to apply:**
- Avant de chercher une instabilité dans un test instrumenté qui échoue sans message, lire `/tmp/adb.1000.log` à l'heure de l'échec : `adb server killed by remote request` suivi d'un `blame_kill.cpp` qui nomme le processus tueur. S'il y est, relancer le test, ne rien corriger.
- Le remède est côté Godot (`export/android/shutdown_adb_on_exit = false`) : à proposer à Franck, il touche tous ses projets Godot.

Voir [[tests-instrumentes-emulateur-seul]].
