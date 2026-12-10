#!/usr/bin/env bash
# Serialise les builds Gradle de TOUTE la machine : toutes les sessions Claude, les
# routines, tous les depots et tous leurs worktrees prennent la meme file. Version de
# reference de l'atelier (socle-android, brique file-gradle) : le projet la copie
# dans .claude/scripts/gradle-queue.sh, sans la modifier.
#
# Pourquoi : deux builds lances en meme temps saturent la machine (32 workers sur
# 16 threads) et se disputent le cache ~/.gradle et les dossiers build/. Et comme
# tous les projets du poste partagent UN daemon Gradle (meme wrapper, meme JDK,
# memes jvmargs), deux projets differents se genent autant que deux worktrees du
# meme : le second build ne trouve pas le daemon libre et en demarre un autre de
# plusieurs Go.
#
# Usage : bash .claude/scripts/gradle-queue.sh assembleDebug
#         bash .claude/scripts/gradle-queue.sh :app:testDebugUnitTest --stacktrace
#         bash .claude/scripts/gradle-queue.sh --stop   (attend la fin du build en cours)
#
# Variables : GRADLE_QUEUE_TIMEOUT (secondes d'attente max, defaut 10800 : un long
#             test d'un autre projet tient plus d'une heure, et d'autres builds
#             peuvent attendre devant)
#             GRADLE_QUEUE_STALL_MINUTES (defaut 30, 0 pour couper la garde) :
#             minutes sans aucun fichier ecrit dans le depot apres lesquelles le
#             build est juge fige, puis arrete
#             GRADLE_QUEUE_AGING (secondes, defaut 1200) : attente apres laquelle
#             un build passe devant les plus courts arrives apres lui
# Sortie    : le code de gradlew ; 75 si le verrou n'est jamais venu (le build
#             n'a pas commence), 124 si le build s'est fige et a ete arrete,
#             130 ou 143 si l'attente a ete interrompue.
#
# ⚠️ Format du verrou fige : le mod voisinage de l'atelier lit
# /tmp/claude-gradle-locks/*.lock/{project,tree,task,since}. Ne renomme ni le
# dossier ni ces fichiers.
#
# Ordre de passage : le build le plus court d'abord (duree du dernier passage
# reussi de la meme commande dans le meme depot), et premier arrive, premier
# servi entre ceux qui attendent depuis plus de GRADLE_QUEUE_AGING.

set -euo pipefail

TIMEOUT="${GRADLE_QUEUE_TIMEOUT:-10800}"
STALL_MINUTES="${GRADLE_QUEUE_STALL_MINUTES:-30}"
AGING="${GRADLE_QUEUE_AGING:-1200}"
# Duree supposee d'une commande jamais vue : entre un test cible et une suite.
UNKNOWN_DURATION=180

# Un JAVA_HOME qui ne mene nulle part (JDK desinstalle ou mis a jour) fait
# refuser gradlew. Sans lui, le `java` du PATH.
if [ -n "${JAVA_HOME:-}" ] && [ ! -d "$JAVA_HOME" ]; then
  unset JAVA_HOME
fi

COMMON_DIR="$(git rev-parse --git-common-dir 2>/dev/null)" || {
  echo "gradle-queue: pas dans un depot git" >&2; exit 1
}
COMMON_DIR="$(cd "$COMMON_DIR" && pwd)"
# Le nom du depot et non du worktree : .../Jeu/.git donne Jeu,
# depuis le worktree de release comme depuis la copie principale.
if [ "$(basename "$COMMON_DIR")" = ".git" ]; then
  PROJECT="$(basename "$(dirname "$COMMON_DIR")")"
else
  PROJECT="$(basename "$COMMON_DIR" .git)"
fi

# Chemin fixe, sans $TMPDIR : une file machine doit etre la meme pour tous les
# processus, et TMPDIR change d'un environnement a l'autre (bac a sable, routine,
# macOS). Sous Git Bash, /tmp est le %TEMP% de l'utilisateur.
# GRADLE_QUEUE_LOCKS_ROOT ne sert qu'au test de la file (gradle-queue.test.sh).
LOCKS_ROOT="${GRADLE_QUEUE_LOCKS_ROOT:-/tmp/claude-gradle-locks}"
LOCK_DIR="$LOCKS_ROOT/machine.lock"
WAITING_DIR="$LOCKS_ROOT/waiting"
REAPER_DIR="$LOCKS_ROOT/reaper"
mkdir -p "$LOCKS_ROOT" "$WAITING_DIR"
# Sans droit d'ecriture, `mkdir` du verrou echouerait comme si la file etait tenue,
# et le build attendrait le delai entier pour rien.
[ -w "$LOCKS_ROOT" ] || { echo "gradle-queue: impossible d'ecrire dans $LOCKS_ROOT" >&2; exit 1; }

