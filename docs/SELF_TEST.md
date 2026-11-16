# Run the application yourself - complete test flow

Use this after the Member 1 integration. Allow about 15-20 minutes for manual
checks. Run the automated checks first, then work through the desktop flow.
Record any failure with the step, input file, expected/actual result and screenshot.

## 1. Check Java and run the full automated suite

Open PowerShell in the project folder:

```powershell
Set-Location 'D:\Computer_Science_Stuff\Linux_auditd_GUI'
java -version
.\mvnw.cmd -version
.\mvnw.cmd clean verify -Pui-tests
```

Maven must use **Java 21**. The existing BellSoft Java 21 installation is suitable;
no JavaFX SDK path or Java 25 override is needed. JavaFX remains 21.0.6 and
ControlsFX 11.2.2. The wrapper supplies Maven 3.9.9. First use may need internet.

Expected: **BUILD SUCCESS, 154 tests, 0 failures, 0 errors, 0 skipped**, and
`target/auditlens-ui-1.0.0.jar`. These are automated model/parser/service and
headless GUI tests. Detailed results are in `target/surefire-reports/`; measured
samples are in `target/member5-performance.txt`.

## 2. Launch the real desktop application

In VS Code, open this project folder, wait for Java/Maven import, then select
**Run Auditd Parser** in Run and Debug and click Run. Use **Java: Configure Java
Runtime** to confirm that this project's runtime is JDK 21; the Java extension's
own tooling runtime may differ. Alternatively:

```powershell
.\mvnw.cmd javafx:run
```

Keep that terminal running while the window is open. For commands later in this
guide, use a second PowerShell terminal in the same folder.

Expected: window title **Auditd Parser**, Events view, bundled demo loaded.
The sidebar should identify the integrated parser/event processing/domain queries.

## 3. Verify the initial demo and complete-dataset statistics

Expected: **32 events, 81 valid records, 3 parsing issues**.
Open Statistics and compare:

| Category | Count |
| --- | ---: |
| Execution | 12 |
| Authentication | 8 |
| File system | 6 |
| System | 3 |
| Other | 3 |

| Outcome | Count |
| --- | ---: |
| Success | 23 |
| Failure | 5 |
| Unknown | 4 |

Line accounting: **85 = 81 valid + 3 malformed + 1 blank**. Category totals and
outcome totals must each equal 32. The three malformed demo lines are intentional.

## 4. Exercise search, filters, no-match and reset

1. Return to Events. Search `  SHADOW  ` (spaces and capitalization intentional).
2. Select category **Execution**, outcome **Failure**.
3. Expect exactly **one event, #429**, and a **1 of 32** label.
4. Open Statistics: totals must still describe all **32 events**, not just one.
5. Return to Events, click Reset, then select outcome **Unknown**: expect **4 of 32**.
6. Select All: expect all **32**. All and Unknown must be distinct.
7. Search `no-such-event`: expect zero matches, an empty-state message and no
   previous event's data left in the inspector. Reset must restore all 32.

## 5. Inspect details, raw records and native desktop behavior

1. Select an execution event, double-click or press Enter. Confirm full identity,
   category, outcome, command/available fields, UTC label and original records.
2. Select/copy raw text; use Copy raw records and paste into Notepad. Confirm
   clipboard content matches the displayed evidence. Escape should close details.
3. Search `session.previous`: expect event **#444**. Its details should preserve
   both `/tmp/session.tmp` and `/tmp/session.previous`.
4. Reset. Sort a table column, resize columns, drag the table/inspector divider,
   and select rows with the keyboard. Confirm the inspector follows selection.
5. Resize to the minimum window and use your usual Windows scaling. Check that
   controls remain usable and focused controls are visible.

## 6. Inspect diagnostics and cancel a file selection

1. With the demo loaded, open Diagnostics: expect **3 malformed lines** at source
   lines **14, 50 and 84**. Selecting one should show its original text and reason.
