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

- Exact hashes/ownership of all nine host tools listed in `deploy_contract.py`.
- Deployment gate, free disk (3 GiB), lock, services, health and running revision.
- SQL and development-file backup age (36 hours), SHA-256 and gzip integrity.
- Actual application storage sources, directory ownership/access and backup coverage.
- All applied SQL **and Java** migration identities contained in the candidate;
  after activation the target and applied sets must be identical and successful.

`host_checks.py` pins the reviewed packaged application configuration hashes and
rejects unknown external Spring/JVM/configtree overrides. When changing application
configuration, review effective storage and backup coverage, update these hashes
and tests, and install the reviewed host tools before merging. Do not weaken checks
to make a release pass. The file backup covers local development originals; it is
not a full OSS backup. Migration checks compare identities/success, while Flyway's
normal startup validation remains responsible for migration checksum validation.

Install changed tools through the administrator channel using
`scripts/production/install_host_tools.py PAYLOAD_JSON PAYLOAD_SHA256`. Payload has
`requirements` and a `files` map of the nine names to Base64 content. Independently
verify installer and `deploy_contract.py` hashes in root-only staging, confirm no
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
