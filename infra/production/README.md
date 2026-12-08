# Production deployment

This configuration supports one existing Ubuntu 24.04 host with Java 21, MySQL 8,
Caddy and a separately mounted `/srv/jiugeng` data volume. Builds run on GitHub,
not on the application server. No paid runner, registry or cloud backup is required.

## Release gates

`Production` runs only for `main` and only with repository variable
`PRODUCTION_DEPLOY_ENABLED=true`. The project manager merging the reviewed PR
into main is the release approval; there is no additional environment approval.
The server additionally requires `/etc/jiugeng/deploy-enabled`.
Keep both gates disabled until final data migration and public access acceptance.
The project manager reviews and merges changes to main; this setup does not merge.

The workflow reruns secret scanning, backend verify, frontend quality, import
contracts and deployment tooling tests before packaging the exact commit.
Environment secrets: `PRODUCTION_SSH_HOST`, `PRODUCTION_SSH_KEY`, and
`PRODUCTION_KNOWN_HOSTS`. Pin the independently verified SSH host key.
The environment must restrict deployment branches to main, with no required
reviewers or wait timer. Keep the main branch PR and required-check protections.

## ERP-123 upload efficiency and final receipts

Production now follows `preflight → backend / frontend / checks → release`.
The three gate jobs use separate hosted runners; the backend caches Maven
dependencies and the frontend caches the pnpm store using the lockfile. Cached
dependencies do not replace clean builds, frozen installs or tests. All previous
gates remain required. PR/main CI gates remain unchanged; cross-workflow reuse of
their application artifacts is deferred.

`build_parts.py` binds each tested component to the full SHA, workflow run ID and
attempt, with a complete file hash map. The release job downloads only those exact
artifacts, checks both before assembly, and packages through the existing manifest
contract. Component artifacts expire after 3 days; the final tested release package
and deployment receipts retain the existing 30-day policy. A cache miss rebuilds
normally. Parallelism adds an internal GitHub artifact transfer and depends on
available runner slots; faster wall time is not guaranteed before measurement.

The upload client uses one private SSH ControlMaster socket for pre-upload checks,
status, chunks and activation, closes it on exit, and preserves strict host-key
verification. Normal transfer queries the offset once and advances only from a
validated chunk acknowledgement. After a transport failure it queries the committed
offset again, including when the last acknowledgement was lost. The server still
checks each chunk and the complete archive; activation is never automatically
replayed. Full SHA checks, preflight, deployment locks, backups and SMS deduplication
are unchanged. No server tool installation is required for ERP-123.

`release-reports/upload.json` records status-query count, acknowledged chunks,
retries, transfer/total duration and activation acknowledgement. These are client
observations, not proof of deployment or a count of physical TCP connections.

The independent **Release result** workflow runs when Production or Retry tested
deployment completes, including failure and cancellation. It reads only the source
run's current-attempt jobs and allowlisted JSON receipts; it does not execute
artifacts, access production credentials, redeploy or send another SMS. Its summary
and `release-result-<run>-<attempt>` artifact distinguish workflow outcome, verified
live outcome, both public version checks, SMS status and stage durations. A recovery
target is taken from `target.json`, not from the recovery workflow's head SHA.
Missing or unreadable evidence is **unverified**, never inferred successful from a
green workflow. SMS `accepted` means provider acceptance, not delivery to the phone.

PJM must close every release with a user-facing final result containing the full
application SHA, actual deploy outcome, both public version results, SMS status,
elapsed time and original run link. Failure/cancellation must identify the failed
stage and next action. If the independent reporter itself is unavailable, PJM must
inspect the source run and explicitly report missing evidence; this reporter is not
an automatic Codex chat message and does not replace the PJM final response.

After release inputs have been committed and the remote run started, PJM must
explicitly release the shared checkout write slot when no local work remains.
Remote-only observation does not reserve the local write slot. Any later evidence
archiving requires coordination with the current writer; never switch branches or
edit beneath another agent. A clean worktree alone is not a write-slot grant.

Recovery rules:

