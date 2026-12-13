package dev.sylvyespvphud;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.loader.api.Version;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UpdateCheckerTest {
    private HttpServer server;
    private HttpClient client;

    @BeforeEach void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        client = HttpClient.newHttpClient();
    }

    @AfterEach void stopServer() {
        server.stop(0);
        client.close();
    }

    @Test void resolvesNewerVersionAndBuildsLinkFromTheTag() throws Exception {
        respond("/newer", 200, "{\"tag_name\":\"1.10.0\",\"html_url\":\"https://example.invalid/\"}");
        respond("/prefixed", 200, "{\"tag_name\":\"v1.3.1\"}");

        var release = check("/newer");
        assertEquals("1.10.0", release.version());
        assertEquals(URI.create("https://github.com/Sylvye/MacePvPMod/releases/tag/1.10.0"), release.url());

        var prefixed = check("/prefixed");
        assertEquals("1.3.1", prefixed.version());
        assertEquals(URI.create("https://github.com/Sylvye/MacePvPMod/releases/tag/v1.3.1"), prefixed.url());
    }

    @Test void ignoresEqualOlderOrInvalidReleases() throws Exception {
        respond("/equal", 200, "{\"tag_name\":\"1.3.0\"}");
        respond("/older", 200, "{\"tag_name\":\"1.2.18\"}");
        respond("/prerelease", 200, "{\"tag_name\":\"1.4.0-beta.1\"}");
        respond("/invalid", 200, "{\"tag_name\":\"v1.4.0/\"}");
        respond("/missing", 200, "{}");
        respond("/malformed", 200, "{tag_name:'1.4.0'}");
        for (String path : new String[]{"/equal", "/older", "/prerelease", "/invalid", "/missing", "/malformed"}) {
            assertNull(check(path), path);
        }
    }

    @Test void makesOneBackgroundRequestAndIgnoresHttpFailure() throws Exception {
        var received = new CountDownLatch(1);
        var releaseResponse = new CountDownLatch(1);
        var requests = new AtomicInteger();
        server.createContext("/unavailable", exchange -> {
            try (exchange) {
                requests.incrementAndGet();
                received.countDown();
                if (releaseResponse.await(5, TimeUnit.SECONDS)) exchange.sendResponseHeaders(503, -1);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            }
        });
        var result = UpdateChecker.check(client, request("/unavailable"), Version.parse("1.3.0"));
        try {
            assertTrue(received.await(3, TimeUnit.SECONDS));
            assertFalse(result.isDone());
        } finally {
            releaseResponse.countDown();
        }
        assertNull(result.get(5, TimeUnit.SECONDS));
        assertEquals(1, requests.get());
    }

    private UpdateChecker.Update check(String path) throws Exception {
        return UpdateChecker.check(client, request(path), Version.parse("1.3.0")).get(5, TimeUnit.SECONDS);
    }

    private HttpRequest request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path))
                .timeout(Duration.ofSeconds(4)).build();
    }

    private void respond(String path, int status, String body) {
        server.createContext(path, exchange -> {
            try (exchange) {
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
    }
}
