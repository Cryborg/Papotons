#!/usr/bin/env python3
"""Fabrique les bases Papotons abîmées que lit DatabaseCorruptionFixturesTest (TODO-8).

Une base saine au schéma 5, celui des versions publiées (identity hash compris : Room l'ouvre comme
une base de l'appli, et la migre comme une mise à jour), puis une copie par panne, chacune abîmée
d'une seule façon. Plus une base au schéma 10, à la feuille des cases à moitié à zéro, pour les
tests d'une corruption vue en cours d'usage : aucune migration ne la lit avant eux. Tout est déterministe (graine fixe) : relancer le script redonne les mêmes octets.
Les fichiers produits sont versionnés tels quels et jamais édités à la main.

Usage : python3 -I tools/corruption/make_corrupted_fixtures.py

Les numéros de pages ne sont pas en dur : le script les retrouve dans sqlite_master et en
parcourant l'arbre de la table `cells`. Le test vérifie les comptes de lignes écrits ici
(PROFILE_IDS, BOARDS, cases par grille) : les changer oblige à revoir ses constats.
"""
import json
import pathlib
import random
import sqlite3
import struct
import tempfile
import uuid

ROOT = pathlib.Path(__file__).resolve().parents[2]
SCHEMAS = ROOT / "app/schemas/com.wobblebot.papotons.data.PapotonsDatabase"
OUTPUT = ROOT / "app/src/androidTest/assets/corrupted-databases"
PAGE_SIZE = 4096
SEED = 20261107
# Épinglés : un schéma de plus changerait les octets, donc tous les constats des tests.
FIXTURE_SCHEMA = 5
IN_USE_SCHEMA = 10
FILE_MODE = 0o644
# Au-delà des 32 768 ids que la récupération lit avant de conclure à la fin d'une table sans `max(id)`.
HIGH_IDS_OFFSET = 40_000

# Deux utilisateurs, comme une famille avec deux enfants ; ids de grilles comme l'appli les donne
# (1 à 999 pour le premier, 1000 et plus ensuite).
PROFILES = [(1, "Léo"), (2, "Inès")]
# (id, nom, lignes, colonnes, utilisateur, position d'écran ou None pour un dossier)
BOARDS = [
    (1, "Accueil", 6, 8, 1, 0),
    (2, "Manger", 4, 6, 1, None),
    (3, "Jouer", 4, 6, 1, None),
    (4, "École", 6, 8, 1, 1),
    (1000, "Accueil", 4, 5, 2, 0),
    (1001, "Émotions", 3, 4, 2, None),
    (1002, "Maison", 6, 8, 2, 1),
]
WORDS = ["je", "tu", "vouloir", "manger", "boire", "jouer", "encore", "fini", "pas", "oui",
         "maman", "papa", "dehors", "dormir", "aider", "aimer", "gâteau", "eau", "ballon", "livre",
         "content", "triste", "fatigué", "où ?", "quoi ?", "avec", "dans", "grand", "petit", "chaud"]
CATEGORIES = ["PEOPLE", "VERB", "DESCRIPTOR", "NOUN", "SOCIAL", "QUESTION", "NEGATION", "LITTLE_WORD", None]


def room_schema(version: int) -> dict:
    return json.loads((SCHEMAS / f"{version}.json").read_text(encoding="utf-8"))["database"]


