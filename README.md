# Auditd Parser — JavaFX UI and event processing

JavaFX UI and Member 3's event reconstruction, classification and in-memory storage
for the five-person Linux Auditd Log Analyzer project. The application starts with
synthetic audit data. Its limited raw-log preview reader now feeds the real
`EventAssembler` and `EventClassifier`; successful imports populate `EventRepository`.

See [Section 1.5 implementation and acceptance mapping](docs/EVENT_PROCESSING.md)
and [the verification record](docs/EVENT_PROCESSING_VERIFICATION.md).

The interface uses your five colors, square geometry, thin dividers, an event stream,
an adjacent inspector, and dedicated Statistics and Diagnostics screens. It is a
native JavaFX desktop application with FXML and CSS.

![Event workspace](docs/screenshots/events.png)

## Run on your Windows computer

1. Extract the project so `pom.xml` is directly inside:
   `D:\Computer_Science_Stuff\Linux_auditd_GUI`.
2. Open PowerShell in that directory and check the installed toolchain:

   ```powershell
   Set-Location 'D:\Computer_Science_Stuff\Linux_auditd_GUI'
   java -version
   mvn -version
   ```

   Maven must report Java **25 or newer**. It uses `JAVA_HOME` when that variable is
   set; `java -version` alone does not establish which JDK Maven uses.
3. Build/test and launch:

   ```powershell
   mvn clean test
   mvn javafx:run
   ```

You can also double-click `run.cmd`. The first run needs internet to download Maven
dependencies. After dependencies are cached, `mvn -o javafx:run` runs offline.

The project targets Java 25, the current LTS, and retains its pinned
**JavaFX 21.0.6** and **ControlsFX 11.2.2** dependencies. This runtime upgrade
does not change the UI dependency baseline. ControlsFX is a library, not a
standalone program to install or put on PATH; Maven downloads it automatically.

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

The archive includes an initialized local Git repository and an initial commit.
Run `git log --oneline` after extraction to inspect it. No remote is configured.

## Run with VS Code

1. Open this project folder (the folder containing `pom.xml`) in VS Code.
2. Install the recommended **Extension Pack for Java** and let Maven project
   import finish. Use **Java: Configure Java Runtime** to select JDK 25 for this
   project if VS Code selects another JDK. The Java language server may require
   a newer tooling JDK; that is separate from the application's JDK 25 runtime.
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
preview category or outcome is not a security verdict.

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

## Preview data and parser boundary

`demo/PreviewAnalysisGateway` retains a replaceable preview reader and the existing
search/statistics adapter. It delegates grouping and classification to Member 3's
`service` classes. The final Member 2 parser and Member 5 services can replace those
remaining preview operations without rewriting the event-processing module or UI.

It reads UTF-8 **raw Auditd text**, optionally prefixed by `node=...`, for example:

```text
node=log-src-linux type=SYSCALL msg=audit(1792483200.125:420): success=yes uid=1000 exe="/usr/bin/bash"
node=log-src-linux type=EXECVE msg=audit(1792483200.125:420): argc=3 a0="bash" a1="-c" a2="id"
```

Preview support includes composite `(node, timestamp, serial)` grouping, basic quoted
fields, a common single-quoted authentication `msg` envelope, multiple PATH records,
five coarse categories and explicit success/failure/unknown results. Raw text is
always retained for accepted records. Classification precedence follows the plan:
execution → authentication → system → filesystem → other.

Limits: 64 MiB or 200,000 lines per preview import. This provider does not support
arbitrary syslog/journal prefixes, the complete Auditd escaping/grammar, hex decoding,
chunked EXECVE reconstruction, syscall architecture/name resolution, UID-to-account
resolution, every result-field convention, or completeness detection. Some values
can only be inspected in raw records. Basic flattened fields can lose repeated keys;
repeated result fields are omitted rather than trusted, and nested fields are read
only from the supported authentication `msg` envelope. Raw records remain authoritative.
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
  service/      EventAssembler and EventClassifier (no JavaFX dependencies)
  repository/   EventRepository and snapshot-based InMemoryEventRepository
  controller/   MainController and EventDetailController
  demo/         Preview reader/search/statistics adapter using the event services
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

See [docs/INTEGRATION.md](docs/INTEGRATION.md). Implement `AnalysisGateway`, map the
parser output into `model.AuditRecord`, assemble domain events, and return an
`ImportSession`. Its presentation rows are derived once through `EventRowMapper`.
Change the gateway injection in `AuditLensApp` when the remaining backend is ready.
The controller owns the active repository and commits completed imports on the UI
thread. Existing `api` keys/enums remain presentation values mapped from `model`.

## Test

```powershell
mvn test
mvn -Pui-tests test
```

The second command opts into a real JavaFX toolkit test with a headless Monocle
screen. It loads both FXML files and verifies import, search/filter combinations,
navigation, details, clear/reload and retaining the previous data on file failure.
It creates reference PNGs in `target/screenshots`. This is supplementary to a
manual Windows check of native file selection, DPI scaling, focus and clipboard.
See [docs/ACCEPTANCE.md](docs/ACCEPTANCE.md).
The completed build/test record is in [docs/VERIFICATION.md](docs/VERIFICATION.md).

## Troubleshooting

- **`release version 25 not supported`:** Maven is using an older JDK. Correct
  `JAVA_HOME` to your JDK 25 root (not its `bin` directory), reopen your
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
- **Input appears only in Diagnostics:** use the supported raw Auditd format or
  connect the group's full parser. The prototype is transparent about its limits.

Sources: [JavaFX with Maven](https://openjfx.io/openjfx-docs/) and
[ControlsFX 11.2.2 API](https://controlsfx.github.io/javadoc/11.2.2/index.html).
