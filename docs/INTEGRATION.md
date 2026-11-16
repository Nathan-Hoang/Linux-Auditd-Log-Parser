# Team integration contract

The running application integrates Member 2's parser, Member 3's event processing
and repository, Member 5's search/statistics, and the existing JavaFX UI.
`com.auditlens.model` is their shared Java-only domain contract.
`com.auditlens.api` contains presentation values and the completed-import envelope.
Current runtime: Java 21, JavaFX 21.0.6 and ControlsFX 11.2.2.
See [MERGE_LOG.md](MERGE_LOG.md) for integration decisions and validation.

The shared domain contracts use `com.auditlens.model`, parsing uses
`com.auditlens.parser`, application services use `com.auditlens.service`, and
storage interfaces/implementations use `com.auditlens.repository`. The model is
plain Java and must remain independent of JavaFX. Map `EventType` to the UI's
`EventCategory` at the gateway.

## Wiring

Member 1's explicit-key event constructors and immutable typed fields are now
integrated alongside the established constructor API used by the classifier.
Typed constructor inputs produce the same immutable details used by search and
EventRowMapper; details do not maintain a separate mutable model. Empty optional
strings use the existing blank/Unknown presentation convention, and UID displays
use `uid:`. EventKey now implements Comparable with timestamp/serial/node order.
AuditRecord/ParseError/ParseResult retain record accessors and conventional getters;
EventFilter retains Optional accessors, and statistics calculation stays in the
service (AuditStatistics.empty() supplies zero counts). MockEventFactory supplies
domain objects for tests; it is not a raw-log generator or the production demo reader.

The original member commits remain in main history; no alternative model hierarchy
or active repository was introduced. See DomainModelIntegrationTest for the
Member 1 -> domain queries -> presentation regression checks.

1. `AuditLensApp` configures `IntegratedAnalysisGateway`.
2. The gateway holds `LogParser`, `EventAssembler` and `SessionQueries`. Its default
   constructor supplies AuditdLogParser, EventClassifier, SearchService and
   StatisticsService. An injectable constructor supports testing.
3. Open parses the chosen file and assembles a completed ImportSession. Demo copies
   the bundled resource to a temporary file and calls the same parser; the temporary
   file is removed on success or failure. The Path parser contract is unchanged.
4. Search delegates through SessionQueries to domain SearchService. Statistics
   delegates to domain StatisticsService and combines event counts with metadata.
5. The controller owns active storage. Workers never hold the repository.
   PreviewAnalysisGateway remains only for legacy comparison tests.

## Operations and threading

| Gateway operation | Invoked on | Contract |
| --- | --- | --- |
| `load(path, progress)` | Import worker | Read/parse/assemble into a new immutable ImportSession. Throw file-level errors. Return line diagnostics for recoverable errors. Do not mutate active data or call JavaFX. |
| `demo(progress)` | Import worker | Return the deterministic demonstration session. Keep useful for UI development after integration. |
| `search(session, filter)` | JavaFX thread | Query domain events; return matching session row occurrences without mutation. Null session means empty. Combine conditions using AND. |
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

## Outcome extraction contract

The generic `AuditFieldParser.parse(body)` remains a first-value convenience view.
Production parsing uses `parseRecord(recordType, body)`, which tracks duplicate
keys and scopes before passing results to the classifier. Only top-level SYSCALL
success and system res are supported; authentication res may also come from one
unambiguous msg envelope. Repeated results or overlapping authentication result
scopes are omitted, leaving UNKNOWN. Unsupported nested results cannot establish
success. Full original text remains available.

GUI imports retain the 64 MiB/200,000-line limits. The line-count limit is checked
on the completed parse result before assembly; standalone parser/CLI behavior is
unchanged. The parser holds records in memory, rather than streaming unbounded
files into a repository.

## Search contract change

`AnalysisGateway.search` now accepts ImportSession instead of List<EventRow>.
Domain services access actual events without a worker-mutated cached dataset.
The controller, preview adapter and test doubles have been migrated. Projection
preserves each occurrence even when a domain object occurs multiple times.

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
