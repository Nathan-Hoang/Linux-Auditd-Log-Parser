# UI/UX design notes

## Palette

| Color | Role |
| --- | --- |
| `#001427` Prussian Blue | Main canvas and raw-record background |
| `#708D81` Deep Teal | Source badge and success bars |
| `#F4D58D` Jasmine | Primary action, total count, keyboard focus and Unknown outcomes |
| `#EB8A90` Light Coral | Failures and parsing issue counts |
| `#7067CF` Slate Blue | Active navigation, selection accents and category bars |

Near-white `#F2F6FA` supplies primary text and blue-gray `#A9BBC9` supports secondary
copy. Derived navy surfaces `#0D2940` and `#17374F`, plus visible `#365469` borders,
separate cards, controls and table headers from the canvas. Lighter teal `#A1C3B2`
and violet `#B5AEFF` keep small text and counts readable on dark panels; the exact
palette colors remain on larger fills and accents. Success, Failure and Unknown
always retain their text and distinct symbols. Unknown is not a failure.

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
allows independent UI development and should be described that way. Since the
Section 1.5 implementation, the preview reader delegates reconstruction and
classification to Member 3's services; those services and the repository are no
longer preview scaffolding. See `EVENT_PROCESSING.md` for the ownership boundary.
