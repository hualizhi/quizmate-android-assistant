package com.dsh.quizmate;

/** 一次请求所需的全部参数。 */
public final class LlmConfig {
    public final String baseUrl;
    public final String apiKey;
    public final String model;
    public final float temperature;
    /** 单次读等待上限（毫秒）。 */
    public final int timeoutMs;
    public final Integer maxTokens;
    public final String reasoningEffort;
    public final boolean stream;

    public LlmConfig(String baseUrl, String apiKey, String model, float temperature,
                     int timeoutMs, Integer maxTokens, String reasoningEffort, boolean stream) {
        this.baseUrl = baseUrl == null ? "" : baseUrl;
        this.apiKey = apiKey == null ? "" : apiKey;
        this.model = model == null ? "" : model;
        this.temperature = temperature;
        this.timeoutMs = timeoutMs;
        this.maxTokens = maxTokens;
        this.reasoningEffort = reasoningEffort;
        this.stream = stream;
    }

    public LlmConfig withStream(boolean s) {
        return new LlmConfig(baseUrl, apiKey, model, temperature, timeoutMs, maxTokens, reasoningEffort, s);
    }

    public String endpoint() {
        String t = baseUrl.trim();
        while (t.endsWith("/")) t = t.substring(0, t.length() - 1);
        if (t.endsWith("/chat/completions")) return t;
        return t + "/chat/completions";
    }

    public String modelsEndpoint() {
        String t = baseUrl.trim();
        while (t.endsWith("/")) t = t.substring(0, t.length() - 1);
        if (t.endsWith("/chat/completions")) t = t.substring(0, t.length() - "/chat/completions".length());
        return t + "/models";
    }
}