package com.axonbase.server;

import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.core.security.AuthCatalog;
import com.axonbase.value.AxonJson;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Ligação entre bancos de dados com usuário de um só banco de dados")
class DatabaseLinkScopedUserTest {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private final Datastore remote = Datastore.memory();
    private final Datastore local = Datastore.memory();
    private AxonServer server;

    @BeforeEach
    void start() throws Exception {
        remote.createDatabase("loja", "estoque");
        remote.createDatabase("loja", "folha");
        remoteRun("estoque", "CREATE item:a SET quantidade = 10");
        remoteRun("folha", "CREATE salario:a SET valor = 1");
        define("operador", "estoque", "operator");
        define("leitor", "estoque", "viewer");
        server = AxonServer.startRandomPort(remote, "secret-testing", "root", "root-password", true);
    }

    @AfterEach
    void stop() throws Exception {
        server.stop();
    }

    @Test
    void signinComNamespaceEBancoDeDadosAutenticaOUsuarioDele() throws Exception {
        HttpResponse<String> response = signin("{\"user\":\"operador\",\"pass\":\"pw-operador\","
            + "\"ns\":\"loja\",\"db\":\"estoque\"}");

        assertEquals(200, response.statusCode(), response.body());
        String token = AxonJson.parseDocument(response.body()).asObject().get("token").asString();
        assertEquals(200, sql(token, "estoque", "SELECT * FROM item").statusCode());
        assertEquals(401, sql(token, "folha", "SELECT * FROM salario").statusCode());
    }

    @Test
    void signinSemEscopoOuComOutroBancoDeDadosContinuaRecusado() throws Exception {
        assertEquals(401, signin("{\"user\":\"operador\",\"pass\":\"pw-operador\"}").statusCode());
        assertEquals(401, signin("{\"user\":\"operador\",\"pass\":\"pw-operador\","
            + "\"ns\":\"loja\",\"db\":\"folha\"}").statusCode());
        assertEquals(400, signin("{\"user\":\"operador\",\"pass\":\"pw-operador\",\"ns\":1}").statusCode());
    }

    @Test
    void escopoNuloValeComoAusente() throws Exception {
        assertEquals(200,
            signin("{\"user\":\"root\",\"pass\":\"root-password\",\"ns\":null,\"db\":null}").statusCode());
    }

    @Test
    void ligacaoComUsuarioDoBancoDeDadosLeGravaECompensa() {
        link("estoque", "operador");
        localRun("CREATE SAGA pedido WITH DATABASES 'estoque'");

        assertEquals(10, quantity());
        localRun("BEGIN SAGA pedido WITH CORRELATION 'p1'");
        localRun("JOIN SAGA pedido WITH CORRELATION 'p1'; UPDATE estoque.item:a SET quantidade = 9");
        assertEquals(9, quantity());
        localRun("CANCEL SAGA pedido WITH CORRELATION 'p1'");

        assertEquals(10, quantity());
    }

    @Test
    void ligacaoRespeitaOPapelDoUsuario() {
        link("estoque", "leitor");

        assertEquals(10, quantity());
        assertThrows(RuntimeException.class, () -> localRun("UPDATE estoque.item:a SET quantidade = 0"));
        assertEquals(10, quantity());
    }

    @Test
    void ligacaoDeUmUsuarioNaoAlcancaOutroBancoDeDados() {
        localRun("CREATE DATABASE LINK \"folha\" CONNECT BY \"http://127.0.0.1:" + server.port()
            + "\" WITH ns=\"loja\" db=\"folha\" user=\"operador\" password=\"pw-operador\"");

        RuntimeException error = assertThrows(RuntimeException.class, () -> localRun("SELECT * FROM folha.salario"));

        assertTrue(error.getMessage().contains("401"), error.getMessage());
    }

    private void define(String name, String database, String role) {
        remote.authCatalog().defineUser(name, AuthCatalog.Scope.DATABASE, "loja", database, "pw-" + name,
            List.of(role), List.of());
    }

    private void link(String database, String user) {
        localRun("CREATE DATABASE LINK \"" + database + "\" CONNECT BY \"http://127.0.0.1:" + server.port()
            + "\" WITH ns=\"loja\" db=\"" + database + "\" user=\"" + user + "\" password=\"pw-" + user + "\"");
    }

    private long quantity() {
        return localRun("SELECT * FROM estoque.item:a").asArray().get(0).asObject().get("quantidade").asLong();
    }

    private AxonValue localRun(String statement) {
        Session session = Session.create();
        session.namespace("loja");
        session.database("pedidos");
        return local.execute(statement, session, null);
    }

    private void remoteRun(String database, String statement) {
        Session session = Session.create();
        session.namespace("loja");
        session.database(database);
        remote.execute(statement, session, null);
    }

    private HttpResponse<String> signin(String body) throws Exception {
        return HTTP.send(HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + server.port() + "/signin"))
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> sql(String token, String database, String statement) throws Exception {
        return HTTP.send(HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + server.port() + "/sql"))
            .header("Authorization", "Bearer " + token)
            .header("Axon-Ns", "loja")
            .header("Axon-Db", database)
            .POST(HttpRequest.BodyPublishers.ofString(statement))
            .build(), HttpResponse.BodyHandlers.ofString());
    }
}
