# Security, privacy, and content-pipeline audit

Static, read-only review of `docs/sol-audit-2026-12-02` at `af4bf3c4`: parent authentication and dashboard, app entry points and policy XML, bundled lesson loading, both downloadable media paths, APK updates, and Gradle/signing. Cross-checked `HANDOFF.md`, both prior audits, and the packaging/schema docs; prior findings are included only where still open and marked as such. `engine-sync` is not in the current module list (`android/settings.gradle.kts:25–45`); lesson loading reads APK assets (`android/core-content/src/main/java/com/maxinesworld/corecontent/ContentLessonLoader.kt:34`, `context.assets.open(...)`), and no production ZIP importer was found. No live build, merged-manifest inspection, device test, or network probe was performed. The source manifest exposes a launcher and keeps its FileProvider non-exported; it disables backup and supplies cloud/device-transfer exclusions (`android/app/src/main/AndroidManifest.xml:13–15,22–37`; `android/app/src/main/res/xml/data_extraction_rules.xml:8–21`). No production call site for progress sync, telemetry SDK integration, or checked-in release signing credentials was found in the reviewed source; Quick Bits does permit playback-related requests to destinations chosen by the catalog (F-03). The previously fixed mini-game network kill switch, unsupported media schema rejection, and OTA checksum-token validation were not re-reported.

### F-01 [P0] The shared PIN and math recovery defeat the caregiver gate

- **Evidence:** `android/feature-auth/src/main/java/com/maxinesworld/featureauth/ParentAuthManager.kt:34,53–61` declares `const val DEFAULT_PIN` and provisions `hashPin(DEFAULT_PIN, salt)`; `:108–122` restores that hash and `prefs.remove(KEY_LOCKED_UNTIL)`. `android/feature-parent/src/main/java/com/maxinesworld/featureparent/ParentGateScreen.kt:335–345,399–408` exposes recovery even during lockout and calls `viewModel.onResetPin` after `challenge.verify(answerInput)`; failure only sets `errorText`. `android/feature-auth/src/main/java/com/maxinesworld/featureauth/ParentAuthViewModel.kt:381–385` compares against `factorA * factorB`. Still open: prior audit A-01/A-02.
- **Impact:** The factory credential is shared across installations. Recovery requires no caregiver-held secret and clears the persisted lockout, so even a non-default credential would not protect the dashboard. The dashboard can change God Mode, revoke badges, and initiate APK updates (`android/feature-parent/src/main/java/com/maxinesworld/featureparent/ParentDashboardScreen.kt:360–370,421–434`).
- **Fix:** Require a caregiver-chosen PIN during provisioning. Replace arithmetic recovery in both UIs with a caregiver-held recovery secret or a device credential only if the child does not know it. Enforce recovery authorization and rate limits in the auth service. Treat shipped default credentials as unprovisioned and require authorized re-enrollment.
- **Effort:** L. **Change risk:** high.

### F-02 [P1] Quick Bits trusts remote IDs as on-device file paths

- **Evidence:** `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsRepository.kt:76–83` decodes the cleartext response as `QuickBitsCatalog`; `:107–114,119–126` uses `File(storageDir, "${item.id}.mp4")` and `File(storageDir, "${item.id}.mp4.part")` without ID validation or containment. `:141,159–161` opens `FileOutputStream(tempFile)` and promotes it with `tempFile.renameTo(targetFile)`. The child's screen wires `onDownloadSingle` and `onDownloadAll` to the view model (`android/app/src/main/java/com/maxinesworld/app/MaxinesNavGraph.kt:317–332`).
- **Impact:** A modified LAN catalog and a download action can direct writes outside the Quick Bits cache, to app-writable paths constrained by the generated `.mp4` and `.mp4.part` suffixes. Path components in an ID can also make the app treat an existing out-of-cache MP4 as the selected clip. This is not evidence of arbitrary DB/PIN overwrite or code execution.
- **Fix:** Validate unique IDs against a strict ASCII single-segment allowlist at catalog acceptance and again at the storage boundary; require canonical containment for reads, writes, deletes, and promotions. Prefer locally generated or digest-derived paths. Add traversal and duplicate-ID regression cases.
- **Effort:** S. **Change risk:** low.