- If a failed/cancelled run retained a complete tested release package, use **Retry
  tested deployment** with its original run and exact SHA. Do not rebuild or delete
  the retained artifact merely because transmission failed.
- If no final package exists, rerun **all** jobs (or a new authorized Production
  run). Rerunning only failed jobs increments the attempt and cannot mix previously
  successful components from an earlier attempt; assembly intentionally fails.
- Do not rerun all jobs over an existing immutable `erp-release-<SHA>` artifact in
  the same run. Use the retained-package recovery path instead.

ERP-123 local validation and outstanding live measurements are recorded in
[the implementation record](../../deliverables/pjm/ERP123_RELEASE_EFFICIENCY_LOCAL_2026-12-07.md).
These changes remain local until an explicit release handoff; this document does
not assert that the new workflow has run in GitHub or that production has changed.

## ERP-121 preflight, verification and notification

Release ownership remains with PJM. Before merging a release candidate, run the
**Release preflight** workflow from trusted `main`, with the reviewed candidate's
full SHA. It reads candidate Git objects as data (including SQL and Java Flyway
migration names); it never executes candidate code. Keep its successful receipt
with the PR and rerun if candidate requirements or host state change. This is a
PJM merge requirement, not an automatically installed branch-protection check.
For the first bootstrap release only, use the reviewed local CLI against the exact
committed candidate and retain its receipt; the new workflow is not yet on main.

Production and Retry production deployment run preflight before build/recovery,
then again immediately before activation under the deployment lock. Checks cover:

- Exact hashes/ownership of all host tools listed in `deploy_contract.py` (ten with ERP-126).
- Deployment gate, free disk (3 GiB), lock, services, health and running revision.
- SQL and development-file backup age (36 hours), SHA-256 and gzip integrity.
- Actual application storage sources, directory ownership/access and backup coverage.
- All applied SQL **and Java** migration identities contained in the candidate;
  after activation the target and applied sets must be identical and successful.
- ERP-126 provider configuration requirements, file safety, supported sources and
  value validation; after activation, provider values must match the live process.

`host_checks.py` pins the reviewed packaged application configuration hashes and
rejects unknown external Spring/JVM/configtree overrides. When changing application
configuration, review effective storage and backup coverage, update these hashes
and tests, and install the reviewed host tools before merging. Do not weaken checks
to make a release pass. The file backup covers local development originals; it is
not a full OSS backup. Migration checks compare identities/success, while Flyway's
normal startup validation remains responsible for migration checksum validation.

Install changed tools through the administrator channel using
`scripts/production/install_host_tools.py PAYLOAD_JSON PAYLOAD_SHA256`. Payload has
`requirements` and a `files` map of the exact names in `HOST_FILES` to Base64 content. Independently
verify installer, `deploy_contract.py` and its `provider_config.py` dependency in root-only staging, confirm no
active deployment/staging operation, then run the installer. It takes the global
lock, validates content and syntax, backs up old files under
`/srv/jiugeng/recovery/erp121-tools-*`, installs fixed root-owned paths, and restores
old files on installation failure. It does not restart the application. Recheck
`stage-preflight` through restricted SSH afterward; never grant a generic SSH shell.

Production environment variable `PRODUCTION_PUBLIC_URLS` is a JSON array containing
exactly the two independently verified ERP public origins (HTTPS domain and temporary
IP entry). Values belong in protected environment configuration. Release success
requires current backend/frontend SHA, health, migration checks and both external
`/version.json` responses matching the target; requests prohibit redirects and use
cache-busting/no-cache headers. Upload/activation ambiguity triggers verification,
not blind replay. A same-SHA retry skips upload/activation. Existing stopped-write
backup, locking, resumable transfer and full application gates remain in place.

Preflight/result/SMS receipts are retained as workflow artifacts for 30 days. A
failure must name the blocked check; a green build or finished upload is not proof
of a published release. Old artifacts lacking requirements must be rebuilt through
the tested Production workflow; do not bypass the manifest contract.

### Success SMS

Store `/etc/jiugeng/release-sms.json` as root-owned mode 0600, non-symlink:

