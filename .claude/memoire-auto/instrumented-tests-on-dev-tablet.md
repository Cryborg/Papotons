---
name: instrumented-tests-on-dev-tablet
description: "connectedAndroidTest permis sur la tablette Galaxy Tab A9+ (SM-X210) quand elle est branchée : appareil de dev, sans données à garder ; sinon l'émulateur"
metadata:
  type: feedback
  modified: 2026-12-03
---

Les tests instrumentés peuvent tourner sur la tablette Galaxy Tab A9+ (SM-X210) quand elle est branchée : c'est l'appareil de dev de Franck, il n'y a aucune donnée à garder dessus. Sans elle, l'émulateur (`ANDROID_SERIAL=emulator-5554`, AVD `Medium_Phone_API_37.0`, lancé sans fenêtre). Le Pixel 7 Pro reste hors des tests.

**Why:** le 2026-12-03, Franck a levé l'ancienne règle « émulateur seul, la tablette porte les vraies grilles d'un enfant » : la tablette est vide, et y lancer les tests est plus efficace.

**How to apply:**
- Tablette branchée : `connectedDebugAndroidTest` dessus, sans `ANDROID_SERIAL`. La réveiller d'abord (`adb shell input keyevent KEYCODE_WAKEUP`) : en veille, tous les tests Compose échouent sur « No compose hierarchies found ».
- Plusieurs classes : un appel par classe (`-Pandroid.testInstrumentationRunnerArguments.class=<classe>`), puis compter les `classname` du XML de `app/build/outputs/androidTest-results/connected/debug/`. Le 2026-12-03, `class=A,B,C` passé par la file Gradle n'a lancé que A, avec un BUILD SUCCESSFUL.
- Suite complète avec `timeout 580` devant, pour qu'un test bloqué ne fige pas la session ; aucune autre commande adb vers l'appareil pendant la suite.
- Un échec sans message (`<failure></failure>`) : voir d'abord [[adb-server-killed-by-godot]].