def create_healthy(path: pathlib.Path, version: int) -> None:
    schema = room_schema(version)
    path.unlink(missing_ok=True)
    connection = sqlite3.connect(path)
    connection.execute(f"PRAGMA page_size = {PAGE_SIZE}")
    # Comme SQLiteOpenHelper : la table de la langue, puis la version du schéma.
    connection.execute("CREATE TABLE android_metadata (locale TEXT)")
    connection.execute("INSERT INTO android_metadata VALUES ('fr_FR')")
    for entity in schema["entities"]:
        name = entity["tableName"]
        connection.execute(entity["createSql"].replace("${TABLE_NAME}", name))
        for index in entity.get("indices", []):
            connection.execute(index["createSql"].replace("${TABLE_NAME}", name))
    for query in schema["setupQueries"]:
        connection.execute(query)
    connection.execute(f"PRAGMA user_version = {schema['version']}")

    connection.executemany("INSERT INTO profiles (id, name, start_board_id, is_exit_locked) VALUES (?, ?, NULL, 1)", PROFILES)
    connection.executemany(
        "INSERT INTO boards (id, name, row_count, column_count, profile_id, core_board_id, screen_position) VALUES (?, ?, ?, ?, ?, NULL, ?)",
        BOARDS,
    )
    names = random.Random(SEED)
    word = 0
    for board_id, _, rows, columns, _, _ in BOARDS:
        for row in range(rows):
            for column in range(columns):
                label = WORDS[word % len(WORDS)]
                connection.execute(
                    "INSERT INTO cells (board_id, grid_row, grid_column, label, linked_board_id, pictogram_id, word_category, photo_file, spoken_text)"
                    " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    (
                        board_id, row, column, label, linked_board(board_id, row, column), 2000 + word,
                        CATEGORIES[word % len(CATEGORIES)],
                        # Une case sur cinq porte une photo prise à l'appareil, nommée comme CellPhotos.
                        f"{uuid.UUID(int=names.getrandbits(128), version=4)}.jpg" if word % 5 == 0 else None,
                        # Une sur trois dit une phrase à elle.
                        f"Je voudrais {label}, s'il te plaît" if word % 3 == 0 else None,
                    ),
                )
                word += 1
    connection.commit()
    connection.execute("VACUUM")
    connection.close()
    path.chmod(FILE_MODE)


def linked_board(board_id: int, row: int, column: int) -> int | None:
    """Les deux premières cases de l'accueil de Léo ouvrent ses dossiers."""
    if board_id == 1 and row == 0 and column < 2:
        return 2 + column
    return None


def root_pages(path: pathlib.Path) -> dict[str, int]:
    connection = sqlite3.connect(path)
    pages = dict(connection.execute("SELECT name, rootpage FROM sqlite_master WHERE rootpage > 0"))
    connection.close()
    return pages


def table_leaves(data: bytes, root: int) -> list[int]:
    """Feuilles d'un arbre de table, de gauche à droite."""
    offset = (root - 1) * PAGE_SIZE
    header = offset + (100 if root == 1 else 0)
    kind = data[header]
    if kind == 0x0D:
        return [root]
    if kind != 0x05:
        raise ValueError(f"page {root}: not a table b-tree page ({kind:#x})")
    cell_count = struct.unpack(">H", data[header + 3:header + 5])[0]
    right_most = struct.unpack(">I", data[header + 8:header + 12])[0]
    pointers = [struct.unpack(">H", data[header + 12 + 2 * i:header + 14 + 2 * i])[0] for i in range(cell_count)]
    children = [struct.unpack(">I", data[offset + pointer:offset + pointer + 4])[0] for pointer in pointers]
    return [leaf for child in children + [right_most] for leaf in table_leaves(data, child)]


def overwrite_page(data: bytearray, page: int, start: int, content: bytes) -> None:
    offset = (page - 1) * PAGE_SIZE + start
    data[offset:offset + len(content)] = content


