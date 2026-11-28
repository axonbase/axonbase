package com.axonbase.core.security;

import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.core.engine.LiveBus;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Um aviso de LIVE SELECT segue as PERMISSIONS de leitura e as variáveis de quem assinou, mesmo sendo calculado
 * durante a escrita de outra sessão.
 */
class LiveReadPermissionTest {

    private static Session local() {
        Session s = Session.create();
        s.namespace("app");
        s.database("main");
        return s;
    }

    private static Session user(String id) {
        Session s = local();
        Map<String, AxonValue> claims = new LinkedHashMap<>();
        claims.put("id", AxonValue.str(id));
        claims.put("scope", AxonValue.str("DATABASE"));
        claims.put("ns", AxonValue.str("app"));
        claims.put("db", AxonValue.str("main"));
        claims.put("roles", AxonValue.str("editor"));
        s.auth(AxonValue.object(claims));
        return s;
    }

    private static List<LiveBus.Notification> collect(Session s) {
        List<LiveBus.Notification> got = new ArrayList<>();
        s.liveListener(got::add);
        return got;
    }

    private static Datastore ds() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        run(ds, "DEFINE TABLE item SCHEMALESS PERMISSIONS FOR select WHERE dono = $auth.id");
        return ds;
    }

    private static AxonValue run(Datastore ds, String query) {
        return ds.execute(query, local(), null);
    }

    private static List<String> actions(List<LiveBus.Notification> got) {
        return got.stream().map(LiveBus.Notification::action).toList();
    }

    @Test
    void naoAvisaSobreRegistroQueOAssinanteNaoPodeLer() {
        Datastore ds = ds();
        Session ana = user("ana");
        List<LiveBus.Notification> got = collect(ana);
        ds.execute("LIVE SELECT * FROM item", ana, null);

        run(ds, "CREATE item:2 CONTENT {dono: 'bia', valor: 'segredo'}");
        run(ds, "UPDATE item:2 SET valor = 'outro segredo'");
        run(ds, "DELETE item:2");
        assertEquals(List.of(), got);

        run(ds, "CREATE item:1 CONTENT {dono: 'ana', valor: 'meu'}");
        run(ds, "UPDATE item:1 SET valor = 'novo'");
        run(ds, "DELETE item:1");
        assertEquals(List.of("CREATE", "UPDATE", "DELETE"), actions(got));
    }

    @Test
    void assinaturaDeUmRegistroNegadoNaoAvisa() {
        Datastore ds = ds();
        run(ds, "CREATE item:2 CONTENT {dono: 'bia', valor: 'segredo'}");
        Session ana = user("ana");
        List<LiveBus.Notification> got = collect(ana);
        ds.execute("LIVE SELECT * FROM item:2", ana, null);

        run(ds, "UPDATE item:2 SET valor = 'outro segredo'");

        assertEquals(List.of(), got);
    }

    @Test
    void registroQueMudaDeDonoSoApareceParaQuemPodeLerOEstadoNovo() {
        Datastore ds = ds();
        run(ds, "CREATE item:1 CONTENT {dono: 'bia', valor: 'segredo'}");
        Session ana = user("ana");
        Session bia = user("bia");
        List<LiveBus.Notification> toAna = collect(ana);
        List<LiveBus.Notification> toBia = collect(bia);
        ds.execute("LIVE SELECT * FROM item", ana, null);
        ds.execute("LIVE SELECT * FROM item", bia, null);

        run(ds, "UPDATE item:1 SET dono = 'ana', valor = 'meu'");

        assertEquals(List.of("UPDATE"), actions(toAna));
        assertEquals(List.of(), toBia);
    }

    @Test
    void diffNaoSeApoiaNumEstadoAnteriorQueOAssinanteNaoPodiaLer() {
        Datastore ds = ds();
        run(ds, "CREATE item:1 CONTENT {dono: 'bia', antigo: 'segredo', igual: 1}");
        Session ana = user("ana");
        List<LiveBus.Notification> got = collect(ana);
        ds.execute("LIVE SELECT * FROM item DIFF", ana, null);

        run(ds, "UPDATE item:1 CONTENT {dono: 'ana', igual: 1}");

        assertEquals(1, got.size());
        List<AxonValue> ops = got.get(0).result().asArray();
        assertTrue(ops.stream().allMatch(op -> "add".equals(op.asObject().get("op").asString())), ops.toString());
        assertTrue(ops.stream().anyMatch(op -> "/igual".equals(op.asObject().get("path").asString())), ops.toString());
        assertFalse(ops.toString().contains("antigo"), ops.toString());
    }

    @Test
    void diffEntreDoisEstadosLegiveisNaoMuda() {
        Datastore ds = ds();
        run(ds, "CREATE item:1 CONTENT {dono: 'ana', valor: 1}");
        Session ana = user("ana");
        List<LiveBus.Notification> got = collect(ana);
        ds.execute("LIVE SELECT * FROM item DIFF", ana, null);

        run(ds, "UPDATE item:1 SET valor = 2");

        List<AxonValue> ops = got.get(0).result().asArray();
        assertEquals(1, ops.size(), ops.toString());
        assertEquals("replace", ops.get(0).asObject().get("op").asString());
    }

    @Test
    void notificacaoDeTransacaoSegueAsPermissoes() {
        Datastore ds = ds();
        Session ana = user("ana");
        List<LiveBus.Notification> got = collect(ana);
        ds.execute("LIVE SELECT * FROM item", ana, null);

        Session writer = local();
        ds.execute("BEGIN", writer, null);
        ds.execute("CREATE item:1 CONTENT {dono: 'ana'}", writer, null);
        ds.execute("CREATE item:2 CONTENT {dono: 'bia'}", writer, null);
        ds.execute("COMMIT", writer, null);

        assertEquals(1, got.size(), got.toString());
    }

    @Test
    void projecaoNaoLeRegistroLigadoNegado() {
        Datastore ds = ds();
        run(ds, "CREATE item:1 CONTENT {dono: 'ana', valor: 'meu'}");
        run(ds, "CREATE item:2 CONTENT {dono: 'bia', valor: 'segredo'}");
        run(ds, "CREATE cliente:1 CONTENT {n: 0}");
        run(ds, "RELATE cliente:1->comprou->item:1");
        run(ds, "RELATE cliente:1->comprou->item:2");
        Session ana = user("ana");
        List<LiveBus.Notification> got = collect(ana);
        ds.execute("LIVE SELECT ->comprou->item.valor AS v FROM cliente", ana, null);

        run(ds, "UPDATE cliente:1 SET n = 1");

        assertEquals(1, got.size());
        assertTrue(got.get(0).result().toString().contains("meu"), got.toString());
        assertFalse(got.get(0).result().toString().contains("segredo"), got.toString());
    }

    @Test
    void parametroDoFiltroVemDeQuemAssinouENaoDeQuemGrava() {
        Datastore ds = ds();
        Session subscriber = user("ana");
        List<LiveBus.Notification> got = collect(subscriber);
        ds.execute("LET $minimo = 10", subscriber, null);
        ds.execute("LIVE SELECT * FROM livre WHERE n > $minimo", subscriber, null);
        Session writer = local();
        ds.execute("LET $minimo = 0", writer, null);

        ds.execute("CREATE livre:1 CONTENT {n: 5}", writer, null);
        assertEquals(List.of(), got);
        ds.execute("CREATE livre:2 CONTENT {n: 20}", writer, null);
        assertEquals(1, got.size());
        ds.execute("CREATE livre:3 CONTENT {n: 5}", local(), null);
        assertEquals(1, got.size(), got.toString());
        // a escrita não perde as variáveis dela
        assertEquals(0L, ds.execute("RETURN $minimo", writer, null).asLong());
    }

    @Test
    void parametroDoFiltroEODaHoraDaAssinatura() {
        Datastore ds = ds();
        Session subscriber = user("ana");
        List<LiveBus.Notification> got = collect(subscriber);
        ds.execute("LIVE SELECT * FROM livre WHERE n > $minimo", subscriber, Map.of("minimo", AxonValue.num(10)));
        ds.execute("LET $minimo = 0", subscriber, null);

        run(ds, "CREATE livre:1 CONTENT {n: 5}");
        run(ds, "CREATE livre:2 CONTENT {n: 20}");

        assertEquals(1, got.size(), got.toString());
        assertEquals(20L, got.get(0).result().asObject().get("n").asLong());
    }

    @Test
    void parametroDaProjecaoVemDeQuemAssinou() {
        Datastore ds = ds();
        Session subscriber = user("ana");
        List<LiveBus.Notification> got = collect(subscriber);
        ds.execute("LET $marca = 'minha'", subscriber, null);
        ds.execute("LIVE SELECT $marca AS m FROM livre", subscriber, null);
        Session writer = local();
        ds.execute("LET $marca = 'dele'", writer, null);

        ds.execute("CREATE livre:1", writer, null);

        assertEquals("minha", got.get(0).result().asObject().get("m").asString());
    }

    @Test
    void assinaturaAutenticadaCalaQuandoASessaoDeixaDeEstarAutenticada() {
        Datastore ds = ds();
        Session ana = user("ana");
        List<LiveBus.Notification> got = collect(ana);
        ds.execute("LIVE SELECT * FROM item", ana, null);
        ds.execute("LIVE SELECT * FROM livre", ana, null);

        ana.auth(null);
        ana.vars().set("auth", AxonValue.object(Map.of("id", AxonValue.str("bia"))));
        run(ds, "CREATE item:2 CONTENT {dono: 'bia', valor: 'segredo'}");
        run(ds, "CREATE livre:1");

        assertEquals(List.of(), got);
    }

    @Test
    void subconsultaDaPermissaoNaoReaproveitaOResultadoDeOutroAssinante() {
        Datastore ds = ds();
        run(ds, "CREATE acl:1 CONTENT {quem: 'ana', alvo: 'k-ana'}");
        run(ds, "CREATE acl:2 CONTENT {quem: 'bia', alvo: 'k-bia'}");
        run(ds, "DEFINE TABLE acl SCHEMALESS PERMISSIONS FOR select WHERE quem = $auth.id");
        run(ds, "DEFINE TABLE doc SCHEMALESS PERMISSIONS FOR select WHERE chave INSIDE (SELECT VALUE alvo FROM acl)");
        Session ana = user("ana");
        Session bia = user("bia");
        List<LiveBus.Notification> toAna = collect(ana);
        List<LiveBus.Notification> toBia = collect(bia);
        ds.execute("LIVE SELECT VALUE chave FROM doc", ana, null);
        ds.execute("LIVE SELECT VALUE chave FROM doc", bia, null);

        run(ds, "INSERT INTO doc [{id: 1, chave: 'k-ana'}, {id: 2, chave: 'k-bia'}]");

        assertEquals(1, toAna.size(), toAna.toString());
        assertTrue(toAna.get(0).result().toString().contains("k-ana"), toAna.toString());
        assertEquals(1, toBia.size(), toBia.toString());
        assertTrue(toBia.get(0).result().toString().contains("k-bia"), toBia.toString());
    }

    @Test
    void permissaoRecursivaNoAvisoNaoDerrubaAEscrita() {
        Datastore ds = ds();
        run(ds, "DEFINE TABLE eco SCHEMALESS PERMISSIONS FOR select WHERE (SELECT VALUE id FROM eco) != []");
        Session ana = user("ana");
        List<LiveBus.Notification> got = collect(ana);
        ds.execute("LIVE SELECT * FROM eco", ana, null);

        run(ds, "CREATE eco:1");

        assertEquals(List.of(), got);
        run(ds, "DEFINE TABLE eco SCHEMALESS PERMISSIONS FOR select WHERE true");
        assertEquals(1, run(ds, "SELECT * FROM eco").asArray().size());
    }

    @Test
    void permissaoQueFalhaNoAvisoNaoDerrubaAEscrita() {
        Datastore ds = ds();
        run(ds, "DEFINE TABLE torta SCHEMALESS PERMISSIONS FOR select WHERE funcao_que_nao_existe() = 1");
        Session ana = user("ana");
        List<LiveBus.Notification> got = collect(ana);
        ds.execute("LIVE SELECT * FROM torta", ana, null);

        run(ds, "CREATE torta:1");

        assertEquals(List.of(), got);
        run(ds, "DEFINE TABLE torta SCHEMALESS PERMISSIONS FOR select WHERE true");
        assertEquals(1, run(ds, "SELECT * FROM torta").asArray().size());
    }
}
