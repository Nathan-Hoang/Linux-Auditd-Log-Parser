package com.auditlens.controller;

import com.auditlens.api.*;
import com.auditlens.view.ViewComponents;
import com.auditlens.model.AuditEvent;
import com.auditlens.repository.EventRepository;
import com.auditlens.repository.InMemoryEventRepository;
import javafx.animation.PauseTransition;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.SortedList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.controlsfx.control.StatusBar;

import java.io.File;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;

public final class MainController implements AutoCloseable {
    @FXML private BorderPane root;
    @FXML private Button eventsNav, statisticsNav, diagnosticsNav, demoButton, clearButton, openButton, detailsButton;
    @FXML private Label providerLabel, pageTitle, pageSubtitle, sourceBadge, sourceName, sourceHint;
    @FXML private Label eventsMetric, recordsMetric, executionMetric, authenticationMetric, diagnosticsMetric, shownLabel;
    @FXML private Label inspectorId, inspectorTitle, inspectorSummary, inspectorCategory, inspectorOutcome;
    @FXML private Label accountingLabel, timeRangeLabel;
    @FXML private TextField searchField;
    @FXML private ComboBox<Choice<EventCategory>> categoryFilter;
    @FXML private ComboBox<Choice<EventOutcome>> outcomeFilter;
    @FXML private TableView<EventRow> eventTable;
    @FXML private TableView<ParseIssue> issuesTable;
    @FXML private VBox eventsPage, diagnosticsPage, inspectorFields, categoryBreakdown, outcomeBreakdown;
    @FXML private ScrollPane statisticsPage;
    @FXML private VBox alerts;
    @FXML private Button alertsNav;
    @FXML private AlertsController alertsController;
    @FXML private TextArea inspectorRaw, issueRaw;
    @FXML private StatusBar statusBar;

