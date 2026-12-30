# Mosaic development handoff

This is the current development-continuity handoff, not a release ledger or a substitute for the
[roadmap](MOSAIC_ROADMAP.md), [architecture](ARCHITECTURE.md), or operating guides in the
[documentation index](README.md). Historical acceptance applies only to the tested candidate and
scenarios; source implementation alone does not establish device, deployment or release acceptance.

## Project and working model

Mosaic is an independently maintained personal Android TV application derived from Wholphin.
Jellyfin owns the local playable library; optional Seerr-custom integration adds discovery,
requests, acquisition awareness, Watchlist and other context. Preserve useful upstream behavior and
existing native mechanisms where practical. Unavailable Seerr data must not prevent ordinary
Jellyfin browsing and playback or be represented as confirmed absence.

Inspect the branch, working tree and active Git operations before changing anything. Protect
unrelated and unpublished work. Use ordinary purpose-specific branches and the protected `main`
workflow. Managed upstream synchronization was retired in PR #150: ordinary merges, selective
cherry-picks and adapted changes remain available with human semantic review. See
[upstream incorporation](UPSTREAM_SYNC.md).

Publication requires explicit authorization. Normal PR publication can request native auto-merge;
`-ReviewOnly` leaves it disabled. [PR preparation](PREPARE_PR.md) and [validation](VALIDATION.md)
define the exact workflow and hosted checks. Local Fast feedback is not hosted Full validation.
[Development delivery](MOSAIC_DEVELOPMENT_RELEASE.md), [signing](MOSAIC_SIGNING.md) and
[Stable/Hold](MOSAIC_STABLE.md) own release and recovery requirements: do not infer Stable
promotion or production deployment from a Development release. Production changes require their
own authority.

## Baseline and active work

Stage 4D.1 is an unpublished Fresh native-browsing candidate based on main
`9cc5e7716b74c70e953c2722c257300226ae3b84`. It reuses the Discover header and poster grid while
retaining Fresh's session fence, typed keys, server-side paging and independent View Options.
Fresh explicitly requests Included visibility, not a local eligibility or membership calculation.
Its five categories are server queries. Ordinary resume does not reload the feed; a new destination
entry creates a new ViewModel and initial query, while retry remains available. The operator reports
all six 4D.1C.1 physical-TV acceptance groups passing on the tested Debug APK. This is group-level
operator evidence, not independent proof of every exceptional scenario or production performance.
The Movies membership checkpoint remains separate and must not be inferred to be part of this work.

Stage 4D.1B adds a local, opt-in shared hidden action row to Fresh and Watchlist V2. It uses the
absolute dataset position, not a loaded-window index, for first-row Up. Native Discover keeps its
existing behavior. Fresh's loading focus owner and Details-return epoch remain intentionally in
place as safeguards in the accepted candidate. The header/selected-details layouts are separate.
The operator reported Part 1 on the earlier 4D.1B APK and all six acceptance groups on the later
4D.1C.1 APK. Exact request counts, quantitative performance, exhaustive outages, session-switch
permutations and optional playback decoder paths remain unverified. The candidate is unpublished.

Stage 3B is integrated and published to Development v1.0.135. Its recorded device scenarios do not
establish every playback or Zidoo case. Stage 3C is a local, uncommitted native upstream merge
candidate; preserve the separate unpublished Movies membership checkpoint for Stage 4. A native
merge records intentionally excluded upstream changes in ancestry, so record their rationale in the
external Stage 3C disposition rather than expecting later Git merges to reoffer them.

As of 2026-12-17, the verified documentation baseline is `0667065c579316f066ab1e87588817315168988c`.
Recheck current `origin/main` before starting new work; a checkout or this snapshot may be older.

- Watchlist V2 Phases 1–6C were integrated in PR #149 and published as Development v1.0.130.
  The original Watchlist remains available alongside V2 under the existing eligibility conditions.
- Phase 5 filtering received operator physical-TV acceptance for 40/40 scenarios. Phase 6C received
  acceptance for 28/28 across the original and corrected builds. The later release-visibility
  change passed authenticated release-variant emulator checks; that specific delta was not tested
  on physical TV. These do not imply acceptance of every exceptional state or later build.
- PR #150 retired managed synchronization; PR #151 added explicit review-only PR publication.
  Repository and documentation cleanup is in progress and remains unpublished.
- **Local, unpublished checkpoint:** `feat/movies-membership-indicators` at
  `fee2777b51b82abb81a23159b2c9918712339f47`. Discover Movies has Watchlist, Fresh and Leaving
  Soon indicators; the native Movies Library has Watchlist and Leaving Soon indicators. The
  implementation uses the existing generic membership API, typed identities, bounded asynchronous
  batches, user/session isolation and Watchlist mutation reconciliation. The indicator row is
  provisional. Preserve the checkpoint, reassess it after relevant upstream changes, and separately
  validate request counts, latency and actual Seerr outage behavior. Broader rollout and final
  placement, layout and customization remain decisions, not accepted design.

