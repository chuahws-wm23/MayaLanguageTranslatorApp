"""Build offline dictionary evidence from the pinned TWKM graphs and related tables.

Pass a directory with graphs.parquet, artefacts.parquet, entities.parquet and
bibliography.parquet from the snapshot revision in reference_art/index.json.
Requires pyarrow. Generates dictionary content only.
"""

import argparse
import json
from pathlib import Path

import pyarrow.parquet as pq


# Preserve drawing-specific observations while explaining specialist terms in English.
VISUAL_LABELS = {
    "animal skull": "animal skull",
    "human head": "human head",
    "animal head": "animal head",
    "full-figure": "whole figure",
    "front view": "front-facing view",
    "profile": "side view",
    "flame": "flame-like shapes",
    "firewood bundle": "bundle of wood",
    "feathered": "feather details",
    "waterlily": "water lily details",
    "maize seed": "maize seed",
    "maize plant": "maize plant",
    "agave leaf": "agave leaf",
    "solar disk": "round sun motif",
    "antler": "antler",
    "hand": "hand shape",
    "forehead marking": "forehead marking",
    "cheek marking": "cheek marking",
    "scroll eye": "curled eye detail",
    "T-shaped incisor": "T-shaped front tooth",
    "row of dots in cartouche": "row of dots inside a frame",
    "vertical row of dots": "vertical row of dots",
    "black round spot": "dark round spot",
    "three dots - row": "three dots in a row",
    "multiple dots": "several dots",
    "dotted or beaded contour line": "outline made of dots or beads",
    "dotted line": "dotted line",
    "single circle": "single circle",
    "plain scroll": "curled line",
    "spiral-shaped": "spiral shape",
    "wavy line": "wavy line",
    "crossed bands element": "crossed bands",
    "crossed bands": "crossed bands",
    "stack of horizontal lines": "stack of horizontal lines",
    "multiple stripes": "several stripes",
    "comb-shaped element": "comb-like detail",
    "bifurcated element - asymmetric": "uneven forked shape",
    "bifurcated element - symmetric": "even forked shape",
    "C-shaped": "C-shaped outline",
    "T-shaped": "T-shaped outline",
    "U-shaped": "U-shaped outline",
    "open on the bottom": "opening at the bottom",
    "open on the right": "opening on the right",
    "arranged horizontally": "parts placed side by side",
    "arranged vertically": "parts stacked vertically",
    "arranged diagonally": "parts arranged diagonally",
    "overlapping": "overlapping parts",
    "separate with space inbetween": "gap between parts",
    "plain cartouche": "simple frame",
    "closed contour line": "closed outline",
    "solid contour line": "continuous outline",
}


def rows(directory, name, columns):
    return pq.read_table(directory / f"{name}.parquet", columns=columns).to_pylist()


def make_evidence(directory, artwork):
    graphs = {row["graph_no"]: row for row in rows(directory, "graphs", [
        "graph_no", "image_sha256", "source_image_url", "iconography_ids",
        "occurrence_count", "artefact_ids", "bibliography_json",
    ])}
    labels = {row["entity_id"]: row["label"] for row in rows(
        directory, "entities", ["entity_type", "entity_id", "label"],
    ) if row["entity_type"] == "iconography"}
    artefacts = {row["artefact_id"]: row for row in rows(
        directory, "artefacts", ["artefact_id", "label", "date_start_ce", "date_end_ce"],
    )}
    bibliography = {row["bibliography_id"]: row for row in rows(
        directory, "bibliography", ["bibliography_id", "abbreviation", "zotero_uri"],
    )}

    evidence = {}
    for graph, drawing in sorted(artwork["entries"].items()):
        note = {key: drawing[key] for key in ("creator", "license", "source_url")}
        if drawing.get("adaptation"):
            note["adaptation"] = drawing["adaptation"]
        if "supplemental_sign" in drawing:
            evidence[graph] = note
            continue
        record = graphs[graph]
        if record["source_image_url"] != note["source_url"] or record["image_sha256"] != drawing["sha256"]:
            raise ValueError(f"Source mismatch for {graph}")

        tags = {labels[key] for key in record["iconography_ids"] if key in labels}
        clues = list(dict.fromkeys(label for key, label in VISUAL_LABELS.items() if key in tags))
        note["clues"] = clues[:4]
        note["occurrences"] = record["occurrence_count"]
        note["object_count"] = len(record["artefact_ids"])
        examples = [artefacts[key] for key in record["artefact_ids"]
                    if key in artefacts and artefacts[key]["label"]]
        examples.sort(key=lambda row: (row["date_start_ce"] is None, row["label"]))
        unique = {}
        for row in examples:
            unique.setdefault(row["label"], row)
        note["examples"] = [{
            "name": row["label"],
            "start": row["date_start_ce"],
            "end": row["date_end_ce"],
        } for row in list(unique.values())[:2]]

        for citation in json.loads(record["bibliography_json"] or "[]"):
            publication = bibliography.get(str(citation.get("bibId")))
            if publication and publication["abbreviation"] and (publication["zotero_uri"] or "").startswith("https://"):
                note["publication"] = {
                    "name": publication["abbreviation"],
                    "url": publication["zotero_uri"],
                    "pages": str(citation.get("pages") or ""),
                }
                break
        evidence[graph] = note
    return evidence


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("snapshot", type=Path)
    args = parser.parse_args()
    assets = Path(__file__).resolve().parents[2] / "app/src/main/assets"
    artwork = json.loads((assets / "reference_art/index.json").read_text(encoding="utf-8"))
    result = make_evidence(args.snapshot, artwork)
    source = f"https://huggingface.co/datasets/{artwork['source_dataset']}/tree/{artwork['source_revision']}"
    header = json.dumps({"version": 1, "snapshot": source}, ensure_ascii=False)
    records = ",\n".join(
        f"  {json.dumps(key)}: {json.dumps(value, ensure_ascii=False, separators=(',', ':'))}"
        for key, value in result.items()
    )
    (assets / "maya_dictionary_evidence.json").write_text(
        header[:-1] + ', "drawings": {\n' + records + "\n}}\n", encoding="utf-8",
    )
    print(f"{len(result)} drawings, {sum(bool(row.get('examples')) for row in result.values())} with named objects.")


if __name__ == "__main__":
    main()
