# Client requirements

Requirements for Hey Genda for Android, collected from the [backend specification](https://github.com/alondrauno/heygenda-backend/blob/main/docs/BACKEND_SPEC.md) and its decisions. The specification and the contract in heygenda-backend are the source of truth; update this page when they change.

## Status

Implemented, with one gap (several spaces). Checked against the code on 2026-12-09; the evidence is in
[FEATURE-MAP.md](FEATURE-MAP.md) (`CLOUD-*`, `SYNC-*`) and [CLOUD.md](CLOUD.md).

| Rule | Status | Where |
| --- | --- | --- |
| Local schema migrations | Done | Room migrations in `data/local/AppDatabase.kt`; production builds never use destructive migrations. |
| Offline create, edit, complete, delete | Done | Everything is stored locally first; changes go to `sync_outbox` in the same Room transaction (SYNC-OUT-01). |
| Sync status and conflicts visible | Done | Settings → Cloud Sync shows the state, last synced time and changes waiting; conflicts keep both versions and appear under Sync issues (SYNC-CONF-01, SYNC-CONF-02). |
| No secrets in synced configuration | Done | The discovery manifest holds only endpoints and is Ed25519-signed (CLOUD-DISC-01); the refresh token stays in EncryptedSharedPreferences with a key in the Android Keystore (`auth/SessionStore.kt`). |
| Separate data per account and space | Partly | One account per device's data: another account is refused (SYNC-ACCT-01); shared-list copies are kept per account. Only the personal space is used; choosing among several spaces is a gap (CLOUD-SPACE-01). |
| Logout revokes the session; user-controlled removal of local data | Done | Log out calls `POST /v1/auth/logout` and keeps local data (`auth/AccountRepository.kt`); Settings → Delete local data removes it on request; logging out deletes the shared-list copy. |
| Opt-in cloud | Done | Usable without an account; background sync and discovery refresh run only after sign-in and Turn on Cloud Sync (with a merge preview, SYNC-ON-01); usage statistics are off unless turned on in Settings → Privacy (`data/telemetry/Telemetry.kt`). |

## Platform choices

| Concern | Choice |
| --- | --- |
| Local storage | Room/SQLite, with an outbox for pending changes |
| Credentials | EncryptedSharedPreferences with a key in the Android Keystore |
| Background sync | WorkManager (best effort, subject to OS constraints) |
| Invitations | App Links for shared-list invitations (`https://app.<env>/shared/join`, verified by `assetlinks.json`), plus the `heygenda` / `alondra1-dev` scheme |

## Shared rules

Across all clients ([spec §11](https://github.com/alondrauno/heygenda-backend/blob/main/docs/BACKEND_SPEC.md#11-client-requirements)):

- local database schema migrations;
- offline create, edit, complete, and delete;
- user-visible sync status and conflicts;
- no secrets in synced configuration;
- separate local databases or logical partitions per account and space;
- logout revokes the cloud session and offers user-controlled removal of locally cached data.

Rules every client follows:

- **Opt-in cloud** ([ADR 0001](https://github.com/alondrauno/heygenda-backend/blob/main/docs/decisions/0001-opt-in-cloud.md)): the app is fully usable without an account; the cloud is contacted only after the user connects it.
- **Local/cloud boundary** ([ADR 0002](https://github.com/alondrauno/heygenda-backend/blob/main/docs/decisions/0002-local-cloud-task-boundary.md)): what is uploaded and what stays on the device.
- **Sync protocol** ([ADR 0005](https://github.com/alondrauno/heygenda-backend/blob/main/docs/decisions/0005-sync-protocol.md)): outbox with patch composition, conflict queue, expired cursors, lost access. The reference implementation is [`internal/cloudsync/client`](https://github.com/alondrauno/heygenda-backend/tree/main/internal/cloudsync/client).
- **Contract:** the `/v1` API in [openapi.yaml](https://github.com/alondrauno/heygenda-backend/blob/main/contract/openapi.yaml) and the task model in [todo-v1.schema.json](https://github.com/alondrauno/heygenda-backend/blob/main/contract/schemas/todo-v1.schema.json), with the [golden fixture](https://github.com/alondrauno/heygenda-backend/blob/main/contract/fixtures/todo-v1/full-document.json) every client must read and write unchanged.

## Not in scope

The mail, calendar, notes, and contacts integrations of the Windows app, and its provider accounts (Microsoft 365, Google, IMAP/POP3/SMTP).
