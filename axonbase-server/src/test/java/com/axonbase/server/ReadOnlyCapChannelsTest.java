package com.axonbase.server;

import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.core.security.AuthCatalog;
import com.axonbase.value.AxonJson;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** O teto {@code Axon-Role-Cap} vale em todos os canais, também no WebSocket e na depuração. */
class ReadOnlyCapChannelsTest {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private Datastore ds;
    private AxonServer server;
    private int port;

    @BeforeEach
    void subir() throws Exception {
        ds = Datastore.memory();
        ds.createDatabase("app", "main");
        ds.authCatalog().defineUser("sempapel", AuthCatalog.Scope.DATABASE, "app", "main", "pw",
            List.of(), List.of());
        Session local = Session.create();
        local.namespace("app");
        local.database("main");
        ds.execute("CREATE PROCEDURE grava(v) AS $$ db.exec('CREATE it CONTENT {v: $v}', {'v': v}) $$", local, null);
        server = AxonServer.startRandomPort(ds, "secret-testing", "root", "pw", true);
        port = server.port();
    }

    @AfterEach
    void descer() throws Exception {
        server.stop();
    }

    private String signin(String user) throws Exception {
        HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + port + "/signin"))
            .POST(HttpRequest.BodyPublishers.ofString("{\"user\":\"" + user + "\",\"pass\":\"pw\"}")).build(),
            HttpResponse.BodyHandlers.ofString());
        return AxonJson.parseDocument(r.body()).asObject().get("token").asString();
    }

    /** O {@code /signin} do HTTP não leva o banco: um usuário de banco entra pelo RPC. */
    private String signinOnDatabase(String user) throws Exception {
        HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + port + "/rpc"))
            .header("Axon-Ns", "app").header("Axon-Db", "main")
            .POST(HttpRequest.BodyPublishers.ofString("{\"id\":1,\"method\":\"signin\",\"params\":[{\"user\":\""
                + user + "\",\"pass\":\"pw\",\"ns\":\"app\",\"db\":\"main\"}]}")).build(),
            HttpResponse.BodyHandlers.ofString());
        AxonValue token = AxonJson.parseDocument(r.body()).asObject().get("result");
        assertTrue(token != null && token.isString(), r.body());
        return token.asString();
    }

    private static final class WsClient implements WebSocket.Listener {
        final LinkedBlockingQueue<String> frames = new LinkedBlockingQueue<>();
        private final StringBuilder partial = new StringBuilder();
        private WebSocket socket;
        private int nextId = 1;

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                frames.add(partial.toString());
                partial.setLength(0);
            }
            ws.request(1);
            return null;
        }

        @Override
        public void onOpen(WebSocket ws) {
            ws.request(1);
        }

        AxonValue call(String method, String paramsJson) throws Exception {
            int id = nextId++;
            socket.sendText("{\"id\":" + id + ",\"method\":\"" + method + "\",\"params\":" + paramsJson + "}", true)
                .join();
            for (;;) {
                String frame = frames.poll(10, TimeUnit.SECONDS);
                if (frame == null) {
                    throw new AssertionError("sem resposta do WebSocket para " + method);
                }
                AxonValue parsed = AxonJson.parseDocument(frame);
                AxonValue answered = parsed.asObject().get("id");
                if (answered != null && answered.isNumber() && answered.asLong() == id) {
                    return parsed;
                }
            }
        }
    }

    private WsClient capped(String token) throws Exception {
        WsClient client = new WsClient();
        client.socket = HTTP.newWebSocketBuilder().header("Axon-Role-Cap", "viewer")
            .buildAsync(URI.create("ws://127.0.0.1:" + port + "/rpc/ws"), client).join();
        assertTrue(client.frames.poll(10, TimeUnit.SECONDS).contains("hello"));
        assertFalse(client.call("use", "[\"app\",\"main\"]").asObject().containsKey("error"));
        assertFalse(client.call("authenticate", "[\"" + token + "\"]").asObject().containsKey("error"));
        return client;
    }

    @Test
    void tetoDeLeituraValeNoWebSocket() throws Exception {
        WsClient client = capped(signin("root"));
        try {
            AxonValue write = client.call("query", "[\"CREATE it:1\"]");
            AxonValue live = client.call("live", "[\"it\"]");

            assertTrue(write.asObject().containsKey("error"), write.toString());
            assertTrue(live.asObject().containsKey("error"), live.toString());
            assertFalse(client.call("query", "[\"SELECT * FROM it\"]").asObject().containsKey("error"));
        } finally {
            client.socket.sendClose(WebSocket.NORMAL_CLOSURE, "fim").join();
        }
    }

    @Test
    void tetoDeLeituraImpedeDepurarMesmoSemPapel() throws Exception {
        HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + port + "/admin/v1/databases/app/main/programs/grava/debug"))
            .header("Authorization", "Bearer " + signinOnDatabase("sempapel")).header("Axon-Role-Cap", "viewer")
            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[1]}")).build(),
            HttpResponse.BodyHandlers.ofString());

        assertEquals(403, r.statusCode(), r.body());
    }
}
