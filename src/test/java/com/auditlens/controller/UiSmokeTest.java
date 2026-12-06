package com.auditlens.controller;

import com.auditlens.api.EventRow;
import com.auditlens.api.AnalysisGateway;
import com.auditlens.api.EventFilter;
import com.auditlens.api.ImportSession;
import com.auditlens.api.SessionStatistics;
import com.auditlens.integration.IntegratedAnalysisGateway;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CountDownLatch;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/** Explicit opt-in: mvn -Pui-tests test. Monocle supplies the headless JavaFX screen. */
@EnabledIfSystemProperty(named = "auditlens.uiTests", matches = "true")
class UiSmokeTest {
    @TempDir Path ruleLibraryDirectory;
    private Scene scene;
    private Stage stage;
    private MainController controller;

    @Test void userWorkflowsAndFxmlRunOnRealJavaFxToolkit() throws Exception {
        String oldRuleDirectory = System.getProperty("auditlens.rulesDir");
        System.setProperty("auditlens.rulesDir", ruleLibraryDirectory.toString());
        var uncaught = new java.util.concurrent.CopyOnWriteArrayList<Throwable>();
        var startup = new CompletableFuture<Void>();
        Platform.startup(() -> {
            Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> uncaught.add(error));
            Platform.setImplicitExit(false); startup.complete(null);
        });
        startup.get(10, TimeUnit.SECONDS);
        try {
            fx(() -> {
                var loader = new FXMLLoader(getClass().getResource("/com/auditlens/view/main.fxml"));
                scene = new Scene(loader.load(), 1440, 900);
                scene.getStylesheets().add(getClass().getResource("/com/auditlens/theme/auditlens.css").toExternalForm());
                controller = loader.getController(); controller.configure(new IntegratedAnalysisGateway());
                stage = new Stage(); stage.setScene(scene); stage.show(); controller.installShortcuts(scene);
                controller.loadDemo(); return null;
            });
            awaitImport();
            fx(() -> {
                assertEquals("Auditd Parser", ((Label) scene.lookup(".brand")).getText());
                assertEquals(32, table().getItems().size());
                assertEquals(controller.currentSession().domainEvents(), controller.currentEvents());
                assertEquals("32", label("eventsMetric").getText());
                assertEquals("81 valid records", label("recordsMetric").getText());
                assertEquals("3", label("diagnosticsMetric").getText());
                assertFalse(button("detailsButton").isDisabled());
                snapshot("events.png");
                return null;
            });
            fx(() -> {
                ((TextField) scene.lookup("#searchField")).setText("shadow");
                ((ComboBox<?>) scene.lookup("#categoryFilter")).getSelectionModel().select(1);
                ((ComboBox<?>) scene.lookup("#outcomeFilter")).getSelectionModel().select(2);
                controller.applyFilters();
                assertEquals(1, table().getItems().size());
                assertEquals(429, table().getItems().getFirst().key().serial());
                assertEquals("32", label("eventsMetric").getText());
                ((TextField) scene.lookup("#searchField")).setText("not-present-anywhere"); controller.applyFilters();
                assertTrue(table().getItems().isEmpty()); assertTrue(button("detailsButton").isDisabled());
                assertEquals("", ((TextArea) scene.lookup("#inspectorRaw")).getText());
                controller.resetFilters();
                button("statisticsNav").fire();
                assertTrue(scene.lookup("#statisticsPage").isVisible());
                snapshot("statistics.png");
                button("diagnosticsNav").fire();
                assertTrue(scene.lookup("#diagnosticsPage").isVisible());
                var issues = (TableView<?>) scene.lookup("#issuesTable");
                assertEquals(3, issues.getItems().size()); issues.getSelectionModel().selectFirst();
                assertTrue(((TextArea) scene.lookup("#issueRaw")).getText().contains("not-a-time"));
                snapshot("diagnostics.png");
                controller.showEvents(); controller.openDetails();
                var details = Window.getWindows().stream().filter(w -> w != stage && w.isShowing()).findFirst().orElseThrow();
                assertTrue(((TextArea) details.getScene().lookup("#rawArea")).getText().contains("type=EXECVE"));
                snapshot(details.getScene(), "details.png");
                details.hide();
                return null;
            });
            fx(() -> { stage.setWidth(1100); stage.setHeight(720); return null; });
            // A later pulse applies native resize events before we inspect the smaller layout.
            Thread.sleep(180);
            fx(() -> {
                assertTrue(scene.getWidth() <= 1100, "Compact viewport actually resized");
                assertTrue(scene.lookup("#openButton").getBoundsInParent().getWidth() > 60);
                snapshot("compact.png");
                controller.clearWorkspace(); assertNull(controller.currentSession());
                assertTrue(controller.currentEvents().isEmpty());
                assertTrue(table().getItems().isEmpty());
                assertEquals("0", label("eventsMetric").getText());
                assertEquals("", ((TextArea) scene.lookup("#issueRaw")).getText());
                snapshot("empty.png");
                controller.loadPath(Path.of("samples/grouping.log")); return null;
            });
            awaitImport();
            fx(() -> { assertEquals(3, table().getItems().size()); controller.loadPath(Path.of("samples/does-not-exist.log")); return null; });
            awaitImport();
            fx(() -> {
                assertEquals(3, table().getItems().size());
                assertEquals("grouping.log", controller.currentSession().name());
                assertEquals(3, controller.currentEvents().size());
                assertFalse(button("openButton").isDisabled());
                assertFalse(button("clearButton").isDisabled());
                return null;
            });
            // Hold a completed worker result before its callback to prove active data cannot leak.
            var held = new HeldGateway(false);
            var oldEvents = fx(() -> controller.currentEvents());
            var oldSession = fx(() -> controller.currentSession());
            fx(() -> { controller.configure(held); controller.loadDemo(); return null; });
            assertTrue(held.prepared.await(10, TimeUnit.SECONDS));
            try {
                fx(() -> {
                    assertTrue(controller.isBusy());
                    assertEquals(oldEvents, controller.currentEvents());
                    assertSame(oldSession, controller.currentSession());
                    assertTrue(button("openButton").isDisabled()); assertTrue(button("clearButton").isDisabled());
                    assertTrue(button("demoButton").isDisabled());
                    controller.clearWorkspace(); controller.loadDemo(); controller.loadPath(Path.of("samples/empty.log"));
                    assertEquals(oldEvents, controller.currentEvents());
                    return null;
                });
            } finally { held.release.countDown(); }
            awaitImport();
            fx(() -> {
                assertEquals(32, controller.currentEvents().size());
                assertEquals(controller.currentSession().domainEvents(), controller.currentEvents());
                assertEquals(32, table().getItems().size());
                return null;
            });
            // A failure after preparation must retain the entire prior repository and session.
            var failed = new HeldGateway(true);
            var beforeFailure = fx(() -> controller.currentSession());
            fx(() -> { controller.configure(failed); controller.loadDemo(); return null; });
            assertTrue(failed.prepared.await(10, TimeUnit.SECONDS));
            failed.release.countDown(); awaitImport();
            fx(() -> {
                assertSame(beforeFailure, controller.currentSession());
                assertEquals(beforeFailure.domainEvents(), controller.currentEvents());
                assertFalse(button("openButton").isDisabled());
                controller.configure(new IntegratedAnalysisGateway());
                controller.loadPath(Path.of("samples/empty.log")); return null;
            });
            awaitImport();
            fx(() -> {
                assertTrue(controller.currentEvents().isEmpty()); assertTrue(table().getItems().isEmpty());
                assertEquals("empty.log", controller.currentSession().name());
                controller.loadPath(Path.of("samples/malformed.log")); return null;
            });
            awaitImport();
            fx(() -> {
                assertTrue(controller.currentEvents().isEmpty());
                assertEquals(2, controller.currentSession().issues().size()); return null;
            });
            // M3: the real parser -> assembler -> domain services -> TableView path.
            fx(() -> { controller.loadPath(Path.of("src/test/resources/reference/reference-small.log")); return null; });
            awaitImport();
            fx(() -> {
                assertEquals(3, table().getItems().size());
                assertEquals(10, controller.currentSession().validRecords());
                assertEquals(controller.currentSession().domainEvents(), controller.currentEvents());
                assertEquals("3", label("eventsMetric").getText());
                ((ComboBox<?>) scene.lookup("#outcomeFilter")).getSelectionModel().select(2);
                controller.applyFilters();
                assertEquals(1, table().getItems().size());
                assertEquals("3", label("eventsMetric").getText());
                controller.resetFilters();
                assertEquals(3, table().getItems().size());
                return null;
            });
            // Exercise the shipped >2 MiB fixture through the asynchronous UI boundary.
            {
                var large = Path.of("samples/demo-audit-large.log");
                var memory = java.lang.management.ManagementFactory.getMemoryMXBean();
                long heapBefore = memory.getHeapMemoryUsage().getUsed();
                long begin = System.nanoTime();
                fx(() -> { controller.loadPath(large); assertTrue(controller.isBusy()); return null; });
                // Successfully processing this callback while loading demonstrates off-thread work.
                assertEquals("responsive", fx(() -> "responsive"));
                awaitImport();
                fx(() -> {
                    assertEquals(8_192, table().getItems().size());
                    assertEquals(8_192, controller.currentEvents().size());
                    assertEquals(controller.currentSession().domainEvents(), controller.currentEvents());
                    assertEquals("768", label("diagnosticsMetric").getText());
                    assertEquals("20,736 valid records", label("recordsMetric").getText());
                    table().applyCss(); table().layout();
                    var scrollbar = (ScrollBar) table().lookup(".scroll-bar:vertical");
                    assertTrue(scrollbar.isVisible());
                    assertTrue(scrollbar.getWidth() >= 18, "Scrollbar remains easy to grab");
                    assertTrue(scrollbar.lookup(".thumb").getBoundsInParent().getHeight() >= 24,
                        "Large datasets retain a visible scrollbar handle");
                    scrollbar.setValue(scrollbar.getMax()); table().layout();
                    assertTrue(table().lookupAll(".table-row-cell").stream()
                        .anyMatch(node -> node instanceof TableRow<?> row && !row.isEmpty() && row.getIndex() == 8_191),
                        "Dragging the scrollbar to its end reaches the final event");
                    scrollbar.setValue(scrollbar.getMin()); table().layout();
                    assertTrue(table().lookupAll(".table-row-cell").stream()
                        .anyMatch(node -> node instanceof TableRow<?> row && !row.isEmpty() && row.getIndex() == 0),
                        "Scrollbar can return to the first event");
                    snapshot("event-scrollbar-large.png");
                    return null;
                });
                System.out.printf("Large fixture UI import: 20,736 records / 8,192 events in %.3f s%n", (System.nanoTime() - begin) / 1e9);
                System.out.printf("Observed JVM heap before/after import: %.1f / %.1f MiB (not peak or retained-only memory)%n",
                    heapBefore / 1048576.0, memory.getHeapMemoryUsage().getUsed() / 1048576.0);
            }
            // YAML detection through the real asynchronous controller and included FXML page.
            fx(() -> { controller.loadPath(Path.of("samples/detection-demo.log")); return null; });
            awaitImport();
            fx(() -> {
                controller.showAlerts(); controller.alertsController().loadRules(Path.of("samples/detection-rules.yaml"));
                return null;
            });
            awaitDetection();
            fx(() -> {
                assertEquals(2, controller.alertsController().currentRules().rules().size());
                assertNull(controller.alertsController().currentReport());
                assertFalse(button("runAnalysisButton").isDisabled());
                ((TextField) scene.lookup("#searchField")).setText("no-such-value"); controller.applyFilters();
                assertTrue(table().getItems().isEmpty());
                button("runAnalysisButton").fire(); return null;
            });
            awaitDetection();
            var completedReport = fx(() -> controller.alertsController().currentReport());
            fx(() -> {
                assertEquals(2, completedReport.findings().size());
                assertEquals(5, completedReport.findings().getFirst().matchedEventCount());
                assertTrue(label("analysisLabel").getText().startsWith("Analysis complete"));
                button("evidenceDetailsButton").fire();
                var details = Window.getWindows().stream().filter(w -> w != stage && w.isShowing()
                    && w.getScene().lookup("#rawArea") != null).findFirst().orElseThrow();
                assertTrue(((TextArea) details.getScene().lookup("#rawArea")).getText().contains("acct=\"alice\""));
                details.hide();
                // Evidence navigation must work with a sort order and conflicting event filters.
                table().getColumns().get(0).setSortType(TableColumn.SortType.DESCENDING);
                table().getSortOrder().setAll(table().getColumns().get(0));
                button("evidenceEventsButton").fire();
                assertEquals(8, table().getItems().size());
                assertEquals(1001, table().getSelectionModel().getSelectedItem().key().serial());
                controller.showAlerts();
                stage.setWidth(1440); stage.setHeight(900); return null;
            });
            Thread.sleep(180);
            fx(() -> { snapshot("alerts.png"); return null; });
            var invalidRules = Path.of("target", "invalid-rules.yaml");
            Files.writeString(invalidRules, "version: 99\nrules: []\n");
            fx(() -> { controller.alertsController().loadRules(invalidRules); return null; });
            awaitDetection();
            fx(() -> {
                assertSame(completedReport, controller.alertsController().currentReport());
                assertTrue(label("analysisLabel").getText().contains("Rule load failed"));
                assertEquals(2, controller.alertsController().currentRules().rules().size());
                controller.alertsController().runAnalysis(); controller.alertsController().cancelAnalysis();
                assertSame(completedReport, controller.alertsController().currentReport());
                assertFalse(controller.alertsController().isBusy());
                controller.alertsController().loadRules(Path.of("samples/detection-rules.yaml")); return null;
            });
            awaitDetection();
            fx(() -> {
                assertSame(completedReport, controller.alertsController().currentReport(), "Reloading unchanged library preserves completed results");
                controller.alertsController().runAnalysis(); return null;
            });
            awaitDetection();
            fx(() -> { stage.setWidth(1100); stage.setHeight(720); return null; });
            Thread.sleep(180);
            fx(() -> {
                snapshot("alerts-compact.png");
                var split = scene.lookup("#findingsTable").getParent();
                while (!(split instanceof SplitPane)) split = split.getParent();
                assertTrue(button("evidenceDetailsButton").localToScene(button("evidenceDetailsButton").getBoundsInLocal()).getMaxY()
                    <= split.localToScene(split.getBoundsInLocal()).getMaxY(), "Evidence actions fit the compact viewport");
                controller.clearWorkspace();
                assertNull(controller.alertsController().currentReport());
                assertNotNull(controller.alertsController().currentRules());
                assertTrue(button("runAnalysisButton").isDisabled());
                controller.loadDemo(); return null;
            });
            awaitImport();
            fx(() -> {
                assertNull(controller.alertsController().currentReport());
                controller.alertsController().runAnalysis(); return null;
            });
            awaitDetection();
            fx(() -> {
                assertNotNull(controller.alertsController().currentReport());
                assertTrue(controller.alertsController().currentReport().findings().isEmpty()); return null;
            });
            // A valid YAML edit changes detection behavior without recompiling Java.
            var editedDirectory = Path.of("target", "edited-rules"); Files.createDirectories(editedDirectory);
            var editedRules = editedDirectory.resolve("detection-rules.yaml");
            Files.writeString(editedRules, Files.readString(Path.of("samples/detection-rules.yaml")).replace("threshold: 5", "threshold: 7"));
            fx(() -> { controller.loadPath(Path.of("samples/detection-demo.log")); return null; });
            awaitImport();
            fx(() -> { controller.alertsController().loadRules(editedRules); return null; });
            awaitDetection();
            fx(() -> { controller.alertsController().runAnalysis(); return null; });
            awaitDetection();
            fx(() -> {
                assertEquals(1, controller.alertsController().currentReport().findings().size());
                assertEquals("execution-from-temp", controller.alertsController().currentReport().findings().getFirst().ruleId());
                return null;
            });
            exerciseRuleEditor();
            capturePresentationDemo();
            var cancelled = new HeldGateway(false);
            var beforeCancel = fx(() -> controller.currentSession());
            fx(() -> { controller.configure(cancelled); controller.loadDemo(); return null; });
            assertTrue(cancelled.prepared.await(10, TimeUnit.SECONDS));
            fx(() -> { controller.close(); return null; });
            cancelled.release.countDown(); awaitImport();
            fx(() -> {
                assertSame(beforeCancel, controller.currentSession());
                assertEquals(beforeCancel.domainEvents(), controller.currentEvents()); return null;
            });
            assertTrue(uncaught.isEmpty(), () -> "Uncaught JavaFX error: " + uncaught);
        } finally {
            fx(() -> { if (controller != null) controller.close(); for (var window : java.util.List.copyOf(Window.getWindows())) window.hide(); return null; });
            Platform.exit();
            if (oldRuleDirectory == null) System.clearProperty("auditlens.rulesDir");
            else System.setProperty("auditlens.rulesDir", oldRuleDirectory);
        }
    }

    private void capturePresentationDemo() throws Exception {
        // Only the private @TempDir library is changed; the user's saved rules are untouched.
        for (var name : List.of("additional.yaml", "detection-rules.yaml", "dropped.yaml"))
            Files.delete(ruleLibraryDirectory.resolve(name));
        Files.copy(Path.of("samples/detection-rules.yaml"), ruleLibraryDirectory.resolve("default-rules.yaml"));
        Files.copy(Path.of("samples/presentation-identity-rule.yaml"), ruleLibraryDirectory.resolve("presentation-identity-rule.yaml"));
        fx(() -> { controller.alertsController().refreshLibrary(); return null; }); awaitDetection();
        fx(() -> { controller.loadPath(Path.of("samples/detection-demo-501.log")); return null; }); awaitImport();
        fx(() -> {
            assertEquals(501, controller.currentSession().events().size());
            assertEquals("201", label("authenticationMetric").getText());
            stage.setWidth(1440); stage.setHeight(900); controller.showEvents();
            table().getSortOrder().clear(); controller.resetFilters();
            table().getSelectionModel().clearSelection(); table().getSelectionModel().selectFirst(); return null;
        });
        Thread.sleep(180);
        fx(() -> {
            snapshot("presentation-events-501.png"); controller.showAlerts();
            controller.alertsController().runAnalysis(); return null;
        }); awaitDetection();
        fx(() -> {
            assertEquals(37, controller.alertsController().currentReport().findings().size());
            snapshot("presentation-alerts-501.png");
            button("editRulesButton").fire(); return null;
        }); awaitEditor();
        fx(() -> {
            selectEditorFile("presentation-identity-rule.yaml");
            snapshot(editorScene(), "presentation-rule-editor-501.png");
            editorButton("closeEditorButton").fire(); return null;
        });
    }

    private void exerciseRuleEditor() throws Exception {
        fx(() -> { button("editRulesButton").fire(); return null; });
        awaitEditor();
        fx(() -> {
            var editor = editorScene();
            assertTrue(((Stage) editor.getWindow()).isShowing());
            assertFalse(((TextField) editor.lookup("#ruleFilename")).isEditable());
            assertEquals("detection-rules.yaml", ((TextField) editor.lookup("#ruleFilename")).getText());
            var yaml = (TextArea) editor.lookup("#ruleYaml");
            yaml.setText(yaml.getText().replace("threshold: 7", "threshold: 5"));
            editorButton("saveRuleButton").fire(); return null;
        });
        awaitEditor();
        fx(() -> {
            assertNull(controller.alertsController().currentReport());
            assertFalse(controller.alertsController().editorController().isDirty());
            snapshot(editorScene(), "rule-editor.png");
            editorButton("newRuleButton").fire();
            ((TextField) editorScene().lookup("#ruleFilename")).setText("additional.yaml");
            editorButton("saveRuleButton").fire(); return null;
        });
        awaitEditor();
        assertTrue(Files.exists(ruleLibraryDirectory.resolve("additional.yaml")));
        fx(() -> {
            assertEquals(3, controller.alertsController().currentRules().rules().size());
            ((TextArea) editorScene().lookup("#ruleYaml")).setText("version: [");
            editorButton("saveRuleButton").fire(); return null;
        });
        awaitEditor();
        fx(() -> {
            assertTrue(controller.alertsController().editorController().isDirty());
            assertTrue(((TextArea) editorScene().lookup("#editorStatus")).getText().contains("Operation failed"));
            answerNextEditorDialog("Discard"); editorButton("refreshRulesButton").fire(); return null;
        });
        awaitEditor();
        assertTrue(Files.readString(ruleLibraryDirectory.resolve("additional.yaml")).contains("version: 1"));

        // Import creates an editable draft; only Save copies it into the persistent library.
        var imported = Path.of("target", "imported-rule.yml");
        Files.writeString(imported, "version: 1\nrules:\n  - id: imported-rule\n    name: Imported rule\n    severity: low\n"
            + "    match:\n      all:\n        - {field: executable, operator: starts_with, value: '/tmp/'}\n");
        fx(() -> { controller.alertsController().editorController().importDraft(imported); return null; });
        awaitEditor();
        assertFalse(Files.exists(ruleLibraryDirectory.resolve("imported-rule.yml")));
        fx(() -> { editorButton("saveRuleButton").fire(); return null; }); awaitEditor();
        assertEquals(Files.readString(imported), Files.readString(ruleLibraryDirectory.resolve("imported-rule.yml")));
        fx(() -> {
            assertEquals(4, controller.alertsController().currentRules().rules().size());
            answerNextEditorDialog("Yes"); editorButton("deleteRuleButton").fire(); return null;
        });
        awaitEditor();
        assertFalse(Files.exists(ruleLibraryDirectory.resolve("imported-rule.yml")));

        // An external edit cannot be overwritten by an older draft.
        fx(() -> {
            selectEditorFile("additional.yaml");
            var yaml = (TextArea) editorScene().lookup("#ruleYaml");
            yaml.setText(yaml.getText().replace("New rule", "Local draft")); return null;
        });
        var additional = ruleLibraryDirectory.resolve("additional.yaml");
        String external = Files.readString(additional).replace("New rule", "External edit"); Files.writeString(additional, external);
        fx(() -> { editorButton("saveRuleButton").fire(); return null; }); awaitEditor();
        assertEquals(external, Files.readString(additional));
        fx(() -> {
            assertTrue(controller.alertsController().editorController().isDirty());
            assertTrue(((TextArea) editorScene().lookup("#editorStatus")).getText().contains("changed outside"));
            answerNextEditorDialog("Cancel"); editorButton("closeEditorButton").fire();
            assertTrue(editorScene().getWindow().isShowing());
            answerNextEditorDialog("Discard"); editorButton("closeEditorButton").fire(); return null;
        });
        fx(() -> { button("refreshLibraryButton").fire(); return null; }); awaitDetection();

        // External folder drops are discovered explicitly, including invalid files that block analysis.
        Files.writeString(ruleLibraryDirectory.resolve("dropped.yaml"), Files.readString(imported).replace("imported-rule", "dropped-rule"));
        fx(() -> { button("refreshLibraryButton").fire(); return null; }); awaitDetection();
        fx(() -> {
            assertEquals(4, controller.alertsController().currentRules().rules().size());
            assertFalse(button("runAnalysisButton").isDisabled()); return null;
        });
        Files.writeString(ruleLibraryDirectory.resolve("bad.yaml"), "version: 99\nrules: []\n");
        fx(() -> { button("refreshLibraryButton").fire(); return null; }); awaitDetection();
        fx(() -> {
            assertTrue(button("runAnalysisButton").isDisabled());
            assertTrue(label("analysisLabel").getText().contains("Library invalid"));
            button("editRulesButton").fire(); return null;
        });
        awaitEditor();
        fx(() -> {
            selectEditorFile("bad.yaml"); answerNextEditorDialog("Yes"); editorButton("deleteRuleButton").fire(); return null;
        });
        awaitEditor();
        fx(() -> {
            assertFalse(button("runAnalysisButton").isDisabled());
            editorButton("closeEditorButton").fire(); return null;
        });
        // A fresh FXML/controller instance loads the saved library without any import call.
        var restarted = fx(() -> {
            var fxml = new FXMLLoader(getClass().getResource("/com/auditlens/view/alerts.fxml")); fxml.load();
            var c = fxml.<AlertsController>getController(); c.initializeLibrary(); return c;
        });
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (fx(restarted::isBusy)) { if (System.nanoTime() > deadline) fail("Restart library load timed out"); Thread.sleep(20); }
        fx(() -> { assertEquals(4, restarted.currentRules().rules().size()); restarted.close(); return null; });
        assertTrue(new com.auditlens.detection.FileRuleLibrary(ruleLibraryDirectory).refresh().healthy());
    }
    private Scene editorScene() {
        return Window.getWindows().stream().filter(w -> w.isShowing() && w.getScene() != null
            && w.getScene().lookup("#ruleYaml") != null).findFirst().orElseThrow().getScene();
    }
    private Button editorButton(String id) { return (Button) editorScene().lookup("#" + id); }
    @SuppressWarnings("unchecked") private void selectEditorFile(String name) {
        var files = (ListView<com.auditlens.detection.RuleLibrary.Document>) editorScene().lookup("#libraryFiles");
        files.getSelectionModel().select(files.getItems().stream().filter(d -> d.name().equals(name)).findFirst().orElseThrow());
    }
    private void answerNextEditorDialog(String caption) {
        Platform.runLater(() -> {
            for (var window : List.copyOf(Window.getWindows())) {
                if (!window.isShowing() || !(window.getScene().getRoot() instanceof DialogPane pane)) continue;
                var type = pane.getButtonTypes().stream().filter(b -> b.getText().equals(caption)).findFirst();
                if (type.isPresent()) { ((Button) pane.lookupButton(type.get())).fire(); return; }
            }
            fail("Expected editor dialog button: " + caption);
        });
    }
    private void awaitEditor() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (fx(() -> controller.alertsController().editorController().isBusy())) {
            if (System.nanoTime() > deadline) fail("Rule editor operation timed out"); Thread.sleep(25);
        }
    }

    private static final class HeldGateway implements AnalysisGateway {
        final CountDownLatch prepared = new CountDownLatch(1), release = new CountDownLatch(1);
        final IntegratedAnalysisGateway delegate = new IntegratedAnalysisGateway();
        final boolean fail;
        HeldGateway(boolean fail) { this.fail = fail; }
        @Override public ImportSession demo(Consumer<Progress> progress) throws Exception {
            assertFalse(Platform.isFxApplicationThread());
            var result = delegate.demo(progress);
            prepared.countDown();
            if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Test worker was not released");
            if (fail) throw new IllegalStateException("Simulated import failure after preparation");
            return result;
        }
        @Override public ImportSession load(Path path, Consumer<Progress> progress) throws Exception {
            return delegate.load(path, progress);
        }
        @Override public List<EventRow> search(ImportSession session, EventFilter filter) { return delegate.search(session, filter); }
        @Override public SessionStatistics statistics(ImportSession session) { return delegate.statistics(session); }
        @Override public String modeLabel() { return "Controlled import test"; }
    }

    private void awaitImport() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (fx(() -> controller.isBusy())) {
            if (System.nanoTime() > deadline) fail("Background import did not finish");
            Thread.sleep(25);
        }
        awaitDetection();
    }
    private void awaitDetection() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (fx(() -> controller.alertsController().isBusy())) {
            if (System.nanoTime() > deadline) fail("Background detection operation did not finish");
            Thread.sleep(25);
        }
    }
    @SuppressWarnings("unchecked") private TableView<EventRow> table() { return (TableView<EventRow>) scene.lookup("#eventTable"); }
    private Label label(String id) { return (Label) scene.lookup("#" + id); }
    private Button button(String id) { return (Button) scene.lookup("#" + id); }
    private void snapshot(String file) throws Exception { snapshot(scene, file); }
    private void snapshot(Scene target, String file) throws Exception {
        target.getRoot().applyCss(); target.getRoot().layout();
        var image = target.snapshot(null);
        var output = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < output.getHeight(); y++) for (int x = 0; x < output.getWidth(); x++)
            output.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        var directory = Path.of("target", "screenshots"); Files.createDirectories(directory);
        ImageIO.write(output, "png", directory.resolve(file).toFile());
    }
    private <T> T fx(Callable<T> action) throws Exception {
        var result = new CompletableFuture<T>();
        Platform.runLater(() -> { try { result.complete(action.call()); } catch (Throwable ex) { result.completeExceptionally(ex); } });
        return result.get(15, TimeUnit.SECONDS);
    }
}
