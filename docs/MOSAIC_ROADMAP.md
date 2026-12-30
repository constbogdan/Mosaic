# Mosaic product and engineering roadmap

Mosaic is an independently maintained personal Android TV application derived from Wholphin.
Jellyfin remains authoritative for the local playable library; optional Seerr-custom capabilities
extend discovery, requests and acquisition context without making ordinary Jellyfin use depend on
Seerr. The aim is one coherent experience, not a single authority for every kind of media state.

This is the authoritative planning roadmap. [Features](MOSAIC_FEATURES.md) describe implementation,
[architecture](ARCHITECTURE.md) owns technical boundaries, [observed issues](OBSERVED_MINOR_ISSUES.md)
records detailed defects, and the [handoff](CODEX_HANDOFF.md) carries current continuity. Historical
records may predate later integrations; verify dated evidence before treating an old status as current.
An implementation, Development publication, emulator check and physical-TV
acceptance are distinct claims.

Status labels below mean **integrated**, **local/unpublished**, **partial**, **pending acceptance**,
**deferred**, **proposed** or **requires decision**. Proposals and historical investigations do not
authorize implementation. The order within a section is not a promised schedule.

## Current sequence and milestone

**Integrated / Development published:** Stage 3B targets Jellyfin 12 and Android 7 and was
published through Development v1.0.135. Its device-specific acceptance remains bounded by the
recorded scenarios. **Local/unpublished:** Stage 3C prepares a native upstream merge with browsing,
card customization, Home and native collection changes; validation and operator TV acceptance
remain separate. The Stage 4 membership checkpoint adaptation remains separate.

The operator's current sequence is documentation consolidation and separately approved publication;
authorized workspace/branch cleanup; review and incorporation of worthwhile upstream changes; then
adaptation and revalidation of the preserved membership checkpoint and further browsing work.
Worktree removal, local branch deletion and remote branch deletion require separate decisions.

- **Integrated:** Watchlist V2 Phases 1–6C were published in Development v1.0.130 through PR #149.
  The original Watchlist and V2 coexist. Phase 5 filtering received 40/40 physical-TV acceptance;
  Phase 6C received 28/28 across two builds. The later release-visibility change was accepted on
  an authenticated release-variant emulator, not a physical TV.
