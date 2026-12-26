package kr.visitkorea.witheval.config.support;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 데이터랩 포털 HTML (GNB 라벨 검증용). */
public final class DatalabPortalHtmlFetcher {

    public static final String PORTAL_BASE = "https://datalab.visitkorea.or.kr";

    private static final HttpClient CLIENT =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    private static final Map<String, String> CACHE = new ConcurrentHashMap<>();

    private DatalabPortalHtmlFetcher() {}

    public static String fetchPath(String portalPath) throws IOException, InterruptedException {
        String key = portalPath.startsWith("http") ? portalPath : PORTAL_BASE + portalPath;
        String cached = CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        IOException last = null;
        for (int attempt = 0; attempt < 4; attempt++) {
            if (attempt > 0) {
                Thread.sleep(1500L * attempt);
            }
            try {
                String html = fetchOnce(key);
                CACHE.put(key, html);
                return html;
            } catch (IOException ex) {
                last = ex;
                if (!ex.getMessage().contains("HTTP 429")) {
                    throw ex;
                }
            }
        }
        throw last;
    }

    private static String fetchOnce(String url) throws IOException, InterruptedException {
        HttpRequest request =
                HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(30))
                        .header("User-Agent", "withEval-GnbAudit/1.0")
                        .GET()
                        .build();
        HttpResponse<InputStream> response =
                CLIENT.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() != 200) {
            throw new IOException("HTTP " + response.statusCode() + " for " + url);
        }
        try (InputStream in = response.body()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}