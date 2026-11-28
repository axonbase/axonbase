package com.axonbase.server;

import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.core.security.AuthCatalog;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A exportação não aplica PERMISSIONS: só um administrador do banco a recebe, como no /import. */
class ExportAuthorizationHttpTest {

    private Datastore ds;
    private AxonServer server;
    private SecurityHttp http;

    @BeforeEach
    void setUp() throws Exception {
        ds = Datastore.memory();
        ds.createDatabase("loja", "ops");
        ds.authCatalog().defineUser("leitor", AuthCatalog.Scope.DATABASE, "loja", "ops", "pw",
            List.of("viewer"), List.of());
        ds.authCatalog().defineUser("editor", AuthCatalog.Scope.DATABASE, "loja", "ops", "pw",
            List.of("operator"), List.of());
        ds.authCatalog().defineUser("chefe", AuthCatalog.Scope.DATABASE, "loja", "ops", "pw",
            List.of("admin"), List.of());
        Session s = Session.create();
        s.namespace("loja");
        s.database("ops");
        ds.execute("CREATE cofre:1 SET saldo = 'S-COFRE'", s, null);
        ds.execute("DEFINE TABLE cofre SCHEMALESS PERMISSIONS FOR select WHERE false", s, null);
        server = AxonServer.startRandomPort(ds, "secret-testing", "root", "pw", true);
        http = new SecurityHttp(server.port());
    }

    @AfterEach
    void tearDown() throws Exception {
        server.stop();
    }

    private HttpResponse<String> exportar(String... headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + server.port() + "/export"))
            .header("Axon-Ns", "loja").header("Axon-Db", "ops");
        for (int i = 0; i < headers.length; i += 2) {
            request.header(headers[i], headers[i + 1]);
        }
        return HttpClient.newHttpClient().send(request.GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> como(String user) throws Exception {
        return exportar("Authorization", "Bearer " + http.signin("loja", "ops", user, "pw"));
    }

    @Test
    void leitorEOperadorNaoExportam() throws Exception {
        for (String user : new String[] {"leitor", "editor"}) {
            HttpResponse<String> r = como(user);

            assertEquals(403, r.statusCode(), r.body());
            assertFalse(r.body().contains("S-COFRE"), r.body());
        }
    }

    @Test
    void administradorDoBancoERootExportam() throws Exception {
        for (HttpResponse<String> r : List.of(como("chefe"),
            exportar("Authorization", "Bearer " + http.rootToken("pw")))) {
            assertEquals(200, r.statusCode(), r.body());
            assertTrue(r.body().contains("S-COFRE"), r.body());
        }
    }

    @Test
    void tetoDePapelValeNoExport() throws Exception {
        HttpResponse<String> r = exportar("Authorization", "Bearer " + http.rootToken("pw"),
            "Axon-Role-Cap", "viewer");

        assertEquals(403, r.statusCode(), r.body());
    }

    @Test
    void semTokenContinuaRecusado() throws Exception {
        assertEquals(401, exportar().statusCode());
    }
}
