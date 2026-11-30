package com.axonbase.server;

import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.core.security.AuthCatalog;
import com.axonbase.server.auth.AuthService;
import com.axonbase.server.auth.UserStore;
import com.axonbase.value.AxonJson;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Os métodos {@code live} e {@code kill} do RPC recusam quem só lê. A recusa de quem não se identificou já existia e
 * fica registrada aqui.
 */
class RpcReadOnlyLiveTest {

    private static Session local() {
        Session s = Session.create();
        s.namespace("app");
        s.database("main");
        return s;
    }

    private static Datastore ds() {
        Datastore ds = Datastore.memory();
        ds.createDatabase("app", "main");
        ds.execute("CREATE itens:1 SET v = 1", local(), null);
        ds.authCatalog().defineUser("visao", AuthCatalog.Scope.DATABASE, "app", "main",
            "senha", List.of("viewer"), List.of());
        return ds;
    }

    private static RpcDispatcher rpc(Datastore ds) {
        return new RpcDispatcher(ds, new AuthService("secret", new UserStore(ds.authCatalog())), true);
    }

    private static Session viewer(RpcDispatcher rpc) {
        Session session = local();
        String signin = rpc.dispatch(
            "{\"id\":1,\"method\":\"signin\",\"params\":[{\"user\":\"visao\",\"pass\":\"senha\"}]}", session);
        String token = AxonJson.parseDocument(signin).asObject().get("result").asString();
        rpc.dispatch("{\"id\":2,\"method\":\"authenticate\",\"params\":[\"" + token + "\"]}", session);
        return session;
    }

    private static String liveId(Datastore ds) {
        return ds.execute("LIVE SELECT * FROM itens", local(), null).asString();
    }

    private static String kill(RpcDispatcher rpc, String id, Session session) {
        return rpc.dispatch("{\"id\":3,\"method\":\"kill\",\"params\":[\"" + id + "\"]}", session);
    }

    @Test
    void anonimoNaoEncerraConsultaAoVivo() {
        Datastore ds = ds();
        String id = liveId(ds);

        String denied = kill(rpc(ds), id, local());

        assertTrue(denied.contains("\"error\""), denied);
        assertTrue(ds.liveBus().kill(id), "a assinatura deveria continuar registrada");
    }

    @Test
    void quemSoLeNaoEncerraConsultaAoVivo() {
        Datastore ds = ds();
        RpcDispatcher rpc = rpc(ds);
        String id = liveId(ds);

        String denied = kill(rpc, id, viewer(rpc));

        assertTrue(denied.contains("\"error\""), denied);
        assertTrue(ds.liveBus().kill(id), "a assinatura deveria continuar registrada");
    }

    @Test
    void quemSoLeNaoAbreConsultaAoVivo() {
        Datastore ds = ds();
        RpcDispatcher rpc = rpc(ds);

        String denied = rpc.dispatch("{\"id\":4,\"method\":\"live\",\"params\":[\"itens\"]}", viewer(rpc));

        assertTrue(denied.contains("\"error\""), denied);
    }

    @Test
    void semAutenticacaoObrigatoriaOKillContinuaValendo() {
        Datastore ds = ds();
        String id = liveId(ds);

        String answer = kill(new RpcDispatcher(ds), id, local());

        assertTrue(answer.contains("true"), answer);
    }
}
