# Mosaic roadmap

This is the canonical product and engineering roadmap. Detailed completed-program evidence is in
the [history index](history/README.md); current architecture and operation have dedicated owners in
the [documentation index](README.md).

## Current engineering phase

- T0-1 validation, operator UX, and pipeline simplification — complete.
- T0-2 bounded authority/bootstrap/diagnostic corrections — complete.
- T0-3.0 Mosaic identity establishment — complete.
- T0-3 Documentation, Wiki & Roadmap consolidation — complete through D7.
- **Baseline T0 — complete.** The final acceptance found no unresolved baseline blocker.

Baseline closure confirms the current engineering foundation; it does not imply that Mosaic's
product feature roadmap is complete.

## Current priorities

1. Resume evidence-driven Mosaic product development from the feature roadmap below.
2. Keep infrastructure and cross-repository work demand-driven rather than reopening completed T0
   programs without new evidence.

## Baseline T0 closure

The final acceptance confirmed T0-1, T0-2, T0-3.0, and T0-3 remain complete and coherent. Current
operation retains PR-only integration, authoritative hosted validation, exact-tree protected-main
reuse, independent Development eligibility, isolated signing, exact-byte Stable promotion,
Hold-plus-forward-fix recovery, Mosaic-only downstream authentication, and human authority over
upstream REVIEW/conflict Drafts.

Live read-only verification at closure found the protected repository settings, required
`Full validation`, Environments, configured Sync Bot credential names, and merge-commit-only model
intact. Recent PR/main CI and scheduled upstream operation were green. Existing upstream Draft PR
#58 is an authenticated human-review waiting state under the accepted model, not a baseline defect.
External settings remain manually administered; future UI/device validation, Wiki publication,
cross-repository standardization, and the feature backlog are non-blocking future responsibilities.

## Product direction

Mosaic should feel like one integrated media application rather than a Jellyfin client with isolated
add-ons. Jellyfin remains authoritative for local playback. Optional Seerr-backed capabilities add
discovery, requests, acquisition awareness, watchlists, and unavailable-content context without
breaking the base Jellyfin experience.

Shared media identity and independently sourced state should be reusable across Library, Series,
Downloads, Discover, Watchlist, Collections, and Suggestions. See
[ARCHITECTURE.md](ARCHITECTURE.md) for the stable model.

## Feature roadmap

### Acquisition and library integrity

- Completed and emulator-accepted Downloads visual redesign: a sectioned poster-card grid with
  acquisition overlays, progress activity, remaining-time presentation, and custom-page focus,
  Back and Details-return behavior. Tracker membership and polling remain unchanged. Physical-TV
  acceptance, Back across simultaneously populated sections, and live active-download animation/
  countdown acceptance remain outstanding.
- Continue real-world hardening of acquisition tracking and Jellyfin readiness.
- Improve progress, completion feedback, and low-storage guidance.
- Preserve contextual season-integrity evaluation from trusted expectations plus fresh Jellyfin and
  acquisition evidence; do not introduce continuous whole-library auditing.
- Consider separate Movies/Series Acquiring rows only after evaluating the existing Home surface.

### Series completeness

- Add Continuing/Ended production status.
- Improve More Seasons selection, availability filtering, and focus behavior.
- Keep available and unavailable seasons in one coherent series experience.

### Watchlist

- Phase 2 local review candidate: personal paginated destination, exclusive category filters,
  session-scoped membership, and page/Discover-detail actions. Device acceptance and publication
  remain separate; personal identity and backend capability failures do not become empty lists.
- Add a dedicated destination, filtering, sorting, and grouping.
- Reuse watchlist membership on cards and across Discover, Collections, and Suggestions.

### Collections and franchises

- Combine locally available and unavailable collection items.
- Reuse TMDB collection identity where appropriate.
- Completed and operator-accepted Collections Details redesign (Phases 1-5): a collection
  overview leads into a focus-driven member and Recommended Collections browser with stable grid
  geometry, dynamic backdrops, authoritative availability, and exact Details-return restoration.
  Collection-level genres and rating are derived conservatively from loaded members; no backend
  change or focus-driven metadata request is required. Physical-TV acceptance remains outstanding.
- Explore broader franchise relationships and release/chronological viewing orders.

### Discover

- Evolve the landing experience across movies, series, animation/anime, and franchises.
- Add useful genre, decade, studio, network, country, and language browsing.
- Surface local availability and request/acquisition state without duplicating state logic.
- The standalone Fresh page candidate supports All, Movies, Shows, Animation, and Documentary
  with typed cards, server pagination, sorting, and the existing Quick Request host. Runtime
  acceptance and protected-main integration remain separate gates.

### Suggestions and automation

- Build availability-, watchlist-, collection-, and franchise-aware suggestions.
- Design opt-in next-season acquisition with duplicate-request and specials safeguards.
- Investigate quality-upgrade actions when higher profiles are genuinely available.

### Playback

- Expand external-player resume, completion, progress, and chapter-thumbnail validation.
- Preserve exact Jellyfin readiness and destination identity.

### External integrations

- Operator-accepted native Seerr subtitle issue reporting: Movie and Series
  Details, regular Season-card long-press, and exact Episode/Special Episode
  actions use the current user's Seerr session, status and idempotent-issue
  capabilities. Exact issue state controls submission; aggregate Series/Season
  state is presentation-only. Physical Special Episode and status-service
  outage acceptance remain outstanding; Stable publication is separate.
- Investigate optional Trakt, IMDb, and TMDB list integrations.
- Define import versus live synchronization and keep core Jellyfin use independent.

## Engineering direction

- Centralize reusable media state incrementally rather than replacing all upstream models.
- Keep the operator-accepted conditional custom-page focus boundary as a narrow maintenance
  correction. Evaluate native Discover/Library browsing focus patterns separately before broader
  simplification; loading/empty/error ownership and focus-restoration timing remain open questions.
- Keep integrations optional and preserve graceful degradation.
- Prefer native GitHub/Git/Gradle capabilities over custom lifecycle state.
- Revisit performance, dependencies, security tooling, or cross-repository standardization only from
  concrete evidence and separately approved scope.
- Maintain one protected downstream integration branch and PR-only integration; do not introduce a
  permanent staging branch without a demonstrated need.

## Major completed foundations

- Protected PR-only integration with authoritative hosted validation and exact-tree main reuse.
- Automatic change-aware Development Build → isolated Sign → Publish.
- Zero-input exact-byte Stable Promotion and emergency Hold/forward-fix policy.
- Ownership-aware hosted upstream synchronization with human-controlled REVIEW/conflict resolution.
- Permanent Mosaic repository, package, signer, updater, asset, URI, and presentation identity.
- Android TV Home acquisition presentation, season-scoped state, and contextual integrity foundation.

Acceptance chronology, measurements, incidents, SHAs, PRs, and run IDs remain available through
[historical engineering records](history/README.md), not this roadmap.
