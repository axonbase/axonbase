package com.axonbase.core.engine;

import com.axonbase.common.AxonError;
import com.axonbase.common.Messages;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Ordena, em um único servidor, quem lê para depois gravar: sem isso duas chamadas partem do mesmo valor e uma das
 * gravações some. O cluster resolve o mesmo pela transação implícita e não passa por aqui.
 *
 * <p>Há três níveis, sempre tomados de cima para baixo: banco de dados, tabela e registro. Cada thread toma as travas
 * uma vez só, no comando de fora; o que ele disparar por dentro já está coberto e não pede nada, o que evita impasse
 * entre níveis. A espera tem prazo, para um evento que chame este mesmo servidor falhar em vez de travar.</p>
 */
final class WriteGate {

    private static final long WAIT_SECONDS = 30;
    private static final int STRIPES = 1_024;

    /** Travas tomadas; fechar solta todas, e fechar de novo não faz nada. */
    interface Held extends AutoCloseable {
        @Override
        void close();
    }

    private static final Held NOTHING = () -> { };

    private final ConcurrentHashMap<String, ReentrantReadWriteLock> databases = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ReentrantReadWriteLock> tables = new ConcurrentHashMap<>();
    private final ReentrantLock[] records = new ReentrantLock[STRIPES];
    private final ThreadLocal<Boolean> holding = ThreadLocal.withInitial(() -> false);

    WriteGate() {
        for (int i = 0; i < STRIPES; i++) {
            records[i] = new ReentrantLock();
        }
    }

    /** Nada a ordenar. */
    Held none() {
        return NOTHING;
    }

    /** O banco de dados inteiro, para o que pode gravar em qualquer tabela. */
    Held database(String database) {
        return hold(List.of(of(databases, database).writeLock()));
    }

    /** Uma tabela inteira, para o que a percorre ou confere índice nela. */
    Held table(String database, String table) {
        return hold(List.of(of(databases, database).readLock(),
            of(tables, database + '\u0000' + table).writeLock()));
    }

    /** Um registro só: comandos sobre outros registros da tabela seguem juntos. */
    Held record(String database, String table, String key) {
        return hold(List.of(of(databases, database).readLock(),
            of(tables, database + '\u0000' + table).readLock(),
            records[Math.floorMod(key.hashCode(), STRIPES)]));
    }

    /** Inclusão que confere unicidade: corre com as outras inclusões, não com quem altera a tabela. */
    Held insert(String database, String table) {
        return hold(List.of(of(databases, database).readLock(),
            of(tables, database + '\u0000' + table).readLock()));
    }

    private static ReentrantReadWriteLock of(ConcurrentHashMap<String, ReentrantReadWriteLock> locks, String key) {
        return locks.computeIfAbsent(key, ignored -> new ReentrantReadWriteLock(true));
    }

    private Held hold(List<Lock> wanted) {
        if (holding.get()) {
            return NOTHING;
        }
        List<Lock> taken = new ArrayList<>(wanted.size());
        try {
            for (Lock lock : wanted) {
                if (!lock.tryLock(WAIT_SECONDS, TimeUnit.SECONDS)) {
                    release(taken);
                    throw AxonError.txnConflict(Messages.get("write_wait_expired", WAIT_SECONDS));
                }
                taken.add(lock);
            }
        } catch (InterruptedException interrupted) {
            release(taken);
            Thread.currentThread().interrupt();
            throw AxonError.txnConflict(Messages.get("write_wait_expired", WAIT_SECONDS));
        }
        holding.set(true);
        return new Held() {
            private boolean closed;

            @Override
            public void close() {
                if (!closed) {
                    closed = true;
                    holding.set(false);
                    release(taken);
                }
            }
        };
    }

    private static void release(List<Lock> taken) {
        for (int i = taken.size() - 1; i >= 0; i--) {
            taken.get(i).unlock();
        }
    }
}