### F-03 [P1] Quick Bits lets an unauthenticated catalog choose playback and thumbnail sources

- **Evidence:** `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsRepository.kt:76–83` loads `http://10.10.10.33/quickbits/quickbits_catalog.json` and directly decodes it; `:44–45,128–130` enables redirects and uses `.url(item.videoUrl)`. `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsScreen.kt:451–458,495–499` supplies `Uri.parse(itemUi.item.videoUrl)` to the player and opens thumbnails with `java.net.URL(url).openStream()`. `QuickBitsRepository.kt:154–163` rejects only an empty file before promotion; `android/core-model/src/main/java/com/maxinesworld/coremodel/QuickBitsModels.kt:18–30` defines `videoUrl` and `thumbnailUrl` but no digest.
- **Impact:** A party able to alter LAN responses can replace child-facing clips and images, including downloaded clips that remain available offline. The catalog can also cause connections to unrelated HTTPS destinations, exposing connection metadata and playback or thumbnail activity. There is no evidence these requests include the child's name or learning records.
- **Fix:** Prefer the APK-bundled catalog until a publisher-signed replacement is available. Use relative paths resolved against fixed HTTPS origins; reject non-HTTPS URLs, unexpected origins, and redirects at every fetch path. Require a trusted digest and exact byte length before persisting media. For streamed content, authenticate the endpoint and serve only approved assets.
- **Effort:** M. **Change risk:** medium.

### F-04 [P1] The lesson-video catalog accepts unsigned replacements and older revisions

- **Evidence:** `android/app/src/main/java/com/maxinesworld/app/di/MediaModule.kt:23–24` supplies the HTTP catalog origin; `android/app/src/main/res/xml/network_security_config.xml:6–9` permits cleartext on both LAN IPs. `android/core-network/src/main/java/com/maxinesworld/corenetwork/MediaLibrary.kt:63–82` does `fetchRaw`, `parse`, `storage.writeCatalog(raw)`, then sets `cachedCatalog = parsed`. `android/core-network/src/main/java/com/maxinesworld/corenetwork/MediaCatalogParser.kt:25–27,54–57` checks schema version, hash syntax, and positive size, not provenance or freshness. `android/core-model/src/main/java/com/maxinesworld/coremodel/MediaModels.kt:44–47` has `catalogVersion` and `generatedAt`, but refresh compares neither against a last accepted publication revision. `android/core-network/src/main/java/com/maxinesworld/corenetwork/MediaStorage.kt:60–70` checks bytes against `asset.sha256` from that catalog. `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/VideoLibraryViewModel.kt:340–344` passes `asset.assessment` to `submitQuizAnswer`.
- **Impact:** An on-path party or compromised mirror can change child-facing video and quiz content or replay a superseded catalog. An attacker-controlled digest is not publisher authentication; verification still blocks ordinary corruption against an honest manifest. Bundled core lessons are not replaced by this path.
- **Fix:** Require HTTPS and verify a publisher-signed manifest containing media digests, lengths, assessment data, and a monotonically increasing revision. Persist the verified revision with the catalog; reject older revisions from either mirror and retain the last trusted catalog on failure. Handle intentional rollback as a new signed revision.
- **Effort:** L. **Change risk:** medium.

### F-05 [P1] OTA verifies a same-origin HTTP checksum but not app identity before handoff

