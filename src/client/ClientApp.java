package client;

import common.Models.User;
import common.Response;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Klienti JavaFX: dritarja e hyrjes dhe paneli sipas rolit. Çdo 3 sekonda pyet serverin për njoftime të reja. */
public class ClientApp extends Application {
    private Stage stage;
    private final ListView<String> news = new ListView<>();
    private final Label status = new Label("Gati.");
    private Timeline poller;
    private Runnable refresh;
    private Object lastVersion;   // versioni i fundit i kalendarit që kemi parë

    public static void main(String[] args) { launch(args); }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        stage.setTitle("Rezervimi i Konsultimeve me Profesorët");
        showLogin();
        stage.show();
    }

    private void showLogin() {
        TextField host = new TextField("localhost");
        TextField user = new TextField();
        PasswordField pass = new PasswordField();
        Button login = new Button("Kyçu");
        login.setDefaultButton(true);
        Label title = new Label("Rezervimi i Konsultimeve");
        title.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");
        Label hint = new Label("Provë: stud1 / stud123,  prof1 / prof123");
        hint.setStyle("-fx-text-fill: gray;");

        GridPane g = new GridPane();
        g.setHgap(8); g.setVgap(10); g.setAlignment(Pos.CENTER); g.setPadding(new Insets(30));
        g.add(title, 0, 0, 2, 1);
        g.addRow(1, new Label("Serveri:"), host);
        g.addRow(2, new Label("Përdoruesi:"), user);
        g.addRow(3, new Label("Fjalëkalimi:"), pass);
        g.add(login, 1, 4);
        g.add(hint, 0, 5, 2, 1);

        login.setOnAction(e -> {
            try {
                NetClient c = new NetClient(host.getText().trim());
                Response r = c.call("LOGIN", user.getText().trim(), pass.getText());
                if (!r.ok()) { c.close(); Ui.error(r.message()); return; }
                Ui.net = c;
                Ui.me = (User) r.data();
                showMain();
            } catch (IOException ex) {
                Ui.error("Nuk u lidh me serverin. A është nisur serveri?");
            }
        });
        stage.setScene(new Scene(g, 440, 300));
    }

    private void showMain() {
        news.getItems().clear();
        lastVersion = null;
        Node view;
        if (Ui.me.role().equals("STUDENT")) {
            StudentView v = new StudentView(news);
            view = v;
            refresh = v::refresh;
        } else {
            ProfessorView v = new ProfessorView(news);
            view = v;
            refresh = v::refresh;
        }
        Label who = new Label(Ui.me.name() + "  [" + (Ui.me.role().equals("STUDENT") ? "student" : "profesor") + "]");
        who.setStyle("-fx-font-weight: bold;");
        Button logout = new Button("Dil");
        logout.setOnAction(e -> logout());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox top = new HBox(10, who, spacer, logout);
        top.setPadding(new Insets(8, 10, 8, 10));
        BorderPane root = new BorderPane(view);
        root.setTop(top);
        root.setBottom(new HBox(status));
        stage.setScene(new Scene(root, 950, 600));

        poller = new Timeline(new KeyFrame(Duration.seconds(3), e -> poll()));
        poller.setCycleCount(Timeline.INDEFINITE);
        poller.play();
        poll();
    }

    /** Njoftimet: serveri i ruan në databazë, klienti i merr periodikisht (edhe ato që erdhën kur ishte offline).
     *  Përveç kësaj pyet për versionin e kalendarit: nëse dikush tjetër rezervoi/anuloi/publikoi, rifreskohet pamja. */
    private void poll() {
        try {
            Response r = Ui.net.call("NEWS");
            List<String> items = Ui.list(r);
            boolean changed = false;
            if (r.ok() && !items.isEmpty()) {
                for (String m : items)
                    news.getItems().add(0, LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")) + "  " + m);
                status.setText("Njoftim i ri: " + items.get(items.size() - 1));
                changed = true;
            }
            Response v = Ui.net.call("VERSION");
            if (v.ok() && !v.data().equals(lastVersion)) {
                if (lastVersion != null) changed = true;   // herën e parë vetëm e mbajmë mend versionin
                lastVersion = v.data();
            }
            if (changed) refresh.run();
        } catch (IOException ex) {
            status.setText("Lidhja me serverin u humb.");
            poller.stop();
        }
    }

    private void logout() {
        poller.stop();
        Ui.net.close();
        showLogin();
    }

    @Override
    public void stop() {
        if (Ui.net != null) Ui.net.close();
    }
}