```json
{"enabled":true,"phone":"<approved recipient>","sign":"<approved sign>","template":"<approved static template>","instanceRole":"<dedicated ECS role>"}
```

The dedicated ECS role uses only `dysms:SendSms`, restricted to the host source IP.
It obtains temporary credentials through IMDSv2; no long-lived keys are stored.
The approved static template announces a verified release, without business data.
Do not invoke `stage-notify` to test an old revision. The workflow calls it only
following successful verification of the newly published revision.

A per-SHA root-only ledger under `/srv/jiugeng/notifications` records `pending`
**before** calling the provider. Existing entries are never automatically resent,
including ambiguous timeouts; check provider records before any operator recovery.
`accepted` means provider acceptance, not handset delivery. SMS rejection, timeout,
or receipt-write failure is reported separately and never changes a verified
successful deployment to failure. Account balance, template policy, carrier limits
and network availability can still affect delivery. This design reduces repeatable
release failures; it does not promise that all future releases cannot fail.

## Image cache proxy configuration (ERP-101)

The API handles in the checked-in Caddy templates use `?Cache-Control "no-store"`
as a default only. Preserve explicit backend private revalidation headers for
ordinary catalog images; other API responses still default to no-store. An older
unconditional proxy header defeats ETag caching. During an authorized release,
PJM must compare the actual host configuration, validate it with Caddy, and reload
it as needed. Deploying the application JAR does not itself update host Caddy
configuration. Never turn authenticated images into a shared/public cache.

## Host setup

Install `openjdk-21-jre-headless mysql-server caddy python3 curl ca-certificates rsync`.
Do not format disks without verifying that they are empty and assigned to this app.
Mount the data volume persistently by UUID. Create a non-login `jiugeng` service
user and root-owned `/srv/jiugeng/releases`, `/srv/jiugeng/backups` (0700).
Only `/srv/jiugeng/data` is writable by the application.

Configure MySQL on loopback, an application database and a database-specific user.
Use a 384 MiB buffer pool, max 40 connections, and application pool size 5.
Store secrets in `/etc/jiugeng`; never put them in Git or command output.
`backend.env.example` documents the required paths. Copy the original `user_defaults_key` (32-byte Base64 AES key) into the
configtree secret directory as well; encrypted default passwords require the same
key as the source database. Preserve it across deployments, with mode 0600 and
application ownership. Never regenerate it when restoring existing encrypted data.
Copy existing OSS credentials
securely and keep the existing bucket; do not create a paid storage service.
Copy catalog/dashboard image directories and the private forwarder templates.
Import a consistent database snapshot and invalidate imported login sessions.
Keep Amazon collection disabled during rehearsal to avoid dual collectors.

Install `jiugeng.service` in `/etc/systemd/system`. Install production scripts in
`/usr/local/lib/jiugeng`, owned by root and executable. Create `erp-deploy`, with a
root-owned home and `.ssh` directory. Its sole key must be configured as:

```
restrict,command="/usr/local/lib/jiugeng/ssh-entry.sh" ssh-ed25519 PUBLIC_KEY
```

Give this account sudo access only to `/usr/local/lib/jiugeng/receive.sh`.
The root receiver validates arguments, gates, checksums, archive paths and manifest;
SSH does not provide an interactive shell, port forwarding or general sudo access.
Revoke the temporary bootstrap administrator key when preparation ends.

## Rehearsal and cutover

1. Deploy the tested main revision and use `Caddyfile.preflight` on loopback only.
2. Verify backend health and `/version.json`, login, permissions, exports, pictures
   and attachment access. Use a synthetic account and revoke its sessions afterward.
3. Compare database and file counts. A rehearsal copy is not the live source of truth.
4. Confirm mainland hosting/ICP eligibility, domain routing and HTTPS before public
   cutover. Do not change public DNS to an unready service.
5. Agree a short write pause. Stop local business writers and collectors, create a
   fresh database backup, sync the final files, restore to cloud and revoke sessions.
6. Repeat business smoke checks, then activate the public Caddy configuration. Keep
   the loopback 4173 probe from `Caddyfile.live.example` for deployment health checks.