- **Integrated:** managed synchronization retirement (PR #150), review-only PR publication
  (PR #151), Mosaic identity and the T0 engineering baseline. Stage 2B documentation cleanup is
  in progress; Stage 2C cleanup and Stage 3 upstream incorporation remain separate work.
- **Local/unpublished:** `feat/movies-membership-indicators` at
  `fee2777b51b82abb81a23159b2c9918712339f47` adds Watchlist/Fresh/Leaving Soon to Discover Movies
  and Watchlist/Leaving Soon to the native Movies Library. Preserve it; it has not been integrated
  into main. Adapt and revalidate it after relevant upstream changes.

## Watchlist and unified browsing

**Integrated:** Watchlist V2 reuses native Discover presentation, selected-details header,
filters, sorting, paging and personal-session mechanisms. Category and multi-genre filtering,
native View Options and card actions have bounded acceptance. Artwork and summaries use available
data and optional enrichment; do not infer availability or ownership from missing data. The original
Watchlist remains available; removal or replacement needs a separate decision.

**Partial / requires decision:** collection/franchise grouping; persisted preferences beyond the
existing V2 controls; and consistent Watchlist state on other surfaces. The operator recalls
request-to-Watchlist, viewing history and administrator visibility as historical requirements.
Seerr's documented baseline has explicit intent, a per-user Jellyfin watched projection, authorized
cross-user views and separately retained activity/intent evidence; requests do not automatically
add membership. Mosaic does not expose every backend history or administrative capability. Reconcile
remaining requirements with those existing authorities before designing additional state. V2 currently exposes added-date
and title sorting, not the historically proposed year sort; genre filtering is not genre grouping.

**Proposed:** investigate native per-user Like/Dislike and optional hiding of disliked content.
Jellyfin preferences and Seerr observation are distinct from played state; do not mark items watched
as a hiding shortcut or change historical playback state. Cross-surface filtering, complete identity
sets, paging and user isolation need explicit design and operator approval.

**Direction:** use V2 as a native-first reference when aligning Fresh, Leaving Soon, Collections,
Downloads and other suitable pages. Reuse existing cards, headers, paging, filters, lifecycle,
focus, Back and backend operations where their semantics fit. Review shared synopsis, backdrop,
clear-logo, rating and media-summary retrieval across surfaces; missing fields remain optional.
This is not a decision to route every page through a Watchlist-specific API or to add a universal
custom-page framework. Per-surface loading, error and empty states must remain usable.

## Cross-surface membership and card presentation

**Integrated foundation:** authenticated, user/session-scoped membership and typed identities can
represent Watchlist, Fresh and Leaving Soon independently. **Local/unpublished:** the two Movies
surface implementations above use bounded asynchronous batches and existing reconciliation.
Unknown, missing IDs, incomplete results and service failures are not confirmed absence. Do not
perform network requests for each card or focus event; preserve existing native overlays.

**Deferred / requires decision:** expand to applicable movie and series surfaces, Collections,
Suggestions, Home and related media; assess season/episode semantics only where supported. Consider
availability, acquisition/request status, watched state and playback progress as separate facts.
The current row is provisional: preserve simultaneous memberships and assess TV readability,
placement, hierarchy and visibility preferences after broader coverage. Revalidate request counts,
latency and actual Seerr-outage behavior; do not claim these were measured. The local Stage 3C
candidate adapts upstream native card customization and Discover changes; the preserved membership
checkpoint must still be adapted and independently validated against that result.

## Discovery, Fresh and Leaving Soon

**Partial:** Discover already supports movie/series browsing, filtering and existing Seerr
availability/request presentation. Continue assessing animation/anime, documentary, franchises,
genre and decade/year browsing, and studio, network, streaming origin, country and language options.
Filtering and totals must be correct before pagination; unsupported source fields are not silently
invented. Whether to redesign the landing page or add new source tabs remains a product decision.

**Integrated:** Mosaic has Fresh and Leaving Soon destinations backed by Seerr-custom. Fresh is a
rebuildable recent-candidate/release-history projection, not permanent Watchlist or acquisition
state; source retention affects its visible history. Leaving Soon represents scheduled removal,
not a per-season or watched-state guarantee. Each source owns its own eligibility and lifecycle.
The operator-approved Leaving Soon scope closed the historical season-level projection concern
without implementing that broader behavior; do not call it a delivered correction.

**Partial / deferred:** native-first page and selected-header alignment, applicable filters/sorts,
metadata/artwork, user-specific watched state, focus/Back, large-data performance and outage/refresh
behavior need per-surface evidence. Seerr owns its datasets, retention and server-side filtering;
backend query, snapshot and SQL changes require separate authorization. A local Fresh worktree
contains historical uncommitted material; compare it with integrated behavior before reusing it.

**Local candidate, unpublished:** Stage 4D.1 aligns Fresh with the native Discover header and
poster grid. Mosaic requests Included visibility and exposes five server-side categories. The
operator reports all six physical-TV acceptance groups passing on the 4D.1C.1 Debug APK; this is
group-level evidence, not exhaustive production or session-switch validation.

**Local candidate, unpublished:** Stage 4D.1B adds an opt-in shared hidden
action-row interaction to Fresh and Watchlist V2, retaining the native browser and Fresh focus
safeguards. The operator accepted Part 1 on the earlier APK and reports all six acceptance groups
passing on the revised APK. Request counts, quantitative performance, exhaustive outages and
optional playback decoder paths remain unverified.

**Future direction, not authorized for implementation:** retain the simple five-category Fresh and
Watchlist V2 interfaces. Consider independent media-type and category queries for suitable native
Movies and Shows pages, with illustrative All, Live Action, Animation and Documentary tabs within
each media context. Labels and classification semantics require separate design; Live Action must
not be assumed to mean merely excluding Animation and Documentary. Reuse native browsing components,
respect dataset ownership, and verify each backend contract: Jellyfin library and Seerr catalog
filtering may require different implementations.

## Collections and franchises

**Integrated / partly accepted:** Collections browsing and Details combine catalog context with
availability and retain navigation/focus state. Operator-observed collection import into an existing
or new collection updated membership and counts; this does not establish removal, final-anchor
removal or post-removal transitions. The physical Back correction was accepted only for its traced
member, poster, nested-return and remote scenarios. Other loading/error/dialog and deep-scroll
cases require their own evidence.

**Partial:** Jellyfin, TMDb and Seerr identities, global counts, visible parts and current-user
playability have distinct semantics. Unknown counts are not zero; unreleased members and nullable
metadata need truthful presentation. Continue evaluating filtering, sorting, similar collections,
configuration and restoration without assuming every count equals visible cards.

**Proposed:** surface wholly unavailable collections related to a Watchlist, add collection
membership indicators and suggestions, and model wider franchises/shared universes with release or
chronological viewing order. Their source of truth, identity, authorization and presentation remain
open decisions; do not replace formal collection membership with inferred franchise relationships.

## Requests, Downloads and acquisition

**Integrated:** movie and series requests, season-aware request actions, a shared acquisition
tracker, Home Acquiring and Downloads presentation connect request state to Jellyfin readiness.
Downloads can navigate to an available exact TV season when safely identified. Ordinary Movies and
Series grids remain Jellyfin-local rather than receiving synthetic acquiring items.

**Partial / pending acceptance:** continue real-world testing of pending/approval, queued,
downloading, import/finalizing, error, cancellation, retry and completion paths, including TV
seasons, replacements and navigation. The shared tracker discovers a bounded recent window plus
known targeted items; it is not a complete request-membership oracle. G04 live import-to-ready and
off-window transitions remain separate evidence gaps. A Seerr availability or progress signal does
not itself establish playable Jellyfin content.

**Deferred / proposed:** reliable completion feedback or notifications, low-storage warnings,
optional separate Movies/Series Acquiring rows, broader progress indicators and request scheduling.
Inspect actual byte/progress telemetry before considering fluid interpolation; display smoothing
must stop when evidence stops and never change authoritative state. Higher-quality upgrades need
genuinely supported profiles and an explicit action; they are not the same as missing-item requests.
Reuse the existing tracker rather than adding a second polling loop.

## Series and persistent library integrity

**Integrated:** known local and Seerr seasons can appear together with placeholders, numeric season
ordering, request-more-seasons and availability context. Trusted released-episode expectations are
persisted separately from short-lived Downloads history. On series open or explicit refresh, the
contextual integrity evaluation compares expectations with fresh Jellyfin playable episodes and
current acquisition coverage. Missing episode numbers and incomplete status are recomputed, not
persisted as a stale complete/incomplete verdict; a later evaluation clears a warning when content
becomes playable. Do not infer identity or coverage from an ambiguous title or queue position.

**Partial:** review the More Seasons dialog's actionable filtering, duplicate selections,
partially available seasons, exact requested scope, permissions and TV focus. Add Continuing/Ended
production status if supported. The refreshed PR #1919 trial branch
`refresh/pr-1919-missing-seasons` at `a471b1e42d9af9844b8afe6efc7859bbe39e3992` is separate from
current main; compare its refinements before reuse rather than assuming either wholesale integration
or absence of the existing feature.

**Requires decision:** whether relevant Jellyfin library updates should trigger further contextual
reevaluation, and whether a lightweight periodic check is justified. Neither is an approved
whole-library crawler or background repair service. Preserve released-episode expectations after
acquisition-history expiry, distinguish active coverage from genuinely missing content, and
validate self-healing against fresh playable inventory.

## Suggestions and optional automation

**Proposed:** availability-, Watchlist-, collection- and franchise-aware suggestions, including
continuing a franchise, newly available watched-list items, missing entries and the next season.
Optional next-season acquisition would require explicit user opt-in, a completion threshold,
duplicate/pending checks, specials safeguards and per-series control; no background automation is
approved by this roadmap. Optional Trakt, IMDb, TMDb and other lists may support browse or import;
decide import versus live synchronization and permissions before proposing implementation.

## Playback, users and integration

**Integrated / needs targeted validation:** native and external playback coexist. Continue
scenario-specific verification of resume, play-from-start, Continue Watching, watched state,
progress, audio/subtitle preferences, chapter thumbnails, Direct Play/transcoding and multiple
versions. Zidoo and SMB/external-player behavior is device-dependent; an absent dashboard session
does not alone prove failed resume, and observed source behavior is not physical-device acceptance.

**Operator-reported deployment:** Jellyfin 12.4.0 and Seerr-custom v1.0.63 are deployed. This does
not establish Mosaic compatibility for every API, player or device; validate affected scenarios
without assuming the earlier Jellyfin 10.10.7 production baseline is current. Preserve per-user and
per-server session isolation and fail safely on authentication or provider-identity ambiguity.

**Separate future decisions:** avatar-to-Settings/update UX, minimalist login, fixed servers,
Jellyfin/Seerr sign-in coordination, and changes to existing feature gates or inherited server-version
restrictions. Investigations and desired outcomes do not authorize an authentication or navigation
rewrite. Subtitle issue reporting uses exact selected scope and existing authenticated Seerr
capabilities; special-episode and status-outage physical acceptance remain separate.

## TV interaction, stability and performance

**Partly accepted:** shared CardGrid Back/Details-return and the conditional collection focus
boundary passed bounded physical scenarios; do not generalize to all loading, empty, error, dialog,
long-press or remote paths. Preserve drawer ownership, destination focus and scroll restoration.
G14K long press remains a separate question. Check accessibility and simultaneous badges at TV
distance when new presentation is proposed.

**Open evidence:** G01 initialization attribution and physical-TV timing remain unresolved; the
tested page-three prefetch deferral showed no repeatable benefit and is not an approved optimization.
G04 and G29 transition gaps are listed above. An earlier SDK error-response leak was attributed in a
bounded historical test; check the current dependency before treating it as a present defect.
The earlier clean-build Hilt classpath failure did not recur in isolated clean checks, but its cause
is unknown. See [observed issues](OBSERVED_MINOR_ISSUES.md) for the incomplete-badge flicker,
Discover Search acquisition presentation and possible tracker-publication lag; a stale UI is not
automatically a backend failure.

**Deferred:** measure initial loading, pagination, request counts, invalidation, background work,
memory and large-library behavior before choosing optimizations. Reuse existing diagnostics; do not
turn source-derived estimates into measured performance claims.

## Upstream and delivery

Upstream incorporation may use ordinary full merges, selective cherry-picks or adapted changes
after human review and separate authorization. Review Jellyfin Kotlin SDK migration, Android minimum
version, build/dependency changes, native card customization, Discover pager and playback fixes
against current downstream behavior and device compatibility. Do not assume all changes before a
release boundary are compatible, and do not silently discard accepted downstream functionality.

Protected-main validation, native auto-merge versus `-ReviewOnly`, Development publication, isolated
signing, exact-byte Stable promotion and Hold/forward recovery are owned by the
[documentation index](README.md) and its linked operating guides. Future update notifications,
Settings organization, optional security/dependency/review tooling and store distribution are
separate decisions driven by actual need; no new publication machinery is approved here.
