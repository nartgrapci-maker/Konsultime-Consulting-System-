package client;

import common.Models.Slot;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/** Kalendari: një kolonë për çdo ditë; çdo termin është buton (jeshil = i lirë, i kuq = i rezervuar). */
public class CalendarView extends ScrollPane {
    private static final String[] DAYS = {"E hënë", "E martë", "E mërkurë", "E enjte", "E premte", "E shtunë", "E diel"};
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final HBox days = new HBox(12);
    private final Consumer<Slot> onClick;

    public CalendarView(Consumer<Slot> onClick) {
        this.onClick = onClick;
        days.setPadding(new Insets(10));
        setContent(days);
        setFitToHeight(true);
    }

    public void show(List<Slot> slots) {
        days.getChildren().clear();
        Map<LocalDate, VBox> columns = new TreeMap<>();
        for (Slot s : slots) {
            VBox col = columns.computeIfAbsent(s.start().toLocalDate(), d -> {
                VBox v = new VBox(6);
                v.setMinWidth(160);
                Label title = new Label(DAYS[d.getDayOfWeek().getValue() - 1] + "\n" + d.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")));
                title.setStyle("-fx-font-weight: bold;");
                v.getChildren().add(title);
                return v;
            });
            Button b = new Button(s.start().format(HM) + " - " + s.end().format(HM) + "\n" + s.professor());
            b.setMaxWidth(Double.MAX_VALUE);
            b.setStyle("-fx-background-color: " + (s.booked() ? "#ff9a9a" : "#8fe3a1") + ";");
            b.setOnAction(e -> onClick.accept(s));
            col.getChildren().add(b);
        }
        days.getChildren().addAll(columns.values());
    }
}
