package com.auditlens.controller;

import com.auditlens.api.EventRow;
import com.auditlens.demo.PreviewAnalysisGateway;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Explicit opt-in: mvn -Pui-tests test. Monocle supplies the headless JavaFX screen. */
@EnabledIfSystemProperty(named = "auditlens.uiTests", matches = "true")
class UiSmokeTest {
    private Scene scene;
    private Stage stage;
    private MainController controller;

    @Test void userWorkflowsAndFxmlRunOnRealJavaFxToolkit() throws Exception {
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
                controller = loader.getController(); controller.configure(new PreviewAnalysisGateway());
                stage = new Stage(); stage.setScene(scene); stage.show(); controller.installShortcuts(scene);
                controller.loadDemo(); return null;
            });
            awaitImport();
            fx(() -> {
                assertEquals(32, table().getItems().size());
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
                assertFalse(button("openButton").isDisabled());
                assertFalse(button("clearButton").isDisabled());
                return null;
            });
            // Representative-size import checks the UI boundary, not just the parser in isolation.
            var large = Files.createTempFile("auditlens-ui-10000-", ".log");
            try {
                var lines = new StringBuilder();
                for (int i = 0; i < 10_000; i++) lines.append("type=USER_AUTH msg=audit(1792483200.125:")
                    .append(i).append("): acct=alice res=success\n");
                Files.writeString(large, lines);
                long begin = System.nanoTime();
                fx(() -> { controller.loadPath(large); assertTrue(controller.isBusy()); return null; });
                // Successfully processing this callback while loading demonstrates off-thread work.
                assertEquals("responsive", fx(() -> "responsive"));
                awaitImport();
                fx(() -> { assertEquals(10_000, table().getItems().size()); return null; });
                System.out.printf("Representative UI import: 10,000 records/events in %.3f s%n", (System.nanoTime() - begin) / 1e9);
            } finally { Files.deleteIfExists(large); }
            assertTrue(uncaught.isEmpty(), () -> "Uncaught JavaFX error: " + uncaught);
        } finally {
            fx(() -> { if (controller != null) controller.close(); for (var window : java.util.List.copyOf(Window.getWindows())) window.hide(); return null; });
            Platform.exit();
        }
    }

    private void awaitImport() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (fx(() -> controller.isBusy())) {
            if (System.nanoTime() > deadline) fail("Background import did not finish");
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
