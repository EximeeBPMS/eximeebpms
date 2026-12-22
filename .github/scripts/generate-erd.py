#!/usr/bin/env python3
"""Generate the database ER diagrams from the engine's own DDL.

The diagrams under erd/ are derived, never hand-drawn: this script reads the
H2 create scripts under
engine/src/main/resources/org/eximeebpms/bpm/engine/db/create/ and emits one
Graphviz .dot plus its rendered .svg per diagram.

Why the H2 dialect specifically: every dialect declares the same logical
schema, and H2's is the one the in-memory test suite runs against, so it is
the variant most likely to be noticed if it ever diverges.

The .dot files are committed alongside the .svg on purpose. They are the
reviewable artifact - an SVG diff is unreadable, while a .dot diff names the
exact thing that changed: one line per column and one per foreign key. That
covers a table or column being added, removed or retyped, a primary key
moving, and a constraint being added, dropped or repointed. Neither file is
edited by hand; erd-gate.yml re-runs this script on every PR touching the DDL
and fails if the committed output no longer matches.

Requires: python3, plus graphviz (`dot`) unless --dot-only is passed. Run from
the repository root:

    python3 .github/scripts/generate-erd.py

With --dot-only the .svg files are left alone and graphviz is not needed. That is
what erd-gate.yml uses: the .dot is deterministic and safe to compare byte for
byte, while Graphviz's layout differs between versions and would make a rendered
comparison fail on version drift rather than on real schema drift.
"""

import re
import subprocess
import sys
from pathlib import Path

DDL_DIR = Path("engine/src/main/resources/org/eximeebpms/bpm/engine/db/create")
OUT_DIR = Path("erd")

# Which DDL files make up which diagram, following the grouping the manual has
# always used. One graph of all 46 tables would be unreadable at page width.
#
# There is deliberately no Community/Enterprise split: as of 1.4.0 the two
# editions declare byte-identical schemas (verified across all seven create
# scripts), business events having moved into the Community Edition in that
# release. The manual used to publish a CE diagram and an EE diagram side by
# side for BPMN and History; that distinction no longer describes anything.
DIAGRAMS = {
    "erd_bpmn": [
        "activiti.h2.create.engine.sql",
        "activiti.h2.create.business.event.sql",
        "activiti.h2.create.script.security.sql",
    ],
    "erd_dmn": [
        "activiti.h2.create.decision.engine.sql",
    ],
    "erd_history": [
        "activiti.h2.create.history.sql",
        "activiti.h2.create.decision.history.sql",
    ],
    "erd_identity": [
        "activiti.h2.create.identity.sql",
    ],
}

# sfdp, not dot. dot's hierarchical layout stacks these into a column roughly
# three times taller than wide; sfdp spreads them across the canvas and lands
# at an aspect ratio of about 1.4, which is the shape the diagrams it replaces
# had and the shape a manual page can actually show.
LAYOUT_ENGINE = "sfdp"

# Taken from the diagrams these replace, so the regenerated set stays visually
# continuous with what the manual already publishes.
HEADER_BG = "#bcd2e8"
HEADER_FG = "#1f3a5f"
BORDER = "#7a8bb0"
TYPE_FG = "#4a6484"
PK_FG = "#b8860b"
EDGE_COLOR = "#5b7aa0"
FONT = "Helvetica,sans-Serif"

# History tables carry no foreign keys at all - that is deliberate in the engine,
# not an omission, so a constraint-derived history diagram would be 13 unconnected
# boxes. These columns reference another table by convention instead. The map is
# kept deliberately narrow: only columns whose target is unambiguous and is itself
# a table on the same diagram. Columns like EXECUTION_ID_ (no history counterpart),
# PROC_DEF_ID_ or BYTEARRAY_ID_ (targets live on other diagrams) and OPERATION_ID_
# (a correlation id, not a row reference) are deliberately left out.
# Edges derived this way are drawn dashed, and the diagram says so.
CONVENTIONAL_REFS = {
    "PROC_INST_ID_": "ACT_HI_PROCINST",
    "ROOT_PROC_INST_ID_": "ACT_HI_PROCINST",
    "TASK_ID_": "ACT_HI_TASKINST",
    "ACT_INST_ID_": "ACT_HI_ACTINST",
    "BATCH_ID_": "ACT_HI_BATCH",
    "VAR_INST_ID_": "ACT_HI_VARINST",
    "CAUSE_INCIDENT_ID_": "ACT_HI_INCIDENT",
    "ROOT_CAUSE_INCIDENT_ID_": "ACT_HI_INCIDENT",
}

