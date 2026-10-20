# UI/UX design notes

## Palette

| Color | Role |
| --- | --- |
| `#2F2235` | Main application canvas and raw-record background |
| `#3F3244` | Cards, inspector and elevated control surfaces |
| `#60495A` | Selected surfaces, emphasis and stronger separators |
| `#A9ACA9` | Supporting labels and secondary copy |
| `#BFC3BA` | Primary text, positive outcome and primary action |

Near-white `#F1F2ED` lifts headings and a restrained rose `#E6BBCB` distinguishes
failure. Both supplement the requested five-color foundation. Success, Failure
and Unknown always use text and distinct symbols so interpretation never depends
on color alone. Unknown is not presented as a failure.

## Layout

The fixed-width left sidebar holds three actual destinations. The content header
contains the active page and primary actions. A source strip always identifies
demo/local input and the UTC display timezone. Four cards establish dataset
context before the working surface.

Events places search/filters above a virtualized table and adjustable inspector.
Selection shows context without opening a new window; full details gives long
records more space. Statistics always describes the loaded dataset, not the
filtered subset. Diagnostics keeps malformed evidence inspectable.

Controls use square or subtly rounded 1–2 px edges. Surfaces have flat fills,
minimal borders, no decorative gradients or shadows. Typography prioritizes
headings, values and evidence over decoration. The CSS is kept in one file with
named colors for future group changes.

## Interaction states

| State | User experience |
| --- | --- |
| Empty | Clear call to open a log or load demo; disabled details/clear |
| Loading | Status message and progress; overlapping import/clear disabled; previous data stays inspectable |
| Loaded | Active source, exact counts, selected-event inspector |
| Partial success | Valid events remain available; malformed lines in Diagnostics |
| No matches | Clear explanation; filters remain available to revise/reset |
| File error | Visible error; old data remains active; Open/Demo enabled again |
| Clear | Filters, diagnostics and details reset together |

## Ownership in the course presentation

Present FXML, CSS, controller orchestration, task lifecycle and view adaptation
as Member 4's implementation. Show `AnalysisGateway` to explain separation from
the parser/domain/service modules. Preview fixtures/provider are scaffolding that
allows independent UI development and should be described that way.
