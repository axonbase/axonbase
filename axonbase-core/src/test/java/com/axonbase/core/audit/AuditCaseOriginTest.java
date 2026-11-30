package com.axonbase.core.audit;

import com.axonbase.common.AxonError;
import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.core.storage.MemoryBackend;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("Auditoria por IA: cada caso pertence ao banco de dados em que foi aberto, também depois do reinício")
class AuditCaseOriginTest {

    private final MemoryBackend backend = new MemoryBackend();

    private static Session local(String db) {
        Session s = Session.create();
        s.namespace("app");
        s.database(db);
        return s;
    }

    private static Map<String, AxonValue> claims(String scope, String db, String role) {
        Map<String, AxonValue> claims = new LinkedHashMap<>();
        claims.put("id", AxonValue.str("quem"));
        claims.put("scope", AxonValue.str(scope));
        if (!"ROOT".equals(scope)) {
            claims.put("ns", AxonValue.str("app"));
        }
        if ("DATABASE".equals(scope)) {
            claims.put("db", AxonValue.str(db));
        }
        claims.put("roles", AxonValue.str(role));
        return claims;
    }

    private static Session user(String scope, String db, String role) {
        Session s = local(db);
        s.auth(AxonValue.object(claims(scope, db, role)));
        return s;
    }

    private Datastore open() {
        Datastore ds = new Datastore(backend);
        ds.createDatabase("app", "main");
        ds.createDatabase("app", "outro");
        return ds;
    }

    private static AuditCase warning(String hash, AuditAuthor author) {
        return new AuditCase(hash, "alheio", "UPDATE segredo SET v = 'x'", "prot", "WARNING", 1L, author);
    }

    private static AiAuditCatalog cases(Datastore ds, String db) {
        return ds.findDatabase("app", db).auditCatalog();
    }

    private static List<String> seen(Datastore ds, Session who) {
        return ds.execute("SELECT * FROM AUDIT_CASES", who, null).asArray().stream()
            .map(row -> row.asObject().get("hash").asString()).sorted().toList();
    }

    private static void assertNotFound(Datastore ds, Session who, String hash) {
        for (String sql : List.of("SET AUDIT CASE '" + hash + "' DENIED REASON 'n'",
            "SET REASON AUDIT CASE '" + hash + "' 'n'")) {
            AxonError refused = assertThrows(AxonError.class, () -> ds.execute(sql, who, null), sql);
            assertEquals(true, refused.getMessage().contains(hash), sql + " -> " + refused.getMessage());
        }
    }

    @Test
    void depoisDoReinicioOCasoContinuaSoNoBancoDeOrigem() {
        cases(open(), "outro").addCase("h1", warning("h1", null));

        Datastore reopened = open();

        assertNotNull(cases(reopened, "outro").getCase("h1"));
        assertNull(cases(reopened, "main").getCase("h1"));
        assertEquals(List.of(), seen(reopened, user("DATABASE", "main", "operator")));
        assertEquals(List.of(), seen(reopened, local("main")));
        assertEquals(List.of("h1"), seen(reopened, user("DATABASE", "outro", "operator")));
        assertNotFound(reopened, user("DATABASE", "main", "operator"), "h1");
    }

    @Test
    void casoResolvidoTambemContinuaNoBancoDeOrigem() {
        Datastore first = open();
        cases(first, "outro").addCase("h2", warning("h2", null));
        first.execute("SET AUDIT CASE 'h2' DENIED REASON 'n'", user("DATABASE", "outro", "admin"), null);

        Datastore reopened = open();

        assertEquals(List.of(), seen(reopened, user("DATABASE", "main", "operator")));
        assertEquals(List.of("h2"), seen(reopened, user("DATABASE", "outro", "operator")));
    }

    @Test
    void casoAntigoDeUsuarioDeBancoVoltaAoBancoDoAutor() {
        // uma versão anterior gravava o caso sem o banco de origem
        new AiAuditCatalog(backend).addCase("h3", warning("h3",
            new AuditAuthor(AxonValue.object(claims("DATABASE", "outro", "operator")), Map.of(), false)));

        Datastore ds = open();

        assertEquals(List.of(), seen(ds, local("main")));
        assertEquals(List.of("h3"), seen(ds, user("DATABASE", "outro", "operator")));
    }

    @Test
    void casoAntigoDeOrigemDesconhecidaSoApareceParaEscopoDeRaiz() {
        new AiAuditCatalog(backend).addCase("h4", warning("h4", null));

        Datastore ds = open();

        assertEquals(List.of(), seen(ds, user("DATABASE", "main", "operator")));
        assertEquals(List.of(), seen(ds, user("NAMESPACE", "main", "admin")));
        assertNotFound(ds, user("DATABASE", "main", "admin"), "h4");
        assertEquals(List.of("h4"), seen(ds, user("ROOT", "main", "admin")));
        assertEquals(List.of("h4"), seen(ds, local("main")));
    }

    @Test
    void casoDeOrigemDesconhecidaPodeSerNegadoMasNaoExecutado() {
        new AiAuditCatalog(backend).addCase("h6", warning("h6",
            new AuditAuthor(AxonValue.object(claims("ROOT", "main", "operator")), Map.of(), false)));
        Datastore ds = open();
        Session root = user("ROOT", "main", "admin");

        AxonError refused = assertThrows(AxonError.class,
            () -> ds.execute("SET AUDIT CASE 'h6' AUTHORIZED REASON 'n'", root, null));

        assertEquals(true, refused.getMessage().contains("h6"), refused.getMessage());
        assertEquals("PENDING", cases(ds, "main").getCase("h6").status());
        ds.execute("SET AUDIT CASE 'h6' DENIED REASON 'n'", root, null);
        assertEquals("DENIED", cases(ds, "main").getCase("h6").status());
    }

    @Test
    void casoAntigoApareceAoAutorMasNaoAUmHomonimo() {
        new AiAuditCatalog(backend).addCase("h7", new AuditCase("h7", "quem", "RETURN 1", "prot", "WARNING", 1L,
            new AuditAuthor(AxonValue.object(claims("NAMESPACE", "main", "operator")), Map.of(), false)));

        Datastore ds = open();

        assertEquals(List.of("h7"), seen(ds, user("NAMESPACE", "main", "operator")));
        assertEquals(List.of(), seen(ds, user("DATABASE", "main", "admin")));
    }

    @Test
    void resolverUmCasoAntigoNaoLheAtribuiUmaOrigem() {
        new AiAuditCatalog(backend).addCase("h5", warning("h5", null));
        open().execute("SET AUDIT CASE 'h5' DENIED REASON 'n'", user("ROOT", "main", "admin"), null);

        Datastore reopened = open();

        assertEquals(List.of(), seen(reopened, user("DATABASE", "outro", "operator")));
        assertEquals(List.of("h5"), seen(reopened, user("ROOT", "outro", "admin")));
    }
}
