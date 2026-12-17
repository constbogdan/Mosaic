# Mosaic Release signing contract

Current state: **permanent signing, automatic Development delivery, Stable promotion and
channel migration COMPLETE / LIVE VALIDATED**. Automatic release #2 produced 1.0.8 from
`5818b605fe64fae97bdd20feed7b1df60600d08a`; signing took 37s with no manual Environment
approval. The `release-sign` Environment and step-only credentials remain
in use. Permanent key custody, backups and prior recovery verification are unchanged;
no private material was handled in this checkpoint. Stable remains manually promoted.
See [automatic acceptance](MOSAIC_DEVELOPMENT_RELEASE.md#historical-automatic-development-and-channel-migration-acceptance)
and [Stable acceptance](MOSAIC_STABLE.md#stable-promotion-acceptance).
Earlier pending/manual-only statements below are historical checkpoints.

Current release authorization Environments are deliberately separate from technical
authentication:

| Environment | Purpose |
| --- | --- |
| `release-sign` | Authorize and protect Development signing credentials |
| `release-promote` | Authorize Stable Release mutation; no signing credentials |
| `release-hold` | Authorize emergency Stable Hold mutation; no signing credentials |

Environment approval proves who authorized an operation. Artifact, source, provenance,
package, signer, freshness, and conflict checks independently prove what may be acted on.

## Current signing authority

`MOSAIC_SIGNING.md` is the canonical owner for signing and credential custody. Release builds are
created without secrets. A fresh, isolated job receives only the exact authenticated unsigned
artifact, verifies its source/run/attempt/hash and unsigned state, then exposes the four
`release-sign` secrets only to the shared signing step. No checkout, Gradle build, untrusted script,
cache, publisher token, or upstream-sync credential shares that secret-bearing boundary. Temporary
private material is removed on every exit.

After signing, public verification requires the pinned permanent certificate, exactly one signer,
the non-debuggable `io.github.constbogdan.mosaic` package, expected version, alignment, and unchanged
non-signature payload. Development publishes only that verified result. Stable promotes the exact
Development bytes and has neither signing credentials nor permission to rebuild or re-sign them.
Other lifecycle stages may rely on a successful authenticated signing record; they may not infer
signer trust from a filename or self-reported metadata.

The zero-input **Signing Diagnostic** runs only from protected main. It validates, builds, signs,
and verifies through the same isolation contract, but cannot publish a GitHub Release or mutate
Development/Stable. It is a diagnostic for the current signer boundary, not a source-selection or
recovery bypass.

Credential custody remains external and operator-controlled. Repository documentation records only
the public certificate fingerprint and secret names; it must never contain or request the keystore,
encoded key, passwords, or private key material. The creation, first-acceptance, and retired-design
sections below are historical evidence and do not authorize regenerating or replacing the signer.

## First permanent Release signing acceptance

> Historical acceptance evidence. Current signing authority is defined above.

The standalone workflow displays **Signing Diagnostic**, retaining
`mosaic-signing-exercise.yml` and its artifact-prefix/authorization contracts. It performs
diagnostic validation/build/sign/verify only; it has no GitHub Release publisher and never
mutates Development/Stable. Its first summary explicitly says that nothing will be published,
and exact source/artifact evidence is collapsed beneath the operator result. Production signing
summaries remain distinct from the standalone diagnostic. No signer, package, Environment,
key handling, verification or source identity changes. The zero-input diagnostic and its
presentation are implemented and hosted validated; any future natural visual observation is
opportunistic rather than a completion gate. Prior signing evidence below remains historical.
See the [historical I05 presentation ledger](https://github.com/constbogdan/Mosaic/blob/0667065c579316f066ab1e87588817315168988c/docs/ITEM_6_I05_PRESENTATION.md).

Evidence supplied by the user from successful hosted execution and independent local
verification; this documentation checkpoint did not rerun signing or inspect private
material. [Mosaic signing exercise run 34323962085](https://github.com/constbogdan/Wholphin/actions/runs/34323962085)
succeeded for source `055dde77b00c9b6e814d1115422bc60f8fd334b3`, version `1.0.3`,
versionCode `3`, package `io.github.constbogdan.mosaic`.

Observed build duration: **approximately 16m43s**; isolated signing job:
**approximately 34s**. Preserve these as a measured example for future efficiency/
deduplication work, not a general performance guarantee or a pure signing-tool timing.

The downloaded artifact contained `Mosaic-release.apk` and `verification.json`.
The latter recorded these public identity/provenance values (unsigned hash is the
source record's `apkSha256`):

```yaml
applicationId: io.github.constbogdan.mosaic
certificateSha256: 63756183d6e77b2a5e7cd69b409532ee0b3c4710e13a10228dfb58186f556b84
signedApkSha256: e70dbd92d9a3f8ca0cb866a2fada9280f79f8bdfe8ad3d4ce7c1c41726ef9b4c
source:
  apkSha256: e8484f3e1356823883d6136a13e27a3d6be4ad4ecdbd87eb4f17eb6cb12803ab
  sourceSha: 055dde77b00c9b6e814d1115422bc60f8fd334b3
  sourceTree: 36aa5e90b74205998959633b710f939f2f4705c8
  upstreamBaseline: 1778bdb34caa699c0590232a7de709a889839765
  dirty: false
  publication: true
  versionCode: 3
  versionName: 1.0.3
```

Independent Android `apksigner` verification returned **Verifies**, one signer,
RSA 4096, and v1/v2/v3 all true. Signer DN:
`CN=Mosaic, OU=Development, O=Mosaic, L=Bucharest, ST=Romania, C=RO`.
The certificate SHA-256 exactly matched the pinned fingerprint above.
Independent `aapt dump badging` confirmed package `io.github.constbogdan.mosaic`,
versionCode `3` and versionName `1.0.3`.

The signed Release APK installed successfully on the Android emulator. Android reported:

```text
versionCode=3
minSdk=23
targetSdk=37
versionName=1.0.3
signatures=PackageSignatures{...}
```

The original 1.0.3 installation was preserved and subsequently updated **through Mosaic's
own updater** to 1.0.5. Android accepted it after first-use unknown-source permission,
without uninstall, ADB installation or data clearing. Existing state and the custom
Update URL survived. See the linked delivery record for the published hash and metadata.
This completes the in-place acceptance; broader device/runtime coverage is not implied.
No GitHub Release was published
by the exercise. `publication: true` denotes eligible source/version provenance, not
that a Release was published.

Permanent key custody remains outside the repository, with two independent encrypted
backups and previously successful recovery verification. Only public certificate
fingerprint/verification metadata is repository-visible; private material remains
user-controlled. Signing secrets live in the protected `release-sign`
Environment. PR jobs receive no signing credentials, and signing does not rebuild.

## Historical release sequence at first signing acceptance

This sequence records the state at the first permanent-signing checkpoint. Every listed
delivery boundary is now implemented and live validated; T0-1 later completed the CI and
developer-velocity simplification without weakening signing authority.

1. **Permanent signing identity - COMPLETE / LIVE VALIDATED.**
2. **Updater routing - COMPLETE / LIVE VALIDATED.**
3. **Rolling development release - COMPLETE / LIVE VALIDATED.**
4. **Live device in-place update acceptance - COMPLETE / LIVE VALIDATED.**
5. **Stable promotion + channel UX - COMPLETE / LIVE VALIDATED.**
6. **CI/developer-velocity simplification - COMPLETE / HOSTED VALIDATED.**

At that checkpoint, item 6 proposed a measured validation-overlap/timing audit before any
pipeline redesign. T0-1 later completed concise prepare-pr output, authoritative PR validation,
exact-tree main reuse, final-context Release assembly, and zero-build signing/publishing while
retaining the distinct trust boundaries. The 16m43s/34s timing remains historical evidence.

## Shared signer and development publication

The exercise and development publisher now bind ordinary signing jobs directly to
`release-sign` and share `.github/actions/mosaic-sign-apk/action.yml`. The
reusable-workflow secret boundary failed live and was removed; signing commands/key
scope remain unchanged. A regression test keeps both signing-job definitions identical. The original
exercise still runs Full Debug then Release; the development workflow reuses successful
exact-main push CI and builds only Release. See [publication and recovery rules](MOSAIC_DEVELOPMENT_RELEASE.md).
The direct Environment-bound signing action is now live validated through unsigned
artifact recovery; permanent signing acceptance and in-place continuity are proven. Historical future-publication statements below are superseded by this
implemented manual publisher, whose delivery was live validated through recovery.

## Implemented manual hosted exercise

Workflow: [.github/workflows/mosaic-signing-exercise.yml](../.github/workflows/mosaic-signing-exercise.yml).
It accepts only zero-input `workflow_dispatch` in `constbogdan/Mosaic` on protected main. The
workflow derives its exact source from the protected-main dispatch `github.sha`; no caller-supplied
SHA/ref/artifact/run can select a different build. This checkpoint supersedes future-only signing-job
statements in the original architecture below.

The build job runs offline acceptance, pre-commit, the existing Full Debug validation
graph first, then defaultRelease unsigned assembly and its existing vital checks in a
second Gradle invocation after success, in the same exact-SHA checkout. Both use
`-PmosaicPublication=true --no-daemon --no-parallel --max-workers=1` to bound hosted
compiler concurrency. The first live combined build exhausted memory before signing;
the sequential correction subsequently succeeded in run 34323962085 above.
Version allocation now also accepts explicitly SHA-authorized protected-main manual
exercises; ordinary PR/arbitrary-branch publication identities remain rejected.
No environment/signing credentials exist in the build job. This manual exercise
revalidates main rather than trying to promote an unrelated PR merge artifact.
Ordinary CI and its required check identity are unchanged. An exploratory full
Release lint run reported 252 errors/106 warnings, including generated Seerr API-level
usage; no baseline/suppression was added. Comprehensive lint remediation is separate
from this exercise. The workflow retains existing Full CI and assembly/vital checks.

The fresh signer job downloads only the successful build job's immutable artifact ID
from the same workflow run. Before secrets, it recomputes exact source/version identity,
checks unsigned APK hash/run/attempt, rejects prior signatures and checks alignment.
The secret-bearing step executes SDK apksigner only, without checkout, local scripts
or Gradle. Private tool diagnostics are suppressed; an EXIT trap removes the private
temporary directory. Secrets are step-scoped and no cache is used in the signing job.
After cleanup, public helpers compare all non-signature ZIP payload entries and run
verify_mosaic_apk.py for the pinned signer, Release package and allocated version.

Artifacts (7 days):

- `unsigned-mosaic-signing-exercise-1.0.N-<full-sha>-run-<run-id>-attempt-<attempt>`:
  exact universal unsigned defaultRelease APK and its source/run/hash provenance.
- `signed-mosaic-signing-exercise-1.0.N-<full-sha>-run-<run-id>-attempt-<attempt>`:
  `Mosaic-release.apk` and `verification.json` with source provenance, unsigned and
  signed SHA-256 hashes, package/version and certificate SHA-256.

The job summary links the signed artifact using the upload action's generated URL.
Download with `gh run download <run-id> --repo constbogdan/Mosaic --name <signed-artifact-name>`;
install the extracted Release APK with `adb install -r Mosaic-release.apk` for a
separately authorized device test. This is the permanent Mosaic Release identity,
not Debug; record any installed exercise version before later release testing.
Artifacts are temporary exercise evidence, not a durable accepted-release ledger.
Rebuilds may differ in bytes: do not treat a rerun as a published identity or promote
exercise APKs to a release. Durable no-replacement enforcement remains required before
publication. Rerun the entire workflow, not only failed signing jobs: provenance binds
the run attempt and deliberately rejects artifacts from an earlier attempt.

For any future exercise, select protected `main` and run:

```powershell
gh workflow run mosaic-signing-exercise.yml --repo constbogdan/Mosaic --ref main
```

The run binds the source selected by GitHub for that protected-main dispatch. Review the source/run
shown by the workflow, then apply any configured `release-sign` Environment approval; do not bypass
it. No tags, GitHub Releases, updater changes or Contents write are part of this run.

## Public custody checkpoint (2026-09-09)

The user reports successful permanent-key creation and recovery acceptance: two
independent encrypted backups exist; restore, file-hash comparison, certificate
verification and restored private-key-access verification all succeeded. This initial
custody checkpoint preceded the successful live signing acceptance recorded above. Only the public
certificate fingerprint is repository-visible; keystore/passwords/private material
remain user-controlled and must never be requested, read or handled by Codex.

Approved Release certificate SHA-256:

```text
63:75:61:83:D6:E7:7B:2A:5E:7C:D6:9B:40:95:32:EE:0B:3C:47:10:E1:3A:10:22:8D:FB:58:18:6F:55:6B:84
```

## Existing support and repository preparation

Release ID is `io.github.constbogdan.mosaic`; Debug adds `.debug`. Kotlin namespace
remains `com.github.damontecres.wholphin`. Gradle now explicitly leaves Release unsigned:
the inherited CI keystore decoding and local signing override were removed. Debug
keeps normal Android Debug signing. No Mosaic signing secret is passed to Gradle.
This intentionally replaces upstream's in-build SIGNING_KEY/KEY_ALIAS/KEY_PASSWORD/
KEY_STORE_PASSWORD mechanism. The inherited `main.yml` / `release.yml` publishers were removed in
T0-1 CP2 and remain explicit downstream-owned absences. Do not restore them to enable Mosaic or to
claim store/AAB support; any future store distribution needs a deliberately owned signing and
publication design.

Current Full CI builds universal and ABI defaultDebug APKs; only the universal PR APK
is retained for seven days. It is not a Release signing input. The manual main-only exercise
build adds defaultRelease assembly/release checks to the authoritative graph,
once, using `-PmosaicPublication=true` in a clean exact authorized main checkout.
Output selection must use the UNIVERSAL entry in
`app/build/outputs/apk/default/release/output-metadata.json`, not a wildcard that
could collect Debug/split/stale files. The explicit manual exercise and development workflow retain main Release artifacts.

## Environment and credentials (externally configured by user)

Environment name: **release-sign**. Select only protected `main` for signing;
exclude PRs, arbitrary branches and all tags initially. Stable later promotes already
signed main bytes rather than signing tag code. Require owner approval, prevent bypass
where supported, and prevent self-review if a separate reviewer is available. With
one owner, ensure the chosen review policy actually permits the intended manual
approval; audit GitHub plan/repository support before configuring it. Do not weaken
PR isolation to work around Environment limitations. Unattended signing requires a
separate explicit bounded standing authorization.

Environment secrets, entered manually by the user:

| Name | Meaning |
| --- | --- |
| MOSAIC_SIGNING_KEY | Base64-encoded PKCS12 keystore; encoding is not encryption. |
| MOSAIC_KEY_ALIAS | `mosaic-release` |
| MOSAIC_KEYSTORE_PASSWORD | Strong keystore password. |
| MOSAIC_KEY_PASSWORD | Key password; for the recommended PKCS12 setup, use the same password. |

No repository-level signing secrets and no fallback to upstream or Sync Bot names.
The expected public certificate SHA-256 belongs in reviewed
[mosaic-signing.json](../scripts/mosaic-signing.json), pinned to the established
certificate above in lowercase unseparated hex. A missing, malformed or different
fingerprint fails verification; there is no trust-on-first-use. Never paste the keystore, base64, passwords or private keys.

Validation/build: Contents read, no signing Environment or secrets. Signing: Contents
read and artifact access only, no release-writing token. A future independent publisher
may use GITHUB_TOKEN Contents write after verification, without the signing key.
Do not reuse the upstream synchronization App, add a PAT or create a release App without demonstrated
need. Only the shared isolated signer step consumes these Environment secrets.

## Historical architecture before publication implementation

The original preparation contract below is retained for context. The current Development
and Stable workflows implement its artifact transport, isolated signing, durable publication,
and promotion trust boundaries. Any future replacement must continue to bind canonical repository, successful trusted main CI,
exact source SHA, run ID/attempt, immutable artifact ID/hash and expected workflow
identity before requesting approval. A self-reported provenance JSON alone is not
proof of trusted CI. Avoid workflow_run unless all these checks are implemented.

1. Build/test unsigned Release without secrets. Record source/version metadata with
   `mosaic_version.py --publication --apk <unsigned-apk>`; its `apkSha256` is the
   unsigned input hash. Capture run/artifact identity, SDK/build-tool/dependency inputs
   and mapping files. Allocate before generating unignored worktree files.
2. In a fresh signer job, install pinned trusted SDK tools BEFORE secret injection.
   Do not execute checkout/candidate Gradle, hooks, local Actions or downloaded scripts
   with the keystore present. Trusted reviewed signing orchestration must be pinned
   independently of arbitrary artifact contents. Download only the exact validated APK
   and public provenance; check the input hash and unsigned status before any signing.
3. Check alignment before signing (`zipalign -c -P 16 4 <unsigned-apk>`). If alignment
   needs changing, produce an explicit aligned intermediate and record its hash;
   never silently replace the validated input. No compilation/rebuild is allowed.
4. Decode the Environment keystore into a unique private runner-temp directory with
   restrictive permissions, shell tracing disabled. Do not print decoded or encoded
   content; keep it out of caches/artifacts. Remove temp key material and secret env
   on every exit, including failure. Codex must not execute this private-material path.
5. Sign to a distinct output using SDK apksigner, with password ENV REFERENCES:

   ```text
   apksigner sign --ks <private-runner-temp-keystore> --ks-type PKCS12 --ks-key-alias <alias> --ks-pass env:MOSAIC_KEYSTORE_PASSWORD --key-pass env:MOSAIC_KEY_PASSWORD --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false --out <signed-apk> <unsigned-apk>
   ```

   This is a future trusted-runner command, not a command executed by Codex. v4 is
   deliberately disabled until a separately specified idsig lifecycle is needed.
   Do not alter APK contents after signing. Compare non-signature payload entries
   before/after signing; only expected APK/JAR signature additions may differ.
6. After key cleanup, run public verification (no keystore argument):

   ```text
   python scripts/verify_mosaic_apk.py --apk <signed-apk> --provenance <unsigned-provenance.json> --apksigner <sdk-apksigner> --aapt <sdk-aapt> --output <new-public-record.json>
   ```

   The prepared verifier requires SDK signature verification success, one matching
   signer, non-debuggable Mosaic package, exact positive 1.0.N/code N, clean publication
   provenance and unsigned input hash. It records signer, input provenance and final
   APK SHA-256; output creation is exclusive to prevent overwriting accepted records.
   It does not authenticate workflow provenance or prove input/output payload equality;
   those remain signer-job responsibilities above. It never reads a keystore.
7. Before any future upload, compare against existing immutable accepted identity
   records and fail on different bytes/provenance for an existing N. Persist signed
   APK, fingerprint/hash/provenance record, input identity and mapping for the support
   lifetime in approved durable storage, with backup. Seven-day PR artifacts and logs
   are insufficient. Storage/publisher wiring is future work, not implemented here.

Reference: [Android apksigner](https://developer.android.com/tools/apksigner).

## Historical creation procedure: completed, do not regenerate

The permanent key already exists. Retain these commands as historical reference,
not a next action or authorization to replace it.

Use a private terminal outside the repository and outside Codex/shell transcription.
Choose a secured directory outside source trees, cloud-sync and build caches. The
following example uses `D:\Mosaic-Key-Custody`; create/select a suitable private
directory yourself. If the target file already exists, STOP: do not replace an
existing permanent identity. Passwords are prompted, never put on command lines.

```powershell
keytool -genkeypair -keystore "D:\Mosaic-Key-Custody\mosaic-release.p12" -storetype PKCS12 -alias mosaic-release -keyalg RSA -keysize 4096 -sigalg SHA256withRSA -validity 10000
keytool -list -v -keystore "D:\Mosaic-Key-Custody\mosaic-release.p12" -storetype PKCS12 -alias mosaic-release
```

The second command displays the public certificate SHA256 fingerprint. Send only the
SHA256 hex value, optionally colon-separated; do not send full terminal transcripts.
Record alias, creation/expiry dates, certificate fingerprint and custody locations in
your password manager/offline custody record. DN fields become public certificate
metadata: use truthful values you are comfortable making public. No signing key has
been created by this task. [keytool reference](https://docs.oracle.com/en/java/javase/21/docs/specs/man/keytool.html).

## Backup and recovery procedure (initial acceptance completed)

Maintain one permanent key with at least TWO encrypted backups stored independently,
for example separate encrypted offline media/locations. Keep recovery passwords
available independently; neither GitHub nor one machine is the sole backup. Never
commit keystores/private keys or upload them as Actions artifacts. Ignore patterns
are accidental-commit protection, not permission to place private material in Git.

Before first Release, restore a backup to another secured directory without overwriting
the working copy. Compare original/restored file SHA256 locally, then verify readability:

```powershell
Get-FileHash "D:\Mosaic-Key-Custody\mosaic-release.p12" -Algorithm SHA256
Get-FileHash "E:\Mosaic-Restore-Test\mosaic-release.p12" -Algorithm SHA256
keytool -list -v -keystore "E:\Mosaic-Restore-Test\mosaic-release.p12" -storetype PKCS12 -alias mosaic-release
```

Confirm matching file hashes, alias, PrivateKeyEntry, certificate SHA256 and validity.
Listing proves the store can be read; additionally prove restored private-key use with
a local throwaway CSR (not sent to any CA), using only the restored keystore:

```powershell
keytool -certreq -keystore "E:\Mosaic-Restore-Test\mosaic-release.p12" -storetype PKCS12 -alias mosaic-release -file "E:\Mosaic-Restore-Test\restore-check.csr"
keytool -printcertreq -file "E:\Mosaic-Restore-Test\restore-check.csr"
```

Record successful restore/read/private-key-use verification privately. Securely manage
the restored copy and disposable CSR yourself; Codex must not inspect them. No APK
or permanent private key is generated by the restore test. Losing the key without
recovery ends compatible sideload updates; a replacement key generally means a new
installation/migration. Rotation requires a separately validated supported lineage,
not simply replacing the keystore. Debug key reset is not Release key recovery.

## Historical authorization boundary

At this checkpoint, permanent signing, Development delivery and in-place updater acceptance
were complete while Stable promotion was next. Stable Promotion, Hold Release, automatic
Development publication and the T0-1 CI simplification are now complete/live validated.
This historical record grants no live-operation authority.

## Updater routing contract

Stable default: `https://github.com/constbogdan/Mosaic/releases/latest`.
Development selection: `https://github.com/constbogdan/Mosaic/releases/tags/develop`.
The existing editable Update URL chooses the channel or custom endpoint; there is no
new channel toggle. One resolver converts GitHub web URLs to API metadata requests
for update checks, the installer APK selection and installed-version notes. Legacy
bundled stable defaults migrate; other custom URLs remain overrides. See the
[the preserved pre-D5 handoff](https://github.com/constbogdan/Mosaic/blob/0667065c579316f066ab1e87588817315168988c/docs/history/CODEX_HANDOFF_PRE_D5.txt).

New downstream publication exposes only the canonical universal `Mosaic-release.apk` plus
`mosaic-release.json`; ABI/debug Gradle outputs are not public updater aliases.
The first supported ABI alias is preferred, then the same build-type universal alias;
do not rely on legacy APK-name fallbacks. Numeric Release names `1.0.N` and `v1.0.N`
are accepted on either channel. Installed-version notes require matching metadata;
version tags may use v1.0.N or 1.0.N. A develop release that has advanced beyond the
installed version cannot supply its old notes unless matching version metadata remains.

The old 1.0.3 binary consumed the JSON API URL
`https://api.github.com/repos/constbogdan/Mosaic/releases/tags/develop` for its successful
bootstrap to 1.0.5. Discovery changed from upstream v1.0.7 to downstream v1.0.5; Mosaic
displayed the downstream metadata and downloaded the expected Release alias. The API
custom URL persisted after the in-place update. Retain the accepted 1.0.5 installation;
do not reset it to reproduce the historical baseline.

## Post-build failure boundary

Routine signing or pre-mutation publication failures use GitHub **Re-run failed jobs**.
The authoritative workflow retains the successful prerequisite jobs and exact artifacts;
live Cases A and B proved that neither Build nor Sign is repeated unnecessarily. Ambiguous
remote state must fail closed for inspection, while stale source or expired/deleted artifacts
require a forward-fix from current protected `main`. Bad already-published releases belong to I07.
