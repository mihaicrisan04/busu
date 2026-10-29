#!/usr/bin/env python3
"""Validate a Convex export and summarize table counts and document ID hashes."""

import argparse
import hashlib
import json
from pathlib import Path
import sys
import zipfile


def manifest(path: Path) -> dict:
    if path.suffix != ".zip":
        raise ValueError("expected a .zip export")

    archive_hash = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            archive_hash.update(chunk)

    tables = []
    with zipfile.ZipFile(path) as archive:
        names = archive.namelist()
        if len(names) != len(set(names)):
            raise ValueError("archive contains duplicate member names")
        if "_tables/documents.jsonl" not in names:
            raise ValueError("archive is missing the root table catalog")
        invalid = archive.testzip()
        if invalid:
            raise ValueError(f"ZIP integrity check failed: {invalid}")

        for name in sorted(names):
            if not name.endswith("/documents.jsonl"):
                continue
            table = name.removesuffix("/documents.jsonl")
            ids = set()
            with archive.open(name) as source:
                for line_number, line in enumerate(source, 1):
                    if not line.strip():
                        continue
                    try:
                        doc = json.loads(line)
                    except (json.JSONDecodeError, UnicodeDecodeError) as error:
                        raise ValueError(f"invalid JSON: {name}:{line_number}") from error
                    if not isinstance(doc, dict):
                        raise ValueError(f"expected a document: {name}:{line_number}")
                    if table.split("/")[-1] == "_tables":
                        table_name = doc.get("name")
                        prefix = table.removesuffix("_tables")
                        if not isinstance(table_name, str) or (
                            f"{prefix}{table_name}/documents.jsonl" not in names
                        ):
                            raise ValueError(f"catalog table is missing its data: {name}:{line_number}")
                        continue
                    doc_id = doc.get("_id")
                    if not isinstance(doc_id, str) or not doc_id:
                        raise ValueError(f"missing document ID: {name}:{line_number}")
                    if doc_id in ids:
                        raise ValueError(f"duplicate document ID: {name}:{line_number}")
                    ids.add(doc_id)
            if table.split("/")[-1] == "_tables":
                continue
            id_hash = hashlib.sha256()
            for doc_id in sorted(ids):
                id_hash.update(doc_id.encode("utf-8") + b"\n")
            tables.append(
                {
                    "table": table,
                    "documents": len(ids),
                    "id_sha256": id_hash.hexdigest(),
                }
            )

    return {
        "format_version": 1,
        "archive": path.name,
        "archive_sha256": archive_hash.hexdigest(),
        "tables": tables,
    }


def check_against(result: dict, previous: dict, guarded: list[str]) -> None:
    counts = {table["table"]: table["documents"] for table in result["tables"]}
    for table in previous["tables"]:
        name = table["table"]
        if name not in counts:
            raise ValueError(f"table {name} is missing, the previous export had it")
        if name in guarded and counts[name] < table["documents"]:
            raise ValueError(f"table {name} shrank from {table['documents']} to {counts[name]} documents")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("export", type=Path)
    parser.add_argument("--meta", action="append", default=[], metavar="KEY=VALUE", help="recorded in the manifest")
    parser.add_argument("--require", action="append", default=[], metavar="TABLE", help="fail if the table is missing")
    parser.add_argument("--previous", type=Path, help="fail if a table of this earlier manifest is missing")
    parser.add_argument("--guard", action="append", default=[], metavar="TABLE", help="with --previous: fail if it shrank")
    args = parser.parse_args()
    try:
        result = manifest(args.export)
        result["meta"] = dict(item.split("=", 1) for item in args.meta)
        missing = set(args.require) - {table["table"] for table in result["tables"]}
        if missing:
            raise ValueError(f"required tables are missing: {', '.join(sorted(missing))}")
        if args.previous:
            check_against(result, json.loads(args.previous.read_text()), args.guard)
    except (OSError, ValueError, zipfile.BadZipFile) as error:
        print(f"Export validation failed: {error}", file=sys.stderr)
        return 1
    print(json.dumps(result, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
