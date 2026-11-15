package com.auditlens.controller;

import com.auditlens.api.EventRow;
import com.auditlens.view.ViewComponents;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public final class EventDetailController {
    @FXML private Label titleLabel, keyLabel, summaryLabel, recordsLabel, copiedLabel;
    @FXML private TextArea rawArea;
    @FXML private VBox fieldsBox;
    private EventRow event;

    public void setEvent(EventRow event) {
        this.event = event;
        titleLabel.setText(event.category().label() + " / #" + event.key().serial());
        keyLabel.setText(event.key().display() + "  ·  UTC");
        summaryLabel.setText(event.summary());
        fieldsBox.getChildren().setAll(
            ViewComponents.field("Outcome", event.outcome().label()),
            ViewComponents.field("User / identity", event.user()),
            ViewComponents.field("Process / executable", event.process()));
        event.fields().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey())
            .forEach(f -> fieldsBox.getChildren().add(ViewComponents.field(f.getKey(), f.getValue())));
        rawArea.setText(event.rawText());
        ViewComponents.resetScroll(rawArea);
        recordsLabel.setText(event.records().size() + " original records · source lines " +
            event.records().stream().map(r -> Integer.toString(r.lineNumber())).collect(java.util.stream.Collectors.joining(", ")));
        copiedLabel.setText("");
    }
    @FXML private void copyRaw() {
        if (event == null) return;
        var content = new ClipboardContent(); content.putString(event.rawText());
        Clipboard.getSystemClipboard().setContent(content);
        copiedLabel.setText("Copied to clipboard");
    }
    @FXML private void close() { ((Stage) titleLabel.getScene().getWindow()).close(); }
}
