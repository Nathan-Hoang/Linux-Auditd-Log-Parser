# Local integration log - 15 November 2026

## Starting point and recovery

- Working directory: `D:\Computer_Science_Stuff\Linux_auditd_GUI`.
- Started on clean `main`, commit `36b03ce` (also `origin/main`).
- Recovery tag: `auditd-before-merge-2026-11-15`, pointing to the starting commit.
- User authorized merging directly into local main; nothing is to be pushed.
- Team target: Java 21, JavaFX 21.0.6, ControlsFX 11.2.2.

## Inputs and order

1. `origin/feature/search-statistics` at `3656af3`; its history already includes
   `origin/member_3_feature` at `5ffb1d1`. Merge this history once to bring in
   Members 3 and 5 without duplicating commits.
2. `origin/method-2` at `0024d75`, Member 2's parser and Maven wrapper.
3. Resolve shared contracts/build settings, connect the real import/search/statistics
   pipeline, add regressions, and verify the combined Java 21 application.

The integration is complete locally. No source branch was rewritten or pushed.

## Actions completed

- Created the recovery tag at `36b03ce` and merged Members 3/5 with merge commit
  `2c43511` (`Merge Members 3 and 5 for local integration`).
- Started Member 2's merge with `--no-commit`. Conflicts were in README,
  INTEGRATION, AuditRecord and EventKey. Retained the model definitions with
  defensive copies, validation, record accessors and conventional getters; those
  satisfy both parser and event-processing callers. Documentation now describes
  the combined application rather than either standalone branch.
- Restored Java 21 and retained Member 2's Java/Maven checks and Monocle settings.
- Added record-aware outcome extraction while preserving the generic field helper.
  Repeated/unsupported result fields cannot become success evidence; raw evidence
  remains unchanged. Added real-parser pipeline regressions for these cases.
- Fixed SessionQueries to project repeated event occurrences by position rather
  than overwriting earlier positions in an identity map.
- Added IntegratedAnalysisGateway and selected it at startup. Open and bundled
  demo now use the real parser/assembler and domain search/statistics. The bundled
  demo is copied to a short-lived file for LogParser's Path contract and removed
  on success or failure; the packaged demo resource is never modified.
- Changed the gateway search contract to accept ImportSession so queries use its
  domain events without caching mutable import state. Migrated controller and tests.
- Migrated reference integration/performance tests and the headless UI workflow to
  the production gateway, including the 10-record/3-event milestone fixture.

## Validation and completed state

- First combined build found an incorrect accessor in a newly added integration
  test (`RecordRow.recordType()` instead of `type()`). Corrected the test; no
  production compilation failure remained. The next full run passed 140 tests.
- Final command: `.\mvnw.cmd -B -ntp clean verify -Pui-tests`.
  **BUILD SUCCESS: 140 tests, 0 failures, 0 errors, 0 skipped**, with a packaged JAR.
  All 44 production and 21 test sources compiled for Java 21 without overrides.
- Environment: Windows 11 amd64, BellSoft Liberica 21.0.9, Maven Wrapper 3.9.9,
  JavaFX 21.0.6, ControlsFX 11.2.2. No machine-wide Java settings were changed.
- Verified the actual Launcher -> AuditLensApp entry point on Java 21 with both
  default demo (32 events) and `--empty` (zero events) using a headless screen.
  Confirmed Java 21 bytecode major version 65 for the integrated gateway.
- Parser CLI with demo-audit-clean.log: 82 lines, 81 valid records, 0 malformed,
  1 blank. Real pipeline reference tests cover all fixtures and exact event counts.
- GUI workflow covers search/filter/reset, statistics/diagnostics/details, clear,
  replacement, import failure/cancellation, overlapping-action protection, the
  10-record/3-event reference fixture and the large fixture.
- Large real GUI import: 21,760 lines, 20,736 valid records, 8,192 events,
  768 diagnostics and 256 blank lines; observed 0.760 seconds in the final run.
  Standalone import/assembly observed 335.4 ms; sample keyword queries about
  26-28 ms; dataset statistics 5.14 ms. These are samples, not guarantees.
  Whole-test-JVM heap snapshots are not component peak memory measurements.
- Inspected fresh normal/compact screenshots and refreshed docs/screenshots.
- Preserved README run instructions, VS Code launch configurations, theme,
  application name and the Local Workspace-only description from the existing UI.
- Completed the Member 2 merge with production wiring, fixes, regressions and this
  log in the merge commit titled `Merge Member 2 parser and integrate Java 21 application`.
  Original Member 2/3/5 commits remain in history. Local main includes all three tips.

## Evidence and remaining manual checks

- `target/surefire-reports/`: full JUnit XML/text results.
- `target/member5-performance.txt`: current real-pipeline performance samples.
- `target/screenshots/`: generated GUI renders, also copied into docs/screenshots.
- Durable raw logs and copied reports for this session:
  `C:\Users\NATO\Documents\ChatGPT\Linux Auditd Parser\merge-2026-11-15`.
  This includes the first test compile error, passing runs and launcher checks.
- Native file chooser, clipboard, DPI and VS Code button clicking were not manually
  exercised. Headless workflows and the actual launcher passed. Shared Astah/report
  submission artifacts remain separate team work; this merge does not claim to
  complete them.
- No push was run. The recovery tag preserves the original main at `36b03ce`.
