package com.axonbase.core.security;

import com.axonbase.common.AxonError;
import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * As PERMISSIONS da tabela da aresta valem no RELATE (FOR create numa aresta nova, FOR update numa que existe) e no
 * UNRELATE (FOR delete). A condição enxerga {@code in}, {@code out} e as propriedades da aresta.
 */
@DisplayName("RELATE e UNRELATE respeitam as PERMISSIONS da tabela da aresta")
class RelatePermissionTest {

    private static Session local() {
        Session s = Session.create();
        s.namespace("app");
        s.database("main");
        return s;
    }

    private static Session operator(String id) {
        Session s = local();
        Map<String, AxonValue> claims = new LinkedHashMap<>();
        claims.put("id", AxonValue.str(id));
        claims.put("scope", AxonValue.str("DATABASE"));
        claims.put("ns", AxonValue.str("app"));
        claims.put("db", AxonValue.str("main"));
        claims.put("roles", AxonValue.str("operator"));
        s.auth(AxonValue.object(claims));
        return s;
    }

    private static Session ana() {
        return operator("pessoa:ana");
    }

    private static Datastore ds(String... setup) {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        run(ds, "CREATE pessoa:ana; CREATE pessoa:bia; CREATE pessoa:cai");
        for (String statement : setup) {
            run(ds, statement);
        }
        return ds;
    }

    private static AxonValue run(Datastore ds, String query) {
        return ds.execute(query, local(), null);
    }

    private static boolean connected(Datastore ds, String from, String to) {
        return run(ds, "RETURN graph::connected(" + from + ", " + to + ", 'segue', 1)").asBool();
    }

    private static void assertDenied(Datastore ds, String query, Session who) {
        AxonError refused = assertThrows(AxonError.class, () -> ds.execute(query, who, null));
        assertTrue(refused.getMessage().contains("permission denied"), refused.getMessage());
    }

    private static int removed(Datastore ds, String query, Session who) {
        return ds.execute(query, who, null).asArray().size();
    }

    @Test
    @DisplayName("FOR create nega a aresta nova, para o operador e para a sessão local")
    void criacaoNegada() {
        Datastore ds = ds("DEFINE TABLE segue SCHEMALESS PERMISSIONS FOR create WHERE false");

        assertDenied(ds, "RELATE pessoa:ana->segue->pessoa:bia", ana());
        assertDenied(ds, "RELATE pessoa:ana->segue->pessoa:bia", local());

        assertEquals(false, connected(ds, "pessoa:ana", "pessoa:bia"));
    }

    @Test
    @DisplayName("criar a aresta não libera mais a leitura que depende dela")
    void semEscaladaPelaAresta() {
        Datastore ds = ds("CREATE grupo:aberto CONTENT {nome: 'aberto'}", "CREATE doc:1 CONTENT {texto: 'S-DOC'}",
            "DEFINE TABLE doc SCHEMALESS PERMISSIONS FOR select WHERE ->visivel->grupo.nome = 'aberto'",
            "DEFINE TABLE visivel SCHEMALESS PERMISSIONS FOR create WHERE false");

        assertDenied(ds, "RELATE doc:1->visivel->grupo:aberto", ana());

        assertEquals(0, ds.execute("SELECT * FROM doc", ana(), null).asArray().size());
    }

    @Test
    @DisplayName("um id ou um tipo de aresta com | não forja uma aresta da tabela protegida")
    void semArestaForjada() {
        Datastore ds = ds("CREATE grupo:aberto CONTENT {nome: 'aberto'}", "CREATE doc:a CONTENT {texto: 'S-DOC'}",
            "DEFINE TABLE doc SCHEMALESS PERMISSIONS FOR select WHERE ->visivel->grupo.nome = 'aberto'",
            "DEFINE TABLE visivel SCHEMALESS PERMISSIONS FOR create WHERE false");

        for (String forged : new String[] {
            // o resto do id vira o tipo da aresta de quem tem o id mais curto
            "RELATE doc:'a|visivel'->grupo->saberto:1",
            // o tipo da aresta carrega o destino
            "RELATE doc:a->`visivel|grupo|saberto`->pessoa:ana",
        }) {
            assertThrows(AxonError.class, () -> ds.execute(forged, ana(), null), forged);
            assertEquals(0, ds.execute("SELECT * FROM doc", ana(), null).asArray().size(), forged);
        }
        // o destino com | também corromperia o espelho da aresta
        assertThrows(AxonError.class,
            () -> ds.execute("RELATE pessoa:ana->segue->pessoa:'x|y'", ana(), null));
    }

