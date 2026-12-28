package com.axonbase.server;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RaftShardLiveTest {

    /** Premissa do piloto: de quais nós de um shard Raft sai o aviso de LIVE SELECT. */
    @Test
    void todosOsNosEmitemAvisos(@TempDir Path dir) throws Exception {
        try (RaftShard shard = RaftShard.start(dir, "s0", "segredo")) {
            RaftShard.Node leader = shard.leader();
            sql(leader, "DEFINE TABLE posicao");
            for (RaftShard.Node node : shard.nodes) {
                try (RpcSocket socket = RpcSocket.open(node.server().port())) {
                    socket.call("use", "[\"n\",\"d\"]");
                    socket.call("query", "[\"LIVE SELECT * FROM posicao\"]");

                    sql(leader, "CREATE posicao SET cliente_id = 'c1'");

                    assertNotNull(socket.notification(10), node.id() + " (líder: " + leader.id() + ")");
                }
            }
        }
    }

    @Test
    void trocaDeLiderDesconectaOCliente(@TempDir Path dir) throws Exception {
        try (RaftShard shard = RaftShard.start(dir, "s0", "segredo")) {
            sql(shard.leader(), "DEFINE TABLE posicao");
            Map<String, String> env = Map.of("AXON_GATEWAY_SHARDS", "s0=" + String.join(",", shard.endpoints()),
                "AXON_GATEWAY_PORT", "0", "AXON_SHARD_SECRET", "segredo", "AXON_GATEWAY_EXPERIMENTAL", "true",
                "AXON_GATEWAY_DEADLINE_MS", "10000");
            try (GatewayServer gateway = GatewayMain.start(GatewayMain.Config.from(env));
                 RpcSocket socket = RpcSocket.open(gateway.port())) {
                socket.call("use", "[\"n\",\"d\"]");
                String reply = socket.call("query", "[\"LIVE SELECT * FROM posicao\"]");
                assertTrue(reply.contains("\"result\""), reply);

                shard.stop(shard.leader());

                assertEquals(1012, socket.closed.poll(10, TimeUnit.SECONDS));
                shard.leader();
                try (RpcSocket again = RpcSocket.open(gateway.port())) {
                    again.call("use", "[\"n\",\"d\"]");
                    assertTrue(again.call("query", "[\"LIVE SELECT * FROM posicao\"]").contains("\"result\""));
                    sql(shard.leader(), "CREATE posicao SET cliente_id = 'c1'");
                    assertNotNull(again.notification(10));
                }
            }
        }
    }

    @Test
    void liderSemMaioriaDesconectaOCliente(@TempDir Path dir) throws Exception {
        try (RaftShard shard = RaftShard.start(dir, "s0", "segredo")) {
            sql(shard.leader(), "DEFINE TABLE posicao");
            Map<String, String> env = Map.of("AXON_GATEWAY_SHARDS", "s0=" + String.join(",", shard.endpoints()),
                "AXON_GATEWAY_PORT", "0", "AXON_SHARD_SECRET", "segredo", "AXON_GATEWAY_EXPERIMENTAL", "true",
                "AXON_GATEWAY_DEADLINE_MS", "10000");
            try (GatewayServer gateway = GatewayMain.start(GatewayMain.Config.from(env));
                 RpcSocket socket = RpcSocket.open(gateway.port())) {
                socket.call("use", "[\"n\",\"d\"]");
                assertTrue(socket.call("query", "[\"LIVE SELECT * FROM posicao\"]").contains("\"result\""));
                RaftShard.Node leader = shard.leader();

                // os dois seguidores caem: o líder continua de pé, mas não confirma mais nada
                shard.nodes.stream().filter(n -> n != leader).toList().forEach(shard::stop);

                assertEquals(1012, socket.closed.poll(10, TimeUnit.SECONDS));
            }
        }
    }

    private static void sql(RaftShard.Node node, String text) throws Exception {
        HttpResponse<String> answer = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create(node.endpoint() + "/sql")).header("Axon-Ns", "n").header("Axon-Db", "d")
            .POST(HttpRequest.BodyPublishers.ofString(text)).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, answer.statusCode(), answer.body());
    }
}