# `--show-toplevel` rend la racine du WORKTREE courant : un build lance depuis
# le worktree de release compile bien le worktree, avec son propre gradlew.
TOPLEVEL="$(git rev-parse --show-toplevel)"
# Tableau et non chaine : le repli porte DEUX mots, et un `$GRADLEW` non quote
# casserait sur un chemin a espaces. Le repli sert quand gradlew a perdu son bit
# d'execution (copie depuis Windows, index en 100644).
if [ -x "$TOPLEVEL/gradlew" ]; then
  GRADLEW=("$TOPLEVEL/gradlew")
else
  GRADLEW=(sh "$TOPLEVEL/gradlew")
fi

# Les durees survivent au redemarrage, hors de /tmp. Au mieux : sans droit
# d'ecriture (bac a sable), toute commande vaut UNKNOWN_DURATION.
DURATIONS="${XDG_STATE_HOME:-$HOME/.local/state}/claude-gradle-queue/durations"
DURATION_KEY="$PROJECT:$(printf '%s' "$*" | cksum | cut -d' ' -f1)"
estimate="$(awk -v key="$DURATION_KEY" '$1 == key { seconds = $2 } END { print seconds }' "$DURATIONS" 2>/dev/null || true)"
case "$estimate" in ''|*[!0-9]*) estimate="$UNKNOWN_DURATION" ;; esac

TOKEN="$$-$(date +%s)-$RANDOM"
TICKET="$WAITING_DIR/$$"
held=0
build_pid=""
owns_lock() { [ "$(cat "$LOCK_DIR/owner" 2>/dev/null)" = "$TOKEN" ]; }
# Le 10 decembre 2026, un verrou supprime pendant un build en a laisse entrer un
# second, dont les resultats ont ecrase ceux du premier. Le build continue (il
# est peut-etre vert), mais il le dit.
warn_lost_lock() {
  [ "$held" -eq 1 ] || return 0
  held=0
  echo "gradle-queue: VERROU PERDU (supprime par un tiers) pendant ce build : un autre a pu tourner en meme temps, ses resultats et les notres sont a relire." >&2
}
release() {
  # Sortir sans arreter gradlew laisserait un build tourner hors de la file.
  if [ -n "$build_pid" ]; then kill "$build_pid" 2>/dev/null || true; fi
  rm -f "$TICKET" 2>/dev/null || true
  [ "$held" -eq 1 ] || return 0
  # Ne rendre que SON verrou : un `rm -rf` aveugle supprimerait celui du build
  # entre apres la perte du notre.
  if owns_lock; then rm -rf "$LOCK_DIR" 2>/dev/null || true; else warn_lost_lock; fi
}
trap release EXIT
# Un signal doit SORTIR : un handler qui rend la main laisserait bash reprendre la
# boucle d'attente, et l'orphelin lancerait plus tard un build que personne n'attend.
# `exit` declenche le trap EXIT, qui rend le verrou s'il est tenu.
trap 'exit 130' INT
trap 'exit 143' TERM

# Qui tient la file, relu a chaque message : le titulaire change pendant l'attente.
holder() {
  local who task since
  who="$(cat "$LOCK_DIR/project" 2>/dev/null || echo '?')"
  task="$(cat "$LOCK_DIR/task" 2>/dev/null || true)"
  since="$(cat "$LOCK_DIR/since" 2>/dev/null || echo '?')"
  echo "$who${task:+ ($task)}, depuis $since"
}

