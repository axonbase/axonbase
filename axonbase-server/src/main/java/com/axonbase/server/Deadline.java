package com.axonbase.server;

import com.axonbase.core.Session;
import com.axonbase.core.engine.Datastore;
import com.axonbase.core.engine.QueryContext;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/**
 * Executa um pedido com o prazo de consulta sem mentir sobre o que foi gravado. Estourado o prazo, o pedido que ainda
 * não gravou nada é abandonado e não grava mais; o que já está gravando é esperado, e a resposta é o resultado dele.
 */
final class Deadline {

    /** Espera mínima por um pedido que já está gravando, antes de declarar o desfecho desconhecido. */
    private static final long MIN_GRACE_MS = 30_000;

    enum Outcome {
        /** Terminou, dentro do prazo ou gravando além dele: vale o resultado. */
        COMPLETED,
        /** Estourou o prazo sem gravar nada. */
        TIMED_OUT,
        /** Parte foi gravada e o resto foi interrompido. */
        PARTIAL,
        /** Estava gravando e não terminou: não se sabe. */
        UNKNOWN
    }

    record Result<T>(Outcome outcome, T value, Throwable failure) {
    }

    private Deadline() {
    }

    /**
     * @param cancel  sinaliza o cancelamento no registro de atividade
     * @param session a sessão do pedido, cuja transação aberta é inutilizada se ele escreveu nela e foi abandonado
     */
    static <T> Result<T> run(ExecutorService executor, long timeoutMs, Datastore datastore, Session session,
                             Runnable cancel, Supplier<T> work) {
        QueryContext.Request request = new QueryContext.Request();
        Future<T> future = executor.submit(() -> {
            QueryContext.Request previous = QueryContext.attachRequest(request);
            try {
                return work.get();
            } finally {
                QueryContext.attachRequest(previous);
            }
        });
        try {
            try {
                return finished(request, future.get(timeoutMs, TimeUnit.MILLISECONDS), null);
            } catch (TimeoutException e) {
                boolean untouched = request.abandon();
                cancel.run();
                if (untouched) {
                    future.cancel(true);
                    if (request.wroteInTransaction()) {
                        datastore.doomTransaction(session);
                    }
                    return new Result<>(Outcome.TIMED_OUT, null, null);
                }
                // sem interromper a thread: interromper um commit é o que deixaria o desfecho em dúvida
                return finished(request, future.get(Math.max(timeoutMs, MIN_GRACE_MS), TimeUnit.MILLISECONDS), null);
            }
        } catch (TimeoutException e) {
            return new Result<>(Outcome.UNKNOWN, null, e);
        } catch (ExecutionException e) {
            return finished(request, null, e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result<>(request.abandon() ? Outcome.TIMED_OUT : Outcome.UNKNOWN, null, e);
        }
    }

    private static <T> Result<T> finished(QueryContext.Request request, T value, Throwable failure) {
        return new Result<>(request.partial() ? Outcome.PARTIAL : Outcome.COMPLETED, value, failure);
    }
}
