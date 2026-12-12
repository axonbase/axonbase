package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonJson;
import com.axonbase.value.AxonValue;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("SAGA: repetir CANCEL ou COMMIT termina o que uma falha deixou pela metade")
class SagaRetryTest {

    private final Datastore orchestrator = Datastore.memory();
    private final Session admin = scope("test", "orchestrator");
    private final Map<String, Participant> participants = new LinkedHashMap<>();

    @BeforeEach
    void start() throws IOException {
        for (String name : List.of("payments", "invoices", "stock")) {
            Participant participant = new Participant(name);
            participants.put(name, participant);
            run("CREATE DATABASE LINK \"" + name + "\" CONNECT BY \"" + participant.url()
                + "\" WITH ns=\"test\" db=\"" + name + "\" user=\"\" password=\"\"");
        }
        run("CREATE SAGA pedido WITH DATABASES 'payments', 'invoices', 'stock'");
    }

    @AfterEach
    void stop() {
        participants.values().forEach(p -> p.server.stop(0));
    }

    @Test
    void cancelRepetidoDepoisDeUmaFalhaCompensaTodos() {
        run("BEGIN SAGA pedido WITH CORRELATION 'c1'");
        participants.values().forEach(p -> p.write("c1"));
        participant("invoices").down = true;

        assertThrows(RuntimeException.class, () -> run("CANCEL SAGA pedido WITH CORRELATION 'c1'"));
        participant("invoices").down = false;
        run("CANCEL SAGA pedido WITH CORRELATION 'c1'");

        participants.values().forEach(p -> assertEquals(0, p.rows(), p.name));
        assertEquals("FAILED", sagaStatus("c1"));
    }

    @Test
    void commitRepetidoDepoisDeUmaFalhaConfirmaTodos() {
        run("BEGIN SAGA pedido WITH CORRELATION 'c2'");
        participants.values().forEach(p -> p.write("c2"));
        participant("invoices").down = true;

        assertThrows(RuntimeException.class, () -> run("COMMIT SAGA pedido WITH CORRELATION 'c2'"));
        participant("invoices").down = false;
        run("COMMIT SAGA pedido WITH CORRELATION 'c2'");

        participants.values().forEach(p -> assertEquals(1, p.rows(), p.name));
        assertEquals("COMMITTED", sagaStatus("c2"));
    }

    @Test
    void cancelNoOrquestradorAceitaParticipanteJaCancelado() {
        run("BEGIN SAGA pedido WITH CORRELATION 'c3'");
        participant("payments").write("c3");
        participant("payments").run("CANCEL SAGA pedido WITH CORRELATION 'c3'");

        run("CANCEL SAGA pedido WITH CORRELATION 'c3'");

        assertEquals("FAILED", sagaStatus("c3"));
    }

    @Test
    void cancelAlcancaQuemNuncaRecebeuOBegin() {
        participant("invoices").down = true;
        assertThrows(RuntimeException.class, () -> run("BEGIN SAGA pedido WITH CORRELATION 'c4'"));
        participant("invoices").down = false;
        participant("payments").write("c4");

        run("CANCEL SAGA pedido WITH CORRELATION 'c4'");

        assertEquals(0, participant("payments").rows());
        assertEquals("FAILED", sagaStatus("c4"));
    }

    @Test
    void cancelContinuaRecusadoSeUmParticipanteJaConfirmou() {
        run("BEGIN SAGA pedido WITH CORRELATION 'c5'");
        participant("stock").run("COMMIT SAGA pedido WITH CORRELATION 'c5'");

        RuntimeException error = assertThrows(RuntimeException.class,
            () -> run("CANCEL SAGA pedido WITH CORRELATION 'c5'"));

        assertTrue(error.getMessage().contains("stock"), error.getMessage());
        assertEquals("RUNNING", sagaStatus("c5"));
    }

    @Test
    void cancelNaoDaSucessoSeALigacaoPassouAApontarParaOutroServidor() throws IOException {
        run("BEGIN SAGA pedido WITH CORRELATION 'c6'");
        participant("payments").write("c6");
        Participant empty = new Participant("payments");
        participants.put("vazio", empty);
        point("payments", empty);

        assertThrows(RuntimeException.class, () -> run("CANCEL SAGA pedido WITH CORRELATION 'c6'"));
        assertEquals("RUNNING", sagaStatus("c6"));
    }

