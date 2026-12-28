package com.axonbase.server;

import com.axonbase.core.Session;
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
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Piloto experimental de shards (docs/plano-piloto-shards.md): tudo atrás de AXON_GATEWAY_EXPERIMENTAL. */
class PilotGatewayTest {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final String SECRET = "segredo-do-gateway";

    private final List<AxonServer> shards = new ArrayList<>();
    private GatewayServer gateway;
    private final Map<String, String> extra = new LinkedHashMap<>();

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
        env.putAll(extra);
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

    @Test
    void movimentacaoComTabelaQueExpiraERecusada() throws Exception {
        cluster(true);
        sql("DEFINE TABLE pedido SHARD BY cliente_id");
        sql("DEFINE FIELD quando ON TABLE pedido TYPE datetime");
        sql("DEFINE PARTITION ON TABLE pedido FIELD quando INTERVAL 1d");
        orders(40);

        HttpResponse<String> moved = post(gateway.port(), "/admin/shard/move",
            "{\"slots\":\"0-699\",\"target\":\"s1\"}", Map.of("Authorization", "Bearer token-de-teste"));

        assertTrue(moved.body().contains("REFUSED"), moved.body());
        assertEquals(40, count("pedido"));
    }

    /** Um cliente que mora em cada shard, descoberto perguntando direto a eles. */
    private List<String> oneClientPerShard() throws Exception {
        orders(20);
        List<String> clients = new ArrayList<>();
        for (AxonServer shard : shards) {
            clients.add(ok(shard.port(), "SELECT VALUE cliente_id FROM pedido LIMIT 1").asArray().get(0).asString());
        }
        return clients;
    }

    private void paymentTables() throws Exception {
        sql("DEFINE TABLE pedido SHARD BY cliente_id");
        sql("DEFINE TABLE pagamento SHARD BY cliente_id");
        sql("DEFINE INDEX pagamento_idem ON TABLE pagamento COLUMNS cliente_id, chave UNIQUE");
    }

    private static String order(String id, String client, String key) {
        // sem id escolhido: o gateway recusa id próprio em tabela dividida por outro campo
        return "BEGIN; CREATE pedido SET cliente_id = '" + client + "', numero = '" + id + "', total = 50;"
            + " CREATE pagamento SET cliente_id = '" + client + "', pedido = '" + id
            + "', valor = 50, chave = '" + key + "'; COMMIT;";
    }

    @Test
    void pedidoEPagamentoSaoAtomicos() throws Exception {
        cluster(true);
        paymentTables();

        sql(order("p1", "c1", "abc"));

        assertEquals(1, count("pedido"));
        assertEquals(1, count("pagamento"));
    }

    @Test
    void falhaNoPagamentoDesfazOPedido() throws Exception {
        cluster(true);
        paymentTables();
        sql(order("p1", "c1", "abc"));

        HttpResponse<String> repeated = post(gateway.port(), "/sql", order("p2", "c1", "abc"), Map.of());

        assertTrue(repeated.statusCode() != 200, repeated.body());
        assertEquals(1, count("pedido"));
        assertEquals(1, count("pagamento"));
    }

    @Test
    void blocoEmShardsDiferentesERecusado() throws Exception {
        cluster(true);
        paymentTables();
        List<String> clients = oneClientPerShard();

        refused("BEGIN; CREATE pedido SET cliente_id = '" + clients.get(0) + "';"
            + " CREATE pagamento SET cliente_id = '" + clients.get(1) + "', chave = 'z'; COMMIT;");

        assertEquals(20, count("pedido"));
        assertEquals(0, count("pagamento"));
    }

    private RpcSocket subscribe(String client) throws Exception {
        RpcSocket socket = RpcSocket.open(gateway.port());
        socket.call("use", "[\"n\",\"d\"]");
        String reply = socket.call("query", "[\"LIVE SELECT * FROM posicao WHERE cliente_id = '" + client + "'\"]");
        assertTrue(reply.contains("\"result\""), reply);
        return socket;
    }

    @Test
    void assinaturaRecebeCriacaoEAtualizacao() throws Exception {
        cluster(true);
        sql("DEFINE TABLE posicao SHARD BY cliente_id");
        try (RpcSocket socket = subscribe("c1")) {
            sql("CREATE posicao SET cliente_id = 'c1', lat = 1");
            String created = socket.notification(10);
            assertTrue(created != null && created.contains("CREATE"), created);

            sql("UPDATE posicao SET lat = 2 WHERE cliente_id = 'c1'");
            String updated = socket.notification(10);
            assertTrue(updated != null && updated.contains("UPDATE"), updated);
        }
    }

    @Test
    void assinaturaNaoRecebeOutroCliente() throws Exception {
        cluster(true);
        sql("DEFINE TABLE posicao SHARD BY cliente_id");
        try (RpcSocket socket = subscribe("c1")) {
            sql("CREATE posicao SET cliente_id = 'c2'");
            sql("CREATE posicao SET cliente_id = 'c1'");

            assertTrue(socket.notification(10).contains("c1"));
            assertNull(socket.notification(1));
        }
    }

    @Test
    void semChaveERecusado() throws Exception {
        cluster(true);
        sql("DEFINE TABLE posicao SHARD BY cliente_id");
        try (RpcSocket socket = RpcSocket.open(gateway.port())) {
            socket.call("use", "[\"n\",\"d\"]");
            for (String query : List.of("LIVE SELECT * FROM posicao",
                "LIVE SELECT * FROM posicao WHERE cliente_id = 'c1' OR lat = 1", "SELECT * FROM posicao")) {
                String reply = socket.call("query", "[\"" + query + "\"]");
                assertTrue(reply.contains("\"error\""), query + " -> " + reply);
            }
        }
    }

