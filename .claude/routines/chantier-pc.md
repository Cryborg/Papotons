# Papotons : consignes `chantier-pc`

Lues par la tournée du soir du PC (programme : `~/.claude/scheduled-tasks/programme.md`). Le temps, les lois communes et la forme du compte rendu sont dans `REGLES_COMMUNES.md`, la passe en général (la file, les verdicts, le worktree, les preuves) dans `passes/chantier-pc.md` ; ici, seulement ce qui est propre à Papotons. Écrites le 2026-12-09.

À LIRE avant tout : `CLAUDE.md` (ses cinq invariants : zéro collecte, hors ligne d'abord, une case ne bouge jamais seule, les données ne se perdent pas, le crédit ARASAAC), la mémoire auto (`.claude/memoire-auto/`) et `docs/TODO.md` § Décisions actées, ainsi que le design que l'entrée cite (`docs/designs/`).

TA FILE : celle de la fiche. L'appli sert à des personnes qui ne parlent pas : une case déplacée, un picto perdu ou un geste qui change sous le doigt leur coupe la parole. Dans le doute sur ce que l'utilisateur verra ou devra réapprendre, c'est le verdict 4, avec ta recommandation.

PAS DE FIREBASE : aucun serveur, aucun déploiement (invariant 1).

LA TABLETTE : l'appli vise d'abord des tablettes, en orientation libre. Le poste n'a pas d'émulateur de tablette : au premier besoin, crée-le une fois, sans rien télécharger, sur l'image système déjà installée :
    ~/Android/Sdk/cmdline-tools/latest/bin/avdmanager create avd -n Papotons_Tablette -k "system-images;android-37.0;google_apis_playstore;x86_64" -d pixel_tablet
et dis-le dans « Fait ». L'image manque ou la commande échoue : le verdict 5, et une ligne dans « Pour toi ». Essaie les deux orientations. Un essai sur une vieille tablette réelle (minSdk 26) reste le verdict 5.

LA BASE (Room, profils, grilles) : jamais de migration destructive (invariant 4) ; une migration se prouve par un test de migration depuis la version précédente du schéma, et c'est une entrée lourde.

LES TEXTES : français seul.

Aucun journal à part : tes commits et ton compte rendu suffisent, et l'état de la file est le TODO lui-même.
