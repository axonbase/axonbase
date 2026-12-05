package com.axonbase.core.engine;

import com.axonbase.common.AxonError;
import com.axonbase.common.Messages;

/**
 * Consulta em execução na thread atual, para cancelamento cooperativo. O servidor cria um {@link Handle} por instrução,
 * liga-o à thread que executa ({@link #attach}) e o {@code Executor} confere o sinal a cada acesso ao armazenamento
 * ({@link #checkCancelled}). Sem handle ligado (uso embarcado, testes) a checagem não faz nada.
 */
public final class QueryContext {

    /** Código de erro de uma consulta cancelada (-32010 e -32011 já são de liderança e quórum). */
    public static final int CANCELLED = -32014;

    private static final ThreadLocal<Handle> CURRENT = new ThreadLocal<>();

    private QueryContext() {}

    /** Ponto de contenção de uma consulta, chamado a cada acesso ao armazenamento (veja o QoS). */
    @FunctionalInterface
    public interface Pacer {
        /** Pode pausar a thread, ou lançar para interromper a consulta. */
        void checkpoint();

        /** A thread começou um lote ou voltou de uma espera: o tempo parado não conta como execução. */
        default void resumed() {
        }
    }

    private static final ThreadLocal<Boolean> SHARED_WORKER = new ThreadLocal<>();

    /** Marca a thread atual como parte de um pool usado por todas as consultas, que não deve ser pausada. */
    public static void sharedWorker(boolean shared) {
        if (shared) {
            SHARED_WORKER.set(Boolean.TRUE);
        } else {
            SHARED_WORKER.remove();
        }
    }

    public static boolean onSharedWorker() {
        return SHARED_WORKER.get() != null;
    }

    /** Avisa a contenção da consulta desta thread de que ela voltou a executar. */
    public static void resumed() {
        Handle h = CURRENT.get();
        Pacer pacer = h == null ? null : h.pacer;
        if (pacer != null) {
            pacer.resumed();
        }
    }

    /** Uma consulta em andamento. {@code cancel()} pode vir de qualquer thread. */
    public static final class Handle {
        private final String id;
        private final long startedNanos = System.nanoTime();
        private final long startedAtMs = System.currentTimeMillis();
        private volatile boolean cancelled;
        private volatile String cancelledBy;
        private volatile Pacer pacer;
        private volatile String requestedWorkload;
        private final java.util.concurrent.CopyOnWriteArrayList<Runnable> cancelHooks =
            new java.util.concurrent.CopyOnWriteArrayList<>();

        public Handle(String id) {
            this.id = id;
        }

        public Pacer pacer() {
            return pacer;
        }

        public void pacer(Pacer pacer) {
            this.pacer = pacer;
        }

        /** O tipo de carga que o cliente pediu para esta consulta, ou {@code null}. */
        public String requestedWorkload() {
            return requestedWorkload;
        }

        public void requestWorkload(String workload) {
            this.requestedWorkload = workload;
        }

        public String id() {
            return id;
        }

        public long startedAtMs() {
            return startedAtMs;
        }

        public long elapsedNanos() {
            return System.nanoTime() - startedNanos;
        }

        public boolean cancelled() {
            return cancelled;
        }

        public String cancelledBy() {
            return cancelledBy;
        }

        /** Pede o cancelamento. A consulta para no próximo acesso ao armazenamento. */
        public void cancel(String by) {
            this.cancelledBy = by;
            this.cancelled = true;
            for (Runnable hook : cancelHooks) {
                hook.run();
            }
        }

        /** Registra o que fazer quando a consulta for cancelada (roda já, se ela já foi). Usado pelo AxonPL. */
        public void onCancel(Runnable hook) {
            cancelHooks.add(hook);
            if (cancelled) {
                hook.run();
            }
        }

        public void removeOnCancel(Runnable hook) {
            cancelHooks.remove(hook);
        }
    }

    /** Liga o handle à thread atual e devolve o anterior (para restaurar com {@link #detach}). */
    public static Handle attach(Handle handle) {
        Handle previous = CURRENT.get();
        CURRENT.set(handle);
        return previous;
    }

