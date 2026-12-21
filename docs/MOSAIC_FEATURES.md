# Mosaic feature catalog

This catalog describes implemented Mosaic-specific capabilities on the assessed integrated source,
not a promise that every device or backend scenario has been accepted. The [roadmap](MOSAIC_ROADMAP.md)
owns proposals and outstanding work; [architecture](ARCHITECTURE.md) owns technical boundaries and
[observed issues](OBSERVED_MINOR_ISSUES.md) owns known observations. Wholphin supplies the underlying
Android TV application. Optional Seerr features require an eligible configured connection and
supported backend; ordinary Jellyfin browsing and playback should remain usable without it.

## Discovery and personal browsing

- **Discover:** existing Seerr-backed Movies, Series, search, request and detail surfaces show
  catalog metadata and supported availability/request presentation. Metadata and access vary by
  source; Seerr availability does not prove a Jellyfin playback target.
- **Watchlist and Watchlist V2:** both destinations remain available. V2 uses native Discover
  cards, selected details, View Options and personal-session data, with categories including
  Animation and Documentary, genre multiselect, sorting, Random and paging. The original remains
  available. Watchlist V2 Phases 1–6C were published in Development v1.0.130; Phase 5 and Phase 6C
  have bounded physical acceptance, and the final release-visibility adjustment was accepted on
  an authenticated emulator. Genre grouping and year sorting are not current V2 features.
- **Fresh:** a Seerr-custom recent-candidate destination with source-specific categories and
  paging. Its population depends on retained source history and configured eligibility; it is not
  a permanent archive or a guarantee of playability.
- **Leaving Soon:** Seerr-custom scheduled-removal browsing with movie/series filtering and
  schedule context. Season-specific removal is not a guarantee of a separate season-level card.
- **Collections:** browse the Seerr library-anchored catalogue and collection details, including
  catalog members, request actions and similar collections where supported. Global collection
  counts and currently visible/playable Jellyfin members do not have identical semantics.

## Requests, acquisition and integrity

- **Requests and seasons:** request supported movies, series and seasons through Seerr, subject to
  permissions, server settings and approval. Series Details can combine local and catalog seasons,
  display placeholders, and offer a request-more-seasons action. Fine-grained request-selection and
  focus cases remain under review; an independent upstream trial is not assumed integrated.
- **Downloads and Home Acquiring:** a shared tracker and readiness projection provide active,
  processing, recent and problem context; supported available TV entries can navigate to the exact
  Jellyfin season. Tracking is bounded and transient, not complete request history.
- **Library integrity:** trusted expected released episode numbers persist independently of short
  Downloads history. A contextual series evaluation compares those expectations with fresh
  Jellyfin playable episodes and current acquisition coverage; incomplete conclusions are not
  persisted as permanent truth.
- **Card state and membership:** selected surfaces reuse existing availability and acquisition
  presentation. Published personal Watchlist membership uses the generated bounded media-membership
  operation. The local Movies cross-surface indicator checkpoint is **not published**; it covers
  Discover Movies and native Movies Library only, with provisional presentation and outstanding
  outage/performance acceptance. Membership, acquisition, availability and playability differ.

## Playback and actions

- The integrated Jellyfin 12 foundation adds separate AVC and HEVC level overrides. Both default
  to automatic device detection; experimental direct play of invalid Dolby Vision remains disabled
  by default and requires the global experimental switch. Device acceptance remains outstanding.

- Native and selected external players, including device-dependent external/SMB integrations,
  use the existing playback flows. Resume, completion, progress, subtitles, media versions and
  chapter behavior need scenario-specific device evidence; source support is not universal device
  acceptance.
- **Report subtitle issue:** supported media action surfaces use the authenticated Seerr client,
  preserve the selected movie/series/season/episode scope and provide pending/result feedback.
  Availability depends on server capability and user authorization; special-episode and outage
  scenarios have separate validation boundaries.

## Settings and product identity

The local Stage 3C candidate adapts native card visibility controls, configurable filtered Home
rows, and native containing-collection rows. It is not yet published or device-accepted; these
native collection rows remain distinct from Seerr catalog Collections.

Existing settings control the optional integrations, UI and update channel. Mosaic maintains its
own application identity, `mosaic:` scheme and Development/Stable updater configuration; Android
installation remains subject to device permissions. Authentication, fixed servers, avatar and
update-UX redesigns are not implemented merely because they have been investigated.
