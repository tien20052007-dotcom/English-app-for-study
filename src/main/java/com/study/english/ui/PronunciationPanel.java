package com.study.english.ui;

import com.study.english.AppServices;
import com.study.english.AudioRecorder;
import com.study.english.ServerApiClient;
import com.study.english.TextToSpeechHelper;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import javax.sound.sampled.LineUnavailableException;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Record → auto-stop → score widget. Shows a live microphone level, the overall score and
 * each word coloured by how clearly it was pronounced.
 */
public class PronunciationPanel extends VBox {
    private static final String IDLE_HINT =
            "Bấm Ghi âm rồi đọc to, rõ ràng. Máy tự dừng khi bạn ngừng nói.";
    private static PronunciationPanel activePanel;

    private final Button recordButton = new Button("Ghi âm");
    private final Button playbackButton = new Button("Nghe lại giọng tôi");
    private final ProgressBar levelBar = new ProgressBar(0);
    private final Label statusLabel = new Label(IDLE_HINT);
    private final Label scoreLabel = new Label();
    private final TextFlow wordsFlow = new TextFlow();
    private final Label messageLabel = new Label();
    private final Label heardLabel = new Label();
    private final VBox resultBox;
    private final AtomicBoolean levelPending = new AtomicBoolean();
    private volatile double latestLevel;

    private Supplier<String> target = () -> "";
    private Consumer<ServerApiClient.PronunciationResult> onResult = r -> { };
    private byte[] lastWav;
    private boolean recording;
    private boolean scoring;
    private int session;

    public PronunciationPanel() {
        getStyleClass().add("pron-panel");
        setSpacing(8);

        recordButton.getStyleClass().add("record-button");
        recordButton.setOnAction(e -> toggle());
        playbackButton.getStyleClass().add("outline-button");
        playbackButton.setDisable(true);
        playbackButton.setOnAction(e -> AudioRecorder.play(lastWav));
        levelBar.setPrefWidth(170);
        levelBar.getStyleClass().add("level-bar");
        HBox controls = new HBox(10, recordButton, levelBar, playbackButton);
        controls.setAlignment(Pos.CENTER_LEFT);

        statusLabel.getStyleClass().add("muted");
        statusLabel.setWrapText(true);
        scoreLabel.getStyleClass().add("score-label");
        wordsFlow.getStyleClass().add("word-flow");
        HBox scoreRow = new HBox(14, scoreLabel, wordsFlow);
        scoreRow.setAlignment(Pos.CENTER_LEFT);
        messageLabel.setWrapText(true);
        heardLabel.setWrapText(true);
        heardLabel.getStyleClass().add("muted");
        resultBox = new VBox(6, scoreRow, messageLabel, heardLabel);
        resultBox.getStyleClass().add("result-box");
        resultBox.setVisible(false);
        resultBox.setManaged(false);

        getChildren().addAll(controls, statusLabel, resultBox);
    }

    public void setTarget(Supplier<String> target) {
        this.target = target;
    }

    public void setOnResult(Consumer<ServerApiClient.PronunciationResult> onResult) {
        this.onResult = onResult;
    }

    /** Clears the previous result (call when the sentence to practise changes). */
    public void reset() {
        session++;
        cancelRecording();
        lastWav = null;
        playbackButton.setDisable(true);
        resultBox.setVisible(false);
        resultBox.setManaged(false);
        statusLabel.setText(IDLE_HINT);
    }

    public boolean isRecording() {
        return recording;
    }

    /** Cancels whichever panel is currently recording, if any. */
    public static void cancelActive() {
        if (activePanel != null) activePanel.cancelRecording();
    }

