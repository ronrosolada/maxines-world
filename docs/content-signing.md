# Catalog signing

Media and Quick Bits catalogs are authenticated with Ed25519 detached
signatures. The app refuses a catalog whose `.sig` is missing or invalid and
keeps the last accepted catalog instead.

## Keys

- Public key: compiled into `android/core-network` as `CATALOG_PUBLIC_KEY`
  (see `build.gradle.kts`; override with `-Pmaxines.catalogPublicKey=...`).
- Private key: `~/.config/maxines-world/catalog-signing-key.pem` (mode 0600).
  Back it up with the household secrets. Losing it requires shipping an app
  build with a new public key.

## Signing after a content update

```bash
cd /path/to/maxines-world
./tools/sign_catalogs.py \
  /mnt/user/appdata/maxines-world-content/server/content/media/catalog.json \
  /mnt/user/appdata/maxines-world-content/server/content/quickbits/quickbits_catalog.json
```

The script writes `<catalog>.sig` beside each file (base64, one line). The
content container serves the signatures as static files; no server change is
needed. Always re-run after regenerating either catalog, otherwise clients
will keep the previous accepted catalog.

`MAXINES_CATALOG_KEY=/path/to/key.pem` overrides the private-key path.
