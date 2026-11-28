package com.axonbase.core.security;

import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code graph::trail} entrega os campos de um registro só a quem pode lê-lo, com as máscaras aplicadas. */
@DisplayName("graph::trail respeita PERMISSIONS, Data Rules e máscaras")
class GraphPermissionTest {

    private static Session local() {
        Session s = Session.create();
        s.namespace("app");
        s.database("main");
        return s;
    }

    private static Session member(String role, String... dataRules) {
        Session s = local();
        Map<String, AxonValue> claims = new LinkedHashMap<>();
        claims.put("id", AxonValue.str("leitor"));
        claims.put("scope", AxonValue.str("DATABASE"));
        claims.put("ns", AxonValue.str("app"));
        claims.put("db", AxonValue.str("main"));
        claims.put("roles", AxonValue.str(role));
        if (dataRules.length > 0) {
            claims.put("data_rules", AxonValue.array(List.of(dataRules).stream().map(AxonValue::str).toList()));
        }
        s.auth(AxonValue.object(claims));
        return s;
    }

    private static Datastore ds() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        run(ds, "CREATE pessoa:ana CONTENT {segredo: 'S-ANA', nivel: 1, cpf: 'CPF-ANA'}");
        run(ds, "CREATE pessoa:bia CONTENT {segredo: 'S-BIA', nivel: 2, cpf: 'CPF-BIA'}");
        run(ds, "RELATE pessoa:ana->segue->pessoa:bia");
        return ds;
    }

    private static AxonValue run(Datastore ds, String query) {
        return ds.execute(query, local(), null);
    }

    private static final String TRAIL = "RETURN graph::trail(pessoa:ana, pessoa:bia, 'segue', 3)";

    @Test
    @DisplayName("viewer com PERMISSIONS FOR select WHERE false recebe só ids e arestas")
    void viewerSemPermissaoDeLeitura() {
        Datastore ds = ds();
        run(ds, "DEFINE TABLE pessoa SCHEMALESS PERMISSIONS FOR select WHERE false");
        Session viewer = member("viewer");
        assertEquals(0, ds.execute("SELECT * FROM pessoa", viewer, null).asArray().size());

        AxonValue rows = ds.execute(TRAIL, viewer, null);

        assertEquals(2, rows.asArray().size());
        assertEquals(java.util.Set.of("id", "segue"), rows.asArray().get(0).asObject().keySet());
        assertEquals(java.util.Set.of("id"), rows.asArray().get(1).asObject().keySet());
    }

    @Test
    @DisplayName("Data Rule esconde o registro e mascara o campo no caminho")
    void dataRuleEMascara() {
        Datastore ds = ds();
        run(ds, "CREATE DATA RULE baixo APPLY nivel = 1 MASK FIELDS WITH '%cpf%'");

        String text = ds.execute(TRAIL, member("viewer", "baixo"), null).toString();

        assertTrue(text.contains("S-ANA"), text);
        assertFalse(text.contains("CPF-ANA"), text);
        assertFalse(text.contains("S-BIA"), text);
        assertFalse(text.contains("CPF-BIA"), text);
    }
}
