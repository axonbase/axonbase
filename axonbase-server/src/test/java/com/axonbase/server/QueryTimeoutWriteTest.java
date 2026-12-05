package com.axonbase.server;

import com.axonbase.core.Session;
import com.axonbase.core.cluster.CommitCoordinator;
import com.axonbase.core.engine.Datastore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Prazo de consulta em escritas: a resposta de erro nunca esconde uma gravação")
class QueryTimeoutWriteTest {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final long TIMEOUT_MS = 200;

    private static AxonServer server(Datastore datastore) throws Exception {
        return AxonServer.start(datastore, "segredo-de-teste",
            ServerConfig.load(Path.of("nao-existe.conf"), Map.of("AXON_PORT", "0", "AXON_REQUIRE_AUTH", "false",
                "AXON_QUERY_TIMEOUT", String.valueOf(TIMEOUT_MS))));
    }

    private static Datastore datastore() {
        Datastore datastore = Datastore.memory();
        datastore.createDatabase("n", "d");
        return datastore;
    }

    private static int rows(Datastore datastore, String table) {
        Session session = Session.create();
        session.namespace("n");
        session.database("d");
        return datastore.execute("SELECT * FROM " + table, session, null).asArray().size();
    }

    private static String post(AxonServer server, String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
            .header("Axon-Ns", "n").header("Axon-Db", "d")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString()).body();
    }

    /** Confirmação que demora mais que o prazo: o commit já começou quando ele estoura. */
    private static void slowCommit(Datastore datastore) {
        datastore.commitCoordinator((CommitCoordinator) (node, batch) -> {
            LockSupport.parkNanos(TIMEOUT_MS * 4 * 1_000_000L);
            return 1;
        }, "n1");
    }

    @Test
    void commitEmAndamentoNoPrazoRespondeSucessoNoSql() throws Exception {
        Datastore datastore = datastore();
        AxonServer server = server(datastore);
        try {
            slowCommit(datastore);

            String body = post(server, "/sql", "INSERT INTO t (id, n) VALUES (1, 1)");

            assertTrue(!body.contains("\"ERR\""), body);
            assertEquals(1, rows(datastore, "t"));
        } finally {
            server.stop();
        }
    }

    @Test
    void commitEmAndamentoNoPrazoRespondeSucessoNoRpc() throws Exception {
        Datastore datastore = datastore();
        AxonServer server = server(datastore);
        try {
            slowCommit(datastore);

            String body = post(server, "/rpc",
                "{\"id\":1,\"method\":\"query\",\"params\":[\"INSERT INTO t (id, n) VALUES (1, 1)\"]}");

            assertTrue(!body.contains("\"error\""), body);
            assertEquals(1, rows(datastore, "t"));
        } finally {
            server.stop();
        }
    }

    @Test
    void scriptParcialmenteAplicadoDizIsso() throws Exception {
        Datastore datastore = datastore();
        Session session = Session.create();
        session.namespace("n");
        session.database("d");
        StringBuilder load = new StringBuilder("INSERT INTO big (id, v) VALUES (0, 0)");
        for (int i = 1; i < 20_000; i++) {
            load.append(",(").append(i).append(", ").append(i % 10).append(')');
        }
        datastore.execute(load.toString(), session, null);
        AxonServer server = server(datastore);
        try {
            String body = post(server, "/sql", "INSERT INTO a (id) VALUES (1);"
                + "SELECT * FROM big WHERE v = 5;".repeat(400) + "INSERT INTO b (id) VALUES (1);");

            assertTrue(body.contains("já tinha sido aplicada"), body);
            assertEquals(1, rows(datastore, "a"));
            assertEquals(0, rows(datastore, "b"));
        } finally {
            server.stop();
        }
    }

    @Test
    void falhaSemMensagemNuncaViraSucesso() throws Exception {
        // expressão funda demais: a pilha estoura e o erro não traz mensagem
        String sql = "SELECT VALUE " + "(".repeat(100_000) + "1" + ")".repeat(100_000);
        AxonServer server = AxonServer.start(datastore(), "segredo-de-teste",
            ServerConfig.load(Path.of("nao-existe.conf"), Map.of("AXON_PORT", "0", "AXON_REQUIRE_AUTH", "false",
                "AXON_QUERY_TIMEOUT", "60000")));
        try {
            String body = post(server, "/sql", sql);

            assertTrue(body.contains("\"ERR\"") && body.contains("StackOverflowError"), body);
        } finally {
            server.stop();
        }
    }
}
