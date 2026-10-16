package com.study.english.ui;

import com.study.english.AppServices;
import com.study.english.ServerApiClient;
import com.study.english.TextToSpeechHelper;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Secondary tool: look up a word (phonetics, meaning) and practise saying any text. */
public class LookupView extends ScrollPane {
    private final TextField input = new TextField();
    private final Label wordLabel = new Label();
    private final Label ipaLabel = new Label();
    private final Label typeLabel = new Label();
    private final Label meaningLabel = new Label();
    private final Label definitionLabel = new Label();
    private final Label exampleLabel = new Label();
    private final Label sourceLabel = new Label();
    private final VBox resultCard;
    private final PronunciationPanel pronunciation = new PronunciationPanel();

    public LookupView() {
        setFitToWidth(true);
        getStyleClass().add("plain-scroll");

        Label title = new Label("Tra cứu từ");
        title.getStyleClass().add("section-title");
        Label hint = new Label("Nhập một từ để xem phiên âm, nghĩa; hoặc nhập cả câu để nghe và luyện đọc.");
        hint.getStyleClass().add("muted");

        input.setPromptText("Ví dụ: delicious, How are you?");
        input.setOnAction(e -> lookup());
        HBox.setHgrow(input, Priority.ALWAYS);
        Button lookupButton = new Button("Tra cứu");
        lookupButton.setOnAction(e -> lookup());
        Button listen = new Button("Nghe");
        listen.getStyleClass().add("outline-button");
        listen.setOnAction(e -> TextToSpeechHelper.speak(input.getText()));
        Button slow = new Button("Nghe chậm");
        slow.getStyleClass().add("outline-button");
        slow.setOnAction(e -> TextToSpeechHelper.speakSlow(input.getText()));
        HBox searchRow = new HBox(8, input, lookupButton, listen, slow);
        searchRow.setAlignment(Pos.CENTER_LEFT);

        wordLabel.getStyleClass().add("card-word");
        typeLabel.getStyleClass().add("chip");
        HBox wordRow = new HBox(12, wordLabel, typeLabel);
        wordRow.setAlignment(Pos.BASELINE_LEFT);
        ipaLabel.getStyleClass().add("card-ipa");
        meaningLabel.getStyleClass().add("card-meaning");
        meaningLabel.setWrapText(true);
        definitionLabel.setWrapText(true);
        exampleLabel.getStyleClass().add("card-example");
        exampleLabel.setWrapText(true);
        sourceLabel.getStyleClass().add("muted");
        resultCard = new VBox(8, wordRow, ipaLabel, meaningLabel, definitionLabel, exampleLabel, sourceLabel);
        resultCard.getStyleClass().add("card");
        resultCard.setVisible(false);
        resultCard.setManaged(false);

        Label practiceTitle = new Label("Luyện đọc nội dung đã nhập");
        practiceTitle.getStyleClass().add("card-title");
        pronunciation.setTarget(() -> input.getText().trim());
        VBox practiceCard = new VBox(10, practiceTitle, pronunciation);
        practiceCard.getStyleClass().add("card");
        input.textProperty().addListener((o, a, b) -> pronunciation.reset());

        VBox content = new VBox(14, title, hint, searchRow, resultCard, practiceCard);
        content.setPadding(new Insets(16));
        setContent(content);
    }

    private void lookup() {
        String text = input.getText().trim();
        if (text.isEmpty()) return;
        sourceLabel.setText("Đang tra cứu...");
        AppServices.runBackground(() -> {
            try {
                ServerApiClient.LookupResult r = AppServices.api().lookup(text);
                Platform.runLater(() -> show(r));
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    resultCard.setVisible(true);
                    resultCard.setManaged(true);
                    sourceLabel.setText("Lỗi tra cứu: " + ex.getMessage());
                });
            }
        });
    }

    private void show(ServerApiClient.LookupResult r) {
        wordLabel.setText(r.text());
        ipaLabel.setText(r.phonetic().isEmpty() ? "(chưa có phiên âm)" : r.phonetic());
        typeLabel.setText(r.type());
        typeLabel.setVisible(!r.type().isEmpty());
        setOptional(meaningLabel, r.meaningVi());
        setOptional(definitionLabel, r.definitionEn().isEmpty() ? "" : "English: " + r.definitionEn());
        String example = r.example().isEmpty() ? ""
                : "Ví dụ: " + r.example() + (r.exampleVi().isEmpty() ? "" : "\n" + r.exampleVi());
        setOptional(exampleLabel, example);
        sourceLabel.setText("Nguồn: " + r.source());
        resultCard.setVisible(true);
        resultCard.setManaged(true);
    }

    private static void setOptional(Label label, String text) {
        label.setText(text);
        label.setVisible(!text.isEmpty());
        label.setManaged(!text.isEmpty());
    }
}