# Un verrou dont le processus proprietaire est mort est recuperable. Un seul
# recuperateur a la fois : sans cela, B lit le PID mort, A recupere et prend le
# verrou, puis le `rm -rf` de B supprime le verrou VIVANT de A.
stale_check() {
  local recovered=1
  if ! mkdir "$REAPER_DIR" 2>/dev/null; then
    # Un recuperateur mort en route ne doit pas bloquer les suivants.
    [ -n "$(find "$REAPER_DIR" -maxdepth 0 -mmin +1 2>/dev/null)" ] && rmdir "$REAPER_DIR" 2>/dev/null
    return 1
  fi
  reap_stale_lock && recovered=0
  rmdir "$REAPER_DIR" 2>/dev/null || true
  return "$recovered"
}
reap_stale_lock() {
  local pid
  [ -d "$LOCK_DIR" ] || return 1
  pid="$(cat "$LOCK_DIR/pid" 2>/dev/null || echo '')"
  if [ -z "$pid" ]; then
    # Sans PID depuis plus d'une minute : le proprietaire est mort entre le mkdir et
    # l'ecriture du PID (signal tombe avant `held=1`, kill -9), personne ne le rendra.
    # Ecrire le PID touche le dossier : un verrou vivant n'a pas un mtime aussi vieux.
    [ -n "$(find "$LOCK_DIR" -maxdepth 0 -mmin +1 2>/dev/null)" ] || return 1
    echo "gradle-queue: verrou sans PID depuis plus d'une minute, recuperation" >&2
    rm -rf "$LOCK_DIR" 2>/dev/null || true
    return 0
  fi
  if kill -0 "$pid" 2>/dev/null; then return 1; fi
  echo "gradle-queue: verrou orphelin (PID $pid mort), recuperation" >&2
  rm -rf "$LOCK_DIR" 2>/dev/null || true
  return 0
}

# Vrai si ce build est le prochain a passer parmi ceux qui attendent. Sans
# ordre, le premier a sonder apres la liberation passait : un build de dix
# secondes a attendu 50 minutes derriere des suites entieres (2026-12-10).
my_turn() {
  local now ticket pid arrival seconds key best_key="" best_pid=""
  now=$(date +%s)
  # Un ticket vivant est touche a chaque sonde. Le test du PID seul ne suffit
  # pas : apres un kill -9, le PID repris par un autre processus garderait son
  # ticket en tete de file pour toujours.
  find "$WAITING_DIR" -type f -mmin +1 -delete 2>/dev/null || true
  for ticket in "$WAITING_DIR"/*; do
    [ -f "$ticket" ] || continue
    pid="${ticket##*/}"
    case "$pid" in *[!0-9]*) continue ;; esac
    if ! kill -0 "$pid" 2>/dev/null; then rm -f "$ticket" 2>/dev/null || true; continue; fi
    read -r arrival seconds < "$ticket" 2>/dev/null || continue
    case "$arrival$seconds" in ''|*[!0-9]*) continue ;; esac
    if [ $((now - arrival)) -ge "$AGING" ]; then
      key="$(printf '0 %012d %012d %s' "$arrival" 0 "$pid")"
    else
      key="$(printf '1 %012d %012d %s' "$seconds" "$arrival" "$pid")"
    fi
    if [ -z "$best_key" ] || [[ "$key" < "$best_key" ]]; then best_key="$key"; best_pid="$pid"; fi
  done
  [ -z "$best_pid" ] || [ "$best_pid" = "$$" ]
}

start=$(date +%s)
# Ecrit puis renomme : un ticket ne se lit jamais a moitie. Rappele a chaque
# sonde : il rafraichit le ticket, ou le repose si une machine en veille l'a
# laisse vieillir jusqu'a sa suppression.
post_ticket() {
  { echo "$start $estimate" > "$TICKET.tmp" && mv "$TICKET.tmp" "$TICKET"; } 2>/dev/null || true
}
announced=0
while true; do
  post_ticket
  if my_turn && mkdir "$LOCK_DIR" 2>/dev/null; then
    held=1
    rm -f "$TICKET" 2>/dev/null || true
    # `project`, `tree` et `task` ne servent qu'a l'affichage : messages d'attente
    # des autres builds, bandeau du plugin voisinage.
    { echo "$TOKEN" > "$LOCK_DIR/owner"
      echo "$$" > "$LOCK_DIR/pid"; date '+%Y-%m-%d %H:%M:%S' > "$LOCK_DIR/since"
      echo "$PROJECT" > "$LOCK_DIR/project"; basename "$TOPLEVEL" > "$LOCK_DIR/tree"
      echo "$*" > "$LOCK_DIR/task"; } 2>/dev/null || true
    break
  fi
  if [ -d "$LOCK_DIR" ]; then stale_check && continue; fi
  now=$(date +%s); waited=$((now - start))
  if [ "$waited" -ge "$TIMEOUT" ]; then
    echo "gradle-queue: abandon apres ${TIMEOUT}s d'attente, la file est tenue par $(holder)." >&2
    echo "gradle-queue: si aucun build ne tourne et que le verrou est bloque a tort : rm -rf '$LOCK_DIR'" >&2
    exit 75
  fi
  if [ "$announced" -eq 0 ]; then
    if [ -d "$LOCK_DIR" ]; then
      echo "gradle-queue: un build Gradle tourne deja sur la machine : $(holder). Mise en file d'attente..." >&2
    else
      echo "gradle-queue: un build plus court ou plus ancien passe devant. Mise en file d'attente..." >&2
    fi
    announced=1
  elif [ $((waited % 300)) -lt 3 ]; then
    echo "gradle-queue: toujours en attente (${waited}s), file tenue par $(holder)..." >&2
  fi
  sleep 3
