package com.axonbase.server;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OutboxTest {

    /** Um cliente que não lê: o envio não pode bloquear quem produz, e a fila tem teto. */
    @Test
    void clienteQueNaoLeEDesconectadoSemBloquear() {
        List<Runnable> pending = new ArrayList<>();
        AtomicInteger overflows = new AtomicInteger();
        Outbox outbox = new Outbox((payload, done) -> pending.add(done), 3, overflows::incrementAndGet);

        for (int i = 0; i < 10; i++) {
            outbox.send("aviso " + i);
        }

        assertEquals(3, pending.size());
        assertEquals(1, overflows.get());
    }

    @Test
    void envioConcluidoAbreEspaco() {
        AtomicInteger sent = new AtomicInteger();
        AtomicInteger overflows = new AtomicInteger();
        Outbox outbox = new Outbox((payload, done) -> {
            sent.incrementAndGet();
            done.run();
        }, 1, overflows::incrementAndGet);

        outbox.send("a");
        outbox.send("b");

        assertEquals(2, sent.get());
        assertEquals(0, overflows.get());
    }
}
