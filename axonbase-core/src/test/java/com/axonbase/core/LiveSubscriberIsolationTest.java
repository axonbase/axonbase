package com.axonbase.core;

import com.axonbase.core.engine.Datastore;
import com.axonbase.core.engine.LiveBus;
import com.axonbase.value.AxonValue;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Calcular o aviso de um assinante durante a escrita de outra sessão não muda a identidade nem as variáveis dela, que
 * outra thread pode estar usando para avaliar as assinaturas dessa mesma sessão.
 */
class LiveSubscriberIsolationTest {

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

    @Test
    void outraThreadNaoVeAIdentidadeDoOutroAssinante() throws InterruptedException {
        HookBackend backend = new HookBackend();
        Datastore ds = new Datastore(backend);
        ds.createDatabase("app", "main");
        ds.execute("CREATE cfg:1 CONTENT {v: 1}", local(), null);
        ds.execute("DEFINE TABLE item SCHEMALESS PERMISSIONS FOR select WHERE dono = $auth.id", local(), null);
        Session ana = user("ana");
        Session bia = user("bia");
        List<LiveBus.Notification> toAna = new CopyOnWriteArrayList<>();
        List<LiveBus.Notification> toBia = new ArrayList<>();
        ana.liveListener(toAna::add);
        bia.liveListener(toBia::add);
        ds.execute("LET $marca = 'ana'; LIVE SELECT * FROM item", ana, null);
        ds.execute("LET $marca = 'bia'; LIVE SELECT cfg:1.v AS v FROM livre", bia, null);
        AtomicBoolean fired = new AtomicBoolean();
        List<String> seenOnWriter = new CopyOnWriteArrayList<>();
        // enquanto o aviso da Bia é calculado na escrita da Ana, outra conexão grava um registro da Bia
        backend.beforeGet = key -> {
            if (key.contains("\u0000cfg\u0000") && fired.compareAndSet(false, true)) {
                seenOnWriter.add(ana.auth().asObject().get("id").asString());
                seenOnWriter.add(ana.vars().get("marca").asString());
                Thread other = new Thread(
                    () -> ds.execute("CREATE item:9 CONTENT {dono: 'bia'}", local(), null));
                other.start();
                try {
                    other.join(10_000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                assertFalse(other.isAlive(), "a escrita concorrente não terminou");
            }
        };

        ds.execute("CREATE livre:1", ana, null);

        assertEquals(List.of("ana", "ana"), seenOnWriter);
        assertEquals(List.of(), List.copyOf(toAna));
        assertEquals(1, toBia.size());
    }
}
