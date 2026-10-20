# Verification record — 20 October 2026

Built in the development environment with Liberica OpenJDK 21.0.6 and Maven 3.9.9
on Linux, using the project's pinned JavaFX 21.0.6 and ControlsFX 11.2.2 dependencies.
No access to the user's Windows D: drive was available in this session.

## Completed checks

- `mvn -Pui-tests package`: BUILD SUCCESS.
- Seven tests: six preview-provider tests and one end-to-end JavaFX workflow test.
  Zero failures, zero errors, zero skipped in the UI-test profile.
- Both FXML views loaded with the actual JavaFX toolkit and project stylesheet.
- Tested combined keyword/category/outcome filters, no-match behavior, sidebar
  navigation, full event details, diagnostics, clear, file replacement and retaining
  the previous dataset after a file error.
- The compact screenshot was generated after the viewport actually resized to
  1100 × 720. Table columns and the inspector remain adjustable; long cell/header
  text can be truncated at this width. Complete event data is in the inspector/details.
- A generated 10,000-line, 10,000-event fixture loaded through the real background
  import workflow in approximately **0.20 seconds** in this environment. A callback
  was handled on the JavaFX thread while the import was running. This measurement
  is a small synthetic regression check, not a performance guarantee for other
  machines, log formats or datasets.
- Rendered images inspected: event workspace, statistics, diagnostics, full event
  details and compact layout. The initial logo truncation and multi-class FXML
  styling issue were corrected before the final build.
- The headless toolkit logs the usual unnamed-module configuration warning for
  this non-modular test setup. No uncaught JavaFX errors occurred in the final run.

Screenshots copied from that build are in `docs/screenshots/`. They are actual
JavaFX renderings, not a web mockup or a generated concept image.

## Still requires the user's Windows environment

Native file chooser behavior, clipboard integration, Windows font rendering,
high-DPI scaling and local path/toolchain configuration need the manual checks
in `ACCEPTANCE.md`. The production group parser and services are not installed;
the included provider is explicitly a limited preview adapter.

No Windows applications, environment variables or files were changed by this work.