- **Evidence:** `android/feature-parent/src/main/java/com/maxinesworld/featureparent/ParentDashboardScreen.kt:47–48,421–425` uses HTTP endpoints and passes no pinned hash. `android/core-network/src/main/java/com/maxinesworld/corenetwork/AppUpdateManager.kt:94–96,131–148,160–165,217` uses `fetchSidecarChecksum(servedFromUrl!!)` and `URL("$apkUrl.sha256")`, accepts a parseable archive with a higher `versionCode`, and hands it off via `Intent.ACTION_VIEW`. Candidate package name and signing identity are not checked.
- **Impact:** A modified LAN response can make the app label an unrelated APK ready and launch install UI for it; installing it still requires platform permission and user confirmation. Android signature checks protect updates to the existing package against a different signer; this is not silent installation or a verified signature bypass. Prior audit A-05 remains open; the missing package-name check is material because a different package is not an update to the existing one.
- **Fix:** Verify the application ID and platform-verified signing identity/approved lineage before `ReadyToInstall`; use signed, HTTPS release metadata rather than a same-origin checksum as the trust anchor. Recheck the exact candidate before sharing it, keep it in a dedicated private cache subdirectory, and scope the FileProvider to that directory (`android/app/src/main/res/xml/file_paths.xml:3–5` currently maps three whole roots).
- **Effort:** M. **Change risk:** medium.

### F-06 [P2] Active download paths lack trusted resource limits

- **Evidence:** `android/core-network/src/main/java/com/maxinesworld/corenetwork/MediaCatalogClient.kt:23–24` reads `body.string()` unbounded; `MediaCatalogParser.kt:57` requires only `asset.sizeBytes > 0`, and `MediaDownloader.kt:49–58` caps writes only at `asset.sizeBytes`. `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsRepository.kt:81,138–150` buffers the catalog and uses `expectedBytes` only for `onProgress`. `android/core-network/src/main/java/com/maxinesworld/corenetwork/AppUpdateManager.kt:185–201,225–227` tracks update progress without enforcing a hard cap and calls `it.readBytes()` on the sidecar.
- **Impact:** Oversized responses can terminate the app through memory pressure or exhaust available storage. Main catalog retrieval can occur without a download tap (`android/app/src/main/java/com/maxinesworld/app/MainActivity.kt:26–33`); the large binary write paths require downloads. The separate `MediaCacheManager.reserve()` helper is not called by these download paths, so fixing the older A-10 eviction defect alone will not bound them.
- **Fix:** Enforce independent limits on bytes read, catalog entries, thumbnails/decoded dimensions, media/APK size, and aggregate disk use including partials. Cancel over-budget requests and remove incomplete output; reserve and account for space across concurrent downloads.
- **Effort:** M. **Change risk:** medium.

### F-07 [P2] Parent dashboard is not bound to a live caregiver session

- **Evidence:** `android/app/src/main/java/com/maxinesworld/app/MaxinesNavGraph.kt:368–386` navigates after `onAuthenticated`, but the dashboard destination checks only `arguments?.getString("childId")` before `ParentDashboardScreen(...)`; `android/app/src/main/java/com/maxinesworld/app/MainActivity.kt:44–45` uses `rememberNavController()`. Sensitive actions such as `godModeManager.setEnabled(childId, enabled)` have no session check (`android/feature-parent/src/main/java/com/maxinesworld/featureparent/ParentDashboardScreen.kt:367–370`). Still open: prior audit A-08.
- **Impact:** An already-open dashboard has no caregiver session expiry or background relock. Route rendering itself would also accept restored navigation state without re-authentication. No external route injection was confirmed from the source manifest/graph; exact process-restoration behavior on a device was not tested.
- **Fix:** Issue a short-lived in-memory caregiver session on successful unlock, invalidate it when the protected flow ends or the app backgrounds, and enforce it at destination entry and before privileged mutations. Never restore authorization from navigation state.
- **Effort:** M. **Change risk:** medium.

### F-08 [P2] Main video playback can reuse bytes that do not match the current manifest

