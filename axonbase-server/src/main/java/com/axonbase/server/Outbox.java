package com.axonbase.server;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Saída de um cliente WebSocket: envia sem bloquear quem produz e desiste do cliente que acumula envios pendentes, em
 * vez de segurar quem avisa (no fim da fila está a thread que grava no nó).
 */
final class Outbox {

    /** Envia sem bloquear e chama {@code done} quando o envio termina, com ou sem sucesso. */
    interface Sender {
        void send(String payload, Runnable done);
    }

    private final Sender sender;
    private final int limit;
    private final Runnable overflow;
    private final AtomicInteger pending = new AtomicInteger();
    private final AtomicBoolean overflowed = new AtomicBoolean();

    Outbox(Sender sender, int limit, Runnable overflow) {
        this.sender = sender;
        this.limit = limit;
        this.overflow = overflow;
    }

    void send(String payload) {
        if (overflowed.get()) {
            return;
        }
        if (pending.incrementAndGet() > limit) {
            pending.decrementAndGet();
            if (overflowed.compareAndSet(false, true)) {
                overflow.run();
            }
            return;
        }
        sender.send(payload, pending::decrementAndGet);
    }
}
