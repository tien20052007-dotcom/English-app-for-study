package com.study.english;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Alert;
import javafx.scene.input.KeyCode;
import javax.sound.sampled.LineUnavailableException;
import java.io.IOException;

public class ClientController {

    // --- Server connection tab ---
    @FXML private TextField serverHostField;
    @FXML private TextField serverPortField;
    @FXML private Label connectionStatusLabel;

    // --- Phonetics tab ---
    @FXML private TextField wordField;
    @FXML private TextArea resultArea;
    @FXML private Label phoneticLabel;
    @FXML private Label recordingStatusLabel;
    @FXML private Button recordButton;
    @FXML private Button stopButton;

    // --- AI chat tab ---
    @FXML private PasswordField apiKeyField;
    @FXML private Label apiStatusLabel;
    @FXML private TextArea chatArea;
    @FXML private TextField chatInputField;

    private final AudioRecorder recorder = new AudioRecorder();
    private byte[] recordedAudio;
    private final ClaudeService claudeService = new ClaudeService();

    @FXML
    public void initialize() {
        serverHostField.setText("127.0.0.1");
        serverPortField.setText(String.valueOf(AppLauncher.ACTUAL_SERVER_PORT));
        recordingStatusLabel.setText("Chưa ghi âm.");
        phoneticLabel.setText("Phiên âm sẽ hiển thị ở đây.");
        stopButton.setDisable(true);

        chatArea.setText("Lily: Xin chào! Tôi là Lily, gia sư tiếng Anh của bạn.\n"
                + "Vui lòng nhập Claude API Key ở trên và nhấn 'Kết nối AI' để bắt đầu luyện tập!\n\n");

        chatInputField.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && !e.isShiftDown()) {
                onSendChat();
            }
        });
    }

    // ── Server connection ──────────────────────────────────────────────

    @FXML
    private void onTestConnection() {
        runBackground(() -> {
            try {
                ServerApiClient client = createApiClient();
                String phonetic = client.fetchPhonetic("hello");
                updateStatus("Kết nối OK — phiên âm 'hello': " + phonetic);
            } catch (Exception ex) {
                updateStatus("Lỗi kết nối: " + ex.getMessage());
            }
        });
    }

    // ── Phonetics tab ─────────────────────────────────────────────────

    @FXML
    private void onFetchPhonetic() {
        String text = wordField.getText();
        if (text == null || text.isBlank()) {
            showAlert("Vui lòng nhập từ hoặc cụm từ để lấy phiên âm.");
            return;
        }
        runBackground(() -> {
            try {
                String phonetic = createApiClient().fetchPhonetic(text);
                Platform.runLater(() -> {
                    phoneticLabel.setText("Phiên âm: " + phonetic);
                    resultArea.appendText("Phiên âm cho \"" + text + "\": " + phonetic + "\n\n");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> resultArea.appendText("Lỗi: " + ex.getMessage() + "\n\n"));
            }
        });
    }

    @FXML
    private void onSpeak() {
        String text = wordField.getText();
        if (text == null || text.isBlank()) {
            showAlert("Vui lòng nhập từ hoặc câu tiếng Anh để phát âm.");
            return;
        }
        TextToSpeechHelper.speak(text);
    }

    @FXML
    private void onStartRecording() {
        try {
            recorder.startRecording();
            recordingStatusLabel.setText("Đang ghi âm... Hãy nói vào micro.");
            recordButton.setDisable(true);
            stopButton.setDisable(false);
        } catch (LineUnavailableException e) {
            showAlert("Không thể bật micro: " + e.getMessage());
        }
    }

    @FXML
    private void onStopRecording() {
        try {
            recordedAudio = recorder.stopRecording();
            recordingStatusLabel.setText("Ghi âm xong. " + recordedAudio.length + " bytes.");
            recordButton.setDisable(false);
            stopButton.setDisable(true);
        } catch (IOException e) {
            showAlert("Lỗi khi dừng ghi âm: " + e.getMessage());
        }
    }

    @FXML
    private void onCheckPronunciation() {
        String text = wordField.getText();
        if (text == null || text.isBlank()) {
            showAlert("Vui lòng nhập từ hoặc câu để kiểm tra.");
            return;
        }
        if (recordedAudio == null || recordedAudio.length == 0) {
            showAlert("Vui lòng ghi âm trước khi kiểm tra phát âm.");
            return;
        }
        runBackground(() -> {
            try {
                String result = createApiClient().checkPronunciation(text, recordedAudio);
                Platform.runLater(() -> resultArea.appendText(result + "\n\n"));
            } catch (Exception ex) {
                Platform.runLater(() -> resultArea.appendText("Lỗi kiểm tra: " + ex.getMessage() + "\n\n"));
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

        runBackground(() -> {
            try {
                String greeting = claudeService.chat(
                        "Hello! Please introduce yourself briefly and ask me what I want to practice today.");
                Platform.runLater(() -> appendChat("Lily", greeting));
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

        runBackground(() -> {
            try {
                String reply = claudeService.chat(text);
                Platform.runLater(() -> {
                    appendChat("Lily", reply);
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

    @FXML
    private void onClearChat() {
        claudeService.clearHistory();
        chatArea.clear();
        appendChat("Lily", "Lịch sử đã được xóa. Hãy bắt đầu cuộc trò chuyện mới nhé! What would you like to practice today?");
    }

    // ── Helpers ───────────────────────────────────────────────────────

    private void appendChat(String sender, String message) {
        chatArea.appendText(sender + ": " + message + "\n\n");
        chatArea.setScrollTop(Double.MAX_VALUE);
    }

    private ServerApiClient createApiClient() {
        String host = serverHostField.getText().trim();
        int port = Integer.parseInt(serverPortField.getText().trim());
        return new ServerApiClient(host, port);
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

    private void runBackground(Runnable task) {
        Thread thread = new Thread(task, "client-background");
        thread.setDaemon(true);
        thread.start();
    }
}