- **Evidence:** `android/core-network/src/main/java/com/maxinesworld/corenetwork/MediaLibrary.kt:74–76,133–142` replaces the catalog but returns a cache hit on `it.isFile && it.length() > 0L`; the fallback also checks only existence and nonzero length. `android/core-network/src/main/java/com/maxinesworld/corenetwork/MediaStorage.kt:38–40` already checks size and SHA-256 in `isVerified`, but `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/VideoLibraryViewModel.kt:177–183,221–223` displays the local path and skips download when it is non-null.
- **Impact:** When a catalog corrects a clip but retains its ID, a formerly verified file can continue playing with the new quiz or metadata. A nonempty damaged file is also still considered downloaded. This is not a claim that other apps can write to the private media directory.
- **Fix:** Resolve local media against the active asset digest and size. Use content-addressed filenames or a verified file index keyed by manifest digest; invalidate hits on refresh, and reverify on an I/O dispatcher before use when identity changes.
- **Effort:** M. **Change risk:** medium.

### F-09 [P2] Lockout depends on mutable wall time and unsaturated shift arithmetic

- **Evidence:** `android/feature-auth/src/main/java/com/maxinesworld/featureauth/ParentAuthManager.kt:80–91` computes `now + duration` from `System.currentTimeMillis()`, uses `(BASE_LOCKOUT_MILLIS shl (lockLevel - 1)).coerceAtMost(MAX_LOCKOUT_MILLIS)`, and reads attempts before the `edit`; `android/feature-parent/src/main/java/com/maxinesworld/featureparent/ParentGateScreen.kt:99–104` compares the stored deadline to wall time.
- **Impact:** A clock change, where device policy allows one, can shorten or lengthen a lockout. Sufficient accumulated failures can make the shift wrap and break escalation; concurrent failure updates can also lose increments because the read and write are separate. These are secondary weaknesses, not prerequisites for F-01.
- **Fix:** Centralize verification and failure accounting; update attempts and deadline in a single serialized transaction, saturate before shifting, and use monotonic time while a boot session is active with a bounded, documented reboot policy.
- **Effort:** M. **Change risk:** medium.

### F-10 [P2] The stored PIN verifier is cheap to guess offline

- **Evidence:** `android/feature-auth/src/main/java/com/maxinesworld/featureauth/ParentAuthManager.kt:20,27–28,126–127,149–163` uses `preferencesDataStore(name = "auth_prefs")`, a random salt and `MessageDigest.isEqual`, but computes the verifier with `MessageDigest.getInstance("SHA-256").digest(first)` after only one prior SHA-256 pass. Still open: prior audit A-09.
- **Impact:** If app-private storage is acquired independently, guessing a caregiver-chosen six-digit PIN is cheap and bypasses online rate limits. The manifest's backup exclusions reduce exposure; this is not a finding that regular Android backup exposes the verifier.
- **Fix:** Version the verifier, use a calibrated PBKDF2-HMAC-SHA256 or Argon2id KDF, and consider binding it to a non-exportable Android Keystore key. Keep the salt and constant-time comparison; migrate valid non-default credentials on verified entry.
- **Effort:** M. **Change risk:** medium.

### F-11 [P2] Gradle inputs are versioned but not fully verified or locked

- **Evidence:** `android/gradle/wrapper/gradle-wrapper.properties:3–5` has a fixed `distributionUrl` and `validateDistributionUrl=true`, but no `distributionSha256Sum`. `android/settings.gradle.kts:15–21` restricts repositories and `android/gradle/libs.versions.toml:2–17` pins direct versions; no dependency lockfiles or `android/gradle/verification-metadata.xml` are tracked. `.github/workflows/release-gate.yml:37,45–46,61` uses `actions/checkout@v4`, `gradle/actions/setup-gradle@v4`, and `actions/upload-artifact@v4` rather than immutable action SHAs.
- **Impact:** CI and release workstations lack a checked-in checksum constraint on the Gradle distribution and resolved artifact bytes; transitively resolved inputs may drift. GitHub action tags can move. This is a supply-chain control gap, not evidence of malicious artifacts or leaked signing keys.
- **Fix:** Pin the official wrapper distribution hash, enforce strict dependency verification and transitive lockfiles, and pin CI actions to reviewed commit SHAs. Update pins through reviewed changes.
- **Effort:** M. **Change risk:** medium.

### F-12 [P2] Release version codes depend on local checkout history

