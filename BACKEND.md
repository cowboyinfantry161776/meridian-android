# Backend work outside this Android repository

The Android client now queues Civil reports, Civil disputes, MR1 radio passes, and mesh positions in an on-device outbox and flushes them when a validated network returns. The live desk at `https://dailybriefing-fa.grok.me` still needs matching server changes. Those changes are **not** in this repository.

## `civilSubmit` must accept `clientEventId`

The app sends `clientEventId` (a UUID) on every queued Civil submit and dispute, including the immediate send after enqueue.

`civilSubmit` on `dailybriefing-fa.grok.me` must:

1. Accept optional `clientEventId`.
2. Treat a repeated `clientEventId` as an idempotent upsert so a retry after a dropped response does not create a second pin.
3. Keep the existing token, category, lat, lon, and note fields working when `clientEventId` is absent.

`civilDispute` should likewise accept `clientEventId` for the same retry safety.

Until that lands, a reconnect flush can still succeed, but a timeout after the server already stored the pin may duplicate the report.

## MR1 and mesh ingest endpoints

The outbox can flush:

- `POST /api/mr1` with `{ clientEventId, packet, category, lat, lon, note, observedAtEpochMs }`
- `POST /api/mesh-positions` with `{ clientEventId, nodeId, lat, lon, observedAtEpochMs, altitudeM, note }`

Those routes, or equivalent server functions, need to exist on `dailybriefing-fa.grok.me` **or** on a separate Vercel/PGLite backend. Point **Settings → Sync URL** at that backend when it is not the desk origin.

If `POST /api/mr1` is missing, the Android client currently falls back to filing the parsed MR1 pass through `civilSubmit`. Mesh positions stay queued (and retry) until `/api/mesh-positions` exists; HTTP 404 quarantines the item.

This is server-side work. It is outside the MERIDIAN Android repository.