    @Test
    @DisplayName("a condição enxerga as pontas: cada um só cria arestas que saem de si")
    void condicaoSobreAsPontas() {
        Datastore ds = ds("DEFINE TABLE segue SCHEMALESS PERMISSIONS FOR create WHERE in = $auth.id");

        ds.execute("RELATE pessoa:ana->segue->pessoa:bia", ana(), null);
        assertDenied(ds, "RELATE pessoa:bia->segue->pessoa:cai", ana());

        assertTrue(connected(ds, "pessoa:ana", "pessoa:bia"));
        assertEquals(false, connected(ds, "pessoa:bia", "pessoa:cai"));
    }

    @Test
    @DisplayName("a condição enxerga as propriedades da aresta nova")
    void condicaoSobreAsPropriedades() {
        Datastore ds = ds("DEFINE TABLE segue SCHEMALESS PERMISSIONS FOR create WHERE peso < 3");

        assertDenied(ds, "RELATE pessoa:ana->segue->pessoa:bia SET peso = 5", ana());
        ds.execute("RELATE pessoa:ana->segue->pessoa:cai SET peso = 1", ana(), null);

        assertEquals(false, connected(ds, "pessoa:ana", "pessoa:bia"));
        assertTrue(connected(ds, "pessoa:ana", "pessoa:cai"));
    }

    @Test
    @DisplayName("repetir o RELATE numa aresta que existe pede FOR update, sobre o estado anterior")
    void arestaExistentePedeUpdate() {
        Datastore ds = ds("RELATE pessoa:ana->segue->pessoa:bia SET fixa = true",
            "RELATE pessoa:ana->segue->pessoa:cai SET fixa = false",
            "DEFINE TABLE segue SCHEMALESS PERMISSIONS FOR update WHERE fixa = false");

        assertDenied(ds, "RELATE pessoa:ana->segue->pessoa:bia SET fixa = false", ana());
        ds.execute("RELATE pessoa:ana->segue->pessoa:cai SET nota = 'ok'", ana(), null);
        // aresta nova não é alteração
        ds.execute("RELATE pessoa:bia->segue->pessoa:cai SET fixa = true", ana(), null);

        String dump = ds.exportDatabase("app", "main");
        assertTrue(dump.contains("fixa = true"), dump);
        assertTrue(dump.contains("nota"), dump);
        // a de ana para bia continua protegida
        assertDenied(ds, "RELATE pessoa:ana->segue->pessoa:bia SET nota = 'x'", ana());
    }

    @Test
    @DisplayName("FOR delete mantém a aresta, que não aparece na resposta do UNRELATE")
    void remocaoNegada() {
        Datastore ds = ds("RELATE pessoa:ana->segue->pessoa:bia", "RELATE pessoa:ana->segue->pessoa:cai",
            "DEFINE TABLE segue SCHEMALESS PERMISSIONS FOR delete WHERE false");

        assertEquals(0, removed(ds, "UNRELATE pessoa:ana->segue->pessoa:bia", ana()));
        assertEquals(0, removed(ds, "UNRELATE pessoa:ana->segue", ana()));
        assertEquals(0, removed(ds, "UNRELATE pessoa:ana->segue", local()));

        assertTrue(connected(ds, "pessoa:ana", "pessoa:bia"));
        assertTrue(connected(ds, "pessoa:ana", "pessoa:cai"));
    }

    @Test
    @DisplayName("UNRELATE sem destino remove só as arestas que a condição permite")
    void remocaoParcial() {
        Datastore ds = ds("RELATE pessoa:ana->segue->pessoa:bia SET fixa = true",
            "RELATE pessoa:ana->segue->pessoa:cai",
            "DEFINE TABLE segue SCHEMALESS PERMISSIONS FOR delete WHERE fixa != true AND in = $auth.id");

        assertEquals(1, removed(ds, "UNRELATE pessoa:ana->segue", ana()));

        assertTrue(connected(ds, "pessoa:ana", "pessoa:bia"));
        assertEquals(false, connected(ds, "pessoa:ana", "pessoa:cai"));
    }

