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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/** Ndërfaqja e profesorit: publikon terminë, i shqyrton rezervimet, sheh raportin dhe evidencën. */
public class ProfessorView extends TabPane {
    private final CalendarView calendar = new CalendarView(this::onSlot);
    private final TableView<Booking> table = new TableView<>();
    private final TextArea report = new TextArea();

    public ProfessorView(ListView<String> news) {
        // Tab 1: publikimi + kalendari
        DatePicker date = new DatePicker(LocalDate.now().plusDays(1));
        TextField time = new TextField("10:00");
        time.setPrefWidth(70);
        TextField minutes = new TextField("30");
        minutes.setPrefWidth(50);
        Button publish = new Button("Publiko");
        publish.setOnAction(e -> {
            try {
                LocalDateTime start = LocalDateTime.of(date.getValue(), LocalTime.parse(time.getText().trim()));
                Response r = Ui.call("PUBLISH", start, Integer.parseInt(minutes.getText().trim()));
                if (r != null) { Ui.info(r.message()); refresh(); }
            } catch (RuntimeException ex) {
                Ui.error("Kontrolloni datën, orën (HH:mm) dhe minutat.");
            }
        });
        VBox cal = new VBox(8,
                new HBox(8, new Label("Data:"), date, new Label("Ora:"), time, new Label("Minuta:"), minutes, publish),
                new Label("Jeshile = e lirë (kliko për ta fshirë)   |   E kuqe = e rezervuar (shih skedën Rezervimet)"),
                calendar);
        cal.setPadding(new Insets(10));
        VBox.setVgrow(calendar, Priority.ALWAYS);

        // Tab 2: rezervimet
        table.getColumns().addAll(
                Ui.<Booking>col("Studenti", Booking::student, 200),
                Ui.<Booking>col("Koha", b -> b.start().format(Ui.DT), 160),
                Ui.<Booking>col("Statusi", b -> Ui.status(b.status()), 120));
        Button confirm = new Button("Konfirmo");
        Button reject = new Button("Refuzo");
        Button cancel = new Button("Anulo");
        confirm.setOnAction(e -> act("CONFIRM"));
        reject.setOnAction(e -> act("REJECT"));
        cancel.setOnAction(e -> act("CANCEL"));
        VBox bookings = new VBox(8, new HBox(8, confirm, reject, cancel), table);
        bookings.setPadding(new Insets(10));
        VBox.setVgrow(table, Priority.ALWAYS);

        // Tab 3: raporti + evidenca
        report.setEditable(false);
        VBox rep = new VBox(8, report);
        rep.setPadding(new Insets(10));
        VBox.setVgrow(report, Priority.ALWAYS);

        getTabs().addAll(Ui.tab("Terminët e mi", cal), Ui.tab("Rezervimet", bookings),
                Ui.tab("Raporte dhe evidencë", rep), Ui.tab("Njoftimet", news));
        refresh();
    }

    public void refresh() {
        Response r = Ui.call("SLOTS", Ui.me.id());
        if (r != null) calendar.show(Ui.<Slot>list(r));
        r = Ui.call("BOOKINGS");
        if (r != null) table.setItems(FXCollections.observableArrayList(Ui.<Booking>list(r)));
        r = Ui.call("REPORT");
        String text = r == null ? "" : "RAPORTI\n" + r.data();
        r = Ui.call("AUDIT");
        if (r != null) text += "\n\nVEPRIMET E MIA TË FUNDIT\n" + String.join("\n", Ui.<String>list(r));
        report.setText(text);
    }

    private void onSlot(Slot s) {
        if (s.booked()) { Ui.info("Ky termin është i rezervuar. Shqyrtojeni te skeda Rezervimet."); return; }
        if (Ui.confirm("Të fshihet termini " + s.start().format(Ui.DT) + "?")) {
            Response r = Ui.call("DELETE", s.id());
            if (r != null) refresh();
        }
    }

    private void act(String action) {
        Booking b = table.getSelectionModel().getSelectedItem();
        if (b == null) { Ui.error("Zgjidhni një rezervim."); return; }
        Response r = Ui.call(action, b.id());
        if (r != null) { Ui.info(r.message()); refresh(); }
    }
}
