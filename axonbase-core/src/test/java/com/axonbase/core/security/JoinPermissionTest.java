package com.axonbase.core.security;

import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** O JOIN aplica à tabela ligada a mesma condição de leitura de PERMISSIONS que o FROM. */
class JoinPermissionTest {

    private static Session local() {
        Session s = Session.create();
        s.namespace("app");
        s.database("main");
        return s;
    }

    private static Session user(String id, String... dataRules) {
        Session s = local();
        Map<String, AxonValue> claims = new LinkedHashMap<>();
        claims.put("id", AxonValue.str(id));
        claims.put("scope", AxonValue.str("DATABASE"));
        claims.put("ns", AxonValue.str("app"));
        claims.put("db", AxonValue.str("main"));
        claims.put("roles", AxonValue.str("editor"));
        if (dataRules.length > 0) {
            claims.put("data_rules", AxonValue.str(String.join(",", dataRules)));
        }
        s.auth(AxonValue.object(claims));
        return s;
    }

    private static Datastore ds() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        run(ds, "CREATE item:1 CONTENT {dono: 'ana', k: 1, nivel: 1, cpf: '111', valor: 'meu'}");
        run(ds, "CREATE item:2 CONTENT {dono: 'bia', k: 2, nivel: 1, cpf: '222', valor: 'segredo'}");
        run(ds, "CREATE pai:1 CONTENT {k: 1}");
        run(ds, "CREATE pai:2 CONTENT {k: 2}");
        run(ds, "DEFINE TABLE item SCHEMALESS PERMISSIONS FOR select WHERE dono = $auth.id");
        return ds;
    }

    private static AxonValue run(Datastore ds, String query) {
        return ds.execute(query, local(), null);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "SELECT * FROM pai JOIN item ON pai.k = item.k",
        "SELECT item.valor FROM pai JOIN item ON pai.k = item.k",
        "SELECT VALUE item.valor FROM pai JOIN item ON pai.k = item.k",
        "SELECT * FROM pai JOIN item:2 ON pai.k = item.k",
        "SELECT * FROM pai JOIN [item:2] ON pai.k = item.k",
        "LET $alvo = item:2; SELECT * FROM pai JOIN $alvo ON pai.k = alvo.k",
        "SELECT * FROM pai JOIN main.item ON pai.k = item.k",
        "RETURN (SELECT * FROM pai JOIN item ON pai.k = item.k)"})
    void joinNaoDevolveRegistroNegado(String query) {
        Datastore ds = ds();

        String result = ds.execute(query, user("ana"), null).toString();

        assertFalse(result.contains("segredo"), result);
    }

    @Test
    void joinContinuaDevolvendoOQueOUsuarioPodeLer() {
        Datastore ds = ds();

        AxonValue rows = ds.execute("SELECT * FROM pai JOIN item ON pai.k = item.k", user("ana"), null);

        assertEquals(1, rows.asArray().size(), rows.toString());
        assertEquals("meu", rows.asArray().get(0).asObject().get("item.valor").asString());
    }

    @Test
    void semODadoNoTokenOJoinNaoTrazATabelaLigada() {
        Datastore ds = ds();

        assertEquals(0, run(ds, "SELECT * FROM pai JOIN item ON pai.k = item.k").asArray().size());
    }

    @Test
    void permissaoEDataRuleValemNaTabelaLigada() {
        Datastore ds = ds();
        run(ds, "CREATE pai:3 CONTENT {k: 3}");
        run(ds, "CREATE item:3 CONTENT {dono: 'ana', k: 3, nivel: 2, cpf: '333', valor: 'outro'}");
        // a regra vale para as duas tabelas do JOIN: as linhas de pai também precisam do nível
        run(ds, "UPDATE pai SET nivel = 1");
        run(ds, "CREATE DATA RULE baixo APPLY nivel = 1 MASK FIELDS WITH '%cpf%'");

        String result = ds.execute("SELECT * FROM pai JOIN item ON pai.k = item.k", user("ana", "baixo"), null)
            .toString();

        assertTrue(result.contains("meu"), result);
        assertTrue(result.contains("***"), result);
        for (String hidden : new String[] {"segredo", "outro", "111", "222", "333"}) {
            assertFalse(result.contains(hidden), hidden + " em " + result);
        }
    }

    @Test
    void subconsultaDePermissaoComJoinContinuaLendoATabelaComoEla() {
        Datastore ds = ds();
        run(ds, "CREATE nota:1 CONTENT {nome: 'nota'}");
        run(ds, "DEFINE TABLE nota SCHEMALESS PERMISSIONS FOR select WHERE "
            + "(SELECT VALUE item.valor FROM pai JOIN item ON pai.k = item.k) CONTAINS 'segredo'");

        assertEquals("nota", ds.execute("RETURN nota:1.nome", user("ana"), null).asString());
    }

    @Test
    void permissaoQueCruzaAPropriaTabelaNaoEntraEmRecursao() {
        Datastore ds = ds();
        run(ds, "CREATE um:1 CONTENT {k: 1}");
        run(ds, "CREATE rec:1 CONTENT {k: 1}");
        run(ds, "DEFINE TABLE rec SCHEMALESS PERMISSIONS FOR select WHERE "
            + "(SELECT * FROM um JOIN rec ON um.k = rec.k) != []");

        assertEquals(1, ds.execute("SELECT * FROM um JOIN rec ON um.k = rec.k", user("ana"), null)
            .asArray().size());
        assertEquals(1, ds.execute("SELECT * FROM rec", user("ana"), null).asArray().size());
    }
}
