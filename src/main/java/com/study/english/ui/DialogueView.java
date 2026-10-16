package com.study.english.ui;

import com.study.english.AppServices;
import com.study.english.TextToSpeechHelper;
import com.study.english.data.LearningContent;
import com.study.english.data.LearningContent.Dialogue;
import com.study.english.data.LearningContent.DialogueLine;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * "Hội thoại giao tiếp": role-play everyday situations. The app reads the partner's lines aloud,
 * the learner says their own lines and each one is scored.
 */
public class DialogueView extends BorderPane {
    private final ListView<Dialogue> dialogueList = new ListView<>();
    private final Label titleLabel = new Label();
    private final Label subtitleLabel = new Label();
    private final ToggleGroup roleGroup = new ToggleGroup();
    private final ToggleButton roleAButton = new ToggleButton();
    private final ToggleButton roleBButton = new ToggleButton();
    private final CheckBox showTranslation = new CheckBox("Hiện bản dịch");
    private final CheckBox hideMyLines = new CheckBox("Thử thách: ẩn câu của tôi");
    private final CheckBox autoRecord = new CheckBox("Tự bật ghi âm khi đến lượt");
    private final Button startButton = new Button("Bắt đầu nhập vai");
    private final Button listenAllButton = new Button("Nghe cả đoạn");
    private final Button stopButton = new Button("Dừng");
    private final VBox linesBox = new VBox(10);
    private final ScrollPane linesScroll = new ScrollPane(linesBox);

    private final Label turnLabel = new Label();
    private final Label targetLabel = new Label();
    private final Label targetTranslation = new Label();
    private final Button nextButton = new Button("Tiếp tục →");
    private final PronunciationPanel pronunciation = new PronunciationPanel();

    private final List<LineView> lineViews = new ArrayList<>();
    private final Map<Integer, Integer> scores = new HashMap<>();
    private Dialogue dialogue;
    private int practiceIndex = -1;
    private int flowToken;
    private boolean flowActive;

    public DialogueView() {
        getStyleClass().add("learning-view");

        dialogueList.getItems().setAll(LearningContent.get().dialogues());
        dialogueList.getStyleClass().add("side-list");
        dialogueList.setPrefWidth(250);
        dialogueList.setCellFactory(lv -> new DialogueCell());
        dialogueList.getSelectionModel().selectedItemProperty().addListener((obs, old, d) -> {
            if (d != null) openDialogue(d);
        });
        Label sideTitle = new Label("Chọn tình huống");
        sideTitle.getStyleClass().add("side-title");
        VBox side = new VBox(8, sideTitle, dialogueList);
        VBox.setVgrow(dialogueList, Priority.ALWAYS);
        side.setPadding(new Insets(16, 0, 16, 16));
        setLeft(side);

        // Header + options
        titleLabel.getStyleClass().add("section-title");
        subtitleLabel.getStyleClass().add("muted");
        roleAButton.setToggleGroup(roleGroup);
        roleBButton.setToggleGroup(roleGroup);
        roleAButton.getStyleClass().add("segment");
        roleBButton.getStyleClass().add("segment");
        roleBButton.setSelected(true);
        roleGroup.selectedToggleProperty().addListener((obs, old, now) -> {
            if (now == null) { old.setSelected(true); return; }
            stopFlow();
            rebuildLines();
        });
        Label roleTitle = new Label("Bạn đóng vai:");
        HBox roleSwitch = new HBox(0, roleAButton, roleBButton);
        roleSwitch.getStyleClass().add("segmented");
        HBox roleRow = new HBox(10, roleTitle, roleSwitch, showTranslation, hideMyLines, autoRecord);
        roleRow.setAlignment(Pos.CENTER_LEFT);
        showTranslation.setSelected(true);
        autoRecord.setSelected(true);
        showTranslation.selectedProperty().addListener((o, a, b) -> lineViews.forEach(LineView::refresh));
        hideMyLines.selectedProperty().addListener((o, a, b) -> {
            lineViews.forEach(LineView::refresh);
            updatePracticeTarget();
        });

        startButton.setOnAction(e -> startFlow());
        listenAllButton.getStyleClass().add("outline-button");
        listenAllButton.setOnAction(e -> listenAll());
        stopButton.getStyleClass().add("outline-button");
        stopButton.setOnAction(e -> stopFlow());
        stopButton.setDisable(true);
        HBox actions = new HBox(10, startButton, listenAllButton, stopButton);
        VBox header = new VBox(8, titleLabel, subtitleLabel, roleRow, actions);
        header.getStyleClass().add("view-header");

        linesBox.getStyleClass().add("lines-box");
        linesScroll.setFitToWidth(true);
        linesScroll.getStyleClass().add("plain-scroll");
        VBox.setVgrow(linesScroll, Priority.ALWAYS);

        // Practice bar
        turnLabel.getStyleClass().add("turn-label");
        targetLabel.getStyleClass().add("target-line");
        targetLabel.setWrapText(true);
        targetTranslation.getStyleClass().add("muted");
        targetTranslation.setWrapText(true);
        nextButton.setOnAction(e -> {
            if (flowActive) runStep(practiceIndex + 1, flowToken);
        });
        nextButton.setVisible(false);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox turnRow = new HBox(10, turnLabel, spacer, nextButton);
        turnRow.setAlignment(Pos.CENTER_LEFT);
        pronunciation.setTarget(() -> practiceIndex < 0 || dialogue == null ? ""
                : dialogue.lines().get(practiceIndex).text());
        pronunciation.setOnResult(result -> {
            if (practiceIndex < 0) return;
            scores.put(practiceIndex, result.score());
            lineViews.get(practiceIndex).showScore(result.score());
            if (hideMyLines.isSelected()) targetLabel.setText(dialogue.lines().get(practiceIndex).text());
            if (flowActive) {
                nextButton.setText(isLastMyLine(practiceIndex) ? "Xem kết quả" : "Tiếp tục →");
                nextButton.setVisible(true);
            }
        });
        VBox practiceBar = new VBox(6, turnRow, targetLabel, targetTranslation, pronunciation);
        practiceBar.getStyleClass().addAll("card", "practice-bar");

        VBox center = new VBox(12, header, linesScroll, practiceBar);
        center.setPadding(new Insets(16));
        setCenter(center);

        if (!dialogueList.getItems().isEmpty()) dialogueList.getSelectionModel().select(0);
    }

