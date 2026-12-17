package client;

import common.Models.Booking;
import common.Models.Slot;
import common.Response;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

/** Ndërfaqja e studentit: kalendari (rezervim me klik), rezervimet e mia, njoftimet. */
public class StudentView extends TabPane {
    private final CalendarView calendar = new CalendarView(this::onSlot);
    private final TableView<Booking> table = new TableView<>();

    public StudentView(ListView<String> news) {
        // Tab 1: kalendari
        Button refresh = new Button("Rifresko");
        refresh.setOnAction(e -> refresh());
        VBox cal = new VBox(8, new HBox(15, refresh, new Label("Jeshile = e lirë (kliko për ta rezervuar)   |   E kuqe = e rezervuar")), calendar);
        cal.setPadding(new Insets(10));
        VBox.setVgrow(calendar, Priority.ALWAYS);

        // Tab 2: rezervimet e mia
        table.getColumns().addAll(
                Ui.<Booking>col("Profesori", Booking::professor, 220),
                Ui.<Booking>col("Koha", b -> b.start().format(Ui.DT), 160),
                Ui.<Booking>col("Statusi", b -> Ui.status(b.status()), 120));
        Button cancel = new Button("Anulo");
        Button change = new Button("Ndrysho terminin");
        cancel.setOnAction(e -> cancel());
        change.setOnAction(e -> change());
        VBox mine = new VBox(8, new HBox(8, cancel, change), table);
        mine.setPadding(new Insets(10));
        VBox.setVgrow(table, Priority.ALWAYS);

        getTabs().addAll(Ui.tab("Kalendari", cal), Ui.tab("Rezervimet e mia", mine), Ui.tab("Njoftimet", news));
        refresh();
    }

    public void refresh() {
        Response r = Ui.call("SLOTS");
        if (r != null) calendar.show(Ui.<Slot>list(r));
        r = Ui.call("BOOKINGS");
        if (r != null) table.setItems(FXCollections.observableArrayList(Ui.<Booking>list(r)));
    }

    private void onSlot(Slot s) {
        if (s.booked()) { Ui.info("Ky termin është i rezervuar."); return; }
        if (Ui.confirm("Të rezervohet termini te " + s.professor() + " më " + s.start().format(Ui.DT) + "?")) {
            Response r = Ui.call("BOOK", s.id());
            if (r != null) { Ui.info(r.message()); refresh(); }
        }
    }

    private void cancel() {
        Booking b = table.getSelectionModel().getSelectedItem();
        if (b == null) { Ui.error("Zgjidhni një rezervim."); return; }
        if (Ui.confirm("Të anulohet rezervimi?")) {
            Response r = Ui.call("CANCEL", b.id());
            if (r != null) { Ui.info(r.message()); refresh(); }
        }
    }

    private void change() {
        Booking b = table.getSelectionModel().getSelectedItem();
        if (b == null) { Ui.error("Zgjidhni një rezervim."); return; }
        Response r = Ui.call("SLOTS");
        if (r == null) return;
        List<Slot> free = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (Slot s : Ui.<Slot>list(r))
            if (!s.booked()) { free.add(s); labels.add(s.professor() + " - " + s.start().format(Ui.DT)); }
        if (free.isEmpty()) { Ui.info("Nuk ka terminë të lirë."); return; }
        ChoiceDialog<String> d = new ChoiceDialog<>(labels.get(0), labels);
        d.setHeaderText(null);
        d.setContentText("Termini i ri:");
        d.showAndWait().ifPresent(choice -> {
            Response rr = Ui.call("CHANGE", b.id(), free.get(labels.indexOf(choice)).id());
            if (rr != null) { Ui.info(rr.message()); refresh(); }
        });
    }
}
