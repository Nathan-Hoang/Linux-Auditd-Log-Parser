package com.auditlens.app;

import com.auditlens.controller.MainController;
import com.auditlens.demo.PreviewAnalysisGateway;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

public final class AuditLensApp extends Application {
    private MainController controller;
    @Override public void start(Stage stage) throws Exception {
        var loader = new FXMLLoader(AuditLensApp.class.getResource("/com/auditlens/view/main.fxml"));
        var root = loader.<javafx.scene.Parent>load();
        controller = loader.getController();
        // Replace this one injection with the team's AnalysisGateway adapter.
        controller.configure(new PreviewAnalysisGateway());
        var scene = new Scene(root, 1440, 900);
        scene.getStylesheets().add(AuditLensApp.class.getResource("/com/auditlens/theme/auditlens.css").toExternalForm());
        stage.setTitle("AuditLens — Linux Auditd Analyzer");
        stage.setMinWidth(1100); stage.setMinHeight(720);
        stage.setScene(scene);
        controller.installShortcuts(scene);
        stage.show();
        if (!getParameters().getRaw().contains("--empty")) controller.loadDemo();
    }
    @Override public void stop() { if (controller != null) controller.close(); }
    public static void main(String[] args) { launch(args); }
}