Current intended sequence, subject to separate approvals: review and validate the Stage 3C merge,
perform operator-managed runtime acceptance, and only then adapt and independently validate the
membership checkpoint. Worktree removal, branch deletion, merge commitment and publication remain
separate decisions.

Stage 3C retains bounded item-page caching but uses an O(unique visible items) typed identity and
page-location index for compacted Discover results. Sequential deep restoration and index memory
remain unmeasured on a TV. Card preference migration checks protobuf message presence, preserving an
explicitly all-disabled message; it must not use a historical upstream version threshold. Seerr
blocklist operations require the matched current session and typed movie/TV identity. The upstream
exported arbitrary-URL image provider was deferred, as was removal of a device-specific workaround.
Explicit Release lint reported errors in unchanged/generated code including API 24/25 compatibility
risks; a separate clean baseline run was not performed. Do not treat successful APK assembly as a
clean lint or physical-device result.

## Product and architecture continuity

- Watchlist V2 is a native-first reference for aligning Fresh, Leaving Soon, Collections and other
  browsing surfaces. Reuse suitable Discover/Library components, existing server contracts, paging,
  focus, navigation and lifecycle behavior. Shared artwork and media summaries need review by
  surface; no rule requires every page to depend on a Watchlist-specific endpoint or a universal
  custom-page framework.
- Treat typed media identity, current user and server, navigation-entry lifetime and asynchronous
  results as boundaries. Reject stale session responses. A missing provider ID, incomplete response
  or failed membership read is unknown, not absent. Preserve mutation reconciliation and existing
  indicators without per-card or focus-driven network requests.
- Jellyfin playability, Seerr request/availability and acquisition progress are different facts.
  Navigate to native Details only with an appropriately verified current-user Jellyfin identity;
  ambiguous or unavailable mapping must fail safely. Seerr global availability does not prove that
  the current Jellyfin user can play an item.
- Recheck request permissions and exact media/season scope at submission. Foreign pending requests
  are not editable by another user. Do not silently widen episode, season or subtitle issue scope.
  Seerr issue capability, user attribution, pending protection and duplicate semantics remain
  distinct from Jellyfin authentication. Quick Request must not let the opening held OK trigger
  a second action or mount before eligibility and the originating session are established.
- Acquisition tracking is shared and demand-driven; do not add an independent polling loop for a
  new UI consumer. A recently discovered list window is not a complete history, and completion in
  Seerr is not necessarily Jellyfin readiness. Preserve terminal shutdown and session fencing.
- Collection count snapshots and visible collection members use different predicates. Unknown
  counts are not zero, and Seerr availability is not per-user Jellyfin ownership. Keep the approved
  behavior for unreleased members and do not infer release status from date alone.
- Keep native TV D-pad interaction, drawer/dialog ownership, scroll and destination focus restoration
  intact. The accepted conditional custom-page boundary retains loading ownership but avoids being
  a focus-exit target when its child owns focus; do not replace it with a device-specific Back
  workaround. Use stable typed identity, not a mutable grid index, when restoring a paged result.
  Later architectural simplification is a separate task.

## Outstanding evidence and risks

- G01 page-initialization attribution remains open. Deferring a page-three prefetch did not show a
  repeatable benefit in the measured experiment; emulator Debug observations do not establish
  physical-TV performance.
- G04 live import-to-Jellyfin-ready and off-window acquisition transitions require separate evidence.
  G29 collection-import acceptance does not establish removal and post-removal behavior. Shared
  CardGrid Back/Details-return acceptance does not establish the separate G14K long-press case.
- Physical-TV Back tests confirmed the bounded collection member, poster, nested-return and remote
  scenarios for the tested correction. Loading, empty, error, dialog and duplicate-callback risks
  not covered by those scenarios remain separate. Do not infer physical-device input behavior from
  emulator keyboard input.
- Downloads presentation, availability reconciliation, subtitle special-episode and outage paths,
  and external-player/Zidoo resume, completion and progress each need scenario-specific evidence;
  consult the roadmap and feature guidance before changing or claiming acceptance for them.
- The earlier clean-build Hilt classpath failure did not recur in isolated clean checks, but its
  cause was not established. Treat a later incremental pass as neither proof of its cause nor a
  substitute for the required hosted validation.
- G03 historically attributed a leaked error response to the Jellyfin SDK 1.7.1 path, not Mosaic's
  generated Seerr client; sustained resource growth was not demonstrated. Check the current SDK
  and evidence before treating that historical observation as a present defect or adding a fix.

Future avatar navigation, updater UX, minimalist authentication, fixed-server configuration,
unified authentication and changes to existing feature gates or version restrictions are separate
investigations or decisions. This handoff does not authorize implementation, upstream integration,
publication, deployment or deletion.

## Where to continue

Start with [agent guidance](AGENTS.md), the [roadmap](MOSAIC_ROADMAP.md) and
[architecture](ARCHITECTURE.md). Use [features](MOSAIC_FEATURES.md),
[observed issues](OBSERVED_MINOR_ISSUES.md) and the [user guide](USER_GUIDE.md) for their respective
topics. [The documentation index](README.md) links the operational owners. Historical engineering
records remain evidence, not current operating instructions; follow dated claims to their original
records before relying on them.