7. Verify HTTPS/login from outside. Enable collection only on the accepted host.
8. Enable both deployment gates after acceptance. Keep local data as a recovery
   copy; do not operate both copies as writers. If rolling back after cloud writes,
   reconcile/export those writes first; never blindly restore an older snapshot.

Do not enable application bootstrap defaults or leave synthetic QA accounts active.

## Deployment failure behavior

### SSH stream reception and interrupted runs

Install `receive_stream.py` together with the reviewed `receive.sh` in the
root-owned `/usr/local/lib/jiugeng` directory. Updating Git or deploying an
application archive does **not** update these host-owned scripts. Back up the
installed scripts and verify their hashes before replacing them through the
authorized management channel. Do not change Caddy or the restricted SSH policy.

The receiver logs initial bytes, progress every 15 seconds, and the final byte
count. It rejects more than 512 MiB, no data for 180 seconds, or total reception
over 600 seconds. These limits run before archive verification, service stop or
backup. TERM/HUP/INT cleanup terminates and waits for the reception child before
exiting; the descriptor-based flock is released naturally, never unlinked.

A GitHub cancellation does not prove the remote receiver exited. Before retrying,
inspect the current receiver command/parent chain and its archive descriptor,
compare size/mtime at two times, and confirm the original CI run ended. Recheck
PID identity immediately before any targeted termination. Only terminate the
verified abandoned receiver session; do not use broad pkill, stop the healthy
application, or unlink the lock file. Then verify receiver exit, lock availability,
application health and current revision. Never infer a lock failure merely from
a silent upload timeout. Check immutable release existence before a same-SHA retry.

The receiver takes an exclusive lock, validates the package before stopping the
application, and backs up the database before changing the current release symlink.
It waits up to three minutes for health and verifies the served frontend revision.
If schema history is unchanged it restores the previous application and checks
health. If migrations changed the schema, it stops for a forward fix; it never
silently restores an older database. Inspect the journal and backup before recovery.
An already existing release directory is intentionally rejected: repeated deployments
of one SHA require an operator inspection, not an overwrite of immutable releases.

## Resumable transport (2026-11-27)

Install the reviewed `staged_upload.py`, `receive_stream.py`, `receive.sh` and
`ssh-entry.sh` together in the existing root-owned tools directory **before**
merging the workflow change. Back up the installed files, verify known old hashes,
validate new syntax and hashes, and acquire the deployment lock during installation.
Keep the existing forced-command key, sudoers, deployment gate and Caddy unchanged.
Application archives do not install these tools.

`upload_release.py` uses the existing restricted SSH identity, configured through
`DEPLOY_HOST`, `DEPLOY_KEY_FILE` and `DEPLOY_KNOWN_HOSTS_FILE`; never copy key values
into logs or handovers. New commands are strictly allowlisted: `stage-current`,
`stage-status SHA DIGEST SIZE`, `stage-chunk SHA DIGEST SIZE OFFSET LENGTH CHUNK_DIGEST`,
and `stage-activate SHA DIGEST SIZE EXPECTED_CURRENT_SHA`. No shell or arbitrary
file path is accepted. The old `deploy SHA DIGEST` is retained only for explicitly
reviewed legacy recovery; it has no expected-current check.

Chunks are at most 1 MiB, with 60-second idle/180-second total limits. A chunk is
appended only after its length/hash pass; the committed offset is read again after
connection failure, including a lost acknowledgement. Each chunk is fsynced. Five
consecutive transport failures stop the client, retaining progress for the next run.
The upload holds a separate staging lock, not the application deployment lock.

Root-only `/srv/jiugeng/uploads` allows at most four pending archives, each no more
than 512 MiB, and reserves 2 GiB free disk space. If quota is reached, an operator
must inspect and archive obsolete staging files while holding its `.lock`; do not
remove active uploads or unlink either lock. Successful activation removes only its
verified staging cache. Failed activation keeps the package for investigation.

