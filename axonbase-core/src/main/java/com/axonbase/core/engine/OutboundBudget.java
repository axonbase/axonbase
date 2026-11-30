package com.axonbase.core.engine;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Textos que um pedido de sessão somente leitura manda para fora (provedor de embeddings). A conta vale por pedido e
 * por thread: várias instruções, subconsultas e funções AxonPL do mesmo pedido somam no mesmo conjunto, e um comando
 * interno do motor, executado no meio dele, tem a própria conta.
 */
final class OutboundBudget {

    private static final ThreadLocal<Set<String>> SENT = new ThreadLocal<>();

    private OutboundBudget() {
    }

    static <T> T perRequest(Supplier<T> work) {
        Set<String> outer = SENT.get();
        SENT.set(new HashSet<>());
        try {
            return work.get();
        } finally {
            if (outer == null) {
                SENT.remove();
            } else {
                SENT.set(outer);
            }
        }
    }

    /**
     * Registra um texto que o pedido quer enviar. Repetir um já registrado não conta de novo.
     *
     * @return {@code false} quando passaria de {@code max} textos diferentes, ou fora de um pedido
     */
    static boolean admit(String text, int max) {
        Set<String> sent = SENT.get();
        if (sent == null) {
            return false;
        }
        if (sent.contains(text)) {
            return true;
        }
        if (sent.size() >= max) {
            return false;
        }
        return sent.add(text);
    }
}
