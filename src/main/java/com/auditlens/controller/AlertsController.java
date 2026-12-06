package com.auditlens.controller;

import com.auditlens.api.*;
import com.auditlens.detection.*;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Modality;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.*;

/** Owns only alert presentation and asynchronous lifecycle; domain evaluation stays JavaFX-free. */
public final class AlertsController implements AutoCloseable {
    @FXML private VBox alertsPage;
    @FXML private Button editRulesButton, refreshLibraryButton, runAnalysisButton, cancelAnalysisButton, evidenceDetailsButton, evidenceEventsButton;
    @FXML private Label rulesLabel, analysisLabel;
    @FXML private TableView<Finding> findingsTable;
    @FXML private TextArea findingExplanation;
    @FXML private ListView<Finding.EventReference> evidenceList;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        var t = new Thread(r, "auditlens-detection"); t.setDaemon(true); return t;
    });
    private final RuleLoader loader;
    private final DetectionService service;
    private final RuleLibrary library;
    private boolean libraryHealthy, libraryInitialized;
    private String libraryRevision;
    private Stage editorStage;
    private RuleEditorController editorController;
    private Supplier<ImportSession> session = () -> null;
    private Consumer<EventRow> openDetails = ignored -> { };
    private IntConsumer showEvent = ignored -> { };
    private RuleCompiler.CompiledRuleSet rules;
    private DetectionService.Report report;
    private Task<?> active;
    private long generation;
    private boolean importBusy, closed;

    public AlertsController() { this(new YamlRuleLoader(), new RuleCompiler(), new DetectionService()); }
    public AlertsController(RuleLoader loader, RuleCompiler compiler, DetectionService service) {
        this(loader, service, new FileRuleLibrary(FileRuleLibrary.defaultDirectory(), new YamlRuleLoader(), compiler));
    }
    public AlertsController(RuleLoader loader, DetectionService service, RuleLibrary library) {
        this.loader = java.util.Objects.requireNonNull(loader);
        this.service = java.util.Objects.requireNonNull(service);
        this.library = java.util.Objects.requireNonNull(library);
    }

    @FXML private void initialize() {
        findingsTable.getColumns().addAll(List.of(column("SEVERITY", f -> f.severity().name(), 90),
            column("RULE", Finding::ruleName, 225), column("LAST OBSERVED (UTC)", f -> f.lastObserved().toString(), 210),
            column("EVENTS", f -> Integer.toString(f.matchedEventCount()), 75)));
        @SuppressWarnings("unchecked") var severityColumn = (TableColumn<Finding, String>) findingsTable.getColumns().getFirst();
        severityColumn.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(String severity, boolean empty) {
                super.updateItem(severity, empty); setText(empty ? null : severity);
                setStyle(empty || severity == null ? "" : "-fx-text-fill: " + switch (severity) {
                    case "HIGH" -> "#EB8A90"; case "MEDIUM" -> "#F4D58D"; default -> "#A1C3B2";
                } + ";");
            }
        });
        findingsTable.setPlaceholder(new Label("Run analysis to view findings."));
        findingsTable.getSelectionModel().selectedItemProperty().addListener((o, old, selected) -> inspect(selected));
        evidenceList.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(Finding.EventReference ref, boolean empty) {
                super.updateItem(ref, empty);
                setText(empty || ref == null ? null : "#" + ref.key().serial() + "  " + ref.key().timestamp() + "  " + ref.key().node());
            }
        });
        evidenceList.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> updateActions());
        inspect(null); updateActions();
    }
    private TableColumn<Finding, String> column(String name, Function<Finding, String> value, int width) {
        var c = new TableColumn<Finding, String>(name); c.setPrefWidth(width);
        c.setCellValueFactory(v -> new ReadOnlyObjectWrapper<>(value.apply(v.getValue()))); return c;
    }
    public void configure(Supplier<ImportSession> session, Consumer<EventRow> openDetails, IntConsumer showEvent) {
        this.session = session; this.openDetails = openDetails; this.showEvent = showEvent; updateActions();
    }
    @FXML public void editRules() {
        if (isBusy() || importBusy || closed) return;
        if (editorStage != null && editorStage.isShowing()) { editorStage.toFront(); return; }
        try {
            var fxml = new FXMLLoader(getClass().getResource("/com/auditlens/view/rule-editor.fxml"));
            var scene = new Scene(fxml.load(), 1120, 760);
            scene.getStylesheets().addAll(alertsPage.getScene().getStylesheets());
            editorController = fxml.getController();
            editorStage = new Stage(); editorStage.setTitle("Auditd Parser · Edit rules");
            editorStage.initOwner(alertsPage.getScene().getWindow()); editorStage.initModality(Modality.WINDOW_MODAL);
            editorStage.setScene(scene); editorStage.setMinWidth(900); editorStage.setMinHeight(620);
            editorController.attach(editorStage); editorController.configure(library, this::acceptLibrary);
            editorStage.show();
        } catch (java.io.IOException ex) { analysisLabel.setText("Could not open rule editor: " + ex.getMessage()); }
    }
    /** Explicit import API: persists a valid external file, replacing only the same filename. */
    public void loadRules(Path path) {
        if (isBusy() || importBusy || closed) return;
        String previous = analysisLabel.getText();
        var task = new Task<RuleLibrary.Snapshot>() {
            @Override protected RuleLibrary.Snapshot call() throws Exception {
                loader.load(path); // Preserve the injected validation boundary.
                byte[] bytes;
                try (var input = Files.newInputStream(path)) { bytes = input.readNBytes(YamlRuleLoader.MAX_BYTES + 1); }
                if (bytes.length > YamlRuleLoader.MAX_BYTES) throw new java.io.IOException("Rules file exceeds 1 MiB");
                var snapshot = library.refresh(); String name = path.getFileName().toString();
                String yaml = java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
                return library.save(name, yaml, snapshot.revision(),
                    snapshot.documents().stream().noneMatch(d -> d.name().equalsIgnoreCase(name)));
            }
        };
        long token = ++generation;
        active = task; analysisLabel.setText("Loading and validating rules…"); updateActions();
        task.setOnSucceeded(e -> {
            if (!current(task, token)) return;
            finish(); acceptLibrary(task.getValue());
        });
        task.setOnFailed(e -> {
            if (!current(task, token)) return;
            analysisLabel.setText("Rule load failed: " + message(task.getException()) + "\nPrevious rules and results kept. " + previous); finish();
        });
        worker.submit(task);
    }
    public void initializeLibrary() { if (!libraryInitialized && !isBusy() && !importBusy && !closed) refreshLibrary(); }
    @FXML public void refreshLibrary() {
        if (isBusy() || importBusy || closed) return;
        var task = new Task<RuleLibrary.Snapshot>() {
            @Override protected RuleLibrary.Snapshot call() throws Exception { return library.refresh(); }
        };
        long token = ++generation; active = task;
        analysisLabel.setText("Reading rule library…"); updateActions();
        task.setOnSucceeded(e -> { if (current(task, token)) { finish(); acceptLibrary(task.getValue()); } });
        task.setOnFailed(e -> {
            if (!current(task, token)) return;
            libraryInitialized = true; libraryHealthy = false;
            analysisLabel.setText("Library unavailable · detection disabled: " + message(task.getException())); finish();
        });
        worker.submit(task);
    }
    private void acceptLibrary(RuleLibrary.Snapshot snapshot) {
        if (closed) return;
        libraryInitialized = true;
        libraryHealthy = snapshot.healthy();
        if (!libraryHealthy) {
            cancelAnalysis();
            rulesLabel.setText(snapshot.documents().size() + " library files · validation errors");
            rulesLabel.setTooltip(new Tooltip(library.directory().toString()));
            analysisLabel.setText("Library invalid · detection disabled. " + (report == null ? "Repair files using Edit rules.\n" : "Previous results refer to the previous rules.\n")
                + String.join("\n", snapshot.problems()));
            analysisLabel.setTooltip(new Tooltip(String.join("\n", snapshot.problems())));
            updateActions(); return;
        }
        analysisLabel.setTooltip(null);
        if (!snapshot.revision().equals(libraryRevision)) {
            cancelAnalysis(); libraryRevision = snapshot.revision(); rules = snapshot.compiled().orElse(null);
            report = null; findingsTable.getItems().clear(); inspect(null);
            findingsTable.setPlaceholder(new Label("Run analysis to view findings."));
            analysisLabel.setText(rules == null ? "No rules available · use Edit rules to create or import YAML." : "Rules loaded · analysis not run");
        } else analysisLabel.setText(report == null ? "Library unchanged · analysis not run" : "Library unchanged · previous completed results kept");
        rulesLabel.setText(snapshot.documents().size() + (snapshot.documents().size() == 1 ? " file · " : " files · ") + (rules == null ? 0 : rules.rules().size())
            + " enabled / " + (rules == null ? 0 : rules.source().rules().size()) + " rules · SHA-256 " + snapshot.revision().substring(0, 12));
        rulesLabel.setTooltip(new Tooltip(library.directory() + "\nSHA-256 " + snapshot.revision() + "\n"
            + snapshot.documents().stream().map(RuleLibrary.Document::name).collect(java.util.stream.Collectors.joining("\n"))));
        updateActions();
    }
    @FXML public void runAnalysis() {
        if (isBusy() || importBusy || closed || !libraryHealthy || rules == null || session.get() == null || rules.rules().isEmpty()) return;
        var captured = session.get(); var selectedRules = rules;
        var task = new Task<DetectionService.Report>() {
            @Override protected DetectionService.Report call() { return service.analyze(captured.domainEvents(), selectedRules); }
        };
        long token = ++generation;
        active = task; analysisLabel.setText("Analyzing complete dataset…"); updateActions();
        task.setOnSucceeded(e -> {
            if (!current(task, token) || captured != session.get() || selectedRules != rules) return;
            report = task.getValue(); findingsTable.getSelectionModel().clearSelection();
            findingsTable.setItems(FXCollections.observableArrayList(report.findings())); inspect(null);
            int excluded = report.excludedEvents().values().stream().mapToInt(Integer::intValue).sum();
            analysisLabel.setText((report.outputLimited() ? "PARTIAL RESULTS · finding limit reached. " : "Analysis complete · ")
                + report.findings().size() + " findings · " + report.evaluatedRules() + "/" + selectedRules.rules().size()
                + " rules completed · " + excluded + " matching event/rule pairs excluded for missing group fields"
                + (excluded == 0 ? "" : " " + report.excludedEvents()));
            findingsTable.setPlaceholder(new Label("Analysis completed with no findings for these rules."));
            finish();
            if (!report.findings().isEmpty()) findingsTable.getSelectionModel().selectFirst();
        });
        task.setOnFailed(e -> {
            if (!current(task, token)) return;
            analysisLabel.setText("Analysis failed: " + message(task.getException()) + " · previous completed results kept"); finish();
        });
        worker.submit(task);
    }
    private boolean current(Task<?> task, long token) { return !closed && token == generation && active == task; }
    private String message(Throwable error) {
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }
    private void finish() { active = null; updateActions(); }
    @FXML public void cancelAnalysis() {
        if (active != null) {
            ++generation; active.cancel(true); active = null;
            analysisLabel.setText("Operation cancelled · previous completed results kept"); updateActions();
        }
    }
    public void setImportBusy(boolean value) {
        importBusy = value; if (value) cancelAnalysis(); updateActions();
        if (!value) initializeLibrary();
    }
    public void sessionChanged() {
        cancelAnalysis(); report = null; findingsTable.getItems().clear(); inspect(null);
        analysisLabel.setText(!libraryHealthy ? "Refresh or edit the rule library before analysis." : rules == null ? "No rules available · use Edit rules." : "Dataset changed · analysis not run");
        findingsTable.setPlaceholder(new Label("Run analysis to view findings.")); updateActions();
    }
    private void inspect(Finding finding) {
        findingExplanation.setText(finding == null ? "" : finding.explanation() + "\n\nRule: " + finding.ruleId()
            + "\nUTC range: " + finding.firstObserved() + " to " + finding.lastObserved()
            + "\nEvidence: " + finding.evidence().size() + " of " + finding.matchedEventCount() + " matching events"
            + (finding.evidenceTruncated() ? " (first 200 retained; evidence truncated)" : "")
            + "\n\nRule matches require review and are not a security verdict.");
        evidenceList.setItems(FXCollections.observableArrayList(finding == null ? List.of() : finding.evidence()));
        if (finding != null) evidenceList.getSelectionModel().selectFirst(); updateActions();
    }
    private Finding.EventReference selectedEvidence() {
        var ref = evidenceList.getSelectionModel().getSelectedItem(); var s = session.get();
        return ref != null && s != null && ref.sessionIndex() < s.events().size()
            && s.domainEvents().get(ref.sessionIndex()).getKey().equals(ref.key()) ? ref : null;
    }
    @FXML public void openEvidence() {
        var ref = selectedEvidence(); if (ref != null) openDetails.accept(session.get().events().get(ref.sessionIndex()));
    }
    @FXML public void showEvidenceInEvents() {
        var ref = selectedEvidence(); if (ref != null) showEvent.accept(ref.sessionIndex());
    }
    private void updateActions() {
        if (editRulesButton == null) return;
        editRulesButton.setDisable(isBusy() || importBusy || closed);
        refreshLibraryButton.setDisable(isBusy() || importBusy || closed);
        runAnalysisButton.setDisable(isBusy() || importBusy || closed || !libraryHealthy || rules == null || rules.rules().isEmpty() || session.get() == null);
        cancelAnalysisButton.setDisable(!isBusy());
        evidenceDetailsButton.setDisable(importBusy || closed || selectedEvidence() == null);
        evidenceEventsButton.setDisable(importBusy || closed || selectedEvidence() == null);
    }
    public boolean isBusy() { return active != null; }
    public DetectionService.Report currentReport() { return report; }
    public RuleCompiler.CompiledRuleSet currentRules() { return rules; }
    public RuleEditorController editorController() { return editorController; }
    @Override public void close() {
        cancelAnalysis(); closed = true; worker.shutdownNow();
        if (editorController != null) editorController.close();
        if (editorStage != null) editorStage.hide(); updateActions();
    }
}
