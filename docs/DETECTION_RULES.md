# YAML detection rules

Auditd Parser can evaluate user-declared YAML rules against a complete imported
dataset. This is offline rule-based analysis. It does not learn a baseline, capture
live activity, calculate attack probabilities or execute commands from a log.
Severity is a judgment supplied by the rule author. Review the linked evidence.

## First walkthrough

1. Launch with the existing VS Code **Run Auditd Parser** configuration, `run.cmd`,
   or `mvnw.cmd javafx:run`. Java 21 remains the application target.
2. Click **Open log** and select `samples/detection-demo.log` from the project.
   Expected: **10 valid records, 8 events, 6 authentication, 2 execution, 0 parsing issues**.
3. Open **Alerts**. The shipped `rules/default-rules.yaml` loads automatically.
   On an unmodified library expect **1 file, 2 enabled / 2 rules**, a library hash,
   and **analysis not run**. Hover over the library label for its full path and filenames.
4. Click **Run analysis**. Expected: **2 findings**, 2/2 rules completed, 0 exclusions.
5. Select **Repeated authentication failures**. It is High severity and references
   five events, #1001–#1005, from web-01/account alice at 08:00:00–08:00:40 UTC
   on 20 October 2026. The sixth failure at 08:00:50 remains in Events, but the
   cooldown suppresses another finding.
6. Select evidence and click **Open evidence** to inspect the existing full-details
   dialog and raw USER_AUTH record. **Show in Events** resets conflicting filters
   and selects that exact event, respecting any current table sort order.
7. Select **Execution from temporary directory**. It is Medium severity, refers to
   event #1007 and shows `/tmp/helper`. Event #1008 (`/usr/bin/id`) does not match.
8. Click **Edit rules**. A separate window opens. Select `default-rules.yaml`,
   change `threshold: 5` to `threshold: 7`, click **Save**, and close the window.
   Run again. Expected: **1 finding**, the temporary execution. Restore 5, Save
   and rerun to restore two findings. Java does not need rebuilding.
9. Try an invalid field/operator or `version: 99` in the editor and Save. Saving
   fails with an explanation, keeps the draft for correction, and preserves the
   existing disk file and active rules. Discard the invalid draft when closing.
10. Clear the workspace. Findings disappear, the rules remain loaded, and Run
    analysis stays disabled until another log has loaded.

The ordinary startup demo is a different synthetic fixture and produces no findings
with these two example rules. Use `detection-demo.log` for this demonstration.

## Persistent library and editor

Rules now persist as ordinary files in `rules/`, relative to the application's
working directory. Existing VS Code launch configurations set that directory to
the project root. The editor shows the resolved absolute folder. For another
writable location, set the JVM property `-Dauditlens.rulesDir=<absolute-folder>`
(for example in VS Code `vmArgs`). Files are not written into classpath resources
or the JAR. The shipped `rules/default-rules.yaml` contains the two demonstration
rules. Saved custom rules can be tracked and shared through Git.

There are three creation methods, all using the same schema and library validation:

1. **Folder drop:** copy a `.yaml` or `.yml` file into `rules/`, then click Refresh
   on Alerts or in the editor. Startup also discovers the folder. There is no
   background folder watcher and subdirectories are not scanned.
2. **Import:** click Edit rules → Import YAML, choose an external file, inspect
   the draft, choose an unused filename if needed, and click Save. Importing alone
   does not write anything into the library. The external source stays unchanged.
3. **Write:** click Edit rules → New. A valid YAML template appears. Set the
   filename, rule ID/name and conditions, then Save. To change an existing file,
   select it in the left list, edit its YAML and Save.

Every filename may contain several rules. IDs must be unique across the entire
library, including disabled rules. Do not import `samples/detection-rules.yaml`
unchanged alongside the shipped defaults: they contain the same IDs. Edit the
existing default file or give imported rules different IDs. New imports never
silently overwrite an existing file. Filenames are fixed for existing files;
renaming is deliberately outside this editor's first version.

Save validates the edited YAML, checks IDs against other valid files and uses a
temporary file followed by atomic replacement. If the filesystem does not support
atomic replacement, the save fails rather than falling back to a partial write.
Library revisions detect external changes before save/delete. On a conflict, the
draft remains available: copy it somewhere if needed, Refresh (with a discard
choice), and reconcile it with the external version. These are optimistic checks,
not a locking protocol for multiple simultaneous external editors.

Switching files, refreshing, importing, creating, or closing with unsaved changes
offers Save, Discard and Cancel. Delete asks for confirmation and removes the
selected file on disk, including all rules in it. Deleting the last file is valid:
the library becomes empty and analysis is disabled until a rule is created/imported.
Files stay saved across application restarts; findings and imported log data do not.

