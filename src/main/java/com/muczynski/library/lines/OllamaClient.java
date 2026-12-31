/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.lines;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** One JSON chat completion against the local Ollama server. */
@Component
public class OllamaClient implements BookLinesExtractor.LinesModel {

    private static final Logger log = LoggerFactory.getLogger(OllamaClient.class);
    /**
     * A 20,000-character excerpt is about 8,000 tokens. On this machine
     * qwen3.5:4b reads about 14 tokens a second, so that prompt takes about
     * 10 minutes before the model writes the JSON. A 10-minute limit cancelled
     * the request as the prompt finished.
     */
    private static final Duration REQUEST_TIMEOUT = Duration.ofMinutes(20);

    private final OllamaProperties properties;
    private final ObjectMapper mapper;
    private final HttpClient http;

    @Autowired
    public OllamaClient(OllamaProperties properties, ObjectMapper mapper) {
        this(properties, mapper, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build());
    }

    OllamaClient(OllamaProperties properties, ObjectMapper mapper, HttpClient http) {
        this.properties = properties;
        this.mapper = mapper;
        this.http = http;
    }

    @Override
    public String complete(String system, String user) {
        ObjectNode body = mapper.createObjectNode();
        body.put("model", properties.getModel());
        body.put("stream", false);
        body.put("think", false);
        body.put("format", "json");
        // Unload after the reply. Leaving the model loaded restores a hybrid
        // checkpoint from an earlier excerpt, and the next answer is written
        // without reading the new text.
        body.put("keep_alive", 0);
        body.set("messages", mapper.createArrayNode()
                .add(mapper.createObjectNode().put("role", "system").put("content", system))
                .add(mapper.createObjectNode().put("role", "user").put("content", user)));
        ObjectNode options = body.putObject("options");
        options.put("num_ctx", properties.getNumCtx());
        options.put("num_predict", properties.getNumPredict());
        options.put("temperature", 0);
        options.put("presence_penalty", 0);
        options.put("repeat_penalty", 1);
        options.put("seed", 7);

        HttpRequest request = HttpRequest.newBuilder(URI.create(chatUrl()))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                throw new IllegalStateException("Ollama returned HTTP " + response.statusCode());
            }
            JsonNode root = mapper.readTree(response.body());
            if (root.hasNonNull("error")) {
                throw new IllegalStateException(root.get("error").asText());
            }
            String content = root.path("message").path("content").asText("");
            if (content.isBlank()) {
                throw new IllegalStateException("Ollama returned an empty answer");
            }
            log.info("Ollama JSON: {}", content);
            return content;
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Ollama request failed: {}", ex.getMessage());
            String detail = ex.getMessage();
            String message = detail == null || detail.isBlank()
                    ? "Ollama did not answer"
                    : "Ollama did not answer (" + detail + ")";
            throw new IllegalStateException(message, ex);
        }
    }

    private String chatUrl() {
        String base = properties.getBaseUrl() == null ? "" : properties.getBaseUrl().strip();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/api/chat";
    }
}
