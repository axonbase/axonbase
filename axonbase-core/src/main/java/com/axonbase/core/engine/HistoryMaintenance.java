package com.axonbase.core.engine;

import com.axonbase.core.storage.VersionedKvBackend;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * Coleta o histórico de versões (Time Travel) vencido: apaga o que passou da retenção de cada banco de dados e tudo
 * o que sobrou de um banco de dados que desligou o recurso. Cada nó coleta o próprio histórico (ele não é replicado,
 * é derivado do que o nó aplica), então, ao contrário da manutenção de partições, não depende de o nó ser o líder.
 */
public final class HistoryMaintenance implements AutoCloseable {

    /** Entradas apagadas por chamada ao armazenamento, para não segurar o RocksDB por muito tempo. */
    private static final int BATCH = 2000;
    /** Chamadas seguidas numa rodada: uma rodada apaga no máximo {@code BATCH * MAX_CALLS} entradas. */
    private static final int MAX_CALLS = 50;

    private final Datastore ds;
    private final Duration interval;
    private final LongSupplier clock;
    private final AtomicLong removed = new AtomicLong();
    private volatile long lastRun;
    private final Object lifecycle = new Object();
    private volatile boolean closed;
    private ScheduledExecutorService scheduler;

    public HistoryMaintenance(Datastore ds, Duration interval, LongSupplier clock) {
        this.ds = ds;
        this.interval = interval;
        this.clock = clock;
    }

    /** O intervalo de {@code AXON_TIME_TRAVEL_MAINTENANCE_SECONDS} (padrão 60 s; 0 desliga a coleta). */
    public static Duration intervalFromEnvironment(java.util.Map<String, String> env) {
        String raw = env.get("AXON_TIME_TRAVEL_MAINTENANCE_SECONDS");
        if (raw == null || raw.isBlank()) {
            return Duration.ofSeconds(60);
        }
        try {
            return Duration.ofSeconds(Math.max(0, Long.parseLong(raw.trim())));
        } catch (NumberFormatException invalid) {
            return Duration.ofSeconds(60);
        }
    }

    /** Começa a rodar em segundo plano. Com intervalo zero não faz nada. */
    public HistoryMaintenance start() {
        synchronized (lifecycle) {
            if (scheduler != null || closed || interval.isZero()) {
                return this;
            }
            scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "axon-history-maintenance");
                t.setDaemon(true);
                return t;
            });
            long millis = Math.max(1, interval.toMillis());
            scheduler.scheduleWithFixedDelay(() -> {
                try {
                    runOnce();
                } catch (RuntimeException e) {
                    System.err.println("{\"event\":\"history_maintenance_failed\",\"error\":\"" + e.getMessage() + "\"}");
                }
            }, millis, millis, TimeUnit.MILLISECONDS);
            return this;
        }
    }

    /** Uma rodada agora; devolve quantas entradas apagou. */
    public synchronized int runOnce() {
        VersionedKvBackend store = ds.historyBackend();
        if (closed || store == null) {
            return 0;
        }
        long now = clock.getAsLong();
        int total = 0;
        for (int call = 0; call < MAX_CALLS; call++) {
            int n = store.collectHistory(now, BATCH);
            total += n;
            if (n < BATCH) {
                break;
            }
        }
        removed.addAndGet(total);
        lastRun = now;
        return total;
    }

    /** Quantas entradas já foram apagadas desde que o servidor subiu. */
    public long removedTotal() {
        return removed.get();
    }

    /** Quando a última rodada terminou (milissegundos desde a época); 0 se ainda não houve. */
    public long lastRunMillis() {
        return lastRun;
    }

    @Override
    public void close() {
        synchronized (lifecycle) {
            closed = true;
            if (scheduler != null) {
                scheduler.shutdownNow();
            }
        }
    }
}
