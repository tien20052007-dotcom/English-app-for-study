package com.study.english;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;

import java.util.ArrayList;
import java.util.List;

public class ClaudeService {

    private static final String SYSTEM_PROMPT = """
            You are Lily, a friendly and patient English conversation tutor helping Vietnamese learners practice everyday English.

            Guidelines:
            - Respond in English to help learners practice reading and understanding.
            - Gently correct grammar or vocabulary mistakes inline, for example: "Good! (We say 'I want to go' instead of 'I want go')"
            - Keep your replies to 2–3 sentences to maintain a natural conversation pace.
            - Always end with a follow-up question to encourage the learner to keep practicing.
            - Be warm, encouraging, and positive — never make the learner feel embarrassed.
            - You may add a brief Vietnamese note in parentheses only when explaining a grammar rule for the first time.
            """;

    private AnthropicClient client;
    private final List<MessageParam> history = new ArrayList<>();
    private static final int MAX_HISTORY = 20;

    public void initialize(String apiKey) {
        this.client = AnthropicOkHttpClient.builder()
                .apiKey(apiKey.trim())
                .build();
        history.clear();
    }

    public boolean isReady() {
        return client != null;
    }

    public void clearHistory() {
        history.clear();
    }

    public String chat(String userMessage) throws Exception {
        if (client == null) {
            throw new IllegalStateException("API Key chưa được cài đặt.");
        }

        history.add(MessageParam.builder()
                .role(MessageParam.Role.USER)
                .content(userMessage)
                .build());

        while (history.size() > MAX_HISTORY) {
            history.remove(0);
        }

        MessageCreateParams.Builder builder = MessageCreateParams.builder()
                .model("claude-opus-4-8")
                .maxTokens(1024L)
                .system(SYSTEM_PROMPT);

        for (MessageParam msg : history) {
            builder.addMessage(msg);
        }

        Message response = client.messages().create(builder.build());

        String reply = response.content().stream()
                .flatMap(block -> block.text().stream())
                .map(textBlock -> textBlock.text())
                .findFirst()
                .orElse("(Không nhận được phản hồi)");

        history.add(MessageParam.builder()
                .role(MessageParam.Role.ASSISTANT)
                .content(reply)
                .build());

        return reply;
    }
}
