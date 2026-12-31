/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.lines;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * The local Ollama server. Production points {@code baseUrl} at the
 * reading-books qwen3.5:4b already running on the host. A dev machine
 * can set {@code OLLAMA_BASE_URL} to a different server.
 */
@Configuration
@ConfigurationProperties(prefix = "ollama")
@Data
public class OllamaProperties {
    private String baseUrl = "http://127.0.0.1:11434";
    private String model = "qwen3.5:4b";
    /** Context window, in tokens. 64k covers a 20k-character excerpt plus the answer. */
    private int numCtx = 65536;
    private int numPredict = 1024;
}
