# Decision record

[`ARCHITECTURE.md`](ARCHITECTURE.md) says *what* this codebase does. This file says *why*, and what
was given up for it.

Each entry follows the ADR shape — **Context**, **Decision**, **Alternatives rejected**,
**Consequences**, **Review when**. Entries are append-only: a decision that turns out to be
wrong is not edited, it is **superseded** by a later one, so the reasoning stays legible in
both directions. A decision whose core still holds but was written too broadly is **amended**
instead.

**What belongs here.** If another engineer could reasonably make a different choice without
knowing why this one was made, it is an ADR. If the answer is obvious from the code, it is a
comment.

The architecture is adapted from CatsListKMP v3.0.0. Its decision record is not copied; where
a rule here rests on one of its entries, the entry is cited as **CatsListKMP ADR-NNNN**. The
entries below are the points where this project departs from it or goes beyond it.

| # | Decision | Status |
| --- | --- | --- |
| [0001](#adr-0001) | Gradle modules from the first commit | Accepted |
| [0002](#adr-0002) | One `:core:domain`, no separate `:core:model` | Accepted |
| [0003](#adr-0003) | Coil shares the app's Ktor `HttpClient` | Accepted |
| [0004](#adr-0004) | Android + JVM now, `wasmJs` in stage 3; no iOS | Accepted |
| [0005](#adr-0005) | A Ktor server in the same repository | Accepted |
| [0006](#adr-0006) | PostgreSQL tests run in `verify`, skip without Docker, never skip on CI | Accepted, **amended** by 0007 |
| [0007](#adr-0007) | Embedded PostgreSQL when Docker is missing | Accepted |
| [0008](#adr-0008) | Requests go to a placeholder host, resolved per request | Accepted |
| [0009](#adr-0009) | Ask for local network access at startup | Accepted |
| [0010](#adr-0010) | Extra contacts are a sub-resource; the primary client stays on the object | Accepted |
| [0011](#adr-0011) | Photos and receipts are one table with a kind | Accepted |
| [0012](#adr-0012) | Money is whole kopecks, and a payment's history outlives the payment | Accepted |
| [0013](#adr-0013) | The server geocodes addresses through Nominatim, and may be told not to | Accepted |
| [0014](#adr-0014) | The map is drawn in Compose over OpenStreetMap tiles | Accepted, **amends** 0008 |
| [0015](#adr-0015) | Reminders are alarm-clock alarms, remembered for a reboot | Accepted |
| [0016](#adr-0016) | The web client is the same UI as Kotlin/Wasm, served by the server | Accepted, **amends** 0004 |
| [0017](#adr-0017) | The phone keeps its own copy of the data and a queue of changes; screens never wait for the network | Accepted, **amends** 0003 |
| [0018](#adr-0018) | A photo is turned by the server, which makes new files named by the client | Accepted |
| [0019](#adr-0019) | A deleted object or photo waits thirty days in a trash kept by the server | Accepted |
| [0020](#adr-0020) | The server speaks HTTP; HTTPS is a proxy in front of it | Accepted |
| [0021](#adr-0021) | Several accounts on one server, a token per account, every query scoped by the owner | Accepted, **amends** 0005 |
| [0022](#adr-0022) | An account has a room for pictures, one gigabyte unless set otherwise | Accepted, **amends** 0021 |
| [0031](#adr-0031) | Object cover framing is stored as a local preference | Accepted |
| [0032](#adr-0032) | Assistant actions go through confirmed app drafts | Accepted |
| [0033](#adr-0033) | Early Android assistant testing uses a separate app | Accepted |
| [0037](#adr-0037) | Assistant status queries read the local object list | Accepted |
| [0038](#adr-0038) | Assistant history is local and restored proposals are read-only | Accepted |
| [0039](#adr-0039) | Assistant attachments use the existing receipt and photo pipeline | Superseded |
| [0040](#adr-0040) | The Android assistant uses Gemini Nano 4 and in-app AppFunctions | Accepted |

---

## ADR-0001

### Gradle modules from the first commit

**Accepted** · 2026-09-25

**Context.** CatsListKMP started single-module and split only when a trigger appeared
(CatsListKMP ADR-0001, ADR-0022); its architecture guide recommends the same for any fresh
project with two screens. This project's triggers are already present on day one:
`:api-contract` has two consumers (the server and the client) that must not share anything
else; `:core:domain` and `:core:data` will be reused by a web client in stage 3; there are two
features from the start (objects, settings) and a third (receipts) is planned.

**Decision.** Start with the module graph in ARCHITECTURE.md §2b: `:api-contract`, `:server`,
`:core:domain`, `:core:data`, `:core:ui`, `:core:designsystem`, `:core:testing`,
`:feature:objects`, `:feature:settings`, `:shared`, `:app`.

**Alternatives rejected.**
- *Single client module plus the server.* The contract would have to live in the client or
  be duplicated on the server, and the boundary that keeps DTOs out of the UI would be a
  convention instead of a compile error.
- *Split later, as CatsListKMP did.* There the split was a migration of its own
  (CatsListKMP ADR-0022); here the eventual graph is already known.

**Consequences.** More build files and convention plugins from the start. Layering is enforced
by the compiler. `verify` wires new modules in automatically, so the extra modules cost no
upkeep in the gate.

**Review when:** never on its own — only if a module turns out to have a single consumer and
no prospect of another.

---

## ADR-0002

### One `:core:domain`, no separate `:core:model`

**Accepted** · 2026-09-25

**Context.** CatsListKMP keeps its domain models (and `AppError`) in `:core:model`, and ports
and use cases in `:core:domain`, which depends on it. There `:core:designsystem` depends on
the model without the use cases.

**Decision.** Models, `AppError`, ports and use cases live together in `:core:domain`, pure
Kotlin in `commonMain`, with only stdlib, coroutines and kotlinx.collections.immutable on its
classpath.

**Alternatives rejected.**
- *Copy the `:core:model` / `:core:domain` split.* Every consumer here needs both: features
  call use cases and render models, fakes implement ports over models. A second module would
  add a build file and an edge without keeping anything apart.

**Consequences.** `:core:designsystem` sees use cases it has no reason to call; that is a
review concern, not a compile error. Domain models are not compiled by the Compose compiler,
so the ones rendered by screens are listed in `config/compose-stability.conf`.

**Review when:** a module needs the models but must be kept from the use cases.

---

## ADR-0003

### Coil shares the app's Ktor `HttpClient`

**Accepted** · 2026-09-25

**Context.** CatsListKMP shares one `OkHttpClient` between Ktor's OkHttp engine and
`coil-network-okhttp` (CatsListKMP ADR-0030). Here images are served by our own server under
`/files/...`: every image request needs the same bearer token as the API, and its base URL can
change at runtime in the settings screen. The API responses carry relative file URLs for the
same reason.

**Decision.** Coil loads through `coil-network-ktor3` with the same `HttpClient` the API uses.
A small client plugin in `:core:data` reads the base URL and token from `SettingsRepository`
on every request and applies both, so API calls and image loads resolve relative URLs and
authenticate identically. The `ImageLoader` is built in `:app`'s `Application`, as in
CatsListKMP.

**Alternatives rejected.**
- *Share the `OkHttpClient` (CatsListKMP ADR-0030).* Shares the connection pool but not the
  Ktor plugins: token and base-URL handling would need a second implementation as an OkHttp
  interceptor, and none of it would exist for `wasmJs`, which has no OkHttp.
- *Ktor's `DefaultRequest` / `Auth` bearer plugins.* `DefaultRequest` fixes the base URL when
  the client is built; `Auth` caches the token. Both break "change the server without a
  restart".
- *Absolute URLs from the server.* The server does not know the address the phone reaches it
  by, and cached absolute URLs go stale when the address changes.

**Consequences.** One place decides how every request is addressed and authenticated.
The domain carries relative paths only. OkHttp is no longer pinned in the catalog: Ktor's
engine is its only consumer.

**Review when:** images move to a public CDN or another host with different auth.

---

## ADR-0004

### Android + JVM now, `wasmJs` in stage 3; no iOS

**Accepted** · 2026-09-25

**Context.** Stage 3 is a web client in Compose Multiplatform. CatsListKMP targets Android,
JVM desktop and iOS, and holds Kotlin at 2.3 and Coil at 3.4 because newer Coil iOS klibs use
Kotlin 2.4's ABI. Adopting its Compose Multiplatform layout (UI modules in `commonMain`, root
UI in `:shared`) only helps stage 3 if the UI stack also runs on `wasmJs`.

Checked on Maven Central and Google Maven on 2026-09-25 — each publishes a `wasm-js`
variant: `org.jetbrains.androidx.navigation3:navigation3-ui` (1.1.x stable line),
`androidx.navigation3:navigation3-runtime`, `org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose`
and `lifecycle-viewmodel-navigation3`, `io.insert-koin:koin-core`/`koin-compose`/`koin-compose-viewmodel`
4.2.2, `io.coil-kt.coil3:coil-compose`/`coil-network-ktor3` 3.6.3, `io.ktor:ktor-client-core`
3.6.0, kotlinx-serialization, kotlinx-collections-immutable, Compose Multiplatform
`components-resources` and `material3`.

**Decision.** Client KMP modules target Android and JVM now; the JVM target serves the server
(for `:api-contract`) and device-free tests. `wasmJs()` is added to the convention plugins in
stage 3. No iOS or desktop app target. With iOS gone, the catalog takes Kotlin 2.4.x and the
current Coil.

**Alternatives rejected.**
- *Android-only UI modules, as the first draft of the plan had.* The web client would have to
  re-implement every screen.
- *Add `wasmJs` now.* Nothing consumes it in stage 1, and it would make every module compile a
  third target for no running code.

**Consequences.** `commonMain` must stay free of `java.*` and platform APIs from the start.
Platform-bound pieces (DataStore, image compression, the OkHttp engine) sit behind domain
interfaces with `androidMain` implementations and will need `wasmJsMain` ones in stage 3.

**Review when:** stage 3 starts — re-check the versions above, then add the target.

---

## ADR-0005

### A Ktor server in the same repository

**Accepted** · 2026-09-25

**Context.** CatsListKMP is a client for a public API; this project owns its backend. Stage 1
runs the server on the developer's machine; later it moves to a VPS.

**Decision.** `:server` is a JVM module in this repository — Ktor (Netty), Koin (koin-ktor),
Exposed, Flyway, PostgreSQL, HikariCP — with its own convention plugin, `prorab.ktor.server`.
It depends on `:api-contract` and nothing else from the client. Its layering (routes →
services → repositories/storage, errors mapped once in StatusPages) is ARCHITECTURE.md §11.

**Alternatives rejected.**
- *A separate repository for the server.* The DTOs would have to be published as an artifact
  or duplicated, and a contract change would span two pull requests.
- *A backend-as-a-service.* Receipts and analytics (stages 2 and 4) need server-side logic
  and SQL; photo storage would be tied to a vendor.

**Consequences.** One `verify` covers both sides of the contract. The server's integration
tests need Docker (Testcontainers).

**Review when:** the server gets a second, independent client or its own release cadence.

---

## ADR-0006

### PostgreSQL tests run in `verify`, skip without Docker, never skip on CI

**Accepted** · 2026-09-25

**Context.** The server's repositories and migrations are tested against a real PostgreSQL
started by Testcontainers — the schema relies on PostgreSQL-specific behavior (a composite
foreign key with `ON DELETE SET NULL (column)`, `JSONB`) that no in-memory database reproduces.
Testcontainers needs Docker. The CI runner has it; the development machine currently does not.

**Decision.** The integration tests are ordinary tests in `:server:test`, so `verify` runs them.
Each one first calls `TestPostgres.assumeAvailable()`: without Docker the test is skipped with
the reason in the report ("Docker is not available…"), and Gradle lists it as `SKIPPED`. When the
`CI` environment variable is set, a missing Docker fails the test instead.

**Alternatives rejected.**
- *A separate task, like `verifyOnDevice`.* A gate nobody is forced to run is the one that
  stops being run; CI would need a second job to cover it.
- *Always require Docker.* `verify` would be red on a machine that cannot run it, for reasons
  unrelated to the change.
- *H2 in PostgreSQL mode.* Does not implement the partial `SET NULL` or `JSONB`; a green test
  would prove nothing about the real schema.

**Consequences.** A local green `verify` without Docker does not cover the database; CI does.
Anything touching SQL is not done until CI has run it.

**Review when:** Docker is installed on every development machine — then the skip can go.

---

## ADR-0007

### Embedded PostgreSQL when Docker is missing

**Accepted** · 2026-09-25 · amends [ADR-0006](#adr-0006)

**Context.** ADR-0006 lets the PostgreSQL tests skip without Docker and relies on CI to run them.
On the development machine Docker is not installed, and on the day the server's schema was
written GitHub Actions had not started a single run for this repository — so the SQL would
have been merged untested everywhere.

**Decision.** `TestPostgres` tries Testcontainers first and falls back to
`io.zonky.test:embedded-postgres`, which unpacks and starts real PostgreSQL binaries (the same
major version as docker-compose, 17) from Maven. The tests skip only when neither starts; on CI
that is still a failure.

**Alternatives rejected.**
- *Keep skipping (ADR-0006 as written).* Leaves every repository and migration unverified until
  CI works and Docker is installed.
- *H2 or another in-memory database.* Not PostgreSQL: rejected in ADR-0006 for the same reasons.

**Consequences.** One more test-only dependency; the first run downloads the binaries for the
host platform. The server's database tests run on any machine the build runs on.

**Review when:** Docker is present everywhere the build runs — then the fallback can go.

---

## ADR-0008

### Requests go to a placeholder host, resolved per request

**Accepted** · 2026-09-25 · refines [ADR-0003](#adr-0003)

**Context.** ADR-0003 has API calls and image loads share one `HttpClient` whose plugin applies
the configured address and token. The domain carries file locations as server-relative paths.
Coil, though, only hands absolute `http(s)` URLs to its network fetcher, so a relative path
never reaches the client at all.

**Decision.** Every request to our server — API and images alike — is built against the
placeholder base `http://prorab-server.invalid`. The `ServerAddress` plugin in `:core:data`
recognizes that host, replaces scheme, host, port and base path with the configured server,
and adds the bearer token; requests to any other host pass untouched and never carry the
token. File locations in the domain are a `ServerFilePath` value class, so `:app` registers a
Coil mapper for exactly that type (`ServerFilePath.toRequestUrl()`).

**Alternatives rejected.**
- *Absolute URLs built in the data layer's mappers.* Go stale in memory when the address
  changes, and put the configured address into every model.
- *Resolve in a Coil interceptor or mapper against the current settings.* A second place that
  knows the server's address; the API would still need the plugin.

**Consequences.** Changing the server in the settings affects the very next request. A request
that somehow escaped the plugin goes nowhere: `.invalid` never resolves (RFC 2606). The
connection check addresses candidate settings directly, bypassing the placeholder on purpose.

**Review when:** images come from somewhere other than our server.

---

## ADR-0009

### Ask for local network access at startup

**Accepted** · 2026-09-25

**Context.** The app targets SDK 37. Android 17 puts connections to the local network behind a
runtime permission, `ACCESS_LOCAL_NETWORK` (protection level *dangerous*); without it a
connection to a LAN address simply times out. In stage 1 the server is exactly that: a computer
on the same Wi-Fi. Found on the emulator: the connection check timed out while the same address
answered from `adb shell`.

**Decision.** `:app` declares the permission and `MainActivity` requests it on start on
Android 17+, before any screen talks to the server. A refusal needs no special handling: requests
fail as `AppError.Network` and the screens say the server does not answer.

**Alternatives rejected.**
- *Ask only when a request fails.* The first failure would already be on screen, and the data
  layer would have to know about Android permissions.
- *Target an older SDK to avoid the permission.* Postpones the problem to the next Play policy
  bump and drops other platform behavior along with it.

**Consequences.** One system dialog on first launch. The request becomes unnecessary once the
server moves to a public VPS (stage "VPS"), but costs nothing until then.

**Review when:** the server no longer lives on the local network.

---

## ADR-0010

### Extra contacts are a sub-resource; the primary client stays on the object

**Accepted** · 2026-10-01

**Context.** The customer asked for several contacts per client, and for the client and the
executor to be callable from the card. The object already carries `clientName` and `clientPhone`,
which the objects list, the edit form and five test suites know about.

**Decision.** Extra people are rows of a new `contacts` table with a role (client, executor,
other), edited from the card through `/api/objects/{id}/contacts` and `/api/contacts/{id}`. The
object keeps its primary client fields, unchanged.

**Alternatives rejected.**
- *Move the client into `contacts` and drop the columns.* The honest model, but it rewrites the
  object contract, the list's client name, the form and the migration of existing data in one
  step, for no behavior the customer asked for.
- *A free-form contacts blob on the object.* Not callable, not editable one by one.

**Consequences.** A client may appear twice (on the object and as a contact with the client role).
The data is not lost when that is tidied later.

**Review when:** the primary client fields are felt to be in the way, or contacts need their own
screen.

---

## ADR-0011

### Photos and receipts are one table with a kind

**Accepted** · 2026-10-01

**Context.** Each object has two folders: photos of the work and receipts. Both are uploaded
through the same pipeline (type check, thumbnail, storage on disk, row).

**Decision.** `photos.kind` is `PHOTO` or `RECEIPT`, and the upload takes `?kind=`. A receipt never
becomes the cover and cannot be made one; deleting a cover picks the next *photo*, never a receipt.
The objects list counts photos only. The card shows two carousels; the viewer pages through the
folder of the tapped file.

**Alternatives rejected.**
- *A `receipts` table and a second upload route.* Duplicates the pipeline and its tests.

**Consequences.** A third kind is one more enum entry. Files of both kinds share the object's
directory in storage.

**Review when:** receipts need their own fields (amount, shop, date), which would make them more
than photos.

---

## ADR-0012

### Money is whole kopecks, and a payment's history outlives the payment

**Accepted** · 2026-10-01

**Context.** The books of an object: what was agreed with the client and the crew, what was paid
and when, and the extra works. The customer wants a history of payment edits.

**Decision.** Amounts are `Long` kopecks on the wire, in the database and in the domain; `Money`
parses and prints rubles, so no floating point touches an amount. The server sums what is paid and
what is left. Every create, update and delete of a payment writes a row to `payment_history` in the
same transaction; that table has no foreign key to `payments`, so deleting a payment keeps its
history (it goes with the object). The client owes the contract total plus the extras agreed on.

**Alternatives rejected.**
- *Decimal rubles.* Needs a decimal type the domain does not have, and rounding rules.
- *Soft-delete flags on payments.* Every query would have to remember the flag.

**Consequences.** The history can only grow. A payment's day is a `LocalDay` (`yyyy-MM-dd` on the
wire), with no time zone.

**Review when:** a second currency, or the history must be editable or exported.

---

## ADR-0013

### The server geocodes addresses through Nominatim, and may be told not to

**Accepted** · 2026-10-01

**Context.** The map needs a point per object, and the object has only an address.

**Decision.** `ObjectService` asks a `Geocoder` when an object is created, when its address changes,
and on `POST /api/objects/{id}/geocode`. The implementation is OpenStreetMap's Nominatim over the
JDK's HTTP client, with an identifying User-Agent and short timeouts. Anything that goes wrong —
no match, a bad answer, no network — is "not found": the object is saved with no pin, never refused.
A changed address that is not found removes the old pin. `GEOCODER_URL` points at another
Nominatim-compatible server, and `off` disables geocoding.
Addresses are written without a city, so the search carries a `viewbox` around `GEOCODER_NEAR`
(default Yekaterinburg). It is a preference, not a bound: a city typed in the address still wins.
An address may also be chosen on the map: the form opens a picker (a pin fixed in the middle, the map
moves under it), `GET /api/geocode/reverse` turns the point into an address, and the point travels with
the object request (`latitude`/`longitude`), in which case the server does not geocode. Typing another
address drops the point. The two screens do not know each other: the picker leaves its choice in a
`PickedPlaceStore` that the form's view model reads.

**Alternatives rejected.**
- *Geocode on the phone.* Every client would need a geocoder and the policy of its provider.
- *Coordinates typed in by hand.* Nobody knows the coordinates of an address.
- *Yandex or Google geocoders.* Need a key, which the customer does not have.
- *Appending the city to every query.* A different city typed in the address would be contradicted.
- *`bounded=1`.* An address in another city would silently find nothing.

**Consequences.** **The addresses of the owner's objects are sent to nominatim.openstreetmap.org**
unless `GEOCODER_URL=off`; `.env.example` and the README say so. Nominatim's one request a second
limit is not an issue at this volume. Geocoding runs inside the request that saves the object, so a
slow network adds up to its timeout to that save.

**Review when:** objects are imported in bulk, or the owner objects to addresses leaving the machine.

---

## ADR-0014

### The map is drawn in Compose over OpenStreetMap tiles

**Accepted** · 2026-10-01 · **amends** [ADR-0008](#adr-0008)

**Context.** The customer wants the objects on a map and has no key for a commercial map. A map SDK
would be Android-only, and the web client is planned.

**Decision.** `:feature:map` lays out `https://tile.openstreetmap.org` tiles itself — Web Mercator
maths in `WebMercator`, drag and pinch in `MapViewport` — and draws pins on top. Tiles load through
Coil, so through the app's `HttpClient`. That client now sends a `User-Agent` naming the app, which
OpenStreetMap's tile policy asks for. The attribution is shown wherever the map is.

ADR-0008 had said "review when images come from somewhere other than our server". This is that
review: the `ServerAddress` plugin still adds the token only to requests for the placeholder host,
so a tile request carries none, which a test pins down.

**Alternatives rejected.**
- *osmdroid or MapLibre.* Android-only, and they bring their own tile fetching and caching.
- *Yandex MapKit.* Needs a key and a licence.

**Consequences.** No offline map and no tile cache beyond Coil's. The tile server's usage policy
applies: this is an app for one business, far below its limits.

**Review when:** many users, or offline use on sites without a signal.

---

## ADR-0015

### Reminders are alarm-clock alarms, remembered for a reboot

**Accepted** · 2026-10-01

**Context.** A task may have a reminder time, and the customer called the feature "alarms". Android
decides how exact an alarm is and whether the app may set exact ones.

**Decision.** Reminders use `AlarmManager.setAlarmClock`: exact, and
shown as an alarm in the status bar. Newer Android throws `SecurityException` from it without
`SCHEDULE_EXACT_ALARM` or `USE_EXACT_ALARM`, so the manifest declares `USE_EXACT_ALARM` (granted at
install, no prompt) and the scheduler logs and skips an alarm that is still refused. A receiver posts a notification; Android 13+ gets the
notification permission request on start. `AndroidReminderScheduler.sync` makes the set of alarms
equal to the open tasks with a time ahead of now, and writes that set to `SharedPreferences`; a boot
receiver sets the remembered alarms again, with no network. `KeepRemindersUseCase` follows the tasks
for as long as the process lives, and a failed load leaves the alarms as they were.

**Alternatives rejected.**
- *`setExactAndAllowWhileIdle`.* Needs `SCHEDULE_EXACT_ALARM`, which the user must grant on Android 14; `USE_EXACT_ALARM` avoids that prompt.
- *WorkManager.* Not exact; it would remind late.
- *Re-fetch from the server on boot.* The phone may not be on the owner's Wi-Fi yet.

**Consequences.** Reminders are set only for tasks the phone has seen while it could reach the
server. The alarm icon shows while one is pending.

**Review when:** the server is on the internet and pushes can wake the phone instead.

---

## ADR-0016

### The web client is the same UI as Kotlin/Wasm, served by the server

**Accepted** · 2026-10-01 · **amends** [ADR-0004](#adr-0004)

**Context.** ADR-0004 kept `commonMain` free of platform APIs so a web client could reuse the
screens, and checked that the UI stack publishes `wasm-js` variants. The customer wants a web
version once the Android features are in.

**Decision.** Every client KMP module gets a `wasmJs` target from its convention plugin, and `:web`
is the browser entry point: Koin, Coil over the shared `HttpClient`, and `ComposeViewport`. The
platform parts are a handful of `wasmJsMain` files: the Ktor `Js` engine, settings in `localStorage`,
image compression through a canvas, the file chooser as the camera and gallery, and a console log.
The server serves the built site at `/` (`WEB_DIR`), so the page and the API share an origin: no
CORS, and the server address defaults to the page's own. The API token is typed into the settings
once and kept in `localStorage`; the site itself holds no secret.

The build needed three accommodations, each recorded where it is made: `base` replaces the root's
hand-made `clean` task (the Wasm toolchain wants the real one); settings repositories declare the
Node.js, Binaryen and Yarn distributions and `PREFER_SETTINGS` ignores the project repositories the
toolchain adds; and Karma, which the toolchain installs from a GitHub fork for browser tests,
is pinned to the registry's 6.4.4 because no test runs in a browser.

**Alternatives rejected.**
- *A separate JavaScript front end.* Re-implements every screen and drifts from the app.
- *The web served by a separate static host.* Needs CORS on the server and a second place to configure.
- *Baking the token into the site.* Anyone who can load the page would have it.

**Consequences.** The web client has no reminders (no `ReminderScheduler`; the day plan itself works).
`verify` builds the site, which takes a few minutes the first time. The map's tile loading and
the settings screen are shared with Android as they are. A browser needs WebAssembly GC.

**Review when:** the web client must work offline, or must be installable (a service worker and a
manifest), or the token should not live in `localStorage`.

---

## ADR-0017

### The phone keeps its own copy of the data and a queue of changes; screens never wait for the network

**Accepted** · 2026-10-01 · **amends** ADR-0003

**Context.** The customer drives from site to site, often without a signal. He must be able to open
the list of objects and everything about them, and to take photos and write things down, with no
network; the server learns of it later. Until now every screen asked the server and showed what came back.

**Decision.** Screens read a local copy and write to it; the network only keeps the copy and the server
in step.

- *The copy* (`:core:data` `local/`) is one table per kind of record (objects, contacts, photos,
  payments, extra works, materials, finance terms, payment history, tasks), each held in memory as
  an observable map and saved as one JSON file after every change. Files on Android; memory in the
  browser and in tests, which is why the whole thing is tested on the JVM. Rows mirror the wire DTOs,
  so what the server sends is stored as it is and shown through the same mappers.
- *Reads* come from the copy, with the server's own rules applied on the phone: search over address
  and title, the four sorts, the finance sums (the contract plus the agreed extras, less what was paid),
  the day plan's ordering. A copy that never managed to sync is reported as a network error, not as an
  empty list; before the first attempt a screen waits.
- *Writes* make the change in the copy at once and put it in the *outbox*, a persisted, ordered queue
  of operations, each holding what it takes to be sent again as it was. **The queue entry is written
  first**: a sync running in between then already knows the row is waiting and leaves it alone.
- *Ids* of new records are UUIDs chosen on the phone, so an object can be made and photographed with
  no signal. The server accepts the id in the create request (a query parameter for a photo); the same
  create sent twice finds the record it made (`409` if the id belongs to another owner). A retry after
  a lost answer therefore changes nothing.
- *The sync engine* sends the queue in order, then copies the server's data down. An object is fetched
  again only when its `updatedAt` moved (the server moves it on every change to anything of the object),
  and tasks, which have no object, are always read (the open ones and a window of days around today).
  **A row with a change still waiting is never overwritten by a copy-down**: until the server has
  accepted it, the phone's version is the true one. No answer stops the run and keeps everything queued.
  A 4xx is the server saying no for good: the change is marked *failed*, stays in the queue so nothing
  the user entered vanishes silently, and does not hold up the others. A 5xx is tried a few times first,
  except 502, 503 and 504 (the proxy's "server not answering"), which count as no signal and never use up a try.
  A 401 stops everything and says the token was refused. Deleting what is already gone counts as done.
- *When it runs*: at start, a moment after any change, when the settings change, every five minutes,
  with growing pauses after a failed attempt, when Android reports a network, and, with the app closed,
  by WorkManager as soon as there is one.
- *Conflicts*: last write wins, as the server's `PUT`s replace whole records. The customer's business is
  one person's, so the cases where two people edit one record are not worth a merge rule yet.
- *What the user sees*: a small chip on every screen (no signal, N waiting, N refused, token refused),
  a clock mark on every record not yet on the server, and a list of refused changes with retry and
  give-up. Pictures are saved as files, shown at once with the mark, and sent in their turn.
- *Pictures that were seen stay seen*: the image loader's disk cache lives in the app's files (the system
  does not empty it), is 1 GB, and a prefetcher fills it with the small pictures of every object and the
  full-size ones of the ten most recently changed.

**Alternatives rejected.**
- *A SQL database (SQLDelight, Room).* The right tool for millions of rows and ad-hoc queries; this is a few
  hundred rows read whole. It would add a dependency, a schema and migrations for every record, and a
  second way to run the data layer's tests (a native driver) to save writing about forty lines of file code.
- *Caching HTTP responses and queuing requests.* Cheap, but an optimistic change would have to be patched
  into a cached response, and search and sort offline would not work.
- *Merging concurrent edits field by field.* Needs versions or timestamps on every field; revisit with a
  second user.
- *Keeping the web client in step too.* The browser has no store that survives a closed tab that is worth
  trusting with unsent work; the web copy lives while the tab does, and the queue is worked off as long as
  there is a signal.

**Consequences.** Every repository is rewritten over the copy; the old `Invalidator` and the per-endpoint
API classes are gone, replaced by one `RemoteApi` that speaks DTOs. A new record shows at once and is
sent a moment later. The copy of one server is dropped when the app is pointed at another, unless changes
are still waiting (they are kept). A photo taken offline has no width or height until the server has it.
The payment history (`/payments/history`) is read-only on the phone: a change made offline appears in it
after the next sync. Two phones editing one record, offline, will let the later send win.

**Review when:** a second person works in the same data, the data grows beyond what is comfortable to
read whole, or the web client must be usable offline.

## ADR-0018

### A photo is turned by the server, which makes new files named by the client

**Accepted** · 2026-10-01

**Context.** A picture can come out sideways whatever the phone's EXIF says, and the foreman needs to
set it right on the spot, offline as well as on. File names are never reused and are cached for good
(`immutable`), so a file changed in place would stay wrong in every cache.

**Decision.** `POST /api/photos/{id}/rotate` takes the quarter turns (1 to 3, clockwise) and a
`rotationId` the client chose. The server turns the stored picture, writes it and a new thumbnail as
`{rotationId}.jpg` and `{rotationId}_thumb.jpg`, points the row at them, and only then removes the old
files. A request whose `rotationId` already names the photo's file changes nothing, so a turn sent
twice (the answer was lost) is turned once. On the phone a turn is a queued change like any other, and
the picture is shown turned by the turns still waiting; the server's own copy replaces that after the sync.

**Alternatives rejected.**
- *Turning on the phone and re-uploading.* A new id and position for the picture, and a lost cover.
- *Writing the turned file under the old name.* Every cache would keep the old picture.
- *Storing a rotation on the row and turning at display.* Every client would have to honor it, and the
  stored file would stay the wrong way round for anything else that reads it.

**Consequences.** A turned picture is re-encoded as JPEG (quality 92), so a PNG or WebP becomes a JPEG
and one more generation of loss is added per turn. Each turn on the phone is its own queued change.

**Review when:** pictures are turned often enough for the re-encoding loss to show, or the server no
longer owns the files.

---

## ADR-0019

### A deleted object or photo waits thirty days in a trash kept by the server

**Accepted** · 2026-10-02

**Context.** Deleting an object removed it, its photos and its files at once, and the app asks for one
confirmation. One wrong tap on a site with a year of receipts is unrecoverable. The foreman wants a trash,
as on a phone: what is deleted can be got back for a while, and the trash can be emptied by hand.

**Decision.** Deleting only marks.

- `objects` and `photos` get a nullable `deleted_at` (migration V12). Every ordinary query leaves out a
  marked row: the list, `find`, a photo's neighbors, the photo count and cover of the list. `DELETE
  /api/objects/{id}` and `DELETE /api/photos/{id}` keep their shape and now mean "to the trash"; files stay on
  disk, and the object's `updated_at` moves as before, so phones learn of it the way they always did.
- `TrashService` is the only place anything is removed for good: `DELETE /api/trash/objects/{id}`,
  `DELETE /api/trash/photos/{id}` and `DELETE /api/trash` (empty it), each in the order the architecture asks
  for (the row, then the files; a file that will not go is logged). Only what is in the trash can be removed there.
- `POST /api/trash/{objects,photos}/{id}/restore` clears the mark and moves `updated_at`, so the phone's
  next sync brings the object back. A photo can be restored only while its object is not itself in the trash;
  an object in the trash carries its photos with it and they are not listed alone.
- The server removes what has waited thirty days (`TrashLimits.RETENTION_DAYS`), at start and every six hours.
  `GET /api/trash` carries `daysLeft` computed by the server's clock, never by the phone's.
- On the phone the trash is not part of the offline copy (ADR-0017): the screen asks the server each time and
  says so with a network error when there is none. A delete made without a signal still works, since it is
  the same queued request as before; only looking into the trash needs a connection. A restore has the phone
  copy the server down at once.
- A create retried with the id of an object in the trash finds that object instead of failing on the key.

**Alternatives rejected.**
- *Keeping the trash on the phone too.* It would double the rows of the copy and need its own queue for
  restore and removal; the server is where the files are, and the trash is rarely opened.
- *Moving deleted rows to separate tables.* A second schema to keep in step for every column added later,
  and a restore that re-inserts and can clash with ids.
- *Deleting files at once and keeping only rows.* A restored photo without its picture is no restore.

**Consequences.** Deleted data takes disk for thirty days. Search, counts and the web report ignore it;
a deleted object's payments and receipts leave the expenses with it and come back with it. `ObjectService`
no longer touches the files. The trash is reached from the settings screen.

**Review when:** the trash is wanted offline, or a second person works in the same data and one's delete
should not be undoable by the other.

---

## ADR-0020

### The server speaks HTTP; HTTPS is a proxy in front of it

**Accepted** · 2026-10-02

**Context.** The release build forbids cleartext traffic and the debug build allows it (the network
security configs of `:app`). The server runs on the owner's computer and spoke only HTTP, so a signed release
build could not reach it, and the server could not be used outside the home Wi‑Fi without exposing a token in
clear. The owner has a public IP address and wants to pay for nothing.

**Decision.** The server stays plain HTTP and is never given TLS itself. A reverse proxy, Caddy, terminates
HTTPS in front of it: a free DuckDNS name, a certificate Caddy gets and renews alone, ports 80 and 443
forwarded to the computer, `HOST=127.0.0.1` so the server is reachable only through the proxy. The
repository carries `Caddyfile.example` and the steps in the README. Nothing in the app changes: it already
takes any `https://` address in its settings, and the server's own rules (token, path checks) are unchanged.

**Alternatives rejected.**
- *TLS inside the Ktor server.* Certificate issuing and renewal would become this project's code, for what a
  proxy does in two lines, and the debug flow over the local network would need certificates too.
- *Tailscale.* No public exposure and a real certificate, but it must be switched on on every phone and every
  browser that opens the site. Reasonable if the server must not be public; not chosen here.
- *Cloudflare Tunnel.* Needs a paid domain to start with. Fits when there is no public IP.
- *A self-signed certificate.* Every phone must be told to trust it, and the site warns in browsers.

**Consequences.** With the server reachable from the internet the API token is the only lock, so it must be
long and random. The computer must stay on and online for the app to sync. A provider without a public
address cannot use this and must take a tunnel instead.

**Review when:** the server moves to a VPS (then Caddy simply moves with it), or a second person gets access
and one token is no longer enough.

---

## ADR-0021

### Several accounts on one server, a token per account, every query scoped by the owner

**Accepted** · 2026-10-02 · **amends** ADR-0005

**Context.** The server had one database and one `API_TOKEN`: whoever held the token saw and changed
everything. To let anyone but the owner use the app (a friend, a store reviewer, later strangers) without
running a server of their own, each person needs their own data on the one server.

**Decision.**
- *Accounts.* A `users` table (id, unique name). An account is made by the owner from a command of the server
  (`ru.prorabprime.server.admin`), not over HTTP: there is no sign-up page and no password in the app.
- *Tokens.* An `api_tokens` table maps a token to a user. A token is 32 random bytes, shown once when made and
  stored only as its SHA-256 (the token is random and long, so a plain hash is enough; a slow one would only
  cost every request). The app is unchanged: it still sends one `Authorization: Bearer` token.
- *`API_TOKEN` stays.* At every start it is registered as a token of the first account (the one migration
  `V13` makes, named `owner`, which takes all the data that existed). A token of source `ENV` that is no longer
  the configured one is removed, so changing `API_TOKEN` in `.env` still revokes the old value, as before.
  Tokens made by the command are never touched by this.
- *Ownership.* `owner_id` on `objects` and `tasks`, the two things that hang on no other. Everything else hangs
  on an object and is reached through it.
- *Scoping is in the repositories, not the routes.* Every repository call by id, and every list, takes an
  `OwnerId` (a value class, so it is never confused with an object id); the Exposed implementations filter by
  it, the children (photos, contacts, payments, ...) through the owner of their object. A route has no way to
  ask for a record without naming whose it is, and the account comes from the authenticated principal only.
  Listings by an object id are reached only after the service has found that object for the owner.
- *Another account's id is a conflict, not a leak.* A client may choose the id of what it creates (ADR-0017).
  An id already used by someone else makes the insert fail on the primary key, which is answered `409`;
  a lookup by the same id as another account's finds nothing (`404`).
- *Files.* `/files/{objectId}/...` first checks the object is the caller's.
- *Not scoped, on purpose.* The trash's expiry job (it works over every account), the geocoder (a function of the
  address) and `/health`.

**Alternatives rejected.**
- *The owner id taken from the coroutine context inside the repositories.* Fewer signatures, but a hidden
  input; a call outside a request would fail at run time instead of at compile time.
- *PostgreSQL row-level security.* It is the strongest guard, but it does not apply to a superuser, which is what
  the compose file's `POSTGRES_USER` and the embedded test database are.
- *Passwords or a sign-in call.* More to build and to get wrong (hashing, reset, throttling) for an app whose
  users get an account from a person they know.
- *One database per user.* Strong separation, but a migration run, a connection pool and a backup per person.
- *The same token for everyone with the owner's data copied.* No isolation at all.

**Consequences.** Every repository signature gained an owner, and every test of a route now has two accounts to
check against. The person who runs the server can still read everything in the database and on disk: this
separates people inside the app, it is not privacy from the operator (said in the README). A lost token is
replaced by the owner with a new one. There are no quotas on files; one account can fill the disk.

**Review when:** accounts are made by strangers (then a sign-up flow, throttling and quotas), or a second
server instance is needed (the stores are not shared).

---

## ADR-0022

### An account has a room for pictures, one gigabyte unless set otherwise

**Accepted** · 2026-10-02 · **amends** ADR-0021

**Context.** ADR-0021 left one account free to fill the server's disk. With a second person, and a store
reviewer, on the owner's computer, that is the one way an account can harm the others.

**Decision.**
- *What is counted:* the `size_bytes` of the original files of every photo and receipt of the account's objects,
  **the ones in the trash included**: their files stay on disk for thirty days. Thumbnails are not counted
  (they are a few kilobytes each and their size is not stored); the number is therefore a little under what the
  disk really holds.
- *The limit* is `ACCOUNT_QUOTA_MB` (default 1024, `off` for none), the same for every account.
- *Enforced on upload* only: a photo that would take the account past the limit is refused with `507` and the
  error code `QUOTA_EXCEEDED`, before anything is written. A retry of an upload the account already made is not
  refused for the room it already took (the id is found first). Two uploads at the same moment may overshoot by
  one photo; that is accepted over a lock.
- *Shown to the account* by `GET /api/account` (its name, the bytes used, the limit), which the app puts in the
  settings. The app maps `507` to its own message, so the refused change does not read as a broken server.

**Alternatives rejected.**
- *A limit per account in the database.* A column and a command to change it, for three people who can all be
  told the same number. One setting is enough until accounts differ.
- *Counting the disk with a directory walk.* Exact, but a walk of every file on each upload and each look at
  the settings; the database already knows the sizes.
- *Refusing at the object level too (a limit on objects).* Photos are what weighs; text is not worth a rule.

**Consequences.** Emptying the trash is how an account gets room back before thirty days. A change refused for
room waits in the phone's list of refused changes until the user frees room and retries. Lowering the limit
below what an account holds refuses its uploads but takes nothing away.

**Review when:** accounts need different limits, or the thumbnails or the web client's files become a real share
of the disk.


---

## ADR-0023

### A client's payment says whether it was for the contract or for the extras

**Accepted** · 2026-10-02

**Context.** The finance screen added the agreed extras to the contract sum and showed one total, so the client
could not see what the contract came to, what the extras came to, and what had been paid towards each.

**Decision.**
- A payment has a `purpose`: `CONTRACT` or `EXTRAS`, stored with it (`payments.purpose`, default `CONTRACT`,
  also on the history rows). It is only meaningful for the client's side; a payment to the crew is normalized to
  `CONTRACT`.
- The server's overview is unchanged: the client's agreed sum is still the contract plus the agreed extras, and
  `paid` is still everything received. The split is made on the phone from the payments list, so the contract
  and the offline path stay as they were.
- The card shows the contract sum, the extras sum, what was received for each, and the total left.

**Alternatives rejected.**
- *Paying the contract first and the rest to the extras, worked out.* No new field, but it states a fact nobody
  entered: a client who pays an extra early would show as paying down the contract.
- *Linking each payment to one extra work.* More exact, but an advance rarely names a work; a two-way choice is
  what the foreman can answer when the money is handed over.

**Consequences.** Old payments read as for the contract. A DTO without the field decodes as `CONTRACT`, so an
older app keeps working against this server and the other way round.

**Review when:** payments need to be tied to a single extra work, or a third kind of payment appears.


---

## ADR-0024

### An object has a journal of notes, and its tasks are the plan's tasks

**Accepted** · 2026-10-12

**Context.** The foreman wants to keep, inside each object, what was done and what not to forget ("walls
plastered", "order the plaster"), to set tasks with an alarm from the card of an object, and to see every such
task in the one calendar.

**Decision.**
- A note is its own record: `object_notes` (`id`, `object_id`, `text` up to 2000, `created_at`), deleted with its
  object. The phone writes it first (ADR-0017) and sends the time it was written; the server keeps that time but
  never one from the future. A note's text can change; its time cannot.
- A task may belong to an object: `tasks.object_id`, null for a task of no object, deleted with the object. The
  server checks the object is the account's own (`404` otherwise). The tasks already reach the phone whole, so the
  calendar of one object, and the filter by object in the general one, are made on the phone.
- The journal is a screen of its own (`:feature:journal`) that holds notes only. The calendar of an object is the
  existing tasks screen opened for that object: it shows that object's tasks, and a task made there belongs to it.
- Where a note falls on a day is worked out on the device's wall clock (`LocalMoment`), not in UTC.

**Alternatives rejected.**
- *One kind of record, a note with an optional reminder that makes a task.* One list to read, but a plain line of
  the log and a thing to do are different to the person writing them, and every note would drag the task's day and
  time fields along.
- *A chat-like wall with photos and voice.* The most polished, but large and unasked for before anyone has used a
  plain log; it can be added on top of notes later.
- *A second calendar screen for objects.* The same screen filtered says the same, and a fix to one is a fix to both.

**Consequences.** A task that is ticked or edited keeps its object. A task of an object in the trash stays in the
general calendar without the object's name until the object is restored or deleted for good. The journal does not
show the object's tasks; they are in its calendar.

**Review when:** the journal needs photos or tasks in the same feed, or the foreman asks to see an object's open
tasks on its journal page.

---

## ADR-0025

### Three build flavors carry the server and token, not a `-P` flag

**Accepted** · 2026-10-12

**Context.** One APK recipe served three audiences: the owner's local builds, a customer who needs an APK that
opens ready to work, and the store, whose APK must hold no token. The only switch was blanking `-Pprorab.serverUrl`
and `-Pprorab.apiToken` by hand, and forgetting it put the owner's token into an APK handed to someone else.

**Decision.** One flavor dimension, `distribution`: `dev`, `client`, `rustore`. Each flavor fixes its own
`DEFAULT_SERVER_URL` and `DEFAULT_API_TOKEN`, read from `local.properties` under `prorab.<flavor>.*` (a `-P`
property wins). `rustore` never has a token. building `client` for release fails when its token is missing, rather than
producing an APK that opens empty. The values are set per variant (`androidComponents`) and read lazily, so a
flavor that is not being built asks for nothing. `verify` builds `devDebug`.

**Alternatives rejected.**
- *Keep the `-P` overrides.* Safe only if the person remembers; the default was the unsafe direction.
- *Separate build types for the customer.* Build types are for how the code is built, not for whom; a flavor
  keeps debug and release of each audience.
- *A different `applicationId` per flavor.* Lets them sit side by side on one phone, but the store listing is
  `ru.prorabprime` and an update from the customer's APK to the store's would stop working.

**Consequences.** Every Gradle task and path gains a flavor (`assembleClientRelease`, `apk/client/release/`). A new
customer is one more flavor and one more `local.properties` key. A customer's token lives in the APK, so it is
revocable on the server and the APK is for that person only.

**Review when:** a second customer needs an APK, or the token stops being a single shared secret (per-device login).

---

## ADR-0026

### A choice that opens a list is a bottom sheet, built on one design-system component

**Accepted** · 2026-10-12

**Context.** The objects list filtered with a row of chips and sorted with a dropdown menu; the calendar picked an
object with another dropdown. Each looked different, a menu hides that it holds a list, and the calendar could narrow
to one object only.

**Decision.** `ProrabBottomSheet(title, onDismiss, content)` in the design system wraps `ModalBottomSheet`, so the
experimental opt-in lives in one place. Filters, sorting and the calendar's object choice open in it from a labelled
button. Whether such a sheet is open is local `remember` state of the button that opens it, as the old sort menu was;
what the choice changes (statuses, sort, the set of objects) stays in the screen state and goes through events. The
calendar's `objectFilter` is a set of object ids, empty meaning every object, and `ObserveNextTaskUseCase` takes a set
for the same reason.

**Alternatives rejected.**
- *`sheet: XxxSheet?` in the screen state.* Survives rotation, but a sheet that only narrows a list has no meaning to a
  view model, and every screen would gain an event pair and tests for it.
- *Keep the dropdown for the calendar and allow several ticks in it.* A menu closes on every tap, which is wrong for
  ticking several.

**Consequences.** A sheet closes on rotation. The existing raw `ModalBottomSheet` uses (capture, object details, map,
finance history) are not migrated yet. The editor's single-object `ObjectSelector` stays a dropdown.

**Review when:** a sheet must survive rotation or carry its own state, or the raw uses are touched for another reason.

---

## ADR-0027

### The design system lives in code; Figma is not its source of truth

**Accepted** · 2026-10-12

**Context.** Screens had grown one by one: sizes of text, section headings, blocks of facts, chips and the search
line were each set where they were used, so two screens said the same thing in two looks. Someone suggested drawing
the system in Figma first. The account's seat in Figma is view-only (starter plan), so the connector can read a
file but nothing here would be drawn into one.

**Decision.** Tokens and components are code in `core/designsystem`. The type scale is fixed in `ProrabTypography`
(screen title 24/28, section 20/24, card title 16/20, text 16/20, secondary text 14/20, labels 14/16 and 12/16,
footnote 10/12), still in the platform's own font. Parts of a screen are a `SectionHeader` with an `InfoCard` under
it; chips that open something are `ActionChip`; sheets are `ProrabBottomSheet`. `DesignSystemGallery` draws all of it
on one page for a preview, and a test draws it in both themes so a token that breaks a component shows up in
`verify`.

**Alternatives rejected.**
- *Figma tokens and Code Connect.* Needs an edit seat, and a file somebody keeps in step with the code; for one
  developer that is a second place to forget.
- *Bundling Inter.* About a megabyte of fonts for a different look and no gain in reading; Roboto has Cyrillic.
- *Putting the gallery behind a settings item in debug builds.* It would pass a build flag through `:shared` into a
  feature; a preview does the same job for the one person using it.

**Consequences.** A new text size or color is added to the theme first, not at the call site. The gallery is not
reachable on a device yet; it is looked at in the IDE preview. Existing screens that still use `titleMedium` as a
heading move to `SectionHeader` when they are next touched, not all at once.

**Review when:** a designer or a Figma file with an edit seat appears, or the gallery is wanted on a device.

## ADR-0028

### Controls share one height, and text is black or white

**Accepted** · 2026-10-12

**Context.** A button, the search line, a chip and a form field were each given a height where they were drawn
(48, 44, 32 and 56 dp), so buttons standing in one row were not as tall as each other. Text had picked up green
tints from the theme (`onPrimaryContainer`, `onSurface`), and labels were semi-bold, so a button looked like a
heading.

**Decision.** `Sizes.control` is the height of a button, an `ActionChip`, a `FilterChip` and the search line;
`Sizes.field` is the minimum height (56dp) of a form field whose name sits inside it; it was 52dp as a fixed
height, which clipped the text (amended in release 1.4.0). Labels are 14sp in the regular weight.
Text roles are black in the light theme and white in the dark one; only secondary text is a neutral gray. The
`FilterChip` is a pill without an outline. `ActionChip` and the filter row collapse to icons when the sort chip
needs the room (`CollapsingChips`), the sort chip keeping its words.

**Alternatives rejected.**
- *Material's own heights.* 56dp fields next to 40dp buttons, and a 32dp chip with a 48dp touch area that moves its
  corner dot away from the chip.
- *A tinted text color for secondary actions.* Green text on a green fill is what made labels hard to read.

**Consequences.** A new control takes its height from `Sizes`, not from a literal. Previews render only with
`ui-tooling` on the `androidRuntimeClasspath` of every Compose module, which the convention plugin now does.
The other `OutlinedTextField`s of the app keep Material's height until their screens are next touched.

**Review when:** a screen needs a control that cannot be this tall, or the type scale changes.

## ADR-0029

### Yandex AppMetrica for crash reports and analytics

**Accepted** · 2026-10-23

**Context.** A client crashed in production and nobody saw it. The app is published on RuStore, so Google Play
services cannot be assumed, and it is also a portfolio piece, so knowing how it is used has value of its own. The
owner already uses AppMetrica in a work app.

**Decision.** The Android app reports crashes (Java, native, ANR) and a short catalog of events
([`ANALYTICS.md`](ANALYTICS.md)) to Yandex AppMetrica. The domain owns a port, `AnalyticsTracker`, and a sealed
`AnalyticsEvent`, so an event cannot carry free text or an id; `:app` alone imports the SDK and binds the port to it.
The browser client and any build without a key use `AnalyticsTracker.None`. The API key comes from
`prorab.<flavor>.appmetricaKey` (or the environment) and never from git; debug builds never get one. Sending is off
at activation and is switched on only after the settings' opt-out has been read, and the privacy page names Yandex,
what is collected and how to opt out.

**Alternatives rejected.**
- *Sentry.* The better crash tool, but its SaaS is not available to users in Russia and self-hosting it is a
  service to run for one developer.
- *Firebase Crashlytics and Analytics.* Needs Google Play services, which a RuStore install cannot count on, and a
  Google project.
- *The self-hosted telemetry route with a queue file and a server table* (built on branches that were not merged).
  It worked in design, but it is a second product to maintain: an open ingestion route that needs rate limits and
  validation, a database table, an upload worker, and a dashboard that did not exist yet. The crash side alone had no
  grouping or deobfuscation.
- *Calling the SDK from features or use cases.* A feature that imports the SDK cannot be tested without it and ties
  every module to one vendor.

**Consequences.** Usage and crash data leave the user's server and the developer's control, to Yandex; the privacy
page says so, and the switch in the settings stops it. Release stacks are obfuscated, so each release's `mapping.txt`
must be uploaded to the AppMetrica console (RUSTORE.md, section 6). Nothing is verified on a real key or a device
until the owner creates the AppMetrica app. A new event is a change to `AnalyticsEvent`, the catalog and, if it is a
new kind of fact, the privacy page.

**Review when:** AppMetrica stops being reachable or changes its terms for the store's audience, a need appears for
data that must stay on the owner's server, or Sentry becomes usable in Russia and is wanted for grouping and alerts.

## ADR-0030

### The finance journal is a view of the phone's copy, in `:feature:finance`

**Accepted** · 2026-10-23

**Context.** The foreman enters payments per object and wants one list over all objects ("18 Oct, object X, N rub")
with income and expense totals, without opening each object. The phone's local database already holds every
object's payments (the app is offline-first), and the payment form already exists in `:feature:finance`.

**Decision.** The journal is built from the phone's copy by `PaymentJournalRepository` (a read model like
`ExpensesRepository`), filtered and totalled by pure functions in `:core:domain` (`JournalFilter`, `totals`). There
is no new server endpoint, DTO or migration, so older clients and the 1.3.2 server are untouched. Editing and
deleting go through the existing `SavePaymentUseCase` and `DeletePaymentUseCase`, so they are queued and synced as
before. The screen lives in `:feature:finance` as a second entry (`FinanceJournalNavKey`, `FinanceJournalScreen`)
because the payment form is `internal` there and a feature may not depend on another; `PaymentEditorHandler` now
talks to a narrow `PaymentFormHost` instead of the object screen's state holder, and the journal passes no object
id, so it can change and delete payments but not add them. "Cash" is the method `CASH`; every other method is
non-cash. "Income" is a payment from the client, "expense" a payment to the crew; receipts are not in the journal
(they are on the expenses screen).

**Alternatives rejected.**
- *A server endpoint listing payments of all objects.* Needs the network, a contract change and a deploy, for data
  the phone already has.
- *A new feature module with a copy of the form.* Two forms to keep in step, or a form moved to
  `:core:designsystem` with its state, which is a larger change than the feature needs.
- *Reusing `FinanceState` for the journal.* Mixes one object's books with a cross-object list and makes every
  `FinanceState` field optional for one of its two screens.

**Consequences.** `:feature:finance` exposes two NavKeys and two entry composables. The journal shows only objects
the phone has (a payment of an unknown object is skipped). The period filter is a calendar month or all time, not
an arbitrary range.

**Review when:** payments need adding from the journal, an arbitrary date range is asked for, or the list grows
so long that filtering all of it on each change is slow.


## ADR-0031

### Object cover framing is stored as a local preference

**Context.** The object cards have a landscape frame, and a gallery photo can have any aspect ratio.
Users need to choose which part appears on the card while keeping the full photo available.

**Decision.** Store the zoom and alignment for each cover photo in client settings, keyed by its
thumbnail path. Use the existing cover selection operation to select the photo.

**Alternatives rejected.** Replacing the image would discard the full frame in the gallery. Adding
framing to the server contract would require coordinating an update across the clients and server.

**Consequences.** The selected cover photo syncs through the existing object data. Each device or
browser keeps its own framing. A photo with a new thumbnail path can be framed afresh.

**Review when.** Users need the same framing on multiple devices.

## ADR-0032

### Assistant actions go through confirmed app drafts

**Context.** A spoken request can combine a receipt, a journal entry, and a calendar task.
Model output can contain the wrong amount, date, or object.

**Decision.** Apply one confirmed action at a time through typed domain drafts and the existing
client repositories. The caller supplies the resolved object ID and receipt attachment.
The outcome reports whether the local write succeeded. If the receipt uploads and saving
its details fails, the retry targets the existing attachment.

**Alternatives rejected.** Letting the model write directly would allow recognition errors to
change records before review. Retrying an entire request after a partial success could
duplicate entries and attachments.

**Consequences.** The planned review screen can confirm several actions together and record a
separate outcome for each action. The prototype action layer has no model dependency.

**Review when.** A workflow needs all its writes to succeed atomically.

## ADR-0033

### Early Android assistant testing uses a separate app

Superseded by ADR-0036.

**Context.** The client needs to try local multimodal inference while continuing to use their
installed stable app and its data.

**Decision.** Build the proposal prototype as a separate debug Android application with the
ID `ru.prorabprime.assistantprototype`. Download Gemma weights on demand into its own storage.
Keep the prototype disconnected from the live application repositories.

**Alternatives rejected.** Installing a build under the stable application ID would conflict
with the installed app. Bundling the model would add its full size to every prototype install.

**Consequences.** This temporary Android entry point can test recording, receipt recognition,
proposal quality, and latency independently of ProrabPrime's normal navigation and data flow.
The stable app does not acquire the prototype's runtime dependency or microphone permission.

**Review when.** Device tests justify wiring the assistant into the shared app.

## ADR-0034

### Caddy serves the prototype model from the ProrabPrime host

**Decision.** Serve the public Gemma 4 E2B model at `/models/gemma-4-E2B-it.litertlm`.
Set `prorab.assistant.modelServerUrl` in the gitignored `local.properties` or as a Gradle
property when building the prototype APK. Caddy serves that one file with HTTP byte ranges.

**Alternative rejected.** Direct Hugging Face downloads do not use the owner's server.
Serving the file through Ktor would add a backend route for a static download Caddy can handle.

**Consequences.** Put the model in `server/models` and keep Caddy reachable over HTTPS.
The host supplies the full download bandwidth. The model URL is public and needs no account token.

**Review when.** Home upload bandwidth becomes a bottleneck or the host moves.

## ADR-0035

### Prototype writes use the existing account and sync queue

ADR-0036 replaces the separate account setup and local store.

**Decision.** The separate prototype authenticates with the user's ProrabPrime account key.
Gemma proposes field values locally. The prototype resolves the target against the account's
objects and shows the proposed changes. Only selected, explicitly approved actions reach the
existing repositories. The APK contains no account token.

**Alternative rejected.** Letting the model dispatch server requests would bypass object
selection, validation, and per-action approval.

**Consequences.** Approved writes use the standard offline sync queue and may reach the live
account. The prototype uses separate local storage and binds that store to its first account key.
Each action is saved independently and its local outcome is shown in the session history.

**Review when.** A workflow requires atomic writes.

## ADR-0036

### The Android assistant test is a flavor of the full app

**Decision.** The `assistantDebug` APK is the normal ProrabPrime UI with an AI chat destination.
Its application ID is `ru.prorabprime.aitest`, so the stable installation can run alongside it.
The Android chat library is a dependency of the assistant flavor. It uses that installation's
configured account, repositories, and sync queue.

**Alternative rejected.** A standalone assistant required a second sign-in and made users leave
ProrabPrime to review results from a workflow they started there.

**Consequences.** The test install has separate local storage. Use the app's normal settings to
connect it to the intended account. Approved changes sync through that account. The test build
adds microphone access and on-device inference. The other flavors omit the chat and runtime.

**Review when.** The assistant is ready for a production distribution.

## ADR-0037

### Assistant status queries read the local object list

**Decision.** Transcribe voice input before interpreting commands. Match straightforward object
status queries in the app and filter the current account's observed object list. Only write
proposals go through the approval flow.

**Alternative rejected.** Asking the model to produce object names would let it invent names or
include objects with a different status.

**Consequences.** The result reflects the locally loaded list and may lag behind the server.

**Review when:** Users need a fresh server result or queries spanning records outside the local list.

## ADR-0038

### Assistant history is local and restored proposals are read-only

**Decision.** Keep the latest 30 chat exchanges and sent voice recordings in app-private storage
excluded from Android backup. Scope the history to the configured server URL and account key using
a hash, without storing the key in the history. Record review outcomes alongside the response. Persist unresolved contact-deletion questions as
structured clarification state so a reply can resolve the contact after the chat is reopened.

**Alternative rejected.** Restoring executable proposals would reuse potentially stale object
selections and attachment grants after reopening the chat.

**Consequences.** Users can replay their recordings and read previous responses and review outcomes.
A write proposal that was not decided before reopening the chat requires a new request. An unresolved
contact-deletion question resumes lookup against the current object and contacts before building a new
proposal for approval.

**Review when:** Users need to resume approvals across sessions or sync chat history across devices.

## ADR-0039

### Assistant attachments use the existing receipt and photo pipeline

**Decision.** Extract attachment metadata with a dedicated model prompt. The selected attachment
can propose only a receipt or photo write. Resolve the project from the user's choice or follow-up
and require approval. Render an imported PDF locally into a JPEG for inference and storage.

**Alternative rejected.** Passing an attachment to the general action prompt can produce unrelated
writes. Uploading the original PDF would require a document storage and viewing contract.

**Consequences.** The receipt gallery displays the rendered PDF, with a limit of four pages and
15 MB per input. The original PDF is not stored in the account.

**Review when:** Users need to download the original document or commonly receive longer receipts.


## ADR-0040

### The Android assistant uses Gemini Nano 4 and in-app AppFunctions

**Decision.** Keep the Android assistant flavor and use ML Kit AgentRunner with a preview Fast
client. Verify the base model and function calling support before sending prompts. Expose search,
contact listing and phone drafting through self-access AppFunctions. The Compose screen renders
function results and the app validates and saves the phone only after explicit confirmation.

**Alternative rejected.** The previous assistant bundled model downloads and parsed model-generated
commands. The new prototype evaluates AICore-managed inference and Android's typed function bridge.

**Consequences.** This supersedes model download, history and attachment behavior from the previous
prototype. AppFunctions require compile SDK 37 with AGP 9.1 or later and run through KSP. Inference
requires a compatible AICore device. Emulator tests exercise the UI and repository boundary with
test data.

**Review when:** Nano 4 function calling moves to a production channel or the device test validates
Russian requests and follow-ups.
