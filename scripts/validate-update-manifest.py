#!/usr/bin/env python3
"""Validate update.json against docs/android-update-manifest.schema.json."""

from __future__ import annotations

import json
import sys
from pathlib import Path

from jsonschema import Draft202012Validator


def main() -> int:
    root = Path(__file__).resolve().parent.parent
    schema_path = root / "docs" / "android-update-manifest.schema.json"
    manifest_path = root / "update.json"

    try:
        schema = json.loads(schema_path.read_text(encoding="utf-8"))
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    except FileNotFoundError as e:
        print(f"ERROR: missing file: {e.filename}", file=sys.stderr)
        return 1
    except json.JSONDecodeError as e:
        print(f"ERROR: invalid JSON: {e}", file=sys.stderr)
        return 1

    try:
        Draft202012Validator.check_schema(schema)
    except Exception as e:
        print(f"ERROR: invalid schema {schema_path}: {e}", file=sys.stderr)
        return 1

    errors = sorted(Draft202012Validator(schema).iter_errors(manifest), key=lambda err: list(err.path))
    if errors:
        print(f"ERROR: {manifest_path} does not match {schema_path}", file=sys.stderr)
        for err in errors:
            path = ".".join(str(p) for p in err.path) or "<root>"
            print(f"- {path}: {err.message}", file=sys.stderr)
        return 1

    print(f"OK: {manifest_path.name} matches {schema_path.name}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
