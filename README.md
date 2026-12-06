# Auditd Parser — integrated Java 21 application

JavaFX UI with Member 2's raw-log parser, Member 3's event reconstruction,
classification and in-memory storage, and Member 5's domain search/statistics.
The application starts with synthetic audit data. Open and demo use the same
production parser and assembler; successful imports populate `EventRepository`.

See [the current integration contract](docs/INTEGRATION.md),
[parser documentation](docs/PARSER.md), and [local merge/test log](docs/MERGE_LOG.md).

For a step-by-step check with expected results, follow [the self-test flow](docs/SELF_TEST.md).

The interface uses your five colors, square geometry, thin dividers, an event stream,
an adjacent inspector, and dedicated Statistics and Diagnostics screens. It is a
native JavaFX desktop application with FXML and CSS.

![Event workspace](docs/screenshots/events.png)

## YAML rule-based alerts

The project-root `rules/` folder is a persistent rule library, loaded automatically
at startup. Open **Alerts → Edit rules** for a separate YAML editor window with
New, Import YAML, Save, Delete and Refresh. You can also drop YAML files into the
folder and click Refresh. Imports become editable drafts; Save persists them.
Rules support individual-event conditions and repeated activity within sliding
time windows. Each finding links to original event evidence.
For a reproducible two-finding demonstration, import `samples/detection-demo.log`.
See [the rule-writing guide and lecturer walkthrough](docs/DETECTION_RULES.md).
The [501-event presentation demo](docs/PRESENTATION_DEMO.md) includes a larger
synthetic log and an extra Low-severity rule for demonstrating all three labels.
The feature uses Maven-managed SnakeYAML Engine 3.2 and keeps the Java 21 target.

## Run on your Windows computer

1. Extract the project so `pom.xml` is directly inside:
   `D:\Computer_Science_Stuff\Linux_auditd_GUI`.
2. Open PowerShell in that directory and check the installed toolchain:

   ```powershell
   Set-Location 'D:\Computer_Science_Stuff\Linux_auditd_GUI'
   java -version
   mvn -version
   ```

   Maven must report Java **21**. It uses `JAVA_HOME` when that variable is
   set; `java -version` alone does not establish which JDK Maven uses.
3. Build/test and launch:

   ```powershell
   mvn clean test
   mvn javafx:run
   ```

You can also double-click `run.cmd`. The first run needs internet to download Maven
dependencies. After dependencies are cached, `mvn -o javafx:run` runs offline.

The project targets **Java 21** with pinned **JavaFX 21.0.6** and
**ControlsFX 11.2.2** dependencies supplied by Maven. A separate JavaFX SDK or
JDK Full distribution is not required. ControlsFX is a library, not a standalone
program to install or put on PATH. The included `mvnw.cmd`/`mvnw` scripts can
download Maven 3.9.9 when Maven is not installed.

To see dependency versions:

```powershell
mvn dependency:tree '-Dincludes=org.openjfx:*,org.controlsfx:*'
```

To start at the empty state instead of automatically loading demo data:

```powershell
mvn javafx:run '-Dauditlens.args=--empty'
```

`run-empty.cmd` performs the same action. `mvn package` produces a normal Maven
JAR, **not** a self-contained Windows application. Use the Maven launcher; the JAR
does not bundle the JDK, JavaFX or native libraries.

Git history preserves the members' original commits and local integration merges.
See `docs/MERGE_LOG.md` for the recovery tag, conflict resolutions and validation.

## Run with VS Code

1. Open this project folder (the folder containing `pom.xml`) in VS Code.
2. Install the recommended **Extension Pack for Java** and let Maven project
   import finish. Use **Java: Configure Java Runtime** to select JDK 21 for this
   project if VS Code selects another JDK. The Java language server may require
   a newer tooling JDK; that is separate from the application's JDK 21 runtime.
3. In **Run and Debug**, select **Run Auditd Parser** and click the green Run
   button. **F5** runs with debugging; **Ctrl+F5** runs without debugging.
   Alternatively, open `src/main/java/com/auditlens/app/Launcher.java` and click
   **Run** above its `main` method.

The second launch configuration starts with an empty workspace. VS Code builds
the project and resolves runtime dependencies from Maven; no manually installed
JavaFX SDK path or terminal launch command is needed. First-time dependency
resolution needs internet access. Use the Java extension's **Run Java**, rather
than a generic single-file Code Runner action.

The launch configuration uses the existing non-Application `Launcher` and the
Maven runtime classpath. Future backend code and Maven dependencies will be picked
up through this same project. Internal `com.auditlens` package names, Maven
coordinates and `auditlens.*` properties remain stable for team integration.

