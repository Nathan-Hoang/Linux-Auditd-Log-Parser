# Domain search and statistics

Member 5 supplies EventFilter, AuditStatistics, SearchService, StatisticsService,
reference fixtures and SessionQueries. The production gateway now uses these
services; row-based matching is no longer selected at startup.

## Contracts

- Keywords are stripped and matched case-insensitively with Locale.ROOT against
  identity, executable, command, paths, summaries, details, node, serial and raw
  records. Keyword, category and outcome combine with AND.
- An absent category/outcome means All; UNKNOWN is a real outcome filter.
- Search preserves event order/references. SessionQueries preserves display-row
  occurrences, including repeated references.
- Statistics includes every enum member, with zeros as needed. Category and outcome
  totals each equal total events. GUI statistics use the complete session;
  shown/total is separate. Record/error totals come from parse metadata.
- Null sessions are empty workspaces at the adapter boundary. Domain services
  require non-null inputs. Clear/replacement belongs to controller/repository.

## Reference fixtures

| Fixture | Lines / valid / malformed / blank | Events | Execution/auth/file/system/other | Success/failure/unknown |
| --- | --- | ---: | --- | --- |
| reference-small.log | 10 / 10 / 0 / 0 | 3 | 1 / 1 / 1 / 0 / 0 | 2 / 1 / 0 |
| reference-mixed.log | 17 / 13 / 2 / 2 | 9 | 1 / 3 / 1 / 1 / 3 | 3 / 2 / 4 |
| demo-audit.log | 85 / 81 / 3 / 1 | 32 | 12 / 8 / 6 / 3 / 3 | 23 / 5 / 4 |
| demo-audit-large.log | 21760 / 20736 / 768 / 256 | 8192 | 3072 / 2048 / 1536 / 768 / 768 | 5888 / 1280 / 1024 |

The small fixture has three interleaved groups: execution with SYSCALL/CWD/PATH/EOE,
an authentication pair, and a filesystem group. The mixed fixture has nine composite
keys including equal timestamp/serial on different hosts, an authentication result
conflict, unknown types, two malformed and two blank lines. Expected counts are
constants in ReferenceDataset, not computed by the classifier under test. The large
fixture repeats the demo 256 times with shifted identities. Empty/diagnostic-only
fixtures have zero event totals.

## Validation

SearchStatisticsIntegrationTest reads each fixture through the production gateway.
ParserPipelineIntegrationTest covers scoped/repeated results and presentation.
SessionQueriesTest includes repeated-instance projection. The GUI smoke test checks
search/filter/reset, dataset counters, the small fixture and a responsive large import.

Run `mvn clean verify -Pui-tests` on Java 21. PerformanceRecordTest writes
`target/member5-performance.txt`; measurements are observational, not guarantees.
See MERGE_LOG.md for the completed local integration run.