    private char myRole() {
        return roleAButton.isSelected() ? 'A' : 'B';
    }

    private TextToSpeechHelper.Voice voiceFor(char role) {
        return role == 'A' ? TextToSpeechHelper.Voice.MALE : TextToSpeechHelper.Voice.FEMALE;
    }

    private void openDialogue(Dialogue d) {
        stopFlow();
        dialogue = d;
        titleLabel.setText(d.titleVi());
        updateHeader();
        roleAButton.setText(d.roleA());
        roleBButton.setText(d.roleB());
        rebuildLines();
    }

    private void rebuildLines() {
        if (dialogue == null) return;
        scores.clear();
        lineViews.clear();
        linesBox.getChildren().clear();
        for (int i = 0; i < dialogue.lines().size(); i++) {
            LineView view = new LineView(i, dialogue.lines().get(i));
            lineViews.add(view);
            linesBox.getChildren().add(view);
        }
        selectPractice(firstMyLine());
        turnLabel.setText("Bấm \"Bắt đầu nhập vai\" để luyện cả đoạn, hoặc chọn \"Luyện câu này\" ở từng câu.");
        linesScroll.setVvalue(0);
    }

    private int firstMyLine() {
        for (int i = 0; i < dialogue.lines().size(); i++) {
            if (dialogue.lines().get(i).role() == myRole()) return i;
        }
        return -1;
    }

    private boolean isLastMyLine(int index) {
        for (int i = index + 1; i < dialogue.lines().size(); i++) {
            if (dialogue.lines().get(i).role() == myRole()) return false;
        }
        return true;
    }

    private void selectPractice(int index) {
        practiceIndex = index;
        pronunciation.reset();
        updatePracticeTarget();
        for (int i = 0; i < lineViews.size(); i++) lineViews.get(i).setActive(i == index);
    }

    private void updatePracticeTarget() {
        if (dialogue == null || practiceIndex < 0) {
            targetLabel.setText("");
            targetTranslation.setText("");
            return;
        }
        DialogueLine line = dialogue.lines().get(practiceIndex);
        boolean hidden = hideMyLines.isSelected() && line.role() == myRole() && !scores.containsKey(practiceIndex);
        targetLabel.setText(hidden ? "(Hãy tự nói câu tiếng Anh có nghĩa bên dưới)" : line.text());
        targetTranslation.setText(line.translation());
    }