Refresh validates the combined library. An invalid file or duplicate ID disables
detection for the library, rather than silently activating a valid subset. Previous
completed findings may remain visible with an explicit warning that they refer to
previous rules. The editor still lists invalid files for repair or deletion. Several
invalid files can be repaired one at a time; analysis re-enables only when all errors
are gone. Unreadable/oversized files may need deleting or replacing first.

The library allows up to 100 files, 100 combined rule definitions and 8 MiB of
bounded input. Each file retains the existing 1 MiB limit. Simple filenames use
letters, digits, spaces, dots, hyphens or underscores and end in `.yaml`/`.yml`.
Traversal paths and symbolic-link files are rejected. Filename matching for new
files is case-insensitive for portability. Missing directories are created.

## Version 1 file format

See `rules/default-rules.yaml` or `samples/detection-rules.yaml` for a complete example.
Exactly one UTF-8 YAML document is accepted. Top-level keys are `version: 1` and
`rules`. Use 1–100 rules. Every rule requires `id`, `name`, `severity` and `match`.
`description` defaults to an evidence-review message. `enabled` defaults to true.
Optional `aggregate` changes an individual-event rule into a threshold rule.

Rule IDs are unique, 1–80 ASCII letters/digits/hyphens/underscores, starting with a
letter or digit. Strings must be nonblank and at most 4096 characters. Severity
is low, medium or high. Disabled rules are still validated.

`match` contains exactly one of `all` (AND) or `any` (OR), holding 1–32 conditions.
Nested boolean groups are not supported. A condition requires `field`, `operator`
and `value`. Unknown keys and misspellings fail validation instead of being ignored.

| Field | Source / meaning |
| --- | --- |
| category | execution, authentication, file_system, system, other |
| outcome | success, failure, unknown; unknown is a real outcome |
| host | Recorded source node; an absent node is missing data |
| account | Recorded authentication account, not the GUI's combined identity label |
| uid | Recorded UID, represented as a string |
| executable | Event executable |
| command | Existing best-effort reconstructed command |
| path | Individual PATH values, or typed FileSystemEvent paths |
| pid / ppid | Recorded process/parent process ID strings |

Text operators are `equals`, `contains`, `starts_with`, `in` and `exists`.
`equals`, `contains` and `starts_with` take a string. `in` takes 1–100 strings.
Quote numeric identifiers, for example `value: "1000"`. `exists` takes an actual
YAML boolean (`true`/`false`), not a quoted string. Category and outcome accept
`equals`, `in` and `exists`; their values and enum tokens are case-insensitive.
All other text comparisons are literal and case-sensitive. There are no regexes,
shell expressions, arbitrary properties or implicit filesystem lookups.

Missing/blank fields do not match ordinary comparisons. `exists: false` matches
missing fields. For multi-value paths, a comparison succeeds if any individual
path matches. Paths use recorded Linux text; relative paths, encodings and `..`
are not resolved. The parser's existing input/decoding limitations still apply.

Example individual condition:

```yaml
match:
  any:
    - field: path
      operator: equals
      value: "/etc/shadow"
    - field: executable
      operator: in
      value: ["/tmp/helper", "/var/tmp/helper"]
```

## Threshold semantics

```yaml
aggregate:
  group_by: [host, account]
  window_seconds: 60
  threshold: 5
  cooldown_seconds: 60
```

Grouping accepts distinct `host`, `account`, `uid` fields, 1–3 in total.
Include `host` when analyzing multiple hosts. If a matching event lacks any group
field, it is excluded from that rule's aggregation and counted in the report.
An exclusion count is per event/rule pair, not unique events across the ruleset.

Windows and cooldowns require integer seconds from 1 to 86400. Thresholds require
integers from 1 to 200000. Events are ordered by event key and original dataset
position. Windows include both endpoints: `[current time - window, current time]`.
Each event occurrence counts once, regardless of its number of raw records.
Distinct event types indicating the same real-world login are not deduplicated
into a single login attempt; narrow the rule/input appropriately.

The first qualifying window emits a finding. Another finding for that rule/group
requires at least the cooldown interval since the previous finding. The engine can
emit again after cooldown even if the count never fell below threshold. Times come
from the log, making reanalysis independent of the wall clock. Findings capture
their window when emitted; later events do not change an earlier finding.

## Results and lifecycle

Analysis uses the entire imported domain dataset, independently of Events filters.
Results sort chronologically by last observed time, then rule ID and evidence
position. A successfully activated library change clears the old report. Refreshing
an unchanged library keeps the completed report; changing unsaved editor text does
not affect active detection.
Importing a new dataset or clearing the workspace removes stale findings. Failed
imports keep the current dataset and completed report. Beginning an import cancels
pending rule work. Cancellation/failure keeps previous completed results with an
explicit status. Generation checks prevent stale workers publishing into a newer
session. The UI never publishes an unlabelled partial worker result.

