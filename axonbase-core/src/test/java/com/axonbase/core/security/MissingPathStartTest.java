package com.axonbase.core.security;

import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code dono.equipe} num registro sem {@code dono} não pode ler o {@code equipe} do próprio registro. */
@DisplayName("Caminho cujo primeiro campo falta não cai no próprio registro")
class MissingPathStartTest {

    private final Datastore ds = Datastore.memory();

    @BeforeEach
    void data() {
        ds.createDatabase("t", "d");
        run("CREATE u:a SET equipe = 'a'");
        run("CREATE doc:ligado SET dono = u:a, n = 0");
        run("CREATE doc:sem SET equipe = 'a', n = 0");
        run("CREATE doc:nulo SET dono = null, equipe = 'a', n = 0");
    }

    private static Session local() {
        Session s = Session.create();
        s.namespace("t");
        s.database("d");
        return s;
    }

    private static Session operator(String... dataRules) {
        Session s = local();
        Map<String, AxonValue> claims = new LinkedHashMap<>();
        claims.put("id", AxonValue.str("op"));
        claims.put("scope", AxonValue.str("DATABASE"));
        claims.put("ns", AxonValue.str("t"));
        claims.put("db", AxonValue.str("d"));
        claims.put("roles", AxonValue.str("operator"));
        if (dataRules.length > 0) {
            claims.put("data_rules", AxonValue.str(String.join(",", dataRules)));
        }
        s.auth(AxonValue.object(claims));
        return s;
    }

    private AxonValue run(String sql) {
        return ds.execute(sql, local(), null);
    }

    private AxonValue n(String id) {
        AxonValue out = run("SELECT * FROM " + id);
        return (out.isArray() ? out.asArray().get(0) : out).asObject().get("n");
    }

    private String ids(String sql, Session who) {
        AxonValue out = ds.execute(sql, who, null);
        return out.asArray().stream().map(r -> r.asObject().get("id").asString()).sorted().toList().toString();
    }

    private void refusedOrIgnored(String sql, Session who) {
        try {
            ds.execute(sql, who, null);
        } catch (RuntimeException refused) {
            assertTrue(refused.getMessage().contains("permission denied")
                || refused.getMessage().contains("permissão"), refused.getMessage());
        }
    }

    @Test
    void whereComum() {
        assertEquals("[doc:ligado]", ids("SELECT * FROM doc WHERE dono.equipe = 'a'", local()));
        assertTrue(run("SELECT dono.equipe AS e FROM doc:sem").asObject().get("e").isNull());
    }

    @Test
    void nomeDaTabelaContinuaQualificando() {
        assertEquals("[doc:nulo, doc:sem]", ids("SELECT * FROM doc WHERE doc.equipe = 'a'", local()));
        AxonValue grouped = run("SELECT doc.equipe AS e, count() AS c FROM doc GROUP BY doc.equipe ORDER BY c");
        assertEquals(2, grouped.asArray().size());
        assertEquals("a", grouped.asArray().get(1).asObject().get("e").asString());
    }

    @Test
    void apelidoContinuaQualificando() {
        assertEquals("[doc:nulo, doc:sem]", ids("SELECT * FROM doc d WHERE d.equipe = 'a'", local()));
        assertEquals("[{\"d.equipe\": \"a\", \"d.dono.equipe\": null}]",
            run("SELECT d.equipe, d.dono.equipe FROM doc d WHERE d.equipe = 'a' AND d.id = 'doc:sem'").toString());
        assertEquals("[doc:ligado]", ids("SELECT * FROM doc d WHERE d.dono.equipe = 'a' ORDER BY d.n", local()));

        run("CREATE o:1 SET alvo = 'doc:sem', total = 5");
        AxonValue joined = run("SELECT d.equipe, p.total FROM doc d JOIN o p ON d.id = p.alvo");
        assertEquals("[{\"d.equipe\": \"a\", \"p.total\": 5}]", joined.toString());

        run("UPDATE doc d SET d.n = d.n + 7 WHERE d.id = 'doc:sem'");
        assertEquals("[doc:sem]", ids("SELECT * FROM doc WHERE n = 7", local()));
        run("DELETE doc d WHERE d.n = 7");
        assertEquals(2, run("SELECT * FROM doc").asArray().size());
    }

    @Test
    void dataRuleNaLeituraEscritaECriacao() {
        run("CREATE DATA RULE minha APPLY dono.equipe = 'a'");
        Session who = operator("minha");

        assertEquals("[doc:ligado]", ids("SELECT * FROM doc", who));
        refusedOrIgnored("UPDATE doc SET n = 1", who);
        refusedOrIgnored("DELETE doc:sem", who);
        refusedOrIgnored("DELETE doc:nulo", who);
        refusedOrIgnored("CREATE doc:novo SET equipe = 'a'", who);

        assertEquals(0, n("doc:sem").asLong());
        assertEquals(0, n("doc:nulo").asLong());
        assertEquals(3, run("SELECT * FROM doc").asArray().size());
    }

    @Test
    void permissionsDaTabela() {
        run("DEFINE TABLE doc PERMISSIONS FOR select WHERE dono.equipe = 'a' FOR update WHERE dono.equipe = 'a' "
            + "FOR delete WHERE dono.equipe = 'a' FOR create WHERE dono.equipe = 'a'");
        Session who = operator();

        assertEquals("[doc:ligado]", ids("SELECT * FROM doc", who));
        refusedOrIgnored("UPDATE doc SET n = 1", who);
        refusedOrIgnored("DELETE doc:sem", who);
        refusedOrIgnored("CREATE doc:novo SET equipe = 'a'", who);

        // as PERMISSIONS valem também para a sessão local: abre a leitura para conferir o que ficou gravado
        run("DEFINE TABLE doc PERMISSIONS FOR select WHERE true");
        assertEquals(0, n("doc:sem").asLong());
        assertEquals(3, run("SELECT * FROM doc").asArray().size());
    }
}