Activation rechecks the full hash and invokes the existing receiver from the local
file. Under the deployment lock, the receiver rejects a current revision different
from the value observed before upload. Backups, safe extraction, migration handling,
health checks and version verification remain unchanged. Activation itself is never
automatically retried after a lost acknowledgement: inspect `/version.json`, the
release directory and deployment log first.

Production retains the tested package, SHA256 and provenance for 30 days before
attempting transmission. `Retry tested deployment` accepts a completed failed or
cancelled **Production** run and its exact SHA, validates repository/workflow/source,
verifies provenance and archive contents, and resumes without rebuilding or repeating
application gates. It rejects packages superseded by current main application source
(frontend/backend/import templates), but allows documentation-only advancement.
Both workflows share the production concurrency group and deployment environment.
Use this workflow rather than rerunning historical Production jobs. Legacy failed
runs without retained packages require the separate `Recovery artifact` workflow
and reviewed operator recovery; never substitute a local runtime JAR.

## Backups and limits

Install `jiugeng-backup.service` and `.timer`; the timer runs daily at 03:30 server
time plus up to five minutes jitter. Deployments also take database backups.
Backups are compressed, validated and accompanied by SHA-256 checksums. Verify
restoration periodically into an isolated temporary database, never over production.
Monitor backup service failures and disk space. Backups are retained until an operator
sets an appropriate retention policy; the deployment receiver refuses low disk space.

These are database backups on the same disk, not disaster recovery. Local image files,
private templates and encrypted configuration need a separate offline copy before
cutover; existing OSS objects remain in OSS. No off-host backup subscription is created.
The current host's memory and limited bandwidth require monitoring; do not run builds
there. Public acceptance, live collection, final data sync, and actual main deployment
must be recorded separately from successful private rehearsal.


## ERP-124/125 external provider configuration and cutover

The release archive contains no supplier credentials. PJM must provision
`/etc/jiugeng/backend.env` through the administrator channel, preserving its restricted
ownership and permissions and all existing OSS, MySQL and notification settings.
Use only the provider-scoped environment names below. Do not set
`SPRING_CONFIG_ADDITIONAL_LOCATION`, `SPRING_CONFIG_IMPORT` or JVM overrides: the
production storage/backup preflight intentionally rejects external Spring sources.
Do not weaken that check. Never put credential values in PRs, logs, commands or SMS.

Required property names (values supplied privately):

- `ERP_LOGISTICS_KUAIDI100_CUSTOMER`, `ERP_LOGISTICS_KUAIDI100_KEY`.
- `ERP_COLLECTION_APIFY_TOKEN`, `ERP_COLLECTION_APIFY_ENABLED` (initially `false`).
- `ERP_COLLECTION_APIFY_DAILY_LIMIT_USD=1`, `ERP_COLLECTION_APIFY_PRODUCT_LIMIT_USD=0.03`,
  `ERP_COLLECTION_APIFY_STORE_LIMIT_USD=0.50`, `ERP_COLLECTION_APIFY_STORE_PAGES=3`.

These environment names resolve the existing constructor `@Value` properties;
no application YAML or audited host-tool change is required. Validate binding with
`ProviderEnvironmentTest`, then run the complete production preflight. A local
binding test is not evidence that the production environment was provisioned.

The Apify provider account is shared, but application budget ledgers are per
database. Only one environment may issue paid collection runs. Local automatic
Apify collection was disabled for this handoff; do not re-enable it alongside
production. Preserve the provider's free plan and stop when credits are exhausted;
no recharge, plan upgrade or overage purchase is authorized. The restricted token
expires on 2027-03-08 00:00 UTC.

Before enabling production collection:

1. Back up the production database and retain the previous artifact/configuration.
   Deploy with Apify disabled, verify V115 and normal health/version checks.
2. Confirm the local configuration is disabled and no old local Apify request is
   still running. Read only the aggregate local reservation total for the current
   UTC day. The 2026-12-07 UTC day already has US$1.0000 reserved, including direct
   integration probes. This is a conservative reservation, not actual billed cost.
