# Team integration contract

This project implements the UI plus Member 3's reconstruction, classification and
repository. `com.auditlens.model` supplies the minimal domain baseline needed by
those services. `com.auditlens.api` contains presentation values and the immutable
completed-import envelope. See [EVENT_PROCESSING.md](EVENT_PROCESSING.md) for the
Section 1.5 contract, supported evidence and acceptance-test mapping.

## Wiring

1. Implement `com.auditlens.api.AnalysisGateway` in a new team integration package.
2. Supply the group's `LogParser`, the implemented `EventAssembler`, and the group's
   `SearchService` and `StatisticsService` through its constructor. Do not pass the
   active repository to worker operations.
3. In `AuditLensApp.start`, replace `new PreviewAnalysisGateway()` with your adapter.
4. Preserve `MainController.configure(...)`; the FXML and theme need no rewrite.
5. Return a clear `modeLabel()` for the real provider. The source strip uses this
   label automatically, so connecting the adapter needs no controller rewrite.

## Operations and threading

| Gateway operation | Invoked on | Contract |
| --- | --- | --- |
| `load(path, progress)` | Import worker | Read/parse/assemble into a new immutable ImportSession. Throw file-level errors. Return line diagnostics for recoverable errors. Do not mutate active data or call JavaFX. |
| `demo(progress)` | Import worker | Return the deterministic demonstration session. Keep useful for UI development after integration. |
| `search(events, filter)` | JavaFX thread | Return matching EventRow references without mutating input. AND together all selected conditions. Keep this quick. |
| `statistics(session)` | JavaFX thread | Return complete-dataset statistics; handle null as the empty state. Keep this quick. |
| `modeLabel()` | JavaFX thread | Return the provider name for the sidebar. |

Use `progress.accept(new Progress(-1, "Reading records…"))` for indeterminate work;
use a fraction from 0 to 1 for determinate work. The controller marshals task
progress into the status bar. Check thread interruption in long operations.

The controller owns an `EventRepository` backed by `InMemoryEventRepository` and
commits completed imports in one UI-thread callback, keeping Open/Demo/Clear
disabled until the commit and view refresh finish. Workers have no reference to
that repository. An import-task exception or cancellation leaves the old session
and repository intact. `currentEvents()` exposes a read-only snapshot.

`ImportSession` now accepts `List<model.AuditEvent>` in its constructor, rather than
`List<EventRow>`. It defensively copies domain events and creates the corresponding
rows through `EventRowMapper` before returning from the worker. `domainEvents()`
is the exact set of event references committed to storage; `events()` is its cached,
read-only presentation projection. Rows cannot be supplied independently and drift
from domain state. This is a source-level contract change for gateway producers;
all producers in this repository have been migrated. Existing session accessors are
retained, but the envelope is now a final class rather than a Java record.

Do not introduce a second active repository in a future gateway. Do not clear the
controller's repository from a worker. The current MVP uses UI-thread ownership,
not concurrent repository access or database transactions.

For large-scale imports beyond this prototype's limits, make search asynchronous
with generation IDs or cancellation before replacing this quick UI-thread query
contract. Do not let an older search overwrite a more recent result.

## Domain → presentation mapping

| Team data | UI DTO field |
| --- | --- |
| Event node + Instant + serial | `EventKey` (full identity, never serial alone) |
| AuditEvent subtype/category | `EventRow.category` |
| Explicit result / no result | `EventRow.outcome` SUCCESS / FAILURE / UNKNOWN |
| Username, otherwise available UID | `EventRow.user` (do not invent local account mappings) |
| Executable or process | `EventRow.process` |
| Polymorphic `getSummary()` | `EventRow.summary` |
| Original records and line numbers | `List<RecordRow>` |
| Command, paths, UID/AUID, source, service etc. | Named `fields` map; multiline values allowed |
| ParseResult.errors | `List<ParseIssue>` |
| File and parse metadata | `ImportSession` name/source/totalLines/ignoredBlankLines |

An event must reference at least one record. Collections are defensively copied.
Line accounting must reconcile: total lines = valid records + malformed lines +
ignored blank lines. If the group's parser ignores more kinds of lines, extend the
metadata contract and label them rather than reporting incorrect counts.

`EventFilter.category == null` and `outcome == null` mean All. Selecting UNKNOWN is
a real outcome constraint. `SessionStatistics` maps must include all enum members,
including categories/outcomes with count zero. Category and outcome totals each
equal total events. Search should return existing event references, preserving
original order; TableView performs user-selected sorting.

All timestamps are Instant internally and UTC in this prototype. Imported raw
records are read-only. Closing/clearing/replacing the workspace closes stale event
detail windows. No export, database, networking, or live monitoring is implied.

## User-facing work to retain after integration

- Empty, loading, partial-success, failure, no-match and no-diagnostics states.
- Original-record access, full event identity, explicit Unknown outcomes.
- Disabling overlapping Open/Demo/Clear actions during import.
- Safe replacement only after a successful background operation.
- Dataset counters independent of current table filters.
- Keyboard access, visible focus, native file chooser and resizable inspector.