    public void startRecording() {
        if (recording || scoring) return;
        String text = target.get();
        if (text == null || text.isBlank()) {
            statusLabel.setText("Chưa có câu để luyện.");
            return;
        }
        if (activePanel != null && activePanel != this) activePanel.cancelRecording();
        TextToSpeechHelper.stop();
        try {
            AppServices.RECORDER.start(new AudioRecorder.Listener() {
                @Override
                public void onLevel(double level) {
                    latestLevel = level;
                    if (levelPending.compareAndSet(false, true)) {
                        Platform.runLater(() -> {
                            levelPending.set(false);
                            levelBar.setProgress(recording ? latestLevel : 0);
                        });
                    }
                }

                @Override
                public void onAutoStop() {
                    Platform.runLater(PronunciationPanel.this::finishRecording);
                }
            });
        } catch (LineUnavailableException | IllegalStateException ex) {
            statusLabel.setText("Không bật được micro: " + ex.getMessage());
            return;
        }
        activePanel = this;
        recording = true;
        recordButton.setText("Dừng");
        recordButton.getStyleClass().add("recording");
        statusLabel.setText("Đang nghe... hãy đọc: \"" + text + "\"");
    }

    public void cancelRecording() {
        if (!recording) return;
        AppServices.RECORDER.cancel();
        recording = false;
        showIdleButton();
        statusLabel.setText(IDLE_HINT);
    }

    private void toggle() {
        if (recording) finishRecording();
        else startRecording();
    }

    private void showIdleButton() {
        recordButton.setText("Ghi âm");
        recordButton.getStyleClass().remove("recording");
        levelBar.setProgress(0);
    }

    private void finishRecording() {
        if (!recording) return;
        recording = false;
        showIdleButton();
        AudioRecorder.Recording rec;
        try {
            rec = AppServices.RECORDER.stop();
        } catch (IOException e) {
            statusLabel.setText("Lỗi khi dừng ghi âm: " + e.getMessage());
            return;
        }
        lastWav = rec.wav();
        playbackButton.setDisable(lastWav.length <= 44);
        if (!rec.hasSpeech()) {
            statusLabel.setText("Không nghe thấy giọng nói. Hãy kiểm tra micro (Windows: Cài đặt > "
                    + "Quyền riêng tư > Micro, cho phép ứng dụng máy tính dùng micro) rồi nói to hơn.");
            return;
        }
        String text = target.get();
        int mySession = session;
        scoring = true;
        recordButton.setDisable(true);
        statusLabel.setText("Đang chấm điểm..." + (rec.tooQuiet() ? " (micro hơi nhỏ, lần sau nên nói to hơn)" : ""));
        AppServices.runBackground(() -> {
            try {
                ServerApiClient.PronunciationResult result = AppServices.api().checkPronunciation(text, rec.wav());
                Platform.runLater(() -> {
                    scoring = false;
                    recordButton.setDisable(false);
                    if (mySession != session) return;
                    showResult(result);
                    onResult.accept(result);
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    scoring = false;
                    recordButton.setDisable(false);
                    statusLabel.setText("Lỗi chấm điểm: " + ex.getMessage());
                });
            }
        });
    }

    private void showResult(ServerApiClient.PronunciationResult result) {
        scoreLabel.setText(result.score() + "/100");
        scoreLabel.getStyleClass().removeAll("score-good", "score-ok", "score-bad");
        scoreLabel.getStyleClass().add(scoreClass(result.score()));

        wordsFlow.getChildren().clear();
        for (ServerApiClient.WordScore w : result.words()) {
            Text word = new Text(w.word() + "  ");
            word.getStyleClass().addAll("word-text", "word-" + scoreClass(w.score()).substring(6));
            wordsFlow.getChildren().add(word);
        }
        messageLabel.setText(result.message());
        boolean showHeard = result.heard() != null && !result.heard().isBlank();
        heardLabel.setText(showHeard ? "Máy nghe thành: \"" + result.heard() + "\"" : "");
        heardLabel.setVisible(showHeard);
        heardLabel.setManaged(showHeard);
        resultBox.setVisible(true);
        resultBox.setManaged(true);
        statusLabel.setText("Bấm Ghi âm để thử lại, hoặc \"Nghe lại giọng tôi\" để so sánh với giọng mẫu.");
    }

    static String scoreClass(int score) {
        if (score >= 75) return "score-good";
        if (score >= 50) return "score-ok";
        return "score-bad";
    }
}
