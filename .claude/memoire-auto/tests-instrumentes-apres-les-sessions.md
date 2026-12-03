---
name: tests-instrumentes-apres-les-sessions
description: "Quand plusieurs sessions développent en parallèle, aucune ne lance les tests instrumentés : ils passent une fois, quand toutes ont fini"
metadata:
  type: feedback
---

Pendant une vague de sessions parallèles, chaque session s'arrête aux gates JVM (tests unitaires, lint, compilation des tests instrumentés) et ne lance ni `connectedDebugAndroidTest` ni l'émulateur. Les tests instrumentés de toutes les branches passent en une fois, quand toutes les sessions ont terminé.

**Why:** Franck l'a demandé le 2026-11-30 « pour aller plus vite dans le dev ». Le même jour, l'émulateur partagé a bloqué la file Gradle de la machine, puis s'est fermé en plein lancement : chaque session attendait l'émulateur au lieu de coder.

**How to apply:** au compte rendu, dire « tests instrumentés non lancés, en attente de la fin de la vague » plutôt que de les lancer. Celle qui orchestre les lance à la fin, sur la tablette ou l'émulateur ([[instrumented-tests-on-dev-tablet]]).