2. Open the file chooser with Ctrl+O, then cancel. Expect no dataset/counter change.

## 7. Replace the dataset with reference files

Use **Open log** to open each file below. Each successful import must replace the
previous dataset completely, reset search/filters, and remove stale detail views.
Paths are relative to this project folder.

| File | Valid records | Events | Diagnostics | Other expected result |
| --- | ---: | ---: | ---: | --- |
| `src/test/resources/reference/reference-small.log` | 10 | 3 | 0 | 1 execution, 1 authentication, 1 filesystem; 2 success, 1 failure |
| `samples/grouping.log` | 5 | 3 | 0 | Interleaved groups/hosts/times remain distinct |
| `samples/demo-audit-clean.log` | 81 | 32 | 0 | Same event/outcome totals as demo, without malformed lines |
| `samples/empty.log` | 0 | 0 | 0 | Clear empty-dataset feedback; no stale data |
| `samples/malformed.log` | 0 | 0 | 2 | Diagnostic-only result, not a file-open failure |

Check the chosen file name after every import. If a desktop result differs, keep
the input file unchanged and record the discrepancy.

## 8. Check the outcome regressions

Open `samples/outcome-regression.log`.

Expected: **10 valid records, 10 events, no parsing diagnostics**.
Statistics must show **2 Success, 1 Failure and 7 Unknown**.

- Events **#9001-#9007** must all be Unknown. Conflicting repeated fields and
  result text in unsupported nested scopes must not establish Success.
- **#9008** must be Failure (supported authentication message).
- **#9009** and **#9010** must be Success (explicit supported fields).
- In details, confirm original repeated/nested text is still visible.

This same fixture is checked by ParserPipelineIntegrationTest.

## 9. Verify import failure preserves the current dataset

Load the normal demo first (Ctrl+D). In a second PowerShell terminal, create a
deliberately invalid UTF-8 file under the ignored build-output folder:

```powershell
Set-Location 'D:\Computer_Science_Stuff\Linux_auditd_GUI'
[IO.File]::WriteAllBytes((Join-Path (Get-Location) 'target\manual-invalid-utf8.audit'), [byte[]]@(0xC3, 0x28))
```

Open that file through the app. Expect a visible import-error dialog and the
previous **32-event demo retained**. Dismiss the dialog and verify that Open,
Load demo and Clear are available again. Do not edit an existing sample to cause
this failure; the dedicated target file can be discarded by the next clean build.

## 10. Test a larger import and clear/reload

1. Open `samples/demo-audit-large.log` (over 2 MiB).
2. Expect **20,736 valid records, 8,192 events, 768 parsing issues**.
   Statistics: **5,888 success, 1,280 failure, 1,024 unknown**.
3. While loading, Open/Demo/Clear must be disabled; the window should remain
   responsive. Loading may finish too quickly to inspect the disabled controls.
   Automated held-worker tests separately verify this protection.
4. Filter/search, then open details. No data should belong to the earlier file.
5. Click Clear. Expect zero events/counters, cleared diagnostics/inspector,
   reset filters/search, no stale details dialog and an empty workspace.
6. Load demo again: all original counts from step 3 must return. Close and restart
   the app to confirm normal startup still works.

Optional empty startup: choose **Run Auditd Parser (empty workspace)** in VS Code
or run `.\mvnw.cmd javafx:run '-Dauditlens.args=--empty'` after closing the first
instance. Expect an empty workspace until you open a file or load demo.

## Completion record

| Item | Your result |
| --- | --- |
| Date, machine and Java version | |
| Automated build and 154 tests | |
| Startup, filters, details and statistics  | |
| Clipboard, file chooser and Windows scaling | |
| Reference files and outcome regressions | |
| Failed import preserves data | |
| Large import, clear and reload | |
| Observed issues / screenshots | |

The merge validation covers automated and headless workflows. Native clipboard,
file chooser, VS Code button clicking and DPI behavior require the desktop checks
above. Astah/report submission work is separate from this runtime test flow.
