package com.axonbase.server;

import com.axonbase.core.engine.Datastore;
import com.axonbase.core.security.AuthCatalog;
import com.axonbase.value.AxonJson;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A rota de tabela responde uma recusa do motor como o {@code /sql}: 400 em JSON, sem página de erro. */
class TableRouteRefusalTest {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Test
    void escritaRecusadaVoltaEmJsonSemDetalhesDoServidor() throws Exception {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        ds.authCatalog().defineUser("visao", AuthCatalog.Scope.ROOT, null, null, "pw", List.of("viewer"), List.of());
        AxonServer server = AxonServer.startRandomPort(ds, "secret-testing", "root", "pw", true);
        try {
            String base = "http://127.0.0.1:" + server.port();
            HttpResponse<String> signin = HTTP.send(HttpRequest.newBuilder().uri(URI.create(base + "/signin"))
                .POST(HttpRequest.BodyPublishers.ofString("{\"user\":\"visao\",\"pass\":\"pw\"}")).build(),
                HttpResponse.BodyHandlers.ofString());
            String token = AxonJson.parseDocument(signin.body()).asObject().get("token").asString();

            HttpResponse<String> refused = HTTP.send(HttpRequest.newBuilder().uri(URI.create(base + "/table/item"))
                .header("Authorization", "Bearer " + token).header("Axon-Ns", "app").header("Axon-Db", "main")
                .POST(HttpRequest.BodyPublishers.ofString("{\"nome\":\"x\"}")).build(),
                HttpResponse.BodyHandlers.ofString());

            assertEquals(400, refused.statusCode(), refused.body());
            AxonValue body = AxonJson.parseDocument(refused.body());
            assertEquals("ERR", body.asObject().get("status").asString());
            assertTrue(!refused.body().contains("AxonError"), refused.body());
        } finally {
            server.stop();
        }
    }
}