Up to 5000 findings are retained per run. A further finding stops evaluation and
marks **PARTIAL RESULTS**, with the count of rules that fully completed. Files run
in filename order, with YAML rule order within each file, so earlier rules can
consume this limit. Exactly 5000 findings can
still be complete if no additional finding exists. Each finding retains at most
200 evidence references; its full matched-event count remains visible, and the UI
explicitly labels truncated evidence. Reports are in memory; rules persist on disk
and load again on startup. No results export is included.

YAML input is capped at 1 MiB and 12 collection nesting levels. Aliases, duplicate
keys, custom object construction and multi-document input are unsupported.

## OOP implementation and lecturer presentation

Suggested presentation flow (about 3–4 minutes):

1. State the problem: raw events need user-defined review conditions. Explain that
   YAML changes detection configuration without changing the parser or recompiling Java.
2. Show the two sample rules. Explain literal matching versus grouped time-window
   aggregation, and why severity is configurable rather than an attack probability.
3. Run the eight-event fixture and inspect both findings and original evidence.
4. Open the separate editor, change threshold 5 to 7, Save and rerun. One finding remains.
   Close/restart the application to show persistence, then restore the threshold.
5. Connect the visible behavior to the classes below, then mention validation/tests.

| OOP concept | Concrete implementation |
| --- | --- |
| Encapsulation | Rules' immutable nested records validate IDs, bounds and collection copies; Finding keeps immutable evidence |
| Abstraction | RuleLoader exposes loading; DetectionRule exposes evaluation through a common contract |
| Polymorphism | EventMatchRule and ThresholdRule implement DetectionRule; DetectionService evaluates both identically |
| Composition | RuleCompiler combines conditions into predicates; the service coordinates compiled rules and a chronological context |
| Constructor injection | AlertsController has a default FXML constructor and a constructor accepting RuleLoader, RuleCompiler and DetectionService |
| Repository abstraction | RuleLibrary defines refresh/save/delete; FileRuleLibrary implements local persistence with immutable snapshots |
| UI separation | RuleEditorController handles drafts and confirmations, independently of AlertsController's analysis/results |
| Separation of concerns | YamlRuleLoader handles external syntax/schema; compiler builds executable rules; engine evaluates; controller manages JavaFX |

Source entry points under `src/main/java/com/auditlens/`: `detection/Rules.java`,
`YamlRuleLoader.java`, `RuleCompiler.java`, `DetectionRule.java`, `EventMatchRule.java`,
`ThresholdRule.java`, `DetectionService.java` (all under `detection/`), and
`controller/AlertsController.java`. `view/alerts.fxml` is included by the existing
main view. `detection/RuleLibrary.java` and `FileRuleLibrary.java` implement persistence;
`controller/RuleEditorController.java` and `view/rule-editor.fxml` provide the separate
editor. The existing event hierarchy remains the inheritance example.

Suggested explanation in your own words:

> We extended the existing parser with configurable detection. The YAML file
> describes conditions, while Java objects implement the behavior. The compiler
> creates either an individual-event rule or a time-window rule. Both implement
> DetectionRule, so the service evaluates them through one interface. Findings
> reference immutable original events, and the JavaFX controller handles the
> background task and evidence navigation separately.

## Build and verification

The only added runtime dependency is Maven-managed `org.snakeyaml:snakeyaml-engine:3.2`.
There is no separate program to install and no Java/JavaFX version change.
First dependency resolution needs Maven repository access; cached builds work offline.

```powershell
.\mvnw.cmd -B -o -Pui-tests verify
```

DetectionTest covers strict configuration, each supported operator, missing fields,
multiple paths, grouping, inclusive windows, cooldowns, repeated occurrences,
cancellation, immutable evidence and explicit limits. It also generates a temporary
100000-line synthetic input (50000 events) and verifies exactly 5000 complete
findings. RuleLibraryTest covers creation, edits, deletion of the last file,
fresh-instance persistence, folder discovery, duplicate IDs, invalid files, combined
limits and external-edit conflicts. UiSmokeTest covers YAML loading, results independent of event filters,
evidence details, sorted navigation, invalid-load recovery, cancellation, rule edits,
clear/reload, no-findings state and normal/compact screenshots. It also opens the
actual editor FXML/window, creates/imports/saves/deletes files in an isolated temporary
library, verifies unsaved-change choices and loads saved rules in a fresh controller.
Native OS file-chooser
interaction and DPI should still be checked manually on your presentation computer.

Verification on 7 December 2026: the above command passed **191 tests, zero failures,
zero errors and zero skips**, including the headless JavaFX workflow. The synthetic
100000-line test reconstructed 50000 events and produced 5000 complete findings.
The packaged application JAR includes the new classes and FXML; as before, it is
not a self-contained installer. Build evidence is in `target/presentation-verification.txt`;
screenshots are in `target/screenshots/alerts.png`, `alerts-compact.png` and `rule-editor.png`.
