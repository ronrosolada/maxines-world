# Legacy tools archive

Scripts here are retired from the live pipeline. They are kept for reference
and provenance, not for reuse.

- `android-tools/` — retired Android build/content helpers.
- `android-tools/one-off-content/` — scripts written for a single content
  migration or repair pass. Their output is already committed under
  `android/app/build/assets/`; re-running them against current content is not
  supported.
- `media-generation/` — one-off sticker generation and integration scripts.
- `content_engine/` — the pre-Kotlin text-lesson engine.

Live tooling lives in:

- `tools/` — release signing, lesson review, and catalog tooling.
- `android/tools/` — content validation gates and content/media maintenance
  tools that are still run by hand or by CI.

Convention for anything in `android/tools/` that mutates content: dry run is
the default, and the change only lands with an explicit `--write`. `--check`
means "validate and fail if the repo is out of date", never "write". A tool
that needs both is a tool with a bug.
