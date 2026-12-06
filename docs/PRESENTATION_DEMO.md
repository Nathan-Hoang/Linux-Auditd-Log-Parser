# Literature review and feature-update demo

The 7 December 2026 presentation uses `samples/detection-demo-501.log`.
This is synthetic raw Auditd text, not a production incident capture. The original
eight-event `samples/detection-demo.log` remains unchanged for the introductory demo.

## Dataset

| Measurement | Count |
| --- | ---: |
| Events | 501 |
| Valid records / physical lines | 1005 |
| Authentication | 201 |
| Execution | 151 |
| File system | 101 |
| System | 31 |
| Other | 17 |
| Success | 417 |
| Failure | 67 |
| Unknown | 17 |
| Parsing issues | 0 |

Events reference three synthetic hosts: web-01, db-01 and build-01. The activity
includes routine authentication, command execution, file access and service starts.
Nine independent bursts contain seven authentication failures each. Seventeen
executions use `/tmp/helper`, and eleven use `/usr/bin/id`. The remaining activity
provides context around the matching examples. Event serials and category totals
are odd numbers, as requested for the presentation.

## Reproduce the screenshots

1. Open the log through the application's Open log action.
2. Keep the two shipped rules in `rules/default-rules.yaml` active.
3. Use Alerts → Edit rules → Import YAML to import
   `samples/presentation-identity-rule.yaml`, then Save. It has a unique ID and can
   coexist with the two defaults.
4. Close the editor and run analysis. With exactly these three enabled rules,
   expect **37 findings: 9 High, 17 Medium and 11 Low**.
5. Inspect an authentication finding and open its original evidence. The rule
   emits at the fifth failure and suppresses additional alerts during cooldown.
6. Show the rule editor. Explain that severity is supplied by the rule author.
   The identity-command rule intentionally labels commonly legitimate activity
   Low so the demonstration includes all three labels.

If you already imported the earlier `demo-identity-command` or individual failed
authentication examples, they will add findings. For the exact screenshot totals,
disable other rules in their YAML files and Save, then restore your preferred rules
after the demonstration. The two defaults alone produce **26 findings**.

Tests use an isolated temporary library for screenshots. They never modify your
saved library. Captures are in `target/screenshots/presentation-events-501.png`,
`presentation-alerts-501.png` and `presentation-rule-editor-501.png`.

## Related-work sources

- Linux Audit, ausearch manual: https://www.man7.org/linux/man-pages/man8/ausearch.8.html
- lnav, official features: https://lnav.org/features
- Graylog, search: https://go2docs.graylog.org/current/making_sense_of_your_log_data/search_your_log_data.html
- Graylog, dashboards: https://go2docs.graylog.org/current/interacting_with_your_log_data/dashboards.html
- Graylog, event definitions: https://go2docs.graylog.org/current/interacting_with_your_log_data/create_event_definitions.htm

The review compares documented functions and scope. It does not claim a comparative
performance benchmark or that this educational application replaces those tools.

## Verification

On 7 December 2026, `mvnw.cmd -B -o -Pui-tests verify` passed **191 tests**, with zero
failures, errors or skips. The added fixture regression checks reconstruction and
the three severity totals. JavaFX tests import the log, run detection, open the
editor and capture the presentation views. Evidence is in
`target/presentation-verification.txt` and `target/presentation-demo-verification.txt`.