See [VS Code's Java run/debug documentation](https://code.visualstudio.com/docs/java/java-debugging).

## What works

| Plan use case | Implemented behavior |
| --- | --- |
| UC-01 Import | Native file chooser; background loading; loading state; complete replacement on success; old dataset retained on failure |
| UC-02 Browse | Virtualized, sortable event table; UTC timestamps; identity/process/outcome columns; deterministic initial event order |
| UC-03 Details | Adjacent inspector; double-click, Enter or context-menu action opens full details; original records and source line numbers; copy raw records |
| UC-04 Search | Debounced, case-insensitive keyword search across user, command, path, summary, key, details and raw evidence |
| UC-05 Filter | Category AND outcome AND keyword; Unknown is distinct from All; Reset restores the complete event list |
| UC-06 Statistics | Dataset-wide categories, outcomes and line accounting; filtered `shown / total` count remains separate |
| UC-07 Diagnostics | Malformed line table and selectable original text; unfamiliar valid record types are retained as Other |
| UC-08 Clear | Clears data, inspector, full details, selection, diagnostics, filters and counters |

Open, demo and clear actions are disabled during loading. The application never
executes commands found in a log. Original records are read-only in the UI; a
category or outcome is not a security verdict.

### Keyboard shortcuts

| Action | Windows / Linux | macOS |
| --- | --- | --- |
| Open log | Ctrl+O | Command+O |
| Focus search | Ctrl+F | Command+F |
| Load demo | Ctrl+D | Command+D |
| Clear workspace | Ctrl+Shift+L | Command+Shift+L |
| Open selected event | Enter | Enter |
| Close details dialog | Escape | Escape |

The minimum window is 1100 × 720; the initial window is 1440 × 900. Drag the divider
between the table and inspector to give either more room. Table columns can be
resized and sorted. Font fallback differs by operating system.

## Input format and parser boundary

`integration/IntegratedAnalysisGateway` connects `AuditdLogParser`, `EventAssembler`,
`EventClassifier`, and `SessionQueries` (domain search/statistics). The old
`demo/PreviewAnalysisGateway` is retained for comparison tests and is not selected
at startup. Domain services have no JavaFX dependency.

It reads UTF-8 **raw Auditd text**, optionally prefixed by `node=...`, for example:

```text
node=log-src-linux type=SYSCALL msg=audit(1792483200.125:420): success=yes uid=1000 exe="/usr/bin/bash"
node=log-src-linux type=EXECVE msg=audit(1792483200.125:420): argc=3 a0="bash" a1="-c" a2="id"
```

Support includes composite `(node, timestamp, serial)` grouping, quoted/escaped
fields, a common single-quoted authentication `msg` envelope, multiple PATH records,
five coarse categories and explicit success/failure/unknown results. Raw text is
always retained for accepted records. Classification precedence follows the plan:
execution → authentication → system → filesystem → other.

GUI limits: 64 MiB or 200,000 lines per import. The standalone parser CLI does not
impose these GUI limits. The importer does not support
arbitrary syslog/journal prefixes, the complete Auditd escaping/grammar, hex decoding,
chunked EXECVE reconstruction, syscall architecture/name resolution, UID-to-account
resolution, every result-field convention, or completeness detection. Some values
can only be inspected in raw records. Basic flattened fields can lose repeated keys;
repeated result fields are omitted rather than trusted. Outcome fields are accepted
only from supported record-specific scopes; only authentication can supply a nested
result. General nested convenience fields are retained. Raw records remain authoritative.
The display command is best effort and may not
reproduce original shell quoting. Some filesystem events can be incomplete executions.
If a merged input has no trustworthy node identity, identical timestamp/serial values
from different hosts can still be ambiguous.

The importer does not fetch data, connect to your lab, or modify input files.

### Bundled fixtures

`samples/demo-audit.log` and the classpath demo log are identical, synthetic data:

| Measurement | Expected |
| --- | ---: |
| Physical lines | 85 |
| Valid records | 81 |
| Events | 32 |
| Executions | 12 |
| Authentication-related | 8 |
| File system | 6 |
| System | 3 |
| Other | 3 |
| Success | 23 |
| Failure | 5 |
| Unknown | 4 |
| Malformed lines | 3 |
| Ignored blank lines | 1 |

`grouping.log` exercises interleaved groups and reused serials across nodes/times.
`empty.log` and `malformed.log` exercise empty and diagnostic-only imports.

### Large synthetic import fixture

Open `samples/demo-audit-large.log` with the application's **Open log** action
to exercise a larger dataset. It is over **2 MiB** (2,097,152 bytes), generated
from 256 copies of the small synthetic fixture with shifted timestamps and serials
so separate batches do not collapse into the same events. It includes the same
intentional malformed lines and blank lines as the original fixture.

| Measurement | Expected |
| --- | ---: |
| Physical lines | 21,760 |
| Valid records | 20,736 |
| Events | 8,192 |
| Executions / Authentication / File system / System / Other | 3,072 / 2,048 / 1,536 / 768 / 768 |
| Success / Failure / Unknown | 5,888 / 1,280 / 1,024 |
| Malformed / Blank lines | 768 / 256 |

Regenerate it with `powershell -NoProfile -File scripts/New-LargeDemo.ps1`.
This is a reproducible GUI/import test input for backend handoff, not a full
Auditd grammar conformance corpus. The small startup demo remains unchanged.

## Project layout

```text
src/main/java/com/auditlens/
  app/          Entry point and dependency wiring
  api/          Immutable presentation DTOs and AnalysisGateway contract
  model/        Immutable records, event identity, enums and five event subclasses
  parser/       LogParser, AuditdLogParser, ParseResult and standalone CLI
  util/         Field and precise timestamp parsing
  service/      Assembly, classification, search and statistics (JavaFX-free)
  integration/  IntegratedAnalysisGateway and SessionQueries
  repository/   EventRepository and snapshot-based InMemoryEventRepository
  controller/   MainController and EventDetailController
  demo/         Legacy preview adapter retained for comparison tests
  view/         Shared presentation components
src/main/resources/com/auditlens/
  view/         main.fxml, event-details.fxml
  theme/        auditlens.css
  demo/         Synthetic demo audit log
src/test/java/  Service, repository, integration, preview and opt-in JavaFX tests
samples/       Small logs for manual testing
docs/          Integration, design, acceptance and verification notes
```

There is intentionally no `module-info.java`: keeping this standalone prototype
non-modular avoids FXML reflection configuration while the team's packages are
still evolving. Maven supplies the runtime dependencies. If the group adopts JPMS,
open controller packages to `javafx.fxml` and update the launcher configuration.

## Integrate with your teammates

See [docs/INTEGRATION.md](docs/INTEGRATION.md). `AuditLensApp` selects the integrated
gateway. Parsing returns domain records, assembly creates events, and ImportSession
derives presentation rows once through `EventRowMapper`. Search/statistics use
the session's domain events through Member 5's services.
The controller owns the active repository and commits completed imports on the UI
thread. Existing `api` keys/enums remain presentation values mapped from `model`.

## Test

```powershell
mvn test
mvn clean verify -Pui-tests
```

The second command opts into a real JavaFX toolkit test with a headless Monocle
screen. It loads both FXML files and verifies import, search/filter combinations,
navigation, details, clear/reload and retaining the previous data on file failure.
It creates reference PNGs in `target/screenshots`. This is supplementary to a
manual Windows check of native file selection, DPI scaling, focus and clipboard.
See [docs/ACCEPTANCE.md](docs/ACCEPTANCE.md).
The completed build/test record is in [docs/VERIFICATION.md](docs/VERIFICATION.md).

## Troubleshooting

- **Java version check / `release version 21 not supported`:** Correct
  `JAVA_HOME` to your JDK 21 root (not its `bin` directory), reopen your
  terminal and check `mvn -version`.
- **Class-file version / `javafx.base` cannot be read:** remove manual JavaFX SDK
  VM options from this project's run configuration. Launch using Maven and the
  dependencies in this `pom.xml`. No SDK `--module-path` is needed.
- **ControlsFX not found:** reimport the Maven project or run `mvn -U test`.
  You do not need a global ControlsFX installation.
- **JavaFX runtime components are missing:** use `mvn javafx:run` or `run.cmd`,
  rather than double-clicking the plain JAR or running the Application subclass
  without its runtime libraries.
- **Dependency downloads fail:** first-run Maven access is needed. Configure your
  normal Maven proxy if your network requires one. No proxy, credentials or
  machine-specific settings are included in the project.
- **Input appears only in Diagnostics:** use the raw Auditd format described in
  `docs/PARSER.md`; syslog/journal wrappers and interpreted output are unsupported.

Sources: [JavaFX with Maven](https://openjfx.io/openjfx-docs/) and
[ControlsFX 11.2.2 API](https://controlsfx.github.io/javadoc/11.2.2/index.html).