    @Test
    @DisplayName("só FOR select na tabela da aresta, ou tabela sem PERMISSIONS, não muda nada")
    void semCondicaoDeEscrita() {
        Datastore ds = ds("DEFINE TABLE segue SCHEMALESS PERMISSIONS FOR select WHERE false");

        ds.execute("RELATE pessoa:ana->segue->pessoa:bia", ana(), null);
        ds.execute("RELATE pessoa:ana->segue->pessoa:bia SET peso = 1", ana(), null);
        ds.execute("RELATE pessoa:ana->gosta->pessoa:bia", ana(), null);

        assertEquals(1, removed(ds, "UNRELATE pessoa:ana->segue->pessoa:bia", ana()));
        assertEquals(1, removed(ds, "UNRELATE pessoa:ana->gosta", ana()));
    }

    @Test
    @DisplayName("PERMISSIONS NONE na tabela da aresta nega criar e remover")
    void permissoesNone() {
        Datastore ds = ds("RELATE pessoa:ana->segue->pessoa:bia", "DEFINE TABLE segue SCHEMALESS PERMISSIONS NONE");

        assertDenied(ds, "RELATE pessoa:ana->segue->pessoa:cai", ana());
        assertEquals(0, removed(ds, "UNRELATE pessoa:ana->segue", ana()));
        assertTrue(connected(ds, "pessoa:ana", "pessoa:bia"));
    }

    @Test
    @DisplayName("apagar o registro continua levando as arestas dele")
    void apagarORegistroLevaAsArestas() {
        Datastore ds = ds("RELATE pessoa:ana->segue->pessoa:bia",
            "DEFINE TABLE segue SCHEMALESS PERMISSIONS FOR delete WHERE false");

        ds.execute("DELETE pessoa:bia", ana(), null);

        assertEquals(false, connected(ds, "pessoa:ana", "pessoa:bia"));
    }

    @Test
    @DisplayName("o CANCEL SAGA desfaz um RELATE que a aresta não deixaria remover")
    void cancelamentoDeSaga() {
        Datastore ds = ds("DEFINE TABLE segue SCHEMALESS PERMISSIONS FOR delete WHERE false");
        Session s = ana();
        ds.execute("BEGIN SAGA z WITH CORRELATION 'r1'", s, null);
        ds.execute("LET $saga_corr = 'r1'", s, null);
        ds.execute("RELATE pessoa:ana->segue->pessoa:bia", s, null);

        ds.execute("CANCEL SAGA z WITH CORRELATION 'r1'", s, null);

        assertEquals(false, connected(ds, "pessoa:ana", "pessoa:bia"));
    }

    @Test
    @DisplayName("dentro de uma transação a recusa vale do mesmo jeito")
    void dentroDeTransacao() {
        Datastore ds = ds("DEFINE TABLE segue SCHEMALESS PERMISSIONS FOR create WHERE out = pessoa:bia");
        Session s = ana();
        ds.execute("BEGIN", s, null);
        ds.execute("RELATE pessoa:ana->segue->pessoa:bia", s, null);
        assertDenied(ds, "RELATE pessoa:ana->segue->pessoa:cai", s);
        ds.execute("COMMIT", s, null);

        assertTrue(connected(ds, "pessoa:ana", "pessoa:bia"));
        assertEquals(false, connected(ds, "pessoa:ana", "pessoa:cai"));
    }

    @Test
    @DisplayName("o WHERE da travessia não enxerga a aresta que o FOR select esconde")
    void filtroDaTravessiaNaoRevelaArestaEscondida() {
        Datastore ds = ds("DEFINE TABLE segue SCHEMALESS PERMISSIONS FOR select WHERE peso < 5");
        run(ds, "RELATE pessoa:ana->segue->pessoa:bia SET peso = 1");
        run(ds, "RELATE pessoa:ana->segue->pessoa:cai SET peso = 9");

        assertEquals("pessoa:bia",
            ds.execute("RETURN pessoa:ana->segue[WHERE peso > 0]->pessoa", ana(), null).toString());
        // a condição que só a aresta escondida satisfaz não devolve nada, então o valor dela não se descobre
        assertEquals(0,
            ds.execute("RETURN pessoa:ana->segue[WHERE peso > 5]->pessoa", ana(), null).asArray().size());
    }
}
