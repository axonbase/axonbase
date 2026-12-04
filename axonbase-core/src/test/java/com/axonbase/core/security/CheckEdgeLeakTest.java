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

/** Contornos achados na revisão da 1.0.1: CHECK de quem grava, apagar um registro e propriedades de aresta. */
@DisplayName("CHECK, apagar registro e propriedade de aresta não contornam PERMISSIONS")
class CheckEdgeLeakTest {

    private static Session local() {
        Session s = Session.create();
        s.namespace("app");
        s.database("main");
        return s;
    }

    private static Session user(String id, String role) {
        Session s = local();
        Map<String, AxonValue> claims = new LinkedHashMap<>();
        claims.put("id", AxonValue.str(id));
        claims.put("scope", AxonValue.str("DATABASE"));
        claims.put("ns", AxonValue.str("app"));
        claims.put("db", AxonValue.str("main"));
        claims.put("roles", AxonValue.str(role));
        s.auth(AxonValue.object(claims));
        return s;
    }

    private static Session operator() {
        return user("pessoa:eu", "operator");
    }

    private static Datastore ds(String... setup) {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        for (String statement : setup) {
            ds.execute(statement, local(), null);
        }
        return ds;
    }

    private static boolean accepted(Datastore ds, String query, Session who) {
        try {
            ds.execute(query, who, null);
            return true;
        } catch (AxonError refused) {
            return false;
        }
    }

    /** Nada foi lido: nulo, ausente ou lista vazia. */
    private static void assertNothing(Datastore ds, String query, Session who) {
        AxonValue read = ds.execute(query, who, null);
        assertTrue(read.isNull() || read.isNone() || read.isArray() && read.asArray().isEmpty(),
            query + " => " + read);
    }

    // ------------------------------------------------------------------
    // CHECK
    // ------------------------------------------------------------------

    @Test
    @DisplayName("um CHECK criado por quem grava não revela o valor de um registro negado")
    void checkNaoServeDeOraculo() {
        Datastore ds = ds("DEFINE TABLE cofre SCHEMALESS PERMISSIONS FOR select WHERE false",
            "CREATE cofre:1 SET saldo = 42");
        Session op = operator();
        ds.execute("CREATE TABLE sonda (g int, CHECK (g <= cofre:1.saldo))", op, null);

        boolean below = accepted(ds, "CREATE sonda:1 SET g = 42", op);
        boolean above = accepted(ds, "CREATE sonda:2 SET g = 43", op);

        assertEquals(below, above, "a resposta do CHECK depende do valor negado");
    }

    @Test
    @DisplayName("o CHECK continua valendo sobre um registro ligado que quem grava pode ler")
    void checkSobreRegistroLegivel() {
        Datastore ds = ds("DEFINE TABLE limite SCHEMALESS PERMISSIONS FOR select WHERE true",
            "CREATE limite:1 SET maximo = 10",
            "CREATE TABLE pedido (g int, CHECK (g <= limite:1.maximo))");

        assertTrue(accepted(ds, "CREATE pedido:1 SET g = 10", operator()));
        assertEquals(false, accepted(ds, "CREATE pedido:2 SET g = 11", operator()));
        assertEquals(false, accepted(ds, "UPDATE pedido:1 SET g = 11", operator()));
    }

    @Test
    @DisplayName("uma condição negada não passa quando a ligação é negada a quem grava")
    void checkNegadoNaoAbre() {
        Datastore ds = ds("DEFINE TABLE cliente SCHEMALESS PERMISSIONS FOR select WHERE false",
            "CREATE cliente:1 SET bloqueado = true",
            "CREATE TABLE pedido (cliente any, CHECK (cliente.bloqueado != true))",
            "DEFINE TABLE nota SCHEMALESS",
            "DEFINE FIELD cliente ON TABLE nota ASSERT $value.bloqueado != true");
        Session op = operator();

        assertEquals(false, accepted(ds, "CREATE pedido:1 SET cliente = cliente:1", op));
        assertEquals(false, accepted(ds, "CREATE nota:1 SET cliente = cliente:1", op));
    }

    @Test
    @DisplayName("sem a ligação o CHECK e o ASSERT continuam como antes")
    void restricaoSemLigacaoNegada() {
        Datastore ds = ds("DEFINE TABLE cliente SCHEMALESS PERMISSIONS FOR select WHERE true",
            "CREATE cliente:1 SET bloqueado = false",
            "CREATE TABLE pedido (cliente any, CHECK (cliente.bloqueado != true))",
            "DEFINE TABLE nota SCHEMALESS",
            "DEFINE FIELD cliente ON TABLE nota ASSERT $value.bloqueado != true");
        Session op = operator();

        assertTrue(accepted(ds, "CREATE pedido:1 SET cliente = cliente:1", op));
        assertTrue(accepted(ds, "CREATE nota:1 SET cliente = cliente:1", op));
    }

    // ------------------------------------------------------------------
    // apagar um registro
    // ------------------------------------------------------------------

    private static Datastore protectedEdge() {
        return ds("CREATE pessoa:a; CREATE pessoa:b", "RELATE pessoa:a->segue->pessoa:b",
            "DEFINE TABLE segue SCHEMALESS PERMISSIONS FOR delete WHERE false");
    }

    private static boolean connected(Datastore ds, String direction) {
        String query = direction.equals("out")
            ? "RETURN graph::connected(pessoa:a, pessoa:b, 'segue', 1)"
            : "RETURN graph::connected(pessoa:b, pessoa:a, 'segue', 1, 'in')";
        return ds.execute(query, local(), null).asBool();
    }

