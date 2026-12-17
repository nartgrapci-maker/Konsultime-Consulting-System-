package client;

import common.Models.User;
import common.Response;
import javafx.beans.property.SimpleStringProperty;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.Region;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Function;

/** Ndihmëse të përbashkëta të GUI-t: lidhja aktive, përdoruesi, dialogë, kolona. */
final class Ui {
    private Ui() {}

    static NetClient net;   // lidhja aktive me serverin
    static User me;         // përdoruesi i kyçur
    static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    /** Thirr serverin. Kthen përgjigjen OK, ose null (pasi shfaq gabimin). */
    static Response call(String action, Object... args) {
        try {
            Response r = net.call(action, args);
            if (r.ok()) return r;
            error(r.message());
        } catch (IOException e) {
            error("Lidhja me serverin dështoi: " + e.getMessage());
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    static <T> List<T> list(Response r) { return (List<T>) r.data(); }

    private static Alert alert(Alert.AlertType type, String msg, ButtonType... buttons) {
        Alert a = new Alert(type, msg, buttons);
        a.setHeaderText(null);
        a.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);   // teksti nuk pritet
        return a;
    }

    static void info(String msg) { alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK).show(); }
    static void error(String msg) { alert(Alert.AlertType.ERROR, msg, ButtonType.OK).show(); }

    static boolean confirm(String msg) {
        return alert(Alert.AlertType.CONFIRMATION, msg, ButtonType.YES, ButtonType.NO)
                .showAndWait().orElse(ButtonType.NO) == ButtonType.YES;
    }

    static Tab tab(String title, Node content) {
        Tab t = new Tab(title, content);
        t.setClosable(false);
        return t;
    }

    static <S> TableColumn<S, String> col(String title, Function<S, String> f, int width) {
        TableColumn<S, String> c = new TableColumn<>(title);
        c.setCellValueFactory(cd -> new SimpleStringProperty(f.apply(cd.getValue())));
        c.setPrefWidth(width);
        return c;
    }

    static String status(String s) {
        return switch (s) {
            case "PENDING" -> "Në pritje";
            case "CONFIRMED" -> "Konfirmuar";
            case "CANCELLED" -> "Anuluar";
            case "REJECTED" -> "Refuzuar";
            default -> s;
        };
    }
}
