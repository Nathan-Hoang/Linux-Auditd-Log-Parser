package com.auditlens.controller;

import com.auditlens.detection.*;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Separate file editor. All persistence runs on one worker; unfinished drafts never become active rules. */
public final class RuleEditorController implements AutoCloseable {
    @FXML private ListView<RuleLibrary.Document> libraryFiles;
    @FXML private TextField ruleFilename;
    @FXML private TextArea ruleYaml, editorStatus;
    @FXML private Label libraryPath, draftState;
    @FXML private Button newRuleButton, importRuleButton, saveRuleButton, deleteRuleButton, refreshRulesButton, closeEditorButton;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        var t = new Thread(r, "auditlens-rule-library"); t.setDaemon(true); return t;
    });
    private RuleLibrary library;
    private RuleLibrary.Snapshot snapshot;
    private Consumer<RuleLibrary.Snapshot> changed = ignored -> {};
    private RuleLibrary.Document selected;
    private boolean dirty, creating, updating, busy, closing, closed;

    @FXML private void initialize() {
        ruleYaml.textProperty().addListener((o, a, b) -> modified());
        ruleFilename.textProperty().addListener((o, a, b) -> modified());
        libraryFiles.getSelectionModel().selectedItemProperty().addListener((o, old, next) -> {
            if (updating || next == null) return;
            if (dirty) {
                updating = true; libraryFiles.getSelectionModel().select(old); updating = false;
                abandon(() -> select(next.name()));
            } else display(next);
        });
        updateActions();
    }
    public void configure(RuleLibrary library, Consumer<RuleLibrary.Snapshot> changed) {
        this.library = library; this.changed = changed;
        libraryPath.setText(library.directory().toString()); libraryPath.setTooltip(new Tooltip(library.directory().toString()));
        refreshNow();
    }
    public void attach(Stage stage) {
        stage.setOnCloseRequest(e -> {
            if (closing) return;
            e.consume(); requestClose();
        });
        stage.setOnHidden(e -> close());
    }
    private void modified() {
        if (updating) return;
        dirty = true; updateActions();
    }
    private void display(RuleLibrary.Document doc) {
        updating = true;
        selected = doc; creating = false;
        ruleFilename.setText(doc == null ? "" : doc.name()); ruleYaml.setText(doc == null ? "" : doc.yaml());
        dirty = false; updating = false; updateActions();
        if (doc != null && doc.problem() != null) status("This file needs repair: " + doc.problem());
    }
    private void select(String name) {
        var doc = snapshot.documents().stream().filter(d -> d.name().equals(name)).findFirst().orElse(null);
        updating = true; libraryFiles.getSelectionModel().select(doc); updating = false; display(doc);
    }
    private void apply(RuleLibrary.Snapshot next, String selection) {
        snapshot = next;
        updating = true; libraryFiles.setItems(FXCollections.observableArrayList(next.documents())); updating = false;
        changed.accept(next);
        if (selection != null && next.documents().stream().anyMatch(d -> d.name().equals(selection))) select(selection);
        else if (!next.documents().isEmpty()) select(next.documents().getFirst().name());
        else display(null);
    }
    @FXML public void newFile() { if (!busy) abandon(this::newDraft); }
    private void newDraft() {
        String stem = "new-rule"; int suffix = 1;
        while (containsFilename(stem + ".yaml")) stem = "new-rule-" + suffix++;
        updating = true; libraryFiles.getSelectionModel().clearSelection(); selected = null; creating = true;
        ruleFilename.setText(stem + ".yaml");
        ruleYaml.setText("version: 1\nrules:\n  - id: " + stem + "\n    name: New rule\n"
            + "    description: Review the matching audit event.\n    enabled: true\n    severity: medium\n"
            + "    match:\n      all:\n        - field: executable\n          operator: starts_with\n          value: \"/tmp/\"\n");
        dirty = true; updating = false; status("New draft. Edit the YAML and click Save to add it to the library."); updateActions();
    }
    private boolean containsFilename(String name) {
        return snapshot != null && snapshot.documents().stream().anyMatch(d -> d.name().equalsIgnoreCase(name));
    }
    @FXML public void chooseImport() {
        if (busy) return;
        abandon(() -> {
            var chooser = new FileChooser(); chooser.setTitle("Import YAML into rule editor");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("YAML rules", "*.yaml", "*.yml"));
            var file = chooser.showOpenDialog(ruleYaml.getScene().getWindow());
            if (file != null) importDraftNow(file.toPath());
        });
    }
    /** Also used by the integration test to bypass the native OS file chooser. */
    public void importDraft(Path path) { if (!busy) abandon(() -> importDraftNow(path)); }
    private void importDraftNow(Path path) {
        execute(() -> {
            byte[] bytes;
            try (var input = Files.newInputStream(path)) { bytes = input.readNBytes(YamlRuleLoader.MAX_BYTES + 1); }
            new YamlRuleLoader().parse(path.toString(), bytes);
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        }, yaml -> {
            updating = true; libraryFiles.getSelectionModel().clearSelection(); selected = null; creating = true;
            ruleFilename.setText(path.getFileName().toString()); ruleYaml.setText(yaml); dirty = true; updating = false;
            status("Imported draft. Choose an unused filename and unique rule IDs, then Save. Existing files are edited by selecting them on the left.");
        }, "Reading and validating imported file…");
    }
    @FXML public void saveDraft() { saveDraft(() -> {}); }
    private void saveDraft(Runnable after) {
        if (busy || snapshot == null || (!creating && selected == null)) return;
        String name = ruleFilename.getText(), yaml = ruleYaml.getText(), revision = snapshot.revision();
        boolean newFile = creating;
        execute(() -> library.save(name, yaml, revision, newFile), next -> {
            apply(next, name); status(summary("Saved " + name + ".", next)); after.run();
        }, "Validating and saving…");
    }
    @FXML public void deleteFile() {
        if (busy || selected == null || snapshot == null) return;
        String name = selected.name();
        var answer = confirm("Delete rule file?", "Delete " + name + " from the library? This deletes the file on disk.", ButtonType.YES, ButtonType.CANCEL);
        if (answer != ButtonType.YES) return;
        String revision = snapshot.revision();
        execute(() -> library.delete(name, revision), next -> {
            apply(next, null); status(summary("Deleted " + name + ".", next));
        }, "Deleting rule file…");
    }
    @FXML public void refreshFiles() { if (!busy) abandon(this::refreshNow); }
    private void refreshNow() {
        String selection = selected == null ? null : selected.name();
        execute(library::refresh, next -> {
            apply(next, selection); status(summary("Library refreshed.", next));
        }, "Reading rule library…");
    }
    private String summary(String action, RuleLibrary.Snapshot next) {
        return action + (next.healthy() ? (next.documents().isEmpty() ? " No rules available." : " Rules are active. Run analysis again.")
            : " Detection is disabled until all library errors are repaired:\n" + String.join("\n", next.problems()));
    }
    private void abandon(Runnable action) {
        if (!dirty) { action.run(); return; }
        var save = new ButtonType("Save", ButtonBar.ButtonData.YES);
        var discard = new ButtonType("Discard", ButtonBar.ButtonData.NO);
        var answer = confirm("Unsaved YAML changes", "Save this draft before continuing?", save, discard, ButtonType.CANCEL);
        if (answer == save) saveDraft(action);
        else if (answer == discard) action.run();
    }
    private ButtonType confirm(String title, String message, ButtonType... buttons) {
        var dialog = new Alert(Alert.AlertType.CONFIRMATION, message, buttons);
        dialog.setTitle(title); dialog.setHeaderText(title); dialog.initOwner(ruleYaml.getScene().getWindow());
        dialog.getDialogPane().getStylesheets().addAll(ruleYaml.getScene().getStylesheets());
        dialog.getDialogPane().getStyleClass().add("audit-dialog");
        return dialog.showAndWait().orElse(ButtonType.CANCEL);
    }
    @FXML public void requestClose() {
        if (busy) { status("Wait for the current file operation to finish before closing."); return; }
        abandon(() -> { closing = true; ((Stage) ruleYaml.getScene().getWindow()).close(); });
    }
    private <T> void execute(Callable<T> operation, Consumer<T> succeeded, String message) {
        if (closed || busy) return;
        busy = true; status(message); updateActions();
        var task = new Task<T>() { @Override protected T call() throws Exception { return operation.call(); } };
        task.setOnSucceeded(e -> {
            if (closed) return;
            busy = false; succeeded.accept(task.getValue()); updateActions();
        });
        task.setOnFailed(e -> {
            if (closed) return;
            busy = false; status("Operation failed: " + task.getException().getMessage() + "\nYour draft has been kept."); updateActions();
        });
        worker.submit(task);
    }
    private void status(String message) { editorStatus.setText(message); editorStatus.positionCaret(0); }
    private void updateActions() {
        if (newRuleButton == null) return;
        boolean unavailable = busy || closed || snapshot == null;
        newRuleButton.setDisable(unavailable); importRuleButton.setDisable(unavailable);
        saveRuleButton.setDisable(unavailable || !dirty || (!creating && selected == null));
        deleteRuleButton.setDisable(unavailable || selected == null);
        refreshRulesButton.setDisable(busy || closed); closeEditorButton.setDisable(busy || closed);
        libraryFiles.setDisable(busy || closed); ruleYaml.setDisable(unavailable || (!creating && selected == null));
        ruleFilename.setDisable(unavailable || (!creating && selected == null)); ruleFilename.setEditable(!unavailable && creating);
        draftState.setText(dirty ? "Unsaved changes" : selected == null ? "Select a file or create a new rule" : "Saved file");
    }
    public boolean isBusy() { return busy; }
    public boolean isDirty() { return dirty; }
    public RuleLibrary.Snapshot currentSnapshot() { return snapshot; }
    @Override public void close() { closed = true; worker.shutdownNow(); }
}
