# Manual UI acceptance — Windows handover

The automated tests run the actual JavaFX scene graph with a headless display.
Complete the native Windows checks below after extraction. They are not claimed
as already tested on your computer.

- [ ] `mvn -version` or `.\mvnw.cmd -version` reports JDK 21 and Maven 3.9.9.
- [ ] `mvn clean test` passes; `mvn javafx:run` opens the desktop window.
- [ ] Demo source is explicitly labeled; counts are 32 events, 81 valid records,
      12 executions, 8 authentication-related events and 3 parsing issues.
- [ ] Table sorting, column resizing, divider dragging and arrow-key selection work.
- [ ] Search `shadow` + category Execution + Failure produces one event (#429).
- [ ] Unknown produces four events; All restores all outcomes.
- [ ] A search with no matches clears stale inspector data; Reset restores rows.
- [ ] Double-click and Enter open full details; raw data can be selected/copied.
- [ ] Escape closes the details window; the native clipboard receives copied text.
- [ ] Statistics still reports the complete dataset after table filtering.
- [ ] Diagnostics lists three malformed lines and shows the selected original line.
- [ ] Ctrl+O opens the native file chooser; cancelling preserves the current data.
- [ ] Open `samples/grouping.log`: 3 events; no remnants of the demo.
- [ ] Try an inaccessible file: visible error and previous data retained.
- [ ] Open `samples/empty.log`: zero events and an explanatory empty state.
- [ ] Open `samples/malformed.log`: zero events and two diagnostics.
- [ ] Clear resets rows, source, selection, filters, detail windows and counters.
- [ ] Repeated Open/Demo/Clear attempts during an import do not overlap operations.
- [ ] Resize to 1100 × 720 and test your usual Windows DPI/scaling settings.
- [ ] Keyboard focus is visible; Ctrl+F, Ctrl+D and Ctrl+Shift+L work as documented.

Representative-size follow-up: use a synthetic ~10,000-line raw log, record import
duration and memory on your laptop, and confirm the window remains responsive.
The production gateway's documented input limits still apply.

See [SELF_TEST.md](SELF_TEST.md) for a repeatable full flow, fixture counts,
outcome-regression checks and deliberate import-failure instructions.