CREATE_RE = re.compile(r"create\s+table\s+(\w+)\s*\((.*?)\n\);", re.S | re.I)
PK_RE = re.compile(r"primary\s+key\s*\(([^)]*)\)", re.I)
FK_RE = re.compile(
    r"alter\s+table\s+(\w+)\s+add\s+constraint\s+\w+\s+"
    r"foreign\s+key\s*\(([^)]*)\)\s+references\s+(\w+)",
    re.S | re.I,
)


def parse_tables(sql):
    """Return {table: [(column, type, is_pk)]} for every create statement."""
    tables = {}
    for name, body in CREATE_RE.findall(sql):
        pk_match = PK_RE.search(body)
        pks = set()
        if pk_match:
            pks = {c.strip().upper() for c in pk_match.group(1).split(",")}
        columns = []
        for raw in body.split("\n"):
            line = raw.strip().rstrip(",").strip()
            if not line or re.match(r"(primary|foreign|unique|constraint|check)\s", line, re.I):
                continue
            parts = line.split(None, 1)
            if len(parts) != 2:
                continue
            col = parts[0].upper()
            # Constraints and defaults are not the type. Without this the boxes
            # render things like "bigint GENERATED BY DEFAULT AS IDENTITY" and
            # "boolean NOT NULL DEFAULT false", which crowd out the schema itself.
            col_type = parts[1]
            col_type = re.sub(r"\s+generated\s+by\s+default\s+as\s+identity.*$", "", col_type, flags=re.I)
            col_type = re.sub(r"\s+default\s+.*$", "", col_type, flags=re.I)
            col_type = re.sub(r"\s+not\s+null\b", "", col_type, flags=re.I)
            col_type = col_type.strip().lower()
            columns.append((col, col_type, col in pks))
        tables[name.upper()] = columns
    return tables


def parse_foreign_keys(sql):
    """Return [(child, parent)] for every declared foreign key."""
    return [(c.upper(), p.upper()) for c, _, p in FK_RE.findall(sql)]


def escape(text):
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def node_label(table, columns):
    rows = [
        f'<TR><TD BGCOLOR="{HEADER_BG}" COLSPAN="3" ALIGN="CENTER">'
        f'<FONT COLOR="{HEADER_FG}"><B>{escape(table)}</B></FONT></TD></TR>'
    ]
    for col, col_type, is_pk in columns:
        name_cell = f"<B>{escape(col)}</B>" if is_pk else escape(col)
        pk_cell = f'<FONT COLOR="{PK_FG}"><B>PK</B></FONT>' if is_pk else " "
        rows.append(
            f'<TR><TD ALIGN="LEFT">{name_cell}</TD>'
            f'<TD ALIGN="LEFT"><FONT COLOR="{TYPE_FG}">{escape(col_type)}</FONT></TD>'
            f'<TD ALIGN="RIGHT">{pk_cell}</TD></TR>'
        )
    # One row per line, not one long line per table. Graphviz does not care,
    # but a reviewer does: this way adding, retyping or dropping a column shows
    # up in the .dot diff as that single row, instead of replacing a 700-character
    # line of markup and telling the reader nothing.
    indent = "\n      "
    return (f'<<TABLE BORDER="1" CELLBORDER="0" CELLSPACING="0" CELLPADDING="3" COLOR="{BORDER}">'
            + indent + indent.join(rows) + "\n    </TABLE>>")