    @Test
    @DisplayName("apagar um registro com | no id não leva arestas de outros registros")
    void apagarNaoLevaArestaAlheia() {
        Datastore ds = protectedEdge();
        Session op = operator();
        for (String forged : new String[] {
            "pessoa:'a|segue'", "pessoa:'b|segue'", "pessoa:'a|segue|pessoa'", "pessoa:'b|segue|pessoa'",
        }) {
            ds.execute("CREATE " + forged, op, null);
            ds.execute("DELETE " + forged, op, null);

            assertTrue(connected(ds, "out"), forged);
            assertTrue(connected(ds, "in"), forged);
        }
    }

    @Test
    @DisplayName("apagar o registro continua levando as arestas dele, nos dois sentidos")
    void apagarLevaAsProprias() {
        Datastore ds = protectedEdge();

        ds.execute("DELETE pessoa:b", operator(), null);

        assertEquals(false, connected(ds, "out"));
        assertEquals(false, connected(ds, "in"));
    }

    @Test
    @DisplayName("apagar um registro leva a aresta antiga cujo outro lado tem | no id")
    void apagarLevaArestaAntigaComBarra() {
        Datastore ds = ds("CREATE pessoa:a");
        // como a 1.0.0 gravava: o RELATE de hoje recusa o |
        var records = ds.findDatabase("app", "main").records();
        records.put("E|app|main|out|pessoa|sa|segue|pessoa|sx|y", new byte[0]);
        records.put("E|app|main|in|pessoa|sx|y|segue|pessoa|sa", new byte[0]);

        ds.execute("DELETE pessoa:a", operator(), null);

        assertEquals(0, records.keysWithPrefix("E|app|main|").size(), records.keysWithPrefix("E|").toString());
    }

    // ------------------------------------------------------------------
    // propriedades de aresta
    // ------------------------------------------------------------------

    @Test
    @DisplayName("um | no tipo da aresta ou no id de origem não lê propriedade negada")
    void propriedadeNegadaComNomeForjado() {
        Datastore ds = salary("false");
        ds.execute("CREATE emp:ana; RELATE emp:ana->salario->org:1 SET valor = 7000", local(), null);
        Session viewer = user("emp:1", "viewer");

        for (String forged : new String[] {
            "RETURN emp:1->`salario|org`.valor",
            "RETURN org:1<-`salario|emp`.valor",
            "RETURN emp:'ana|salario'->org.valor",
        }) {
            assertNothing(ds, forged, viewer);
        }
        // o filtro não pode depender do valor negado: um limite que ele passa e outro que não passa dão o mesmo
        String filtered = "SELECT id FROM emp WHERE ->`salario|org`.valor > ";
        assertEquals(ds.execute(filtered + "1000000", viewer, null).toString(),
            ds.execute(filtered + "1000", viewer, null).toString());
    }

    private static Datastore salary(String permission) {
        return ds("CREATE emp:1; CREATE emp:2; CREATE org:1",
            "RELATE emp:1->salario->org:1 SET valor = 9000", "RELATE emp:2->salario->org:1 SET valor = 100",
            "DEFINE TABLE salario SCHEMALESS PERMISSIONS FOR select WHERE " + permission);
    }

    @Test
    @DisplayName("FOR select negado na aresta esconde as propriedades dela, também no WHERE")
    void propriedadeNegada() {
        Datastore ds = salary("false");
        Session viewer = user("emp:1", "viewer");

        assertNothing(ds, "RETURN emp:1->salario.valor", viewer);
        // duas arestas chegam em org:1: sem nenhuma legível a leitura volta vazia
        assertNothing(ds, "RETURN org:1<-salario.valor", viewer);
        assertEquals(0, ds.execute("SELECT * FROM emp WHERE ->salario.valor > 1000", viewer, null).asArray().size());
        // a ligação em si continua visível
        assertEquals("org:1", ds.execute("RETURN emp:1->salario->org", viewer, null).toString());
    }

    @Test
    @DisplayName("a condição da aresta enxerga as pontas, nos dois sentidos")
    void propriedadePorPonta() {
        Datastore ds = salary("in = $auth.id");
        Session first = user("emp:1", "viewer");

        assertEquals(9000, ds.execute("RETURN emp:1->salario.valor", first, null).asLong());
        assertTrue(ds.execute("RETURN emp:2->salario.valor", first, null).isNull());
        assertEquals(9000, ds.execute("RETURN org:1<-salario.valor", first, null).asLong());
    }

    @Test
    @DisplayName("sem FOR select na aresta as propriedades continuam legíveis")
    void propriedadeSemPermissao() {
        Datastore ds = ds("CREATE emp:1; CREATE org:1", "RELATE emp:1->salario->org:1 SET valor = 9000");

        assertEquals(9000, ds.execute("RETURN emp:1->salario.valor", user("emp:1", "viewer"), null).asLong());
    }

    @Test
    @DisplayName("uma condição de PERMISSIONS continua lendo a propriedade da aresta como ela é")
    void politicaLeAPropriedade() {
        Datastore ds = salary("false");
        ds.execute("CREATE doc:1 SET dono = emp:1", local(), null);
        // um campo que guarda "emp:1" ainda é texto e a travessia a partir dele volta vazia: o id vai por extenso
        ds.execute("DEFINE TABLE doc SCHEMALESS PERMISSIONS FOR select WHERE emp:1->salario.valor > 1000", local(),
            null);

        assertEquals(1, ds.execute("SELECT * FROM doc", user("emp:1", "viewer"), null).asArray().size());
    }

    @Test
    @DisplayName("um FOR create de aresta que lê outra tabela segue valendo")
    void criarArestaContinua() {
        Datastore ds = salary("false");

        assertThrows(AxonError.class,
            () -> ds.execute("RELATE emp:1->salario->org:1 SET valor = 1", user("emp:1", "viewer"), null));
    }
}