3. If enabling during that same UTC day, carry the local reservation into the new
   production ledger **before** enabling collection. The following idempotent
   operational entry is explicitly a budget carryover, not a business collection:

   ```sql
   SET time_zone = '+00:00';
   INSERT INTO collection_external_run(job_id,actor,reserved_usd,state,created_at)
   VALUES ('budget-carryover-20261207-local','local-cutover-budget',1.0000,
           'BUDGET_CARRYOVER','2026-12-07 00:00:00')
   ON DUPLICATE KEY UPDATE reserved_usd=GREATEST(reserved_usd,1.0000);
   ```

   Run this only after verifying the date and the actual local aggregate. Never
   move an old day's usage to a new date. If cutover occurs on or after 2026-12-08
   00:00 UTC (08:00 Beijing), the old day has expired and this carryover is not
   needed, provided local collection stayed disabled. Do not copy local business
   records or delete/reduce production reservations.
4. Set `enabled=true` and retain `daily-limit-usd=1`; perform the required controlled
   production restart and health check. Same-day exhausted budget must prevent new
   paid runs; the next UTC day becomes available automatically. Any live verification
   run must consume this same ledger, never bypass it with a direct paid API probe.
5. Verify non-secret behavior: logistics permission/empty-result/error handling,
   collection status and no duplicated runs. A real logistics timeline still needs
   a valid shipment; never treat a synthetic test as provider acceptance.

At US$1/day the existing set of stores cannot all update daily. The store actor
collects a latest-product window, not complete inventory; it must not infer
product delisting from absence. Record these limits in the release handoff.

## ERP-126 provider configuration contract

`provider-requirements.json` is versioned non-secret release policy. Build and
candidate preflight put this exact policy into deployment requirements schema 2;
candidate files are read using `git show`, never imported/executed. No environment
values, credential hashes or private files enter the archive. PR tooling tests
check that the current providers' application properties are covered by the host
registry. Any new provider/property must update its registry, policy, example,
binding test and this runbook in the same PR.

The fixed-scope `stage-preflight` now reads `/etc/jiugeng/backend.env` and the live
jiugeng process environment. It returns only per-field `missing`/`invalid`/`valid`,
boolean equality and activation state. It performs no API calls, configuration
writes, restarts, paid runs or shell sourcing. Provider entries support simple
`NAME=value` assignments (optionally single/double quoted); duplicates, unsupported
escapes and continuations are rejected. Do not store example placeholders. Keep
the file a root-owned private regular file (0600 recommended), not a symlink.

- `CONFIG_MISSING`: supply the listed key through the administrator channel.
- `CONFIG_INVALID`: fix syntax/type/range; do not retry deployment unchanged.
  Positive limits must not exceed daily US$3 (authorized 2026-12-08), product US$0.03, store US$0.50,
  pages 3. Changing these maxima requires a separate reviewed authorization.
- `CONFIG_SOURCE` / `CONFIG_FILE`: review file safety, misspelled provider keys,
  or unsupported Spring/JVM overrides; never bypass the storage/backup guard.
- `CONFIG_PROTOCOL`: install the reviewed host tools, then rerun preflight.
- `CONFIG_NOT_LOADED`: postdeploy values differ from the live service; investigate
  its environment and controlled restart, not a blind redeploy.

All providers in the policy require their credentials and explicit parameters,
even while staged. Apify policy `staged` permits either switch value, and reports
`pending_activation` when disabled. `enabled` requires true; `disabled` requires
false. Neither mode flips a switch. The initial policy stays staged because first
activation requires migration/budget cutover. After that operational work is verified,
PJM should explicitly change the policy to enabled in a reviewed subsequent release
if collection must remain enabled. A successful deployment with pending_activation
must still report the unfinished feature activation. Configuration validity does
not prove token expiry, external API access, free credits or real business results;
record those separately and use the existing spending ledger for any paid probes.

Pre-build preflight checks the configured file, since the old process may not have
new variables yet. Activation repeats checks under the existing global lock before
stopping the service. Postdeploy also requires every live provider value to equal
the configured value, including rotated secrets (comparison happens only on host).
Production already depends on preflight; no new permission or generic SSH action
is introduced. Missing fields are listed together, not found by repeated uploads.