    @Test
    void cancelAlcancaOsParticipantesDoBeginMesmoComADefinicaoAlterada() {
        run("BEGIN SAGA pedido WITH CORRELATION 'c7'");
        participants.values().forEach(p -> p.write("c7"));
        run("ALTER SAGA pedido WITH DATABASES 'payments'");

        run("CANCEL SAGA pedido WITH CORRELATION 'c7'");

        participants.values().forEach(p -> assertEquals(0, p.rows(), p.name));
    }

    @Test
    void cancelNaoIgnoraPassoPendenteDeUmParticipanteEncerrado() {
        run("BEGIN SAGA pedido WITH CORRELATION 'c8'");
        participant("payments").write("c8");
        participant("payments").run("CANCEL SAGA pedido WITH CORRELATION 'c8'");
        participant("payments").system("UPDATE saga_step SET status = 'PREPARED'");

        assertThrows(RuntimeException.class, () -> run("CANCEL SAGA pedido WITH CORRELATION 'c8'"));
        assertEquals("RUNNING", sagaStatus("c8"));
    }

    @Test
    void commitNaoAproveitaAConfirmacaoDeUmaExecucaoAnteriorDaMesmaCorrelacao() {
        run("BEGIN SAGA pedido WITH CORRELATION 'c9'");
        run("COMMIT SAGA pedido WITH CORRELATION 'c9'");
        participant("payments").down = true;
        assertThrows(RuntimeException.class, () -> run("BEGIN SAGA pedido WITH CORRELATION 'c9'"));
        participant("payments").down = false;

        assertThrows(RuntimeException.class, () -> run("COMMIT SAGA pedido WITH CORRELATION 'c9'"));
        assertEquals("RUNNING", sagaStatus("c9"));
    }

    @Test
    void beginRepetidoNaoEsqueceQuemJaTinhaSidoAvisado() {
        run("BEGIN SAGA pedido WITH CORRELATION 'c10'");
        participants.values().forEach(p -> p.write("c10"));
        run("ALTER SAGA pedido WITH DATABASES 'payments'");
        run("BEGIN SAGA pedido WITH CORRELATION 'c10'");

        run("CANCEL SAGA pedido WITH CORRELATION 'c10'");

        participants.values().forEach(p -> assertEquals(0, p.rows(), p.name));
    }

    private void point(String link, Participant participant) {
        run("ALTER DATABASE LINK \"" + link + "\" CONNECT BY \"" + participant.url()
            + "\" WITH ns=\"test\" db=\"" + link + "\" user=\"\" password=\"\"");
    }

    private static Session scope(String ns, String db) {
        Session session = Session.create();
        session.namespace(ns);
        session.database(db);
        return session;
    }

    private AxonValue run(String statement) {
        return orchestrator.execute(statement, admin, null);
    }

    private String sagaStatus(String correlationId) {
        return run("SHOW SAGA TRANSACTION pedido '" + correlationId + "'")
            .asObject().get("saga").asObject().get("status").asString();
    }

    private Participant participant(String name) {
        return participants.get(name);
    }

    /** Outro servidor, atendendo {@code POST /sql} como o real; {@code down} simula a queda. */
    private static final class Participant {
        private final String name;
        private final Datastore datastore = Datastore.memory();
        private final HttpServer server;
        private volatile boolean down;

        private Participant(String name) throws IOException {
            this.name = name;
            datastore.createDatabase("test", name);
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", this::handle);
            server.start();
        }

        private String url() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        private AxonValue run(String statement) {
            return datastore.execute(statement, scope("test", name), null);
        }

        private void write(String correlationId) {
            Session session = scope("test", name);
            datastore.execute("JOIN SAGA pedido WITH CORRELATION '" + correlationId + "'", session, null);
            datastore.execute("CREATE item:" + correlationId + " SET v = 1", session, null);
        }

        private void system(String statement) {
            datastore.execute(statement, scope("system", "saga"), null);
        }

        private int rows() {
            return run("SELECT * FROM item").asArray().size();
        }

        private void handle(HttpExchange exchange) throws IOException {
            int code = 200;
            String body;
            if (down) {
                code = 503;
                body = "fora do ar";
            } else {
                String statement = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                try {
                    body = AxonJson.write(run(statement));
                } catch (RuntimeException e) {
                    code = 400;
                    body = e.getMessage();
                }
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(code, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        }
    }
}