    // ── Role-play flow ────────────────────────────────────────────────

    private void startFlow() {
        if (dialogue == null) return;
        flowToken++;
        flowActive = true;
        scores.clear();
        lineViews.forEach(v -> v.showScore(-1));
        startButton.setDisable(true);
        listenAllButton.setDisable(true);
        stopButton.setDisable(false);
        runStep(0, flowToken);
    }

    private void runStep(int index, int token) {
        if (token != flowToken || dialogue == null) return;
        nextButton.setVisible(false);
        if (index >= dialogue.lines().size()) {
            finishFlow();
            return;
        }
        DialogueLine line = dialogue.lines().get(index);
        selectPractice(index);
        lineViews.get(index).scrollIntoView();
        if (line.role() != myRole()) {
            turnLabel.setText(dialogue.roleName(line.role()) + " đang nói...");
            TextToSpeechHelper.speak(line.text(), TextToSpeechHelper.NORMAL_RATE, voiceFor(line.role()))
                    .whenComplete((v, err) -> Platform.runLater(() -> {
                        if (token != flowToken) return;
                        PauseTransition pause = new PauseTransition(Duration.millis(350));
                        pause.setOnFinished(e -> runStep(index + 1, token));
                        pause.play();
                    }));
        } else {
            turnLabel.setText("Đến lượt bạn (" + dialogue.roleName(line.role()) + ") — hãy nói:");
            nextButton.setText("Bỏ qua →");
            nextButton.setVisible(true);
            if (autoRecord.isSelected()) pronunciation.startRecording();
        }
    }

    private void finishFlow() {
        flowActive = false;
        flowToken++;
        resetButtons();
        List<Integer> mine = new ArrayList<>();
        for (int i = 0; i < dialogue.lines().size(); i++) {
            if (dialogue.lines().get(i).role() == myRole() && scores.containsKey(i)) mine.add(scores.get(i));
        }
        if (mine.isEmpty()) {
            turnLabel.setText("Kết thúc hội thoại.");
            return;
        }
        int average = (int) Math.round(mine.stream().mapToInt(Integer::intValue).average().orElse(0));
        boolean best = AppServices.PROGRESS.recordScore("dialogue." + dialogue.id(), average);
        turnLabel.setText("Hoàn thành! Điểm trung bình: " + average + "/100" + (best ? "  — kỷ lục mới!" : ""));
        updateHeader();
        dialogueList.refresh();
    }

    private void updateHeader() {
        int best = AppServices.PROGRESS.bestScore("dialogue." + dialogue.id());
        subtitleLabel.setText(dialogue.titleEn() + "  ·  " + dialogue.lines().size() + " câu"
                + (best >= 0 ? "  ·  điểm cao nhất: " + best : ""));
    }

    private void listenAll() {
        if (dialogue == null) return;
        flowToken++;
        flowActive = false;
        startButton.setDisable(true);
        listenAllButton.setDisable(true);
        stopButton.setDisable(false);
        playLine(0, flowToken);
    }

    private void playLine(int index, int token) {
        if (token != flowToken) return;
        if (index >= dialogue.lines().size()) {
            resetButtons();
            selectPractice(firstMyLine());
            turnLabel.setText("Đã nghe hết đoạn hội thoại. Giờ thử nhập vai nhé!");
            return;
        }
        DialogueLine line = dialogue.lines().get(index);
        for (int i = 0; i < lineViews.size(); i++) lineViews.get(i).setActive(i == index);
        lineViews.get(index).scrollIntoView();
        turnLabel.setText(dialogue.roleName(line.role()) + ": ");
        TextToSpeechHelper.speak(line.text(), TextToSpeechHelper.NORMAL_RATE, voiceFor(line.role()))
                .whenComplete((v, err) -> Platform.runLater(() -> {
                    PauseTransition pause = new PauseTransition(Duration.millis(350));
                    pause.setOnFinished(e -> playLine(index + 1, token));
                    pause.play();
                }));
    }

    /** Stops any role-play or playback in progress (e.g. when leaving the tab). */
    public void stopFlow() {
        flowToken++;
        flowActive = false;
        TextToSpeechHelper.stop();
        pronunciation.cancelRecording();
        nextButton.setVisible(false);
        resetButtons();
    }

