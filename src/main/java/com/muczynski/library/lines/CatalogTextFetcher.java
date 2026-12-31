/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.lines;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;

/** Downloads the book text behind a catalog entry's free-text link. */
@Component
public class CatalogTextFetcher {

    private static final Logger log = LoggerFactory.getLogger(CatalogTextFetcher.class);
    static final int MAX_BYTES = 12_000_000;
    private static final String USER_AGENT = "library-catalog/1 (family library; low volume)";

    private final HttpClient http;

    @Autowired
    public CatalogTextFetcher() {
        this(HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(20))
                .build());
    }

    CatalogTextFetcher(HttpClient http) {
        this.http = http;
    }

    /** The book text, or null when no link could be read. */
    public String fetch(String freeTextField) {
        return fetch(freeTextField, this::download);
    }

    static String fetch(String freeTextField, PageSource source) {
        String best = null;
        for (String url : CatalogBookText.candidateUrls(freeTextField)) {
            String raw;
            try {
                raw = source.get(url);
            } catch (RuntimeException ex) {
                log.warn("Could not download {}: {}", url, ex.getMessage());
                continue;
            }
            String text = CatalogBookText.clean(raw);
            if (text.length() < CatalogBookText.MIN_CHARS) {
                continue;
            }
            best = text;
            break;
        }
        return best;
    }

    private String download(String url) {
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(90))
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "text/plain, text/html;q=0.5, */*;q=0.1")
                    .GET()
                    .build();
        } catch (IllegalArgumentException ex) {
            log.warn("Skipping free-text link {}: {}", url, ex.getMessage());
            return null;
        }
        try {
            HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() / 100 != 2) {
                response.body().close();
                log.info("Free-text link {} returned HTTP {}", url, response.statusCode());
                return null;
            }
            Charset charset = charset(response);
            try (InputStream body = response.body()) {
                byte[] data = body.readNBytes(MAX_BYTES + 1);
                int used = Math.min(data.length, MAX_BYTES);
                if (data.length > MAX_BYTES) {
                    log.warn("Free-text link {} is longer than {} bytes; the ending may be cut off", url, MAX_BYTES);
                }
                return new String(data, 0, used, charset);
            }
        } catch (Exception ex) {
            log.warn("Could not download {}: {}", url, ex.getMessage());
            return null;
        }
    }

    private static Charset charset(HttpResponse<?> response) {
        String type = response.headers().firstValue("Content-Type").orElse("");
        int marker = type.toLowerCase(Locale.ROOT).indexOf("charset=");
        if (marker < 0) {
            return StandardCharsets.UTF_8;
        }
        String name = type.substring(marker + "charset=".length()).split("[;\\s]")[0].replace("\"", "").trim();
        try {
            return Charset.forName(name);
        } catch (Exception ex) {
            return StandardCharsets.UTF_8;
        }
    }

    @FunctionalInterface
    interface PageSource {
        /** Page body, or null when that URL cannot be read. */
        String get(String url);
    }
}
