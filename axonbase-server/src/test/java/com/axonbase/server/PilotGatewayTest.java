package com.axonbase.server;

import com.axonbase.core.engine.Datastore;
import com.axonbase.core.partition.PartitionMaintenance;
import com.axonbase.value.AxonJson;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Piloto experimental de shards (docs/plano-piloto-shards.md): tudo atrás de AXON_GATEWAY_EXPERIMENTAL. */
class PilotGatewayTest {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final String SECRET = "segredo-do-gateway";

    private final List<AxonServer> shards = new ArrayList<>();
    private GatewayServer gateway;

    @AfterEach
    void stop() throws Exception {
        if (gateway != null) {
            gateway.close();
        }
        for (AxonServer shard : shards) {
            shard.stop();
        }
    }

    private void cluster(boolean experimental) throws Exception {
        for (int i = 0; i < 2; i++) {
            Datastore ds = Datastore.memory();
            AxonServer server = AxonServer.startRandomPort(ds, "segredo-de-teste");
            // a expiração em segundo plano, que o Main liga e o startRandomPort não
            server.maintenance(new PartitionMaintenance(ds,
                PartitionMaintenance.Options.defaults().withInterval(Duration.ofSeconds(1)),
                System::currentTimeMillis).start());
            server.shardSecret(SECRET);
            shards.add(server);
        }
        Map<String, String> env = new LinkedHashMap<>();
        env.put("AXON_GATEWAY_SHARDS", "s0=http://127.0.0.1:" + shards.get(0).port()
            + ";s1=http://127.0.0.1:" + shards.get(1).port());
        env.put("AXON_GATEWAY_PORT", "0");
        env.put("AXON_SHARD_SECRET", SECRET);
        env.put("AXON_GATEWAY_ADMIN_TOKEN", "token-de-teste");
        env.put("AXON_GATEWAY_MAP_TTL_MS", "0");
        // folga para o primeiro pedido de um servidor recém subido numa máquina carregada
        env.put("AXON_GATEWAY_DEADLINE_MS", "10000");
        if (experimental) {
            env.put("AXON_GATEWAY_EXPERIMENTAL", "true");
        }
        gateway = GatewayMain.start(GatewayMain.Config.from(env));
    }

    private static HttpResponse<String> post(int port, String path, String body, Map<String, String> extra)
        throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("Axon-Ns", "n").header("Axon-Db", "d").header("Axon-Shard-Secret", SECRET)
            .POST(HttpRequest.BodyPublishers.ofString(body));
        extra.forEach(request::header);
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static AxonValue ok(int port, String script) throws Exception {
        HttpResponse<String> response = post(port, "/sql", script, Map.of());
        assertEquals(200, response.statusCode(), response.body());
        return AxonJson.parseDocument(response.body());
    }

    private AxonValue sql(String script) throws Exception {
        return ok(gateway.port(), script);
    }

    private void refused(String script) throws Exception {
        HttpResponse<String> response = post(gateway.port(), "/sql", script, Map.of());
        assertEquals(400, response.statusCode(), response.body());
        assertTrue(response.body().contains("REFUSED"), response.body());
    }

    private long count(String table) throws Exception {
        AxonValue rows = sql("SELECT count() FROM " + table + " GROUP ALL");
        if (rows.asArray().isEmpty()) {
            return 0;
        }
        return rows.asArray().get(0).asObject().get("count").asLong();
    }

    private void orders(int total) throws Exception {
        for (int i = 0; i < total; i++) {
            sql("CREATE pedido SET cliente_id = 'c" + i + "', quando = time::now()");
        }
    }

    @Test
    void semAChaveParticaoContinuaRecusada() throws Exception {
        cluster(false);
        sql("DEFINE TABLE pedido SHARD BY cliente_id");

        refused("DEFINE PARTITION ON TABLE pedido FIELD quando INTERVAL 5m");
        refused("DEFINE TTL ON TABLE pedido FIELD quando AFTER 1h");
    }

    @Test
    void particaoChegaATodosOsShards() throws Exception {
        cluster(true);
        sql("DEFINE TABLE pedido SHARD BY cliente_id");
        sql("DEFINE FIELD quando ON TABLE pedido TYPE datetime");
        sql("DEFINE PARTITION ON TABLE pedido FIELD quando INTERVAL 5m RETENTION 15m");

        orders(40);

        for (AxonServer shard : shards) {
            assertTrue(!ok(shard.port(), "SHOW PARTITIONS ON TABLE pedido").asArray().isEmpty(),
                "shard sem partição");
        }
        assertEquals(40, count("pedido"));
    }

    @Test
    void ttlRemoveEmTodosOsShards() throws Exception {
        cluster(true);
        sql("DEFINE TABLE pedido SHARD BY cliente_id");
        sql("DEFINE FIELD quando ON TABLE pedido TYPE datetime");
        sql("DEFINE TTL ON TABLE pedido FIELD quando AFTER 1s");
        orders(40);

        long limit = System.currentTimeMillis() + 90_000;
        while (count("pedido") > 0 && System.currentTimeMillis() < limit) {
            Thread.sleep(1_000);
        }

        assertEquals(0, count("pedido"));
    }

    @Test
    void dividirTabelaQueJaExpiraContinuaRecusado() throws Exception {
        cluster(true);
        sql("DEFINE TABLE pedido");
        sql("DEFINE PARTITION ON TABLE pedido FIELD quando INTERVAL 5m");

        refused("DEFINE TABLE pedido SHARD BY cliente_id");
    }

    @Test
    void camadaFriaEListagemRecusadas() throws Exception {
        cluster(true);
        sql("DEFINE TABLE pedido SHARD BY cliente_id");

        refused("DEFINE PARTITION ON TABLE pedido FIELD quando INTERVAL 5m COLD AFTER 1d");
        sql("DEFINE PARTITION ON TABLE pedido FIELD quando INTERVAL 5m");
        refused("ALTER PARTITION ON TABLE pedido AT d\"2026-12-01T00:00:00Z\" TO COLD");
        refused("SHOW PARTITIONS ON TABLE pedido");
    }

    @Test
    void indiceUnicoContinuaExigindoAChave() throws Exception {
        cluster(true);
        sql("DEFINE TABLE pedido SHARD BY cliente_id");

        refused("DEFINE INDEX numero ON TABLE pedido COLUMNS numero UNIQUE");
    }

    @Test
    void falhaParcialInformaQuemRecebeu() throws Exception {
        cluster(true);
        sql("DEFINE TABLE pedido SHARD BY cliente_id");
        AxonServer down = shards.get(1);
        int port = down.port();
        down.stop();

        HttpResponse<String> response = post(gateway.port(), "/sql",
            "DEFINE PARTITION ON TABLE pedido FIELD quando INTERVAL 5m", Map.of());

        assertTrue(response.body().contains("PARTIAL_WRITE"), response.body());
    }
}
