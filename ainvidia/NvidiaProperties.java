package com.example.back_end.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "nvidia")
public class NvidiaProperties {

    /** Injected from application.properties → nvidia.api-key */
    private String apiKey;

    /** Default chat model used when no model is specified */
    private String defaultChatModel = NvidiaModel.MISTRAL_LARGE_3.name();

    /** Default vision model */
    private String defaultVisionModel = NvidiaModel.LLAMA_3_2_90B_VISION.name();

    /** Default document/CV model */
    private String defaultDocumentModel = NvidiaModel.NEMOTRON_TABLE_STRUCTURE.name();

    /** Global timeout for API calls in seconds */
    private int timeoutSeconds = 60;

    /** Whether to enable streaming responses by default */
    private boolean streamingEnabled = false;

    // ── Getters & Setters ─────────────────────────────────────────────────────
    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }

    public NvidiaModel getDefaultChatModel() {
        return NvidiaModel.valueOf(defaultChatModel);
    }
    public void setDefaultChatModel(String defaultChatModel) {
        this.defaultChatModel = defaultChatModel;
    }

    public NvidiaModel getDefaultVisionModel() {
        return NvidiaModel.valueOf(defaultVisionModel);
    }
    public void setDefaultVisionModel(String defaultVisionModel) {
        this.defaultVisionModel = defaultVisionModel;
    }

    public NvidiaModel getDefaultDocumentModel() {
        return NvidiaModel.valueOf(defaultDocumentModel);
    }
    public void setDefaultDocumentModel(String defaultDocumentModel) {
        this.defaultDocumentModel = defaultDocumentModel;
    }

    public int getTimeoutSeconds() { return timeoutSeconds; }
    public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }

    public boolean isStreamingEnabled() { return streamingEnabled; }
    public void setStreamingEnabled(boolean streamingEnabled) {
        this.streamingEnabled = streamingEnabled;
    }
}
