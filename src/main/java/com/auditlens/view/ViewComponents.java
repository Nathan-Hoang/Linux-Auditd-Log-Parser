package com.auditlens.view;

import com.auditlens.api.EventOutcome;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;

public final class ViewComponents {
    private ViewComponents() { }
    public static VBox field(String caption, String value) {
        var heading = new Label(caption.toUpperCase(java.util.Locale.ROOT));
        heading.getStyleClass().add("eyebrow");
        var text = new Label(value == null || value.isBlank() ? "Unknown" : value);
        text.setWrapText(true);
        text.setMaxWidth(Double.MAX_VALUE);
        text.getStyleClass().add("field-value");
        var box = new VBox(4, heading, text);
        box.setMinWidth(0);
        return box;
    }
    public static void styleOutcome(Label label, EventOutcome outcome) {
        label.getStyleClass().removeAll("success", "failure", "unknown");
        label.getStyleClass().add(outcome.name().toLowerCase(java.util.Locale.ROOT));
        label.setText(switch (outcome) { case SUCCESS -> "✓  Success"; case FAILURE -> "×  Failure"; case UNKNOWN -> "—  Unknown"; });
    }
    public static void resetScroll(TextArea text) { text.setScrollTop(0); text.setScrollLeft(0); }
}