def conventional_edges(tables, declared):
    """(child, parent) pairs implied by column naming, minus anything already declared."""
    found = set()
    for table, columns in tables.items():
        for col, _, _ in columns:
            target = CONVENTIONAL_REFS.get(col)
            if target and target in tables and target != table and (table, target) not in declared:
                found.add((table, target))
    return found


def build_dot(name, tables, edges, soft_edges):
    lines = [
        "// GENERATED FILE - do not edit.",
        "// Produced by .github/scripts/generate-erd.py from the engine's H2 create scripts.",
        "// Re-run that script instead of editing; erd-gate.yml verifies it is current.",
        f"digraph {name} {{",
        '  graph [splines=spline, overlap=prism, bgcolor="white",',
        '         nodesep=0.4, K=1.4,',
        '         labelloc="t", labeljust="l", fontname="%s", fontsize=12, fontcolor="%s",' % (FONT, TYPE_FG),
        '         label=%s];' % (
            '"Solid: foreign key declared in the schema.  '
            'Dashed: reference by column-naming convention, not enforced by a constraint.\\l"'
            if soft_edges else
            '"Solid: foreign key declared in the schema.\\l"'
        ),
        f'  node [shape=plaintext, fontname="{FONT}", fontsize=11];',
        f'  edge [color="{EDGE_COLOR}", arrowhead=crow, arrowtail=none, penwidth=1.1];',
        "",
    ]
    for table in sorted(tables):
        lines.append(f"  {table} [label={node_label(table, tables[table])}\n  ];")
    lines.append("")
    # Drawn from the referenced table to the referencing one, so the crow's
    # foot lands on the "many" side: one ACT_RE_DEPLOYMENT has many
    # ACT_GE_BYTEARRAY rows, because BYTEARRAY is the table holding the key.
    for child, parent in sorted(set(edges)):
        lines.append(f"  {parent} -> {child};")
    for child, parent in sorted(soft_edges):
        lines.append(f'  {parent} -> {child} [style=dashed];')
    lines.append("}")
    return "\n".join(lines) + "\n"


def main():
    dot_only = "--dot-only" in sys.argv[1:]
    if not DDL_DIR.is_dir():
        sys.exit(f"DDL directory not found: {DDL_DIR} - run this from the repository root")
    OUT_DIR.mkdir(exist_ok=True)

    # Foreign keys are collected across every create script, then filtered per
    # diagram: a constraint may be declared in one file and point at a table
    # created in another.
    all_sql = "\n".join(p.read_text() for p in sorted(DDL_DIR.glob("activiti.h2.create.*.sql")))
    all_edges = parse_foreign_keys(all_sql)

    for name, sources in DIAGRAMS.items():
        sql = "\n".join((DDL_DIR / f).read_text() for f in sources)
        tables = parse_tables(sql)
        if not tables:
            sys.exit(f"{name}: parsed no tables from {sources} - the DDL format has changed")
        edges = [(c, p) for c, p in all_edges if c in tables and p in tables]
        soft = conventional_edges(tables, set(edges))

        dot_path = OUT_DIR / f"{name}.dot"
        dot_path.write_text(build_dot(name, tables, edges, soft))

        if dot_only:
            print(f"{name}: {len(tables)} tables, {len(set(edges))} foreign keys, "
                  f"{len(soft)} conventional refs -> {dot_path} (--dot-only)")
            continue

        svg_path = OUT_DIR / f"{name}.svg"
        try:
            svg = subprocess.run(
                [LAYOUT_ENGINE, "-Tsvg", str(dot_path)], capture_output=True, check=True
            ).stdout.decode()
        except FileNotFoundError:
            sys.exit(f"graphviz is not installed - `{LAYOUT_ENGINE}` is required to render the diagrams")
        svg_path.write_text(svg)

        print(f"{name}: {len(tables)} tables, {len(set(edges))} foreign keys, "
              f"{len(soft)} conventional refs -> {dot_path}, {svg_path}")


if __name__ == "__main__":
    main()
