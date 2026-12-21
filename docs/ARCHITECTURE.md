# Mosaic architecture

This document is the canonical owner for Mosaic's stable application and engineering architecture.
It describes boundaries and direction, not implementation chronology or operator procedure.

## Product model

Mosaic is a downstream Android TV product derived from
[Wholphin](https://github.com/damontecres/Wholphin). Jellyfin remains the source of truth for the
local, playable library. Seerr extends the experience with discovery, requests, availability,
acquisition state, watchlists, and metadata for content not yet present in Jellyfin.

Extended integrations are optional. When they are disabled, unreachable, or incomplete, ordinary
Jellyfin browsing and playback must remain usable. Mosaic should present one coherent media product,
while retaining truthful source authority rather than treating every backend signal as equivalent.

## Application structure

The Android application follows the existing navigation, ViewModel, repository/service, and shared
domain/data boundaries. New product state should be computed outside individual composables and
made reusable across Library, Series, Downloads, Discover, Watchlist, Collections, and Suggestions.
Adoption is incremental: existing upstream models and screens remain valid consumers.

## Runtime composition and sources

`DestinationContent` selects native and Mosaic destinations; Compose screens observe their
ViewModels and repositories, while Hilt provides long-lived services. Jellyfin's authenticated
client supplies user-scoped `BaseItem` UUIDs, library paging, images, playback and user data.
`SeerrService` owns the optional Seerr connection and generated client from `seerr-api.yml`.
The source-specific session objects capture the authenticated connection and fence asynchronous
results against user/server changes. Persistent settings and native library display preferences
remain separate from transient session caches and network results.

Catalog identity is a typed movie/TV TMDb ID; Seerr's internal `Media.id`, request ID, Jellyfin
UUID and TMDb collection ID are not interchangeable. An identity index is a hint, not proof that
the currently authenticated Jellyfin user can see or play an item. Exact mapping and current
playability must be revalidated; missing or ambiguous identity remains unknown.

| Surface | Dataset and presentation | Boundaries |
| --- | --- | --- |
| Original Watchlist and V2 | `WatchlistSessionSource` / `WatchlistRepository`; personal Seerr pages and typed identity. V2 composes native Discover cards, grid/header and View Options. | Page/window, in-memory membership and mutation reconciliation are user/session scoped. V2 and original coexist. |
| Discover Movies/Series | Seerr Discover pages through `DiscoverRequestPager`, `CardGrid` and `DiscoverItemCard`. | Compacted typed identities retain an O(visible identities) index while item pages are bounded; the filtered total is unknown until exhausted. TMDb catalog data and Seerr `mediaInfo` are not proof of local access. |
| Fresh / Leaving Soon | `FreshSessionSource` / `LeavingSoonSessionSource`, each with its own Seerr dataset and paging. | Fresh is a retained-source projection; Leaving Soon is removal scheduling, not a playback guarantee. |
| Collections / Details | `CollectionsSessionSource` uses Library Collections and collection details; member metadata and requests have their own presentation. | Collection IDs, global counts, visible members and current-user playability differ. |
| Downloads / Home Acquiring | Shared `SeerrAcquisitionTracker`, ledger, state index and Jellyfin readiness projections. | Bounded discovery and tracked work are not a complete history or personal request oracle. |
| Native Movies/Series Library and Details | Jellyfin collection pager, `CollectionFolderView`, `GridCard` and Jellyfin detail destinations. | Native user data, watched and progress remain Jellyfin-owned; ordinary grids do not synthesize Seerr items. |

Page-level focus, paging, refresh and selected-item treatment remain partly independent between
custom screens. Reuse is real but not a single universal browser. `CardGrid`, native cards,
`ViewOptionsDialog` and navigation are shared where appropriate. The accepted conditional
`CustomPageFocus` boundary can own focus while loading but avoids becoming a focus-exit target when
a child owns it; do not generalize its bounded physical acceptance to every loading/dialog path.

### State and metadata contracts

The authenticated `GET /api/v1/media/membership` operation accepts up to 100 typed keys and
selected Watchlist, Fresh, Leaving Soon and Collections dimensions. It returns independently scoped
membership; it is not an availability or playability query. `WatchlistRepository` owns an in-memory
personal membership cache and mutation/session fencing. Failure, incomplete responses and missing
identity must not be interpreted as confirmed absence. The published client uses the Watchlist
dimension; the separately preserved Movies indicator checkpoint is **not published**.

Seerr's `GET /api/v1/media` lists persisted media and supports status filters; typed movie/TV
details and discovery responses also carry Seerr availability. This is not a single bounded,
typed-key availability lookup equivalent to membership, nor a current-user Jellyfin playability
check. Acquisition is a distinct, transient projection; watched and progress are user-specific
Jellyfin data. Client presentation must not collapse these facts into a single Boolean.

Watchlist pages request optional page enrichment: Seerr uses its TMDb details/cache path to
populate nullable poster, backdrop, overview, vote and genre summary data; the client maps the
available fields into its native selected-details presentation. The page request, not every focus
event, is the source of those summaries. Discover and Fresh use their own response/metadata paths;
Leaving Soon and Collections have different projections. Native Library uses Jellyfin images and
metadata. Shared imagery and summary mechanisms are an architectural opportunity, not a decision
to reuse the Watchlist endpoint everywhere; exact provider traffic and latency require measurement.

Seerr owns Watchlist intent, its user-scoped watched projection, discovery and the Fresh/removal
datasets. Its deployed-source documentation describes explicit membership independent of requests;
automatic request-to-Watchlist is therefore an unmet historical intention, not a current guarantee.
Mosaic owns Android TV rendering, local navigation, session-aware consumption and contextual
integrity evaluation. Jellyfin owns actual local media and per-user playback facts.

Native playback and external-player handoff share Jellyfin session and item identity but device
resume, completion, progress, SMB and chapter behavior require separate runtime evidence. Subtitle
issue reporting uses the existing authenticated Seerr client and exact movie/series/season/episode
scope; capability, user authorization, duplicate and outage handling remain distinct from playback.

Prefer existing native browsing, navigation, focus and paging components when aligning custom
surfaces. Preserve the established Back contract and loading, empty and error ownership. Avoid
per-card requests or treating unavailable membership data as confirmed absence. The Watchlist V2
implementation is a reference, not a requirement for other pages to depend on a Watchlist API.

### Authority and state

- **Jellyfin library/playability:** only fresh usable Jellyfin items prove that content can be
  navigated to or played.
- **Seerr discovery/request state:** describes catalog availability, request intent, and request
  lifecycle; it does not prove Jellyfin readiness.
- **Acquisition lifecycle:** answers whether content is queued, downloading, importing, recently
  completed, or awaiting Jellyfin discovery. It is transient operational state.
- **Library integrity:** compares persisted trusted released-episode expectations with fresh
  Jellyfin playability and current acquisition coverage. It is not acquisition history.
- **Persistent season expectations:** retain only stable identity and expected released episode
  numbers. Live counts, missing results, and complete/incomplete conclusions are recomputed.

TV navigation should use the most specific verified Jellyfin destination available, including exact
season and episode identities. Seerr availability alone must never be used as a playback target.

### Shared media direction

Media identity and independently sourced state should support composition rather than screen-local
copies. A title may simultaneously be local, partially available, requested, acquiring, incomplete,
watchlisted, related to a collection, or eligible for an upgrade. Capabilities should gate
fork-added orchestration at semantic boundaries without disabling unrelated upstream behavior,
bug fixes, navigation, or presentation.

## Engineering and delivery architecture

Canonical operating owners are:

| Concern | Owner |
| --- | --- |
| Pull-request preparation and publication | [PREPARE_PR.md](PREPARE_PR.md) |
| Local and hosted validation authority | [VALIDATION.md](VALIDATION.md) |
| Development eligibility and publication | [MOSAIC_DEVELOPMENT_RELEASE.md](MOSAIC_DEVELOPMENT_RELEASE.md) |
| Signing identity, custody, isolation, verification | [MOSAIC_SIGNING.md](MOSAIC_SIGNING.md) |
| Stable Promotion and Hold | [MOSAIC_STABLE.md](MOSAIC_STABLE.md) |
| Upstream ownership and integration | [UPSTREAM_SYNC.md](UPSTREAM_SYNC.md) |
| Product and machine identity | [MOSAIC_IDENTITY.md](MOSAIC_IDENTITY.md) |

PR validation and protected-main exact-tree reuse are distinct from Development release
eligibility. Release assembly occurs only in the authenticated final-main context when required.
Signing credentials exist only inside the isolated signing boundary. Stable authenticates and
promotes exact Development bytes; it never rebuilds or re-signs them.

Ordinary downstream publication, protected-branch merge execution, Environment authorization, and
upstream incorporation have separate authorities. Ordinary merges, selective cherry-picks and
adapted changes require human semantic review under [UPSTREAM_SYNC.md](UPSTREAM_SYNC.md). The former
managed synchronization process is retired. Force push and uncertain identity are never recovery
mechanisms.

The exact downstream repository is `constbogdan/Mosaic`; the upstream source remains
`damontecres/Wholphin`. Historical `wholphin-*` protocol identities are intentionally stable where
they authenticate existing evidence or candidate lifecycles.

## Historical rationale

Detailed T0, Item 6, I06, I07, performance, delivery, and identity acceptance evidence remains in
[revision-pinned Git history](https://github.com/constbogdan/Mosaic/tree/0667065c579316f066ab1e87588817315168988c/docs).
Historical records explain why these boundaries exist but do not replace the current owners above.
