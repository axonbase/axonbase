package com.axonbase.core.security;

import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A condição de leitura de PERMISSIONS vale na leitura por id, no FETCH e na leitura de um registro ligado. */
class ReadPermissionTest {

    private static final String HIDDEN = "segredo";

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
            claims.put("data_rules", AxonValue.array(List.of(dataRules).stream().map(AxonValue::str).toList()));
        }
        s.auth(AxonValue.object(claims));
        return s;
    }

    private static Session ana() {
        return user("ana");
    }

    /** {@code item:1} é da Ana e {@code item:2} é da Bia; o cliente comprou os dois. */
    private static Datastore ds() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        run(ds, "CREATE item:1 CONTENT {dono: 'ana', valor: 'meu'}");
        run(ds, "CREATE item:2 CONTENT {dono: 'bia', valor: 'segredo'}");
        run(ds, "CREATE cliente:1 CONTENT {nome: 'um'}");
        run(ds, "RELATE cliente:1->comprou->item:1");
        run(ds, "RELATE cliente:1->comprou->item:2");
        run(ds, "DEFINE TABLE item SCHEMALESS PERMISSIONS FOR select WHERE dono = $auth.id");
        return ds;
    }

    private static AxonValue run(Datastore ds, String query) {
        return ds.execute(query, local(), null);
    }

    private static String text(Datastore ds, String query, Session s) {
        return ds.execute(query, s, null).toString();
    }

    // ------------------------------------------------------------------
    // leitura por id
    // ------------------------------------------------------------------

    @Test
    void leituraPorIdNaoDevolveCampoDeRegistroNegado() {
        Datastore ds = ds();

        assertTrue(ds.execute("RETURN item:2.valor", ana(), null).isNull());
        assertEquals("meu", ds.execute("RETURN item:1.valor", ana(), null).asString());
        assertEquals(HIDDEN, ds.execute("RETURN item:2.valor", user("bia"), null).asString());
    }

    @Test
    void semODadoNoTokenALeituraPorIdNega() {
        Datastore ds = ds();

        assertTrue(ds.execute("RETURN item:1.valor", local(), null).isNull());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "LET $alvo = item:2; RETURN $alvo.valor",
        "LET $alvo = item:2; SELECT * FROM $alvo",
        "SELECT * FROM [item:2]",
        "SELECT VALUE valor FROM [item:1, item:2]",
        "LET $alvos = [item:2]; SELECT count() AS n, array::group(valor) AS v FROM $alvos GROUP ALL",
        "SELECT item:2.valor AS v FROM cliente:1",
        "RETURN (SELECT * FROM [item:2])"})
    void outrasFormasDeLerPeloIdTambemNegam(String query) {
        Datastore ds = ds();

        assertFalse(text(ds, query, ana()).contains(HIDDEN), query);
    }

    @Test
    void fromComListaDeIdsDevolveSoOsPermitidos() {
        Datastore ds = ds();

        AxonValue rows = ds.execute("SELECT * FROM [item:1, item:2]", ana(), null);

        assertEquals(1, rows.asArray().size());
        assertEquals("meu", rows.asArray().get(0).asObject().get("valor").asString());
    }

    @Test
    void escritaNaoCopiaOQueALeituraNega() {
        Datastore ds = ds();

        ds.execute("CREATE meu:1; UPDATE meu:1 SET copia = item:2.valor", ana(), null);

        assertFalse(text(ds, "SELECT * FROM meu", local()).contains(HIDDEN));
    }

    @Test
    void defaultDoEsquemaLeComAsPermissoesDeQuemGrava() {
        Datastore ds = ds();
        ds.execute("DEFINE FIELD copia ON TABLE livre DEFAULT item:2.valor", ana(), null);

        ds.execute("CREATE livre:1", ana(), null);

        assertFalse(text(ds, "SELECT * FROM livre", local()).contains(HIDDEN));
    }

    // ------------------------------------------------------------------
    // FETCH
    // ------------------------------------------------------------------

    @Test
    void fetchNaoExpandeRegistroNegado() {
        Datastore ds = ds();

        AxonValue row = ds.execute("SELECT ->comprou->item AS itens FROM cliente:1 FETCH itens", ana(), null);

        List<AxonValue> items = row.asObject().get("itens").asArray();
        assertEquals(2, items.size(), row.toString());
        assertEquals(1, items.stream().filter(AxonValue::isObject).count(), row.toString());
        assertEquals(1, items.stream().filter(AxonValue::isRecordId).count(), row.toString());
        assertTrue(row.toString().contains("meu"), row.toString());
        assertFalse(row.toString().contains(HIDDEN), row.toString());
    }

    // ------------------------------------------------------------------
    // registro ligado
    // ------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {
        "RETURN cliente:1->comprou->item.valor",
        "SELECT ->comprou->item.valor AS v FROM cliente:1",
        "SELECT VALUE ->comprou->item.valor FROM cliente",
        "RETURN graph::trail(cliente:1, item:2)"})
    void registroLigadoNegadoNaoELido(String query) {
        Datastore ds = ds();

        assertFalse(text(ds, query, ana()).contains(HIDDEN), query);
    }

    @Test
    void registroLigadoPermitidoContinuaLegivel() {
        Datastore ds = ds();

        assertTrue(text(ds, "RETURN cliente:1->comprou->item.valor", ana()).contains("meu"));
        assertTrue(text(ds, "RETURN graph::trail(cliente:1, item:1)", ana()).contains("meu"));
    }

    @Test
    void filtroNaoEnxergaOValorDeRegistroLigadoNegado() {
        Datastore ds = ds();
        String query = "SELECT * FROM cliente WHERE ->comprou->item.valor CONTAINS 'segredo'";

        assertEquals(0, ds.execute(query, ana(), null).asArray().size());
        assertEquals(1, ds.execute(query, user("bia"), null).asArray().size());
    }

    // ------------------------------------------------------------------
    // políticas continuam lendo o registro ligado como ele é
    // ------------------------------------------------------------------

    private static Datastore teams() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        run(ds, "CREATE usuario:1 CONTENT {equipe: 'a'}");
        run(ds, "CREATE doc:1 CONTENT {nome: 'um'}");
        run(ds, "RELATE doc:1->pertence->usuario:1");
        run(ds, "DEFINE TABLE usuario SCHEMALESS PERMISSIONS FOR select WHERE chefe = $auth.id");
        return ds;
    }

    @Test
    void permissaoQueAtravessaUmLinkContinuaLendoORegistro() {
        Datastore ds = teams();
        run(ds, "DEFINE TABLE doc SCHEMALESS PERMISSIONS FOR select WHERE ->pertence->usuario.equipe = 'a'");

        assertEquals(1, ds.execute("SELECT * FROM doc", ana(), null).asArray().size());
        assertEquals("um", ds.execute("RETURN doc:1.nome", ana(), null).asString());
        assertTrue(ds.execute("RETURN usuario:1.equipe", ana(), null).isNull());
    }

    @Test
    void subconsultaDaPermissaoTambemLeOLinkComoEle() {
        Datastore ds = teams();
        run(ds, "CREATE nota:1 CONTENT {nome: 'nota'}");
        run(ds, "DEFINE TABLE nota SCHEMALESS PERMISSIONS FOR select WHERE "
            + "(SELECT VALUE ->pertence->usuario.equipe FROM doc:1) CONTAINS 'a'");

        assertEquals("nota", ds.execute("RETURN nota:1.nome", ana(), null).asString());
    }

    @Test
    void permissaoQueLeAPropriaTabelaPorIdNaoEntraEmRecursao() {
        Datastore ds = ds();
        run(ds, "CREATE um:1");
        run(ds, "CREATE trava:1 CONTENT {ok: true}");
        run(ds, "DEFINE TABLE trava SCHEMALESS PERMISSIONS FOR select WHERE "
            + "(SELECT VALUE trava:1.ok FROM um:1) = true");

        assertTrue(ds.execute("RETURN trava:1.ok", ana(), null).asBool());
    }

    // ------------------------------------------------------------------
    // junto com Data Rules
    // ------------------------------------------------------------------

    @Test
    void permissaoEDataRuleValemJuntasEAMascaraContinua() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        run(ds, "CREATE ficha:1 CONTENT {dono: 'ana', nivel: 1, cpf: '111'}");
        run(ds, "CREATE ficha:2 CONTENT {dono: 'ana', nivel: 2, cpf: '222'}");
        run(ds, "CREATE ficha:3 CONTENT {dono: 'bia', nivel: 1, cpf: '333'}");
        run(ds, "CREATE DATA RULE baixo APPLY nivel = 1 MASK FIELDS WITH '%cpf%'");
        run(ds, "DEFINE TABLE ficha SCHEMALESS PERMISSIONS FOR select WHERE dono = $auth.id");
        Session restricted = user("ana", "baixo");

        assertEquals("***", ds.execute("RETURN ficha:1.cpf", restricted, null).asString());
        assertTrue(ds.execute("RETURN ficha:2.cpf", restricted, null).isNull());
        assertTrue(ds.execute("RETURN ficha:3.cpf", restricted, null).isNull());
        assertEquals(1, ds.execute("SELECT * FROM [ficha:1, ficha:2, ficha:3]", restricted, null).asArray().size());
    }
}
