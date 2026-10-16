package com.study.english.ui;

import com.study.english.AppServices;
import com.study.english.TextToSpeechHelper;
import com.study.english.data.LearningContent.Topic;
import com.study.english.data.LearningContent.VocabWord;
import com.study.english.data.ProgressStore;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One word at a time: listen, see meaning and example, then record yourself and get scored. */
class FlashcardPane extends ScrollPane {
    private final Runnable onProgressChanged;

    private final Label wordLabel = new Label();
    private final Label ipaLabel = new Label();
    private final Label typeLabel = new Label();
    private final Label meaningLabel = new Label();
    private final Button revealButton = new Button("Hiện nghĩa");
    private final Label exampleLabel = new Label();
    private final Label exampleViLabel = new Label();
    private final Label positionLabel = new Label();
    private final Label bestLabel = new Label();
    private final CheckBox hideMeaningBox = new CheckBox("Che nghĩa để tự kiểm tra");
    private final CheckBox learnedBox = new CheckBox("Đã thuộc");
    private final ToggleGroup practiceGroup = new ToggleGroup();
    private final ToggleButton practiceWord = new ToggleButton("Đọc từ");
    private final ToggleButton practiceExample = new ToggleButton("Đọc câu ví dụ");
    private final PronunciationPanel pronunciation = new PronunciationPanel();

    private Topic topic;
    private List<VocabWord> deck = List.of();
    private int index;
    private boolean updating;

    FlashcardPane(Runnable onProgressChanged) {
        this.onProgressChanged = onProgressChanged;
        setFitToWidth(true);
        getStyleClass().add("plain-scroll");

        // ── Word card ──
        wordLabel.getStyleClass().add("card-word");
        typeLabel.getStyleClass().add("chip");
        HBox wordRow = new HBox(12, wordLabel, typeLabel);
        wordRow.setAlignment(Pos.BASELINE_LEFT);
        ipaLabel.getStyleClass().add("card-ipa");
        Button listen = new Button("Nghe");
        listen.setOnAction(e -> TextToSpeechHelper.speak(current().word()));
        Button listenSlow = new Button("Nghe chậm");
        listenSlow.getStyleClass().add("outline-button");
        listenSlow.setOnAction(e -> TextToSpeechHelper.speakSlow(current().word()));
        HBox listenRow = new HBox(8, listen, listenSlow);

        meaningLabel.getStyleClass().add("card-meaning");
        meaningLabel.setWrapText(true);
        revealButton.getStyleClass().add("outline-button");
        revealButton.setOnAction(e -> setMeaningVisible(true));
        StackPane meaningPane = new StackPane(meaningLabel, revealButton);
        meaningPane.setAlignment(Pos.CENTER_LEFT);

        exampleLabel.getStyleClass().add("card-example");
        exampleLabel.setWrapText(true);
        Button listenExample = new Button("Nghe câu");
        listenExample.getStyleClass().add("outline-button");
        listenExample.setOnAction(e -> TextToSpeechHelper.speak(current().example()));
        Button listenExampleSlow = new Button("Chậm");
        listenExampleSlow.getStyleClass().add("outline-button");
        listenExampleSlow.setOnAction(e -> TextToSpeechHelper.speakSlow(current().example()));
        HBox exampleRow = new HBox(10, exampleLabel, listenExample, listenExampleSlow);
        exampleRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(exampleLabel, Priority.ALWAYS);
        exampleViLabel.getStyleClass().add("muted");
        exampleViLabel.setWrapText(true);
        Label exampleTitle = new Label("Ví dụ");
        exampleTitle.getStyleClass().add("field-title");

        VBox card = new VBox(10, wordRow, ipaLabel, listenRow, meaningPane, exampleTitle, exampleRow, exampleViLabel);
        card.getStyleClass().add("card");

        // ── Pronunciation practice ──
        Label practiceTitle = new Label("Luyện phát âm");
        practiceTitle.getStyleClass().add("card-title");
        practiceWord.setToggleGroup(practiceGroup);
        practiceExample.setToggleGroup(practiceGroup);
        practiceWord.getStyleClass().add("segment");
        practiceExample.getStyleClass().add("segment");
        practiceWord.setSelected(true);
        practiceGroup.selectedToggleProperty().addListener((obs, old, now) -> {
            if (now == null) { old.setSelected(true); return; }
            pronunciation.reset();
            updateBest();
        });
        HBox practiceSwitch = new HBox(0, practiceWord, practiceExample);
        practiceSwitch.getStyleClass().add("segmented");
        Region practiceSpacer = new Region();
        HBox.setHgrow(practiceSpacer, Priority.ALWAYS);
        bestLabel.getStyleClass().add("muted");
        HBox practiceHeader = new HBox(12, practiceTitle, practiceSwitch, practiceSpacer, bestLabel);
        practiceHeader.setAlignment(Pos.CENTER_LEFT);
        pronunciation.setTarget(() -> topic == null ? "" : practiceText());
        pronunciation.setOnResult(result -> {
            VocabWord w = current();
            String key = practiceWord.isSelected() ? ProgressStore.wordKey(w) : ProgressStore.exampleKey(w);
            AppServices.PROGRESS.recordScore(key, result.score());
            if (practiceWord.isSelected() && result.score() >= 85 && !AppServices.PROGRESS.isLearned(w)) {
                AppServices.PROGRESS.setLearned(w, true);
                learnedBox.setSelected(true);
                onProgressChanged.run();
            }
            updateBest();
        });
        VBox practiceCard = new VBox(10, practiceHeader, pronunciation);
        practiceCard.getStyleClass().add("card");

        // ── Navigation ──
        Button prev = new Button("← Trước");
        prev.getStyleClass().add("outline-button");
        prev.setOnAction(e -> show(index - 1));
        Button next = new Button("Sau →");
        next.setOnAction(e -> show(index + 1));
        Button shuffle = new Button("Xáo trộn");
        shuffle.getStyleClass().add("outline-button");
        shuffle.setOnAction(e -> {
            if (topic == null) return;
            List<VocabWord> shuffled = new ArrayList<>(topic.words());
            Collections.shuffle(shuffled);
            deck = shuffled;
            show(0);
        });
        positionLabel.getStyleClass().add("position-label");
        learnedBox.selectedProperty().addListener((obs, old, now) -> {
            if (updating || topic == null) return;
            AppServices.PROGRESS.setLearned(current(), now);
            onProgressChanged.run();
        });
        hideMeaningBox.selectedProperty().addListener((obs, old, now) -> setMeaningVisible(!now));
        Region navSpacer = new Region();
        HBox.setHgrow(navSpacer, Priority.ALWAYS);
        HBox nav = new HBox(10, prev, positionLabel, next, navSpacer, learnedBox, hideMeaningBox, shuffle);
        nav.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(14, nav, card, practiceCard);
        content.getStyleClass().add("pane-content");
        setContent(content);
        setMeaningVisible(true);
    }

