# Team integration contract

Member 2's production parser is now available as `com.auditlens.parser.LogParser`
implemented by `AuditdLogParser`. It returns `ParseResult` using the Java-only
`com.auditlens.model.AuditRecord`, `EventKey` and `ParseError` contracts.
See [PARSER.md](PARSER.md) for API examples, encoding, diagnostics and supported
grammar. These minimal domain contracts can be shared with Member 1; they are
distinct from the existing `api` presentation DTOs. The existing UI preview
adapter remains available until Member 3's assembler is connected.

This project implements the UI/UX assignment. `com.auditlens.api` contains
presentation DTOs. Keep the team's actual model, repository and services in their
agreed packages; adapt them at the gateway rather than duplicating their inheritance
hierarchy in the UI.

## Wiring

1. Implement `com.auditlens.api.AnalysisGateway` in a new team integration package.
2. Supply the group's `LogParser`, `EventAssembler`, repository interface,
   `SearchService` and `StatisticsService` through its constructor.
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

The controller commits a completed session in one UI-thread callback. An exception
leaves the old session intact. If the group's repository is used, do not clear it
from a worker before parsing succeeds. Agree one owner of active session state
instead of maintaining two unrelated repositories.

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