    @Test
    void killEncerra() throws Exception {
        cluster(true);
        sql("DEFINE TABLE posicao SHARD BY cliente_id");
        try (RpcSocket socket = RpcSocket.open(gateway.port())) {
            socket.call("use", "[\"n\",\"d\"]");
            String reply = socket.call("query", "[\"LIVE SELECT * FROM posicao WHERE cliente_id = 'c1'\"]");
            String id = AxonJson.parseDocument(reply).asObject().get("result").asString();

            assertTrue(socket.call("kill", "[\"" + id + "\"]").contains("true"));
            sql("CREATE posicao SET cliente_id = 'c1'");

            assertNull(socket.notification(2));
        }
    }

    @Test
    void movimentacaoDeSlotsDesconecta() throws Exception {
        cluster(true);
        sql("DEFINE TABLE posicao SHARD BY cliente_id");
        try (RpcSocket socket = subscribe("c1")) {
            // tudo vai para um shard só: o dono do cliente muda, ou deixa de ser o que era
            HttpResponse<String> moved = post(gateway.port(), "/admin/shard/move",
                "{\"slots\":\"0-2047\",\"target\":\"s1\"}", Map.of("Authorization", "Bearer token-de-teste"));
            assertEquals(200, moved.statusCode(), moved.body());
            HttpResponse<String> back = post(gateway.port(), "/admin/shard/move",
                "{\"slots\":\"2048-4095\",\"target\":\"s0\"}", Map.of("Authorization", "Bearer token-de-teste"));
            assertEquals(200, back.statusCode(), back.body());

            assertEquals(1012, socket.closed.poll(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void repetirDropTtlParcialCompleta() throws Exception {
        cluster(true);
        sql("DEFINE TABLE pedido SHARD BY cliente_id");
        sql("DEFINE FIELD quando ON TABLE pedido TYPE datetime");
        sql("DEFINE TTL ON TABLE pedido FIELD quando AFTER 1h");
        // como se o primeiro shard já tivesse removido e o outro não
        ok(shards.get(0).port(), "DROP TTL ON TABLE pedido");

        sql("DROP TTL ON TABLE pedido");

        // em nenhum shard sobrou a regra: repetir de novo é erro, como num nó só
        HttpResponse<String> again = post(gateway.port(), "/sql", "DROP TTL ON TABLE pedido", Map.of());
        assertTrue(again.statusCode() != 200, again.body());
    }

    @Test
    void movimentacaoRecusaSeQualquerShardExpira() throws Exception {
        cluster(true);
        sql("DEFINE TABLE pedido SHARD BY cliente_id");
        sql("DEFINE FIELD quando ON TABLE pedido TYPE datetime");
        ok(shards.get(1).port(), "DEFINE TTL ON TABLE pedido FIELD quando AFTER 1h");

        HttpResponse<String> moved = post(gateway.port(), "/admin/shard/move",
            "{\"slots\":\"0-699\",\"target\":\"s1\"}", Map.of("Authorization", "Bearer token-de-teste"));

        assertTrue(moved.body().contains("REFUSED"), moved.body());
    }

    @Test
    void conexoesAlemDoLimiteSaoRecusadas() throws Exception {
        extra.put("AXON_GATEWAY_MAX_SOCKETS", "1");
        cluster(true);
        try (RpcSocket first = RpcSocket.open(gateway.port())) {
            assertThrows(ExecutionException.class, () -> RpcSocket.open(gateway.port()));
        }
    }

    @Test
    void usuarioDoBancoDeDadosAssina() throws Exception {
        Datastore ds = Datastore.memory();
        Session setup = Session.create();
        setup.namespace("n");
        setup.database("d");
        ds.execute("DEFINE TABLE posicao", setup, null);
        ds.execute("DEFINE USER app ON DATABASE PASSWORD \"senha-de-teste\" ROLES admin", setup, null);
        AxonServer server = AxonServer.startRandomPort(ds, "segredo-de-teste", "root", "raiz-de-teste", true);
        server.shardSecret(SECRET);
        shards.add(server);
        gateway = GatewayMain.start(GatewayMain.Config.from(Map.of(
            "AXON_GATEWAY_SHARDS", "s0=http://127.0.0.1:" + server.port(), "AXON_GATEWAY_PORT", "0",
            "AXON_SHARD_SECRET", SECRET, "AXON_GATEWAY_SHARD_USER", "root",
            "AXON_GATEWAY_SHARD_PASS", "raiz-de-teste", "AXON_GATEWAY_EXPERIMENTAL", "true",
            "AXON_GATEWAY_DEADLINE_MS", "10000")));

        try (RpcSocket socket = RpcSocket.open(gateway.port())) {
            String token = socket.call("signin",
                "[{\"user\":\"app\",\"pass\":\"senha-de-teste\",\"ns\":\"n\",\"db\":\"d\"}]");
            assertTrue(token.contains("\"result\""), token);
            socket.call("use", "[\"n\",\"d\"]");
            String reply = socket.call("query", "[\"LIVE SELECT * FROM posicao\"]");
            assertTrue(reply.contains("\"result\""), reply);
        }
    }

    @Test
    void semAChaveExperimentalNaoHaWebSocket() throws Exception {
        cluster(false);

        assertThrows(ExecutionException.class, () -> RpcSocket.open(gateway.port()));
    }
}