**First rollout is a prerequisite upgrade, not self-installation.** ERP-126 changes
host tools and adds `provider_config.py` (ten HOST_FILES). PJM must review/test the
exact candidate, install the reviewed complete set under the existing admin/lock/
backup procedure, and retain its post-install receipt before merging this feature.
The old trusted-main candidate reader does not know provider policy: use the reviewed
local ERP-126 CLI against the exact committed candidate for this bootstrap, rather
than claiming an old green report covers the new checks. Once merged, trusted-main
Release preflight reads policy automatically. Do not execute arbitrary candidate
code with production credentials. Hold the release until missing requirements have
owners and verified remediation; do not disable mandatory checks. Configuration
changes must be provisioned before the candidate preflight; success evidence must
match the candidate SHA and be rerun when requirements or host state change.


## ERP-127/128 tracking and product-only paid collection

The 2026-12-08 iteration makes Apify available only for PRODUCT. STORE and
WATCH_NOVELTY use `amazon-public-us`, including existing enabled schedules;
old queued/retry/running jobs are fenced and cancelled during the source change.
Disabled schedules stay disabled, existing observations and paid-run reservations
are retained. Public-page failures preserve business history and do not switch
back to paid store collection. A running public store crawl cannot be preempted;
PRODUCT has priority when the worker next claims a job.

The user authorized a daily reservation ceiling of US$3 with product per-run
maximum US$0.03, without automatic recharge. Reservations are conservative maximum
exposure, not actual account charges; failed/uncertain runs are not refunded by
assumption. UTC midnight resets the daily accounting window (08:00 Beijing time).
Local Apify stays disabled so two environments cannot each spend a separate budget.

The new policy requires both `apify=enabled` and `amazon_public=enabled`, and adds
`ERP_COLLECTION_AMAZON_ENABLED` to file and running-process validation. The live
read-only diagnosis found the public switch false; replacing application code alone
will not restore store monitoring. The new validator accepts the previous two-provider
policy for rollback. The previous host tool will not accept the new policy or US$3.

After explicit release authorization, PJM must:

1. Review/test the exact candidate; install the reviewed complete host-tool set under
   the existing deployment lock and backup procedure. Preserve prior tools and env.
2. Provision only the approved values: `ERP_COLLECTION_APIFY_ENABLED=true`,
   `ERP_COLLECTION_APIFY_DAILY_LIMIT_USD=3`,
   `ERP_COLLECTION_APIFY_PRODUCT_LIMIT_USD=0.03`,
   `ERP_COLLECTION_AMAZON_ENABLED=true`. Preserve credentials and unrelated settings.
   Leave the existing legacy store limit/pages fields valid; the new app cannot start
   store/novelty Apify runs. Do not restart the old application with the larger budget.
3. Run the reviewed local candidate preflight using the exact SHA and new contract,
   then the normal release flow. One controlled activation loads code and config
   together; postdeploy must confirm file/runtime equality and both enabled states.
4. Verify actual Deploy result, intended `/version.json`, source kinds, migration of
   enabled store/novelty schedules and absence of new non-PRODUCT paid reservations.
   Real collection success requires separate external-service evidence; do not infer
   it from configuration readiness alone.
5. If rolling back the app, restore the matching prior environment before its restart
   (daily US$1/public false at this investigation), to avoid the old app spending the
   new US$3 budget on store/novelty jobs. Retain the append-only paid-run ledger.

Tracking recognizes common aliases for 壹米滴答/一米滴答 and 安能. Saved unknown
carriers can query by number; manual query correction offers explicit number-only
identification. Management identifies on number blur, presents ambiguous guesses
and preserves manual edits. Standalone auto-number entitlement can be unavailable
while signed tracking remains usable; fallback requires actual trace evidence and
remains a candidate requiring confirmation because numbers can overlap across carriers.
Positive results/identification cache for ten minutes, empty results for one minute.
Carrier-required phone validation remains; unsupported/ambiguous numbers still may
need user selection. No server credential is returned to the browser.
