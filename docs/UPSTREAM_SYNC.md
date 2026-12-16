# Incorporating upstream changes

Mosaic is independently maintained. The operator chooses whether to incorporate
all upstream changes, a selection, or an adapted implementation. Repo
Intelligence may provide optional advisory information; it is not required for
authorization, validation or publication.

Work on a dedicated branch from verified `origin/main`, never directly on
`main`. Preserve the meanings of `origin` (Mosaic) and `upstream`
(Wholphin), and existing worktrees and changes. Fetch and inspect current refs,
commits, dependencies and affected files before selecting a specific upstream
revision. Retain source attribution and applicable licenses.

## Approaches

- **Full merge:** merge the selected upstream revision on the integration branch
  using ordinary Git. Inspect every conflict and the entire effective diff,
  including cleanly merged changes; resolve semantic differences explicitly.
- **Selective:** cherry-pick selected commits or coherent dependent groups
  (prefer `git cherry-pick -x` for attribution). Review dependencies and tests.
- **Adapted:** implement an appropriate adaptation and record its upstream
  commit or PR and material differences in the commit and PR description.

Review Git history and previous PR descriptions to identify incorporated,
adapted and deferred changes. An ancestor relationship does not prove a feature
was retained; conversely a cherry-pick or adaptation need not be an ancestor.
Document decisions in the relevant PR when needed, without a mandatory ledger.

## Review checklist

- Preserve Mosaic branding, application ID, signing, versioning, updater,
  Development and Stable release processes. Inherited upstream publishing
  workflows `.github/workflows/main.yml`, `.github/workflows/pr.yml` and
  `.github/workflows/release.yml` are intentionally absent; do not restore or
  execute them without explicit review. Review any
  additional upstream workflows, composite actions, permissions and secrets.
- Preserve Seerr-custom authentication, sessions, API contracts and generated
  client, requests, downloads and acquisition behavior; Watchlist, Fresh,
  Leaving Soon, Collections and cross-surface membership must continue working.
- Review Jellyfin API/SDK compatibility, playback including Zidoo and resume,
  focus/navigation, session isolation, persistent preferences/protobuf and any
  database migrations. Review both clean merges and conflicting files.
- Inspect the effective diff, exclusions, security and dependency changes.
  Run relevant local regression tests and device acceptance where applicable.
  Protected-main PRs still require `CI / Full validation` under the established
  validation classification; exact-tree reuse and delivery safeguards remain.
- Obtain explicit user authorization before publication. Use a normal PR and
  protected-branch process; human review is responsible for semantic correctness.
  Never assume a successful textual merge or CI alone proves device behavior.

Previous managed-sync operational guidance and decisions are historical. The
Stage 1 retirement archive is in the external Mosaic diagnostics workspace;
the Git history also retains the original tracked documents.
