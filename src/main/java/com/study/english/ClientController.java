package com.study.english;

import com.study.english.ui.DialogueView;
import com.study.english.ui.LookupView;
import com.study.english.ui.PronunciationPanel;
import com.study.english.ui.VocabularyView;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;

import javax.sound.sampled.LineUnavailableException;

public class ClientController {

    // --- Tabs ---
    @FXML private TabPane mainTabs;
    @FXML private Tab vocabularyTab;
    @FXML private Tab dialogueTab;
    @FXML private Tab lookupTab;

    // --- Server connection (status bar) ---
    @FXML private TextField serverHostField;
    @FXML private TextField serverPortField;
    @FXML private Label connectionStatusLabel;

    // --- AI chat tab ---
    @FXML private PasswordField apiKeyField;
    @FXML private Label apiStatusLabel;
    @FXML private TextArea chatArea;
    @FXML private TextField chatInputField;
    @FXML private Button micButton;
    @FXML private CheckBox autoSpeakBox;
    @FXML private Label micStatusLabel;

    private final ClaudeService claudeService = new ClaudeService();
    private String lastReply = "";
    private boolean chatRecording;

    @FXML
    public void initialize() {
        serverHostField.setText("127.0.0.1");
        serverPortField.setText(String.valueOf(AppLauncher.ACTUAL_SERVER_PORT));
        serverHostField.textProperty().addListener((o, a, b) -> applyServerSettings());
        serverPortField.textProperty().addListener((o, a, b) -> applyServerSettings());
        applyServerSettings();

        vocabularyTab.setContent(new VocabularyView());
        DialogueView dialogueView = new DialogueView();
        dialogueTab.setContent(dialogueView);
        lookupTab.setContent(new LookupView());
        mainTabs.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            dialogueView.stopFlow();
            TextToSpeechHelper.stop();
            PronunciationPanel.cancelActive();
        });

        chatArea.setText("Lily: Xin chào! Tôi là Lily, gia sư tiếng Anh của bạn.\n"
                + "Vui lòng nhập Claude API Key ở trên và nhấn 'Kết nối AI' để bắt đầu luyện tập!\n\n");
        chatInputField.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && !e.isShiftDown()) {
                onSendChat();
            }
        });

        TextToSpeechHelper.warmUp();
    }

    // ── Server connection ──────────────────────────────────────────────

    private void applyServerSettings() {
        try {
            AppServices.setServer(serverHostField.getText().trim(), Integer.parseInt(serverPortField.getText().trim()));
        } catch (NumberFormatException ignored) {
            // keep the previous port until the field is valid again
        }
    }

    @FXML
    private void onTestConnection() {
        AppServices.runBackground(() -> {
            try {
                String phonetic = AppServices.api().fetchPhonetic("hello");
                updateStatus("Kết nối OK — phiên âm 'hello': " + phonetic);
            } catch (Exception ex) {
                updateStatus("Lỗi kết nối: " + ex.getMessage());
            }
        });
    }

    // ── AI chat tab ───────────────────────────────────────────────────

    @FXML
    private void onSetApiKey() {
        String key = apiKeyField.getText().trim();
        if (key.isEmpty()) {
            apiStatusLabel.setText("API Key không được để trống!");
            return;
        }
        claudeService.initialize(key);
        apiKeyField.clear();
        apiStatusLabel.getStyleClass().removeAll("api-disconnected");
        apiStatusLabel.getStyleClass().add("api-connected");
        apiStatusLabel.setText("Đã kết nối AI ✓");

        AppServices.runBackground(() -> {
            try {
                String greeting = claudeService.chat(
                        "Hello! Please introduce yourself briefly and ask me what I want to practice today.");
                Platform.runLater(() -> showReply(greeting));
            } catch (Exception ex) {
                Platform.runLater(() -> appendChat("Lỗi", ex.getMessage()));
            }
        });
    }

    @FXML
    private void onSendChat() {
        String text = chatInputField.getText().trim();
        if (text.isEmpty()) return;

        if (!claudeService.isReady()) {
            showAlert("Vui lòng nhập API Key và nhấn 'Kết nối AI' trước.");
            return;
        }

        chatInputField.clear();
        chatInputField.setDisable(true);
        appendChat("Bạn", text);

        AppServices.runBackground(() -> {
            try {
                String reply = claudeService.chat(text);
                Platform.runLater(() -> {
                    showReply(reply);
                    chatInputField.setDisable(false);
                    chatInputField.requestFocus();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    appendChat("Lỗi", ex.getMessage());
                    chatInputField.setDisable(false);
                });
            }
        });
    }

    /** Speak instead of typing: records until you stop talking, then puts the transcript in the input box. */
    @FXML
    private void onChatMic() {
        if (chatRecording) {
            finishChatRecording();
            return;
        }
        PronunciationPanel.cancelActive();
        TextToSpeechHelper.stop();
        try {
            AppServices.RECORDER.start(new AudioRecorder.Listener() {
                @Override public void onLevel(double level) { }
                @Override public void onAutoStop() { Platform.runLater(ClientController.this::finishChatRecording); }
            });
        } catch (LineUnavailableException | IllegalStateException ex) {
            micStatusLabel.setText("Không bật được micro: " + ex.getMessage());
            return;
        }
        chatRecording = true;
        micButton.setText("Dừng");
        micButton.getStyleClass().add("recording");
        micStatusLabel.setText("Đang nghe... hãy nói bằng tiếng Anh.");
    }

    private void finishChatRecording() {
        if (!chatRecording) return;
        chatRecording = false;
        micButton.setText("Nói");
        micButton.getStyleClass().remove("recording");
        AudioRecorder.Recording rec;
        try {
            rec = AppServices.RECORDER.stop();
        } catch (Exception ex) {
            micStatusLabel.setText("Lỗi ghi âm: " + ex.getMessage());
            return;
        }
        if (!rec.hasSpeech()) {
            micStatusLabel.setText("Không nghe thấy giọng nói, hãy thử lại.");
            return;
        }
        micStatusLabel.setText("Đang nhận dạng...");
        AppServices.runBackground(() -> {
            try {
                String text = AppServices.api().transcribe(rec.wav());
                Platform.runLater(() -> {
                    if (text.isBlank()) {
                        micStatusLabel.setText("Chưa nhận ra câu nói, hãy nói chậm và rõ hơn.");
                        return;
                    }
                    String existing = chatInputField.getText().trim();
                    chatInputField.setText(existing.isEmpty() ? text : existing + " " + text);
                    chatInputField.positionCaret(chatInputField.getText().length());
                    chatInputField.requestFocus();
                    micStatusLabel.setText("Kiểm tra lại câu rồi bấm Gửi (Enter).");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> micStatusLabel.setText("Lỗi nhận dạng: " + ex.getMessage()));
            }
        });
    }

    @FXML
    private void onSpeakLastReply() {
        TextToSpeechHelper.speak(lastReply);
    }

    @FXML
    private void onClearChat() {
        claudeService.clearHistory();
        chatArea.clear();
        showReply("Lịch sử đã được xóa. Hãy bắt đầu cuộc trò chuyện mới nhé! What would you like to practice today?");
    }

    // ── Helpers ───────────────────────────────────────────────────────

    private void showReply(String reply) {
        lastReply = reply;
        appendChat("Lily", reply);
        if (autoSpeakBox.isSelected()) TextToSpeechHelper.speak(reply);
    }

    private void appendChat(String sender, String message) {
        chatArea.appendText(sender + ": " + message + "\n\n");
        chatArea.setScrollTop(Double.MAX_VALUE);
    }

    private void updateStatus(String status) {
        Platform.runLater(() -> connectionStatusLabel.setText(status));
    }

    private void showAlert(String message) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Thông báo");
            alert.setHeaderText(null);
            alert.setContentText(message);
            alert.showAndWait();
        });
    }
}