    private void resetButtons() {
        startButton.setDisable(false);
        listenAllButton.setDisable(false);
        stopButton.setDisable(true);
    }

    // ── Views ─────────────────────────────────────────────────────────

    private class LineView extends HBox {
        private final int index;
        private final DialogueLine line;
        private final VBox bubble = new VBox(4);
        private final Label textLabel = new Label();
        private final Label translationLabel = new Label();
        private final Label scoreLabel = new Label();

        LineView(int index, DialogueLine line) {
            this.index = index;
            this.line = line;
            boolean mine = line.role() == myRole();
            Label speaker = new Label(dialogue.roleName(line.role()) + (mine ? " (bạn)" : ""));
            speaker.getStyleClass().add("speaker-label");
            textLabel.getStyleClass().add("line-text");
            textLabel.setWrapText(true);
            translationLabel.getStyleClass().add("muted");
            translationLabel.setWrapText(true);

            Button listen = new Button("Nghe");
            listen.getStyleClass().addAll("outline-button", "small-button");
            listen.setOnAction(e -> TextToSpeechHelper.speak(line.text(), TextToSpeechHelper.NORMAL_RATE,
                    voiceFor(line.role())));
            Button slow = new Button("Chậm");
            slow.getStyleClass().addAll("outline-button", "small-button");
            slow.setOnAction(e -> TextToSpeechHelper.speak(line.text(), TextToSpeechHelper.SLOW_RATE,
                    voiceFor(line.role())));
            Button practice = new Button("Luyện câu này");
            practice.getStyleClass().addAll("outline-button", "small-button");
            practice.setOnAction(e -> {
                stopFlow();
                selectPractice(index);
                turnLabel.setText("Luyện câu của " + dialogue.roleName(line.role()) + ":");
            });
            scoreLabel.getStyleClass().add("line-score");
            HBox tools = new HBox(6, listen, slow, practice, scoreLabel);
            tools.setAlignment(Pos.CENTER_LEFT);

            bubble.getChildren().addAll(speaker, textLabel, translationLabel, tools);
            bubble.getStyleClass().addAll("bubble", mine ? "bubble-mine" : "bubble-other");
            bubble.setMaxWidth(560);
            setAlignment(mine ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
            getChildren().add(bubble);
            refresh();
        }

        void refresh() {
            boolean hidden = hideMyLines.isSelected() && line.role() == myRole() && !scores.containsKey(index);
            textLabel.setText(hidden ? "• • •" : line.text());
            translationLabel.setText(line.translation());
            boolean showVi = showTranslation.isSelected() || hidden;
            translationLabel.setVisible(showVi);
            translationLabel.setManaged(showVi);
        }

        void setActive(boolean active) {
            if (active) {
                if (!bubble.getStyleClass().contains("bubble-active")) bubble.getStyleClass().add("bubble-active");
            } else {
                bubble.getStyleClass().remove("bubble-active");
            }
        }

        void showScore(int score) {
            scoreLabel.getStyleClass().removeAll("score-good", "score-ok", "score-bad");
            if (score < 0) {
                scoreLabel.setText("");
            } else {
                scoreLabel.setText(score + "/100");
                scoreLabel.getStyleClass().add(PronunciationPanel.scoreClass(score));
            }
            refresh();
        }

        void scrollIntoView() {
            Platform.runLater(() -> {
                double contentHeight = linesBox.getHeight();
                double viewport = linesScroll.getViewportBounds().getHeight();
                if (contentHeight <= viewport) return;
                double y = getBoundsInParent().getMinY() - viewport / 3;
                linesScroll.setVvalue(Math.max(0, Math.min(1, y / (contentHeight - viewport))));
            });
        }
    }

    private static class DialogueCell extends ListCell<Dialogue> {
        @Override
        protected void updateItem(Dialogue d, boolean empty) {
            super.updateItem(d, empty);
            if (empty || d == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            Label name = new Label(d.titleVi());
            name.getStyleClass().add("item-title");
            int best = AppServices.PROGRESS.bestScore("dialogue." + d.id());
            Label sub = new Label(d.titleEn() + (best >= 0 ? "  ·  " + best + " điểm" : ""));
            sub.getStyleClass().add("item-sub");
            setGraphic(new VBox(3, name, sub));
            setText(null);
        }
    }
}