def main() -> None:
    OUTPUT.mkdir(parents=True, exist_ok=True)
    healthy_path = OUTPUT / "healthy.db"
    create_healthy(healthy_path, FIXTURE_SCHEMA)
    healthy = healthy_path.read_bytes()
    pages = root_pages(healthy_path)
    cell_leaves = table_leaves(healthy, pages["cells"])
    if len(cell_leaves) < 3:
        raise SystemExit(f"cells spans {len(cell_leaves)} leaves: add cells, the variants need at least 3")
    generator = random.Random(SEED)

    variants: dict[str, bytearray] = {}

    # L'en-tête « SQLite format 3 » effacé : SQLite ne reconnaît plus le fichier.
    broken = bytearray(healthy)
    broken[0:16] = bytes(16)
    variants["header-zeroed"] = broken

    # La page de l'index unique des cases (position dans la grille) remplie d'octets aléatoires.
    broken = bytearray(healthy)
    overwrite_page(broken, pages["index_cells_board_id_grid_row_grid_column"], 0, generator.randbytes(PAGE_SIZE))
    variants["cells-index-page-random"] = broken

    # La page de la table des grilles remplie d'octets aléatoires : la première requête de l'appli la lit.
    broken = bytearray(healthy)
    overwrite_page(broken, pages["boards"], 0, generator.randbytes(PAGE_SIZE))
    variants["boards-page-random"] = broken

    # Une feuille de la table des cases dont la seconde moitié (là où vivent les lignes) est à zéro.
    broken = bytearray(healthy)
    overwrite_page(broken, cell_leaves[1], PAGE_SIZE // 2, bytes(PAGE_SIZE // 2))
    variants["cells-page-half-zeroed"] = broken

    # Trois rafales de 16 octets aléatoires dans une autre feuille de la table des cases.
    broken = bytearray(healthy)
    for _ in range(3):
        overwrite_page(broken, cell_leaves[-1], generator.randrange(PAGE_SIZE // 2, PAGE_SIZE - 16), generator.randbytes(16))
    variants["cells-page-random-bytes"] = broken

    # Fichier coupé au milieu d'une page, comme une copie interrompue.
    variants["file-cut-in-half"] = bytearray(healthy[: len(healthy) // 2 + PAGE_SIZE // 3])

    # La dernière feuille des cases et la page de `sqlite_sequence` remplies d'octets aléatoires : ni
    # `max(id)` ni la séquence ne disent jusqu'où lire. Tirée après les autres : elles ne changent pas.
    broken = bytearray(healthy)
    overwrite_page(broken, cell_leaves[-1], 0, generator.randbytes(PAGE_SIZE))
    overwrite_page(broken, pages["sqlite_sequence"], 0, generator.randbytes(PAGE_SIZE))
    variants["cells-last-page-and-sequence-random"] = broken

    # La clé (rowid) de la première case de la feuille la plus à gauche réécrite de 1 en 127 : rien ne
    # lève, mais `min(id)` répond 127 et une recherche par id se perd dans la feuille.
    broken = bytearray(healthy)
    leaf = (cell_leaves[0] - 1) * PAGE_SIZE
    first_cell = leaf + struct.unpack(">H", broken[leaf + 8:leaf + 10])[0]
    payload_size_length = next(i for i in range(9) if broken[first_cell + i] < 0x80) + 1
    if broken[first_cell + payload_size_length] != 1:
        raise SystemExit("the first cell of the leftmost leaf is not the cell 1")
    broken[first_cell + payload_size_length] = 0x7F
    variants["cells-first-key-garbled"] = broken

    variants[f"cells-page-half-zeroed-schema-{IN_USE_SCHEMA}"] = half_zeroed_cells_page_in_use()
    variants["cells-first-page-random-high-ids"] = first_cells_page_random_with_high_ids(healthy)

    for name, content in variants.items():
        path = OUTPUT / f"{name}.db"
        path.write_bytes(bytes(content))
        path.chmod(FILE_MODE)
    print(f"{len(healthy) // PAGE_SIZE} pages, roots {pages}, cells leaves {cell_leaves}")


def first_cells_page_random_with_high_ids(healthy: bytes) -> bytearray:
    """La première feuille des cases remplie d'octets aléatoires, dans une base aux ids de cases hauts.

    Chaque restauration réécrit les cases avec des ids neufs : après quelques dizaines, la plus petite
    case vivante est loin de 1, et toutes les tranches d'avant elle descendent dans la feuille abîmée.
    """
    with tempfile.TemporaryDirectory() as directory:
        path = pathlib.Path(directory) / "high-ids.db"
        path.write_bytes(healthy)
        connection = sqlite3.connect(path)
        connection.execute(f"UPDATE cells SET id = id + {HIGH_IDS_OFFSET}")
        connection.execute(f"UPDATE sqlite_sequence SET seq = seq + {HIGH_IDS_OFFSET} WHERE name = 'cells'")
        connection.commit()
        connection.execute("VACUUM")
        connection.close()
        broken = bytearray(path.read_bytes())
        leaves = table_leaves(bytes(broken), root_pages(path)["cells"])
    # Son propre tirage : celui des autres variantes ne bouge pas.
    overwrite_page(broken, leaves[0], 0, random.Random(SEED + HIGH_IDS_OFFSET).randbytes(PAGE_SIZE))
    return broken


def half_zeroed_cells_page_in_use() -> bytearray:
    """La panne de `cells-page-half-zeroed`, sur une base au schéma de l'appli."""
    path = OUTPUT / "in-use-healthy.db"
    create_healthy(path, IN_USE_SCHEMA)
    healthy = path.read_bytes()
    cell_leaves = table_leaves(healthy, root_pages(path)["cells"])
    path.unlink()
    broken = bytearray(healthy)
    overwrite_page(broken, cell_leaves[1], PAGE_SIZE // 2, bytes(PAGE_SIZE // 2))
    return broken


if __name__ == "__main__":
    main()