done

# La pile du fil le plus gourmand de la JVM Gradle la plus chaude (daemon ou
# executeur de tests) : elle dit quelle tache et quel fichier ont fige le build.
# Au mieux : sans jstack ni ps GNU, rien ne s'affiche.
print_hot_stack() {
  local jvm
  jvm="$(ps -eo pid,pcpu,args --sort=-pcpu 2>/dev/null \
    | awk '/[G]radleDaemon|[G]radle Test Executor|[G]radleWorkerMain/ { print $1; exit }')" || true
  [ -n "$jvm" ] && command -v jstack >/dev/null 2>&1 || return 0
  echo "gradle-queue: fil le plus gourmand de la JVM $jvm :" >&2
  jstack "$jvm" 2>/dev/null | awk '
    function flush() { if (cpu > best) { best = cpu; hottest = block } cpu = 0 }
    /^"/ { flush(); block = $0; cpu = 0
           if (match($0, /cpu=[0-9.,]+ms/)) { c = substr($0, RSTART + 4, RLENGTH - 6); gsub(",", ".", c); cpu = c + 0 }
           lines = 1; next }
    /^$/ { flush(); next }
    { if (lines < 30) { block = block "\n" $0; lines++ } }
    END { flush(); print hottest }' >&2 || true
}

echo "gradle-queue: verrou acquis ($PROJECT), lancement du build" >&2
# Le temoin de progres vit hors du depot (le toucher ne compte pas comme une
# ecriture du build) et hors du verrou (un verrou perdu ne doit pas faire
# sortir en erreur un build vert).
progress="$LOCKS_ROOT/progress.$$"
touch "$progress"
trap 'rm -f "$progress" 2>/dev/null || true; release' EXIT
build_start=$(date +%s)
"${GRADLEW[@]}" "$@" &
build_pid=$!
# Un build fige tient le verrou de TOUTE la machine : sans cette garde, un lint
# a bloque la file 50 minutes (2026-12-09), quatre builds d'autres sessions
# derriere. Une tache qui avance ecrit dans le depot (sortie des tests a la fin
# de chaque cas, resultats classe par classe, classes compilees, rapports). Le
# plus long silence sain mesure : un cas de simulation d'Avalys, dix minutes.
# Sonde chaque seconde, controle toutes les 30 : un `sleep 30` entre deux sondes
# faisait garder le verrou jusqu'a 30 s apres la fin du build.
seconds=0
while kill -0 "$build_pid" 2>/dev/null; do
  sleep 1
  seconds=$((seconds + 1))
  [ $((seconds % 30)) -eq 0 ] || continue
  owns_lock || warn_lost_lock
  [ "$STALL_MINUTES" -gt 0 ] || continue
  if [ -n "$(find "$TOPLEVEL" -path "$TOPLEVEL/.git" -prune -o -type f -newer "$progress" -print -quit 2>/dev/null)" ]; then
    touch "$progress"
  elif [ -n "$(find "$progress" -mmin +"$STALL_MINUTES" 2>/dev/null)" ] && kill -0 "$build_pid" 2>/dev/null; then
    echo "gradle-queue: build fige, aucun fichier ecrit depuis ${STALL_MINUTES} min : arret." >&2
    print_hot_stack
    echo "gradle-queue: ne pas relancer a l'identique ; la pile ci-dessus dit quoi isoler." >&2
    kill "$build_pid" 2>/dev/null || true
    exit 124
  fi
done
code=0
wait "$build_pid" || code=$?
build_pid=""
# Seul un build reussi dit la duree de sa commande : un echec sort trop tot.
if [ "$code" -eq 0 ]; then
  { mkdir -p "$(dirname "$DURATIONS")"
    { awk -v key="$DURATION_KEY" '$1 != key' "$DURATIONS" 2>/dev/null || true
      echo "$DURATION_KEY $(( $(date +%s) - build_start ))"; } > "$DURATIONS.$$"
    mv "$DURATIONS.$$" "$DURATIONS"; } 2>/dev/null || true
fi
exit "$code"