    private record Choice<T>(String caption, T value) { @Override public String toString() { return caption; } }
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneOffset.UTC);
    private final NumberFormat numbers = NumberFormat.getIntegerInstance(Locale.US);
    private final ObservableList<EventRow> visibleRows = FXCollections.observableArrayList();
    private final ObservableList<ParseIssue> issues = FXCollections.observableArrayList();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        var thread = new Thread(r, "auditlens-import"); thread.setDaemon(true); return thread;
    });
    private final PauseTransition searchDelay = new PauseTransition(Duration.millis(160));
    private AnalysisGateway gateway;
    private final EventRepository repository = new InMemoryEventRepository();
    private ImportSession session;
    private Task<ImportSession> activeTask;
    private boolean busy, resetting;
    private Stage detailStage;
    private File lastDirectory;

    @FXML private void initialize() {
        alertsController.configure(() -> session, this::openDetailsFor, index -> {
            resetFilters(); showEvents();
            // The table may have a user-selected sort order. Locate the exact projected occurrence.
            var row = session.events().get(index);
            for (int i = 0; i < eventTable.getItems().size(); i++) if (eventTable.getItems().get(i) == row) {
                eventTable.getSelectionModel().select(i); eventTable.scrollTo(i); break;
            }
        });
        configureEventTable(); configureIssuesTable();
        categoryFilter.getItems().add(new Choice<>("All categories", null));
        for (var c : EventCategory.values()) categoryFilter.getItems().add(new Choice<>(c.label(), c));
        outcomeFilter.getItems().add(new Choice<>("All outcomes", null));
        for (var o : EventOutcome.values()) outcomeFilter.getItems().add(new Choice<>(o.label(), o));
        categoryFilter.getSelectionModel().selectFirst(); outcomeFilter.getSelectionModel().selectFirst();
        searchDelay.setOnFinished(e -> applyFilters());
        searchField.textProperty().addListener((o, before, after) -> { if (!resetting) searchDelay.playFromStart(); });
        categoryFilter.valueProperty().addListener((o, before, after) -> { if (!resetting) applyFilters(); });
        outcomeFilter.valueProperty().addListener((o, before, after) -> { if (!resetting) applyFilters(); });
        eventTable.getSelectionModel().selectedItemProperty().addListener((o, before, after) -> inspect(after));
        issuesTable.getSelectionModel().selectedItemProperty().addListener((o, before, after) -> {
            issueRaw.setText(after == null ? "" : after.rawLine()); ViewComponents.resetScroll(issueRaw);
        });
        sourceHint.setMinWidth(0);
        var local = new Label("●  LOCAL / OFFLINE"); local.getStyleClass().add("tiny");
        statusBar.getRightItems().add(local);
        inspect(null); updateActions();
    }

    public void configure(AnalysisGateway gateway) {
        this.gateway = java.util.Objects.requireNonNull(gateway);
        providerLabel.setText(gateway.modeLabel());
        refreshStatistics();
    }

    private void configureEventTable() {
        var timestamp = column("TIME (UTC)", (EventRow e) -> e.key().timestamp(), 108);
        timestamp.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(java.time.Instant instant, boolean empty) {
                super.updateItem(instant, empty); setText(empty || instant == null ? null : TIME.format(instant));
                getStyleClass().remove("mono"); getStyleClass().add("mono");
            }
        });
        var id = column("ID", (EventRow e) -> e.key().serial(), 64);
        var category = column("CATEGORY", EventRow::category, 143);
        category.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(EventCategory item, boolean empty) {
                super.updateItem(item, empty); setText(null); setGraphic(null);
                if (!empty && item != null) {
                    var label = new Label(item.label()); label.getStyleClass().add("table-category"); setGraphic(label);
                }
            }
        });
        var user = column("USER", EventRow::user, 95);
        var process = column("PROCESS / EXECUTABLE", EventRow::process, 180);
        process.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty); setText(empty ? null : value);
                setTooltip(empty || value == null ? null : new Tooltip(value));
            }
        });
        var outcome = column("RESULT", EventRow::outcome, 99);
        // Keep essential time/result text readable at the minimum window width.
        timestamp.setMinWidth(100); id.setMinWidth(48); category.setMinWidth(112);
        user.setMinWidth(72); process.setMinWidth(125); outcome.setMinWidth(92);
        outcome.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(EventOutcome item, boolean empty) {
                super.updateItem(item, empty); setText(null); setGraphic(null);
                if (!empty && item != null) {
                    var label = new Label(); label.getStyleClass().add("outcome");
                    ViewComponents.styleOutcome(label, item); setGraphic(label);
                }
            }
        });
        eventTable.getColumns().setAll(List.of(timestamp, id, category, user, process, outcome));
        eventTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        eventTable.setFixedCellSize(42);
        var sorted = new SortedList<>(visibleRows);
        sorted.comparatorProperty().bind(eventTable.comparatorProperty()); eventTable.setItems(sorted);
        eventTable.setPlaceholder(emptyState("Your next investigation starts here", "Open a log, or load the demo dataset from the sidebar."));
        eventTable.setRowFactory(table -> {
            var row = new TableRow<EventRow>();
            row.setOnMouseClicked(e -> { if (!row.isEmpty() && e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) openDetails(); });
            var details = new MenuItem("Open event details");
            details.setOnAction(e -> { table.getSelectionModel().select(row.getItem()); openDetails(); });
            var menu = new ContextMenu(details);
            row.emptyProperty().addListener((o, before, empty) -> row.setContextMenu(empty ? null : menu));
            return row;
        });
        eventTable.setOnKeyPressed(e -> { if (e.getCode() == KeyCode.ENTER) { openDetails(); e.consume(); } });
    }

    private void configureIssuesTable() {
        var line = column("LINE", ParseIssue::lineNumber, 90);
        var reason = column("REASON", ParseIssue::reason, 520);
        issuesTable.getColumns().setAll(List.of(line, reason));
        issuesTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        issuesTable.setItems(issues); issuesTable.setFixedCellSize(44);
        issuesTable.setPlaceholder(emptyState("No parsing issues", "Malformed lines will be listed here after import."));
    }

    private <S,T> TableColumn<S,T> column(String caption, Function<S,T> value, double width) {
        var column = new TableColumn<S,T>(caption);
        column.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(value.apply(c.getValue())));
        column.setPrefWidth(width); column.setMinWidth(width * 0.70); column.setReorderable(true);
        return column;
    }
    private VBox emptyState(String title, String description) {
        var headline = new Label(title); headline.getStyleClass().add("empty-title"); headline.setWrapText(true);
        var subtitle = new Label(description); subtitle.getStyleClass().add("muted"); subtitle.setWrapText(true);
        var box = new VBox(8, headline, subtitle); box.getStyleClass().add("empty-state");
        return box;
    }

    @FXML public void openLog() {
        if (busy) return;
        var chooser = new FileChooser(); chooser.setTitle("Open a Linux Auditd log");
        chooser.getExtensionFilters().addAll(new FileChooser.ExtensionFilter("Auditd text logs", "*.log", "*.audit", "*.txt"),
            new FileChooser.ExtensionFilter("All files", "*.*"));
        if (lastDirectory != null && lastDirectory.isDirectory()) chooser.setInitialDirectory(lastDirectory);
        var file = chooser.showOpenDialog(root.getScene().getWindow());
        if (file != null) { lastDirectory = file.getParentFile(); loadPath(file.toPath()); }
    }
    public void loadPath(Path path) {
        java.util.Objects.requireNonNull(path);
        startImport(progress -> gateway.load(path, progress));
    }
    @FXML public void loadDemo() { startImport(progress -> gateway.demo(progress)); }

    @FunctionalInterface private interface ImportOperation {
        ImportSession run(java.util.function.Consumer<AnalysisGateway.Progress> progress) throws Exception;
    }
    private void startImport(ImportOperation operation) {
        if (busy || gateway == null) return;
        busy = true; updateActions();
        activeTask = new Task<>() {
            @Override protected ImportSession call() throws Exception {
                return operation.run(p -> { updateMessage(p.message()); updateProgress(p.fraction(), 1); });
            }
        };
        var task = activeTask;
        statusBar.textProperty().bind(task.messageProperty());
        statusBar.progressProperty().bind(task.progressProperty());
        task.setOnSucceeded(e -> {
            commit(task.getValue());
            finishTask();
            statusBar.setText("Loaded " + session.name() + " · " + n(session.validRecords()) + " records → " +
                n(session.events().size()) + " events · " + n(session.issues().size()) + " parsing issues");
        });
        task.setOnFailed(e -> {
            finishTask();
            var cause = task.getException();
            String message = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
            statusBar.setText("Import failed · " + message);
            var alert = new Alert(Alert.AlertType.ERROR);
            alert.initOwner(root.getScene().getWindow()); alert.setTitle("Could not import log");
            alert.setHeaderText("The log could not be loaded");
            alert.setContentText(message + "\n\n" + (session == null ? "Choose another file to continue." : "Your current dataset has been kept."));
            styleDialog(alert); alert.show();
        });
        task.setOnCancelled(e -> { finishTask(); statusBar.setText("Import cancelled · current dataset kept"); });
        worker.submit(task);
    }
    private void finishTask() {
        statusBar.textProperty().unbind(); statusBar.progressProperty().unbind();
        statusBar.setProgress(0); activeTask = null; busy = false; updateActions();
    }
    private void commit(ImportSession next) {
        java.util.Objects.requireNonNull(next);
        // Only the UI thread commits a completed, already validated import.
        // Keep Open/Clear disabled until repository, session and views all agree.
        repository.clear();
        repository.addAll(next.domainEvents());
        closeDetails(); session = next;
        alertsController.sessionChanged();
        issues.setAll(session.issues()); issueRaw.clear();
        sourceName.setText(session.name());
        sourceName.setTooltip(new Tooltip(session.source()));
        sourceBadge.setText(session.demonstration() ? "DEMO" : "LOCAL LOG");
        sourceHint.setText(session.demonstration() ? "Synthetic audit trail · demo data" : gateway.modeLabel() + " · original lines retained");
        resetFilters(); refreshStatistics(); showEvents(); updateActions();
    }

    @FXML public void clearWorkspace() {
        if (busy) return;
        closeDetails(); repository.clear(); session = null; issues.clear(); issueRaw.clear();
        alertsController.sessionChanged();
        resetFilters(); refreshStatistics(); inspect(null);
        sourceBadge.setText("EMPTY"); sourceName.setText("No log loaded"); sourceName.setTooltip(null);
        sourceHint.setText("Open a log or explore the demo dataset");
        statusBar.setText("Workspace cleared · ready for another log"); updateActions();
    }
    @FXML private void clearSearch() { searchField.clear(); }
    @FXML public void resetFilters() {
        searchDelay.stop(); resetting = true;
        searchField.clear(); categoryFilter.getSelectionModel().selectFirst(); outcomeFilter.getSelectionModel().selectFirst();
        resetting = false; applyFilters();
    }
    public void applyFilters() {
        if (gateway == null) return;
        var selected = eventTable.getSelectionModel().getSelectedItem();
        var filter = new EventFilter(searchField.getText(), categoryFilter.getValue().value(), outcomeFilter.getValue().value());
        var results = gateway.search(session, filter);
        visibleRows.setAll(results);
        if (selected != null && results.contains(selected)) eventTable.getSelectionModel().select(selected);
        else if (!results.isEmpty()) eventTable.getSelectionModel().selectFirst();
        else { eventTable.getSelectionModel().clearSelection(); inspect(null); }
        shownLabel.setText(n(results.size()) + " of " + n(session == null ? 0 : session.events().size()) + " events");
        eventTable.setPlaceholder(session == null ?
            emptyState("Your next investigation starts here", "Open a log, or load the demo dataset from the sidebar.") :
            emptyState(session.events().isEmpty() ? "No events in this log" : "No matching events",
                session.events().isEmpty() ? "Inspect Diagnostics for malformed lines, or open another log." : "Try a different search or reset your filters."));
    }

    private void inspect(EventRow event) {
        detailsButton.setDisable(event == null); inspectorFields.getChildren().clear();
        inspectorId.setText(event == null ? "—" : "#" + event.key().serial());
        inspectorTitle.setText(event == null ? "Select an event" : event.category().label());
        inspectorSummary.setText(event == null ? "Choose a row to explore the event and its original records." : event.summary());
        inspectorCategory.setText(event == null ? "No selection" : event.records().size() + " records");
        inspectorOutcome.getStyleClass().removeAll("success", "failure", "unknown");
        inspectorOutcome.setText("—"); inspectorRaw.setText(event == null ? "" : event.rawText());
        ViewComponents.resetScroll(inspectorRaw);
        if (event == null) return;
        ViewComponents.styleOutcome(inspectorOutcome, event.outcome());
        inspectorFields.getChildren().addAll(
            ViewComponents.field("Timestamp / UTC", event.key().timestamp().toString()),
            ViewComponents.field("User / identity", event.user()),
            ViewComponents.field("Executable", event.process()));
        for (String name : List.of("Command", "Command (preview)", "Paths", "Source address", "Service", "Outcome note"))
            if (event.fields().containsKey(name)) inspectorFields.getChildren().add(ViewComponents.field(name, event.fields().get(name)));
    }

    @FXML public void openDetails() {
        var event = eventTable.getSelectionModel().getSelectedItem(); if (event == null) return;
        openDetailsFor(event);
    }
    private void openDetailsFor(EventRow event) {
        try {
            closeDetails();
            var loader = new FXMLLoader(getClass().getResource("/com/auditlens/view/event-details.fxml"));
            var scene = new Scene(loader.load(), 780, 680);
            scene.getStylesheets().addAll(root.getScene().getStylesheets());
            loader.<EventDetailController>getController().setEvent(event);
            detailStage = new Stage(); detailStage.initOwner(root.getScene().getWindow());
            detailStage.setTitle("Auditd Parser · Event #" + event.key().serial());
            detailStage.setScene(scene); detailStage.setMinWidth(580); detailStage.setMinHeight(500);
            detailStage.show();
        } catch (java.io.IOException ex) { throw new IllegalStateException("Could not load event details view", ex); }
    }
    private void closeDetails() { if (detailStage != null) { detailStage.close(); detailStage = null; } }

    private void refreshStatistics() {
        var stats = gateway == null ? SessionStatistics.from(null) : gateway.statistics(session);
        eventsMetric.setText(n(stats.totalEvents())); recordsMetric.setText(n(stats.validRecords()) + " valid records");
        executionMetric.setText(n(stats.categories().get(EventCategory.EXECUTION)));
        authenticationMetric.setText(n(stats.categories().get(EventCategory.AUTHENTICATION)));
        diagnosticsMetric.setText(n(stats.errors()));
        categoryBreakdown.getChildren().clear(); outcomeBreakdown.getChildren().clear();
        for (var c : EventCategory.values()) categoryBreakdown.getChildren().add(breakdown(c.label(), stats.categories().get(c), stats.totalEvents()));
        for (var o : EventOutcome.values()) {
            var row = breakdown(o.label(), stats.outcomes().get(o), stats.totalEvents());
            row.getStyleClass().add("outcome-" + o.name().toLowerCase(java.util.Locale.ROOT));
            outcomeBreakdown.getChildren().add(row);
        }
        accountingLabel.setText(session == null ? "No import yet." :
            n(session.totalLines()) + " lines  =  " + n(stats.validRecords()) + " valid records  +  " +
            n(stats.errors()) + " malformed  +  " + n(session.ignoredBlankLines()) + " blank");
        if (session == null || session.events().isEmpty()) timeRangeLabel.setText("Time range: —");
        else {
            var range = session.events().stream().map(e -> e.key().timestamp()).sorted().toList();
            timeRangeLabel.setText("UTC time range: " + range.getFirst() + "  →  " + range.getLast());
        }
    }
    private VBox breakdown(String name, int count, int total) {
        var label = new Label(name); label.getStyleClass().add("field-value");
        var amount = new Label(n(count) + "  /  " + (total == 0 ? "0" : Math.round(100.0 * count / total)) + "%");
        amount.getStyleClass().add("muted");
        var spacer = new Region(); HBox.setHgrow(spacer, Priority.ALWAYS);
        var row = new HBox(label, spacer, amount);
        var bar = new ProgressBar(total == 0 ? 0 : (double) count / total); bar.setMaxWidth(Double.MAX_VALUE);
        bar.getStyleClass().add("breakdown-bar");
        return new VBox(9, row, bar);
    }

    @FXML public void showEvents() { showPage(eventsPage, eventsNav, "Event workspace", "A clearer view of what happened on your Linux host."); }
    @FXML public void showStatistics() { showPage(statisticsPage, statisticsNav, "Dataset overview", "The complete audit trail, summarized without losing its context."); }
    @FXML public void showDiagnostics() { showPage(diagnosticsPage, diagnosticsNav, "Parsing diagnostics", "Inspect the lines that could not be interpreted."); }
    @FXML public void showAlerts() { showPage(alerts, alertsNav, "Rule-based alerts", "Review findings and their original audit evidence."); }
    private void showPage(Node page, Button navigation, String title, String subtitle) {
        for (var candidate : List.of(eventsPage, statisticsPage, diagnosticsPage, alerts)) {
            candidate.setVisible(candidate == page); candidate.setManaged(candidate == page);
        }
        for (var button : List.of(eventsNav, statisticsNav, diagnosticsNav, alertsNav)) {
            button.getStyleClass().remove("active"); if (button == navigation) button.getStyleClass().add("active");
        }
        pageTitle.setText(title); pageSubtitle.setText(subtitle);
    }
    private void updateActions() {
        alertsController.setImportBusy(busy);
        openButton.setDisable(busy); demoButton.setDisable(busy); clearButton.setDisable(busy || session == null);
    }
    private void styleDialog(Dialog<?> dialog) {
        dialog.getDialogPane().getStylesheets().addAll(root.getScene().getStylesheets());
        dialog.getDialogPane().getStyleClass().add("audit-dialog");
    }
    public void installShortcuts(Scene scene) {
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.O, KeyCombination.SHORTCUT_DOWN), this::openLog);
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.F, KeyCombination.SHORTCUT_DOWN), () -> { showEvents(); searchField.requestFocus(); searchField.selectAll(); });
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.D, KeyCombination.SHORTCUT_DOWN), this::loadDemo);
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.L, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN), this::clearWorkspace);
        openButton.setTooltip(new Tooltip("Open a raw Auditd text log · Ctrl+O"));
        demoButton.setTooltip(new Tooltip("Load the synthetic demonstration log · Ctrl+D"));
        clearButton.setTooltip(new Tooltip("Clear the current dataset · Ctrl+Shift+L"));
        searchField.setTooltip(new Tooltip("Search identity, command, path and raw text · Ctrl+F"));
    }
    private String n(int number) { return numbers.format(number); }
    public boolean isBusy() { return busy; }
    public ImportSession currentSession() { return session; }
    public List<AuditEvent> currentEvents() { return repository.findAll(); }
    public AlertsController alertsController() { return alertsController; }
    @Override public void close() {
        alertsController.close();
        searchDelay.stop(); if (activeTask != null) activeTask.cancel(true); worker.shutdownNow(); closeDetails();
    }
}