    void setTopic(Topic topic) {
        this.topic = topic;
        this.deck = new ArrayList<>(topic.words());
        show(0);
    }

    void showWord(VocabWord word) {
        int i = deck.indexOf(word);
        if (i < 0 && topic != null) {
            deck = new ArrayList<>(topic.words());
            i = Math.max(0, deck.indexOf(word));
        }
        show(i);
    }

    /** Called when the user switches away from the flashcards. */
    void leave() {
        pronunciation.reset();
    }

    private VocabWord current() {
        return deck.get(index);
    }

    private String practiceText() {
        VocabWord w = current();
        return practiceWord.isSelected() ? w.word() : w.example();
    }

    private void show(int i) {
        if (deck.isEmpty()) return;
        index = Math.floorMod(i, deck.size());
        VocabWord w = current();
        updating = true;
        wordLabel.setText(w.word());
        ipaLabel.setText(w.ipa());
        typeLabel.setText(w.type());
        typeLabel.setVisible(!w.type().isEmpty());
        meaningLabel.setText(w.meaningVi());
        exampleLabel.setText(w.example());
        exampleViLabel.setText(w.exampleVi());
        positionLabel.setText((index + 1) + " / " + deck.size());
        learnedBox.setSelected(AppServices.PROGRESS.isLearned(w));
        updating = false;
        setMeaningVisible(!hideMeaningBox.isSelected());
        pronunciation.reset();
        updateBest();
        setVvalue(0);
    }

    private void setMeaningVisible(boolean visible) {
        meaningLabel.setVisible(visible);
        revealButton.setVisible(!visible);
    }

    private void updateBest() {
        if (topic == null || deck.isEmpty()) return;
        VocabWord w = current();
        int best = AppServices.PROGRESS.bestScore(
                practiceWord.isSelected() ? ProgressStore.wordKey(w) : ProgressStore.exampleKey(w));
        bestLabel.setText(best < 0 ? "Chưa luyện" : "Điểm cao nhất: " + best);
    }
}