- **Evidence:** `android/app/build.gradle.kts:13–26,36–37` uses `ProcessBuilder("git", "rev-list", "--count", "HEAD")` with fallback `70`, and `ProcessBuilder("git", "describe", "--tags", "--always")`. `.github/workflows/release-gate.yml:37` uses `actions/checkout@v4` with no full-history option, and `:56–67` builds and publishes an unsigned candidate; `:13–16` says the signed APK is built separately on a workstation. `android/core-network/src/main/java/com/maxinesworld/corenetwork/AppUpdateManager.kt:142–145` rejects `candidateCode <= installedCode`.
- **Impact:** A shallow tag checkout and a full-history workstation checkout can generate different version codes for the same commit. Branch divergence or the fallback can also make a legitimate upgrade look stale. This weakens release reproducibility and can block security updates; it does not bypass the Android downgrade check.
- **Fix:** Use a committed or release-pipeline-assigned monotonic code shared by tag CI and signing. Fail release builds without valid release metadata and compare application ID, version, and signer at publication.
- **Effort:** M. **Change risk:** medium.

### F-13 [P3] The dormant ZIP helper checks expansion limits after writing

- **Evidence:** `android/core-content/src/main/java/com/maxinesworld/corecontent/ContentVerifier.kt:66–81` checks canonical containment, then calls `zis.copyTo(destFile.outputStream())` before checking `totalBytes > maxTotalBytes`; cleanup runs before `extracted.add(destFile)`. At `:93–102` the stream closes only on normal completion. No production caller was found; `android/docs/content-sync-and-rollback.md:37–44` documents removal of the runtime importer.
- **Impact:** There is no identified shipping ZIP entry point. If reused as the verifier for an import, it could write an oversized entry before stopping, leave that file behind, or leave partial output after an extraction error. The current canonical check does not support a finding of runtime ZIP-slip.
- **Fix:** Delete unused importer code, or require a fresh staging directory, validate entry paths and uniqueness, enforce cumulative limits before each write, and clean the entire staging tree on all failures before any activation.
- **Effort:** S. **Change risk:** low.

### F-14 [P3] Bundled SVG rendering enables file access unnecessarily

- **Evidence:** `android/engine-activity/src/main/java/com/maxinesworld/engineactivity/renderers/AssetSvgPreview.kt:43–46` disables JavaScript and content access but sets `settings.allowFileAccess = true`; `:65–74` intercepts HTTP(S) only, and `:83–94` reads packaged SVGs and calls `loadDataWithBaseURL` with a `file:///android_asset/` base.
- **Impact:** This widens the privileges of a renderer that needs only packaged assets. No remote SVG ingestion or verified file disclosure was found. This is separate from the already-fixed mini-game WebView.
- **Fix:** Disable file access and set `blockNetworkLoads = true`. If relative bundled references are required, serve only approved assets via an AndroidX WebView asset loader or replace the WebView renderer.
- **Effort:** S. **Change risk:** low.

## Open questions

1. Can the actual release merged manifest be reviewed for library-added exported components, permissions, and intent filters once the existing build finishes?
2. Does a supported tablet restore the dashboard after process recreation, and which lifecycle transition should revoke caregiver access?
3. Can Quick Bits use only the APK-bundled catalog until authenticated distribution ships, and who will hold the publisher signing key?
4. Has any deployed version ever scheduled `ProgressSyncWorker`? No current production scheduling call was found; the dormant worker still calls `syncRepository.sync` (`android/feature-progress/src/main/java/com/maxinesworld/featureprogress/ProgressSyncWorker.kt:22–26`), and that repository calls `pushSync(pushReq)` with per-child records (`android/feature-progress/src/main/java/com/maxinesworld/featureprogress/ProgressSyncRepository.kt:59–70`) through the default HTTP client (`android/core-network/src/main/java/com/maxinesworld/corenetwork/ApiClient.kt:30,42`). Confirm old releases before deciding whether to explicitly cancel persisted jobs.
