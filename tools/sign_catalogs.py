#!/usr/bin/env python3
"""Sign Maxine's World catalogs with the household Ed25519 key.

Usage:
  sign_catalogs.py path/to/catalog.json [more.json ...]

Writes `<file>.sig` (base64, one line) next to each catalog. The matching
public key is compiled into the app as `CATALOG_PUBLIC_KEY`
(android/core-network/build.gradle.kts).

Private key: ~/.config/maxines-world/catalog-signing-key.pem by default;
override with MAXINES_CATALOG_KEY. Losing this key means shipping a new app
build with the new public key, so back it up with the other household secrets.
"""
from __future__ import annotations

import base64
import os
import pathlib
import sys

from cryptography.hazmat.primitives import serialization


def main(argv: list[str]) -> int:
    if len(argv) < 2:
        print(__doc__, file=sys.stderr)
        return 2
    key_path = pathlib.Path(
        os.environ.get("MAXINES_CATALOG_KEY", "~/.config/maxines-world/catalog-signing-key.pem")
    ).expanduser()
    key = serialization.load_pem_private_key(key_path.read_bytes(), password=None)
    for raw_path in argv[1:]:
        path = pathlib.Path(raw_path)
        signature = key.sign(path.read_bytes())
        sig_path = path.with_name(path.name + ".sig")
        sig_path.write_text(base64.b64encode(signature).decode("ascii") + "\n")
        print(f"signed {path} -> {sig_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