    public static void detach(Handle previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }

    public static Handle current() {
        return CURRENT.get();
    }

    /**
     * O desfecho de um pedido que tem prazo. Quem espera pela resposta chama {@link #abandon()}; quem executa passa
     * por {@link #committing()} antes de cada gravação. As duas coisas se excluem: ou o pedido é abandonado sem ter
     * gravado nada (e não grava mais), ou quem espera fica sabendo que precisa aguardar o resultado.
     */
    public static final class Request {
        private boolean abandoned;
        private boolean refused;
        private int effects;
        private volatile boolean wroteInTransaction;

        /** Desiste do pedido. {@code true} se nada foi gravado nem está sendo gravado. */
        public synchronized boolean abandon() {
            abandoned = true;
            return effects == 0;
        }

        /** Parte foi gravada e o restante foi interrompido: nem sucesso nem "nada aconteceu". */
        public synchronized boolean partial() {
            return refused && effects > 0;
        }

        /** O pedido preparou escritas numa transação que já estava aberta. */
        public boolean wroteInTransaction() {
            return wroteInTransaction;
        }

        private synchronized boolean abandoned() {
            return abandoned;
        }

        private synchronized void refuse() {
            refused = true;
        }

        private synchronized boolean enter() {
            if (abandoned) {
                refused = true;
                return false;
            }
            effects++;
            return true;
        }

        private synchronized void failed() {
            effects--;
        }
    }

    private static final ThreadLocal<Request> REQUEST = new ThreadLocal<>();
    /** Quantos trechos que não podem ser interrompidos a thread tem abertos. */
    private static final ThreadLocal<int[]> SHIELD = ThreadLocal.withInitial(() -> new int[1]);

    /** Liga o pedido à thread atual e devolve o anterior. */
    public static Request attachRequest(Request request) {
        Request previous = REQUEST.get();
        if (request == null) {
            REQUEST.remove();
        } else {
            REQUEST.set(request);
        }
        return previous;
    }

    public static void wroteInTransaction() {
        Request request = REQUEST.get();
        if (request != null) {
            request.wroteInTransaction = true;
        }
    }

    /** Um trecho em que o cancelamento não vale. Fechar sem {@link #done()} diz que nada ficou gravado. */
    public static final class Section implements AutoCloseable {
        private final Request counted;
        private boolean done;

        private Section(Request counted) {
            this.counted = counted;
            SHIELD.get()[0]++;
        }

        public void done() {
            done = true;
        }

        @Override
        public void close() {
            SHIELD.get()[0]--;
            if (counted != null && !done) {
                counted.failed();
            }
        }
    }

    /**
     * Começo de uma gravação: é a última chance de cancelar. Lança se a consulta já foi cancelada; depois disso, até
     * o fechamento, {@link #checkCancelled} não interrompe, para a gravação não ficar pela metade.
     */
    public static Section committing() {
        if (SHIELD.get()[0] > 0) {
            return new Section(null);
        }
        Handle h = CURRENT.get();
        Request request = REQUEST.get();
        if (h != null && h.cancelled) {
            if (request != null) {
                request.refuse();
            }
            throw cancellation();
        }
        if (request != null && !request.enter()) {
            throw cancellation();
        }
        return new Section(request);
    }

    /** Limpeza depois de uma falha: precisa terminar mesmo com a consulta cancelada. */
    public static Section cleanup() {
        return new Section(null);
    }

    private static AxonError cancellation() {
        return new AxonError(CANCELLED, Messages.get("query_cancelled"));
    }

    /** Lança se a consulta desta thread foi cancelada. Barata: uma leitura de ThreadLocal e de um campo volátil. */
    public static void checkCancelled() {
        Request request = REQUEST.get();
        Handle h = CURRENT.get();
        if (h == null && request == null || SHIELD.get()[0] > 0) {
            return;
        }
        if (request != null && request.abandoned() || h != null && h.cancelled) {
            if (request != null) {
                request.refuse();
            }
            throw cancellation();
        }
        if (h == null) {
            return;
        }
        Pacer pacer = h.pacer;
        if (pacer != null) {
            pacer.checkpoint();
        }
    }
}
