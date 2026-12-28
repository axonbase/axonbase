package com.axonbase.server;

import com.axonbase.value.AxonJson;
import com.axonbase.value.AxonValue;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Carga pequena do piloto de shards. {@code run} gera pedidos com pagamento e posições pelo gateway, mantém
 * assinaturas abertas, confere os dados de tempos em tempos e grava tudo em arquivos; {@code check} lê os arquivos,
 * imprime cada critério (linhas {@code PILOTO}) e sai com 1 se algum reprovar. Opt-in: não roda na suíte.
 */
public final class PilotLoad {

    private static final int SUBSCRIBED = 100;
    private static final int CLIENTS = 200;
    /** Prazo de vida de cada tabela no esquema do piloto, em milissegundos. */
    private static final long ORDER_LIFE = Duration.ofMinutes(15).toMillis();
    private static final long POSITION_LIFE = Duration.ofMinutes(10).toMillis();
    private static final Pattern SEQUENCE = Pattern.compile("\"seq\":(\\d+)");

    private final Map<String, String> options;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final Path out;
    private final Map<Long, Write> writes = new ConcurrentHashMap<>();
    private final Map<Long, Long> notified = new ConcurrentHashMap<>();
    private final List<String> windows = Collections.synchronizedList(new ArrayList<>());
    private volatile String token;
    private volatile boolean running = true;

    /** Uma escrita enviada: {@code acked} é zero enquanto o gateway não confirmou. */
    private static final class Write {
        final boolean order;
        final int client;
        final long sent;
        volatile long acked;

        Write(boolean order, int client, long sent) {
            this.order = order;
            this.client = client;
            this.sent = sent;
        }
    }

    private PilotLoad(Map<String, String> options) throws IOException {
        this.options = options;
        this.out = Path.of(options.getOrDefault("out", "piloto"));
        Files.createDirectories(out);
    }

    public static void main(String[] args) throws Exception {
        Map<String, String> options = new LinkedHashMap<>();
        for (int i = 1; i + 1 < args.length; i += 2) {
            options.put(args[i].substring(2), args[i + 1]);
        }
        PilotLoad load = new PilotLoad(options);
        String command = args.length > 0 ? args[0] : "";
        if (command.equals("run")) {
            load.run();
        } else if (command.equals("check")) {
            System.exit(load.check() ? 0 : 1);
        } else {
            System.err.println("uso: PilotLoad run|check --gateway http://... --out dir [--user u --pass p] "
                + "[--seconds 3600] [--rate 200] [--snapshot-seconds 480]");
            System.exit(2);
        }
        System.exit(0);
    }

    private long number(String name, long fallback) {
        return Long.parseLong(options.getOrDefault(name, String.valueOf(fallback)));
    }

    private int port() {
        return URI.create(options.get("gateway")).getPort();
    }

    // ------------------------------------------------------------------
    // HTTP
    // ------------------------------------------------------------------

    private void signin() throws IOException, InterruptedException {
        if (!options.containsKey("user")) {
            return;
        }
        Map<String, AxonValue> body = new LinkedHashMap<>();
        body.put("user", AxonValue.str(options.get("user")));
        body.put("pass", AxonValue.str(options.get("pass")));
        HttpResponse<String> answer = http.send(HttpRequest.newBuilder(URI.create(options.get("gateway") + "/signin"))
            .timeout(Duration.ofSeconds(10)).POST(HttpRequest.BodyPublishers.ofString(
                AxonJson.write(AxonValue.object(body)))).build(), HttpResponse.BodyHandlers.ofString());
        if (answer.statusCode() != 200) {
            throw new IOException("signin recusado: " + answer.statusCode());
        }
        token = AxonJson.parseDocument(answer.body()).asObject().get("token").asString();
    }

    private AxonValue sql(String script) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(options.get("gateway") + "/sql"))
            .timeout(Duration.ofSeconds(60)).header("Axon-Ns", "piloto").header("Axon-Db", "piloto")
            .POST(HttpRequest.BodyPublishers.ofString(script));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        HttpResponse<String> answer = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        if (answer.statusCode() != 200) {
            throw new IOException(answer.statusCode() + " " + answer.body());
        }
        return AxonJson.parseDocument(answer.body());
    }

    // ------------------------------------------------------------------
    // carga
    // ------------------------------------------------------------------

    private void run() throws Exception {
        signin();
        for (String definition : new String[] {
            "DEFINE TABLE pedido SHARD BY cliente_id", "DEFINE TABLE pagamento SHARD BY cliente_id",
            "DEFINE TABLE posicao SHARD BY cliente_id",
            "DEFINE FIELD quando ON TABLE pedido TYPE datetime",
            "DEFINE FIELD quando ON TABLE pagamento TYPE datetime",
            "DEFINE FIELD quando ON TABLE posicao TYPE datetime",
            "DEFINE INDEX pagamento_idem ON TABLE pagamento COLUMNS cliente_id, chave UNIQUE",
            "DEFINE PARTITION ON TABLE pedido FIELD quando INTERVAL 5m RETENTION 15m",
            "DEFINE PARTITION ON TABLE pagamento FIELD quando INTERVAL 5m RETENTION 15m",
            "DEFINE TTL ON TABLE posicao FIELD quando AFTER 10m"}) {
            sql(definition);
        }
        StringBuilder owners = new StringBuilder();
        for (int client = 0; client < CLIENTS; client++) {
            AxonValue plan = sql("EXPLAIN SELECT * FROM posicao WHERE cliente_id = 'c" + client + "'");
            owners.append(client).append(',')
                .append(plan.asObject().get("shards").asArray().get(0).asString()).append('\n');
        }
        Files.writeString(out.resolve("clientes.csv"), owners);

        ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
        for (int client = 0; client < SUBSCRIBED; client++) {
            int subscriber = client;
            workers.submit(() -> subscribe(subscriber));
        }
        Thread.sleep(3000);
        try (PrintWriter samples = new PrintWriter(Files.newBufferedWriter(out.resolve("amostras.csv")), true)) {
            Thread sampler = Thread.ofVirtual().start(() -> sample(samples));
            generate(workers);
            sampler.interrupt();
            sampler.join();
            // a última conferência pega o que foi escrito depois da anterior
            Thread.sleep(5000);
            verifyData(samples);
        }
        running = false;
        workers.shutdown();
        workers.awaitTermination(30, TimeUnit.SECONDS);
        save();
    }

    private void generate(ExecutorService workers) throws InterruptedException {
        long rate = number("rate", 200);
        long total = rate * number("seconds", 3600);
        Semaphore inFlight = new Semaphore(1000);
        AtomicLong skipped = new AtomicLong();
        long start = System.nanoTime();
        for (long sequence = 0; sequence < total; sequence++) {
            long wait = start + sequence * 1_000_000_000L / rate - System.nanoTime();
            if (wait > 0) {
                TimeUnit.NANOSECONDS.sleep(wait);
            }
            if (!inFlight.tryAcquire()) {
                skipped.incrementAndGet();
                continue;
            }
            long id = sequence;
            workers.submit(() -> {
                try {
                    write(id);
                } finally {
                    inFlight.release();
                }
            });
        }
        inFlight.acquire(1000);
        System.out.println("PILOTO escritas puladas pelo gerador: " + skipped.get());
    }

    /** Uma em cada cinco escritas é um pedido com pagamento; as outras são posições. */
    private void write(long id) {
        boolean order = id % 5 == 0;
        int client = (int) (order ? id / 5 % CLIENTS : id % CLIENTS);
        String owner = "cliente_id = 'c" + client + "'";
        String script = order
            ? "BEGIN; CREATE pedido SET " + owner + ", numero = " + id + ", quando = time::now();"
                + " CREATE pagamento SET " + owner + ", pedido = " + id + ", chave = '" + id
                + "', quando = time::now(); COMMIT;"
            : "CREATE posicao SET " + owner + ", seq = " + id + ", quando = time::now()";
        Write write = new Write(order, client, System.currentTimeMillis());
        writes.put(id, write);
        try {
            sql(script);
            write.acked = System.currentTimeMillis();
        } catch (IOException refused) {
            // desfecho recusado ou desconhecido: não conta como confirmada
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ------------------------------------------------------------------
    // assinaturas
    // ------------------------------------------------------------------

    private void subscribe(int client) {
        long lost = 0;
        while (running) {
            Subscription subscription = new Subscription();
            try {
                WebSocket socket = http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(5))
                    .buildAsync(URI.create("ws://127.0.0.1:" + port() + "/rpc/ws"), subscription)
                    .get(10, TimeUnit.SECONDS);
                try {
                    if (token != null) {
                        subscription.call(socket, "authenticate", "[\"" + token + "\"]");
                    }
                    subscription.call(socket, "use", "[\"piloto\",\"piloto\"]");
                    subscription.call(socket, "query",
                        "[\"LIVE SELECT * FROM posicao WHERE cliente_id = 'c" + client + "'\"]");
                    if (lost > 0) {
                        windows.add(client + "," + lost + "," + System.currentTimeMillis());
                        lost = 0;
                    }
                    while (running && !subscription.closed) {
                        Thread.sleep(200);
                    }
                    if (running) {
                        lost = System.currentTimeMillis();
                    }
                } finally {
                    socket.abort();
                }
            } catch (InterruptedException e) {
                return;
            } catch (Exception retry) {
                try {
                    Thread.sleep(200);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }
        if (lost > 0) {
            // caiu e não voltou a assinar
            windows.add(client + "," + lost + ",0");
        }
    }

    private final class Subscription implements WebSocket.Listener {
        private final LinkedBlockingQueue<String> replies = new LinkedBlockingQueue<>();
        private final StringBuilder partial = new StringBuilder();
        volatile boolean closed;

        void call(WebSocket socket, String method, String params) throws Exception {
            socket.sendText("{\"id\":1,\"method\":\"" + method + "\",\"params\":" + params + "}", true);
            String reply = replies.poll(10, TimeUnit.SECONDS);
            if (reply == null || !reply.contains("\"result\"")) {
                throw new IOException(method + ": " + reply);
            }
        }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                String frame = partial.toString();
                partial.setLength(0);
                if (frame.startsWith("{\"notification\"")) {
                    Matcher sequence = SEQUENCE.matcher(frame);
                    if (frame.contains("CREATE") && sequence.find()) {
                        notified.putIfAbsent(Long.parseLong(sequence.group(1)), System.currentTimeMillis());
                    }
                } else if (frame.contains("\"result\"") || frame.contains("\"error\"")) {
                    replies.add(frame);
                }
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
            closed = true;
            return null;
        }

        @Override
        public void onError(WebSocket ws, Throwable error) {
            closed = true;
        }
    }

    // ------------------------------------------------------------------
    // conferências durante a carga
    // ------------------------------------------------------------------

    /** A cada 30 s, o que já deveria ter sumido; a cada {@code snapshot-seconds}, o que não podia ter sumido. */
    private void sample(PrintWriter samples) {
        long every = number("snapshot-seconds", 480) * 1000;
        long next = System.currentTimeMillis() + every;
        long signed = System.currentTimeMillis();
        while (running) {
            try {
                Thread.sleep(30_000);
                if (System.currentTimeMillis() - signed > Duration.ofMinutes(10).toMillis()) {
                    signin();
                    signed = System.currentTimeMillis();
                }
                // prazo de cada tabela mais os 2 minutos de tolerância; a partição só cai quando vence inteira
                samples.println("vencidos," + System.currentTimeMillis() + ","
                    + (overdue("posicao", "12m") + overdue("pedido", "22m") + overdue("pagamento", "22m")));
                if (System.currentTimeMillis() >= next) {
                    verifyData(samples);
                    next += every;
                }
            } catch (InterruptedException stop) {
                return;
            } catch (IOException failed) {
                samples.println("falha_na_conferencia," + System.currentTimeMillis() + ",1");
            }
        }
    }

    private long overdue(String table, String age) throws IOException, InterruptedException {
        AxonValue rows = sql("SELECT count() FROM " + table + " WHERE quando < time::now() - " + age + " GROUP ALL");
        return rows.asArray().isEmpty() ? 0 : rows.asArray().get(0).asObject().get("count").asLong();
    }

    private Set<Long> ids(String table, String field) throws IOException, InterruptedException {
        Set<Long> out = new HashSet<>();
        for (AxonValue value : sql("SELECT VALUE " + field + " FROM " + table).asArray()) {
            out.add(value.asLong());
        }
        return out;
    }

    private void verifyData(PrintWriter samples) {
        try {
            long at = System.currentTimeMillis();
            Set<Long> positions = ids("posicao", "seq");
            Set<Long> orders = ids("pedido", "numero");
            Set<Long> payments = ids("pagamento", "pedido");
            long lost = 0;
            long orphans = 0;
            for (Map.Entry<Long, Write> entry : writes.entrySet()) {
                Write write = entry.getValue();
                long age = at - write.sent;
                // um minuto de folga antes do prazo: a conferência não é instantânea
                boolean alive = age < (write.order ? ORDER_LIFE : POSITION_LIFE) - 60_000;
                if (!alive) {
                    continue;
                }
                boolean settled = write.acked > 0 && write.acked < at;
                if (write.order) {
                    boolean order = orders.contains(entry.getKey());
                    boolean payment = payments.contains(entry.getKey());
                    if (settled && !(order && payment)) {
                        lost++;
                    }
                    // as duas leituras não são simultâneas: só o que foi enviado há tempo pode ser comparado
                    if (age > 30_000 && order != payment) {
                        orphans++;
                    }
                } else if (settled && !positions.contains(entry.getKey())) {
                    lost++;
                }
            }
            samples.println("perdidos," + at + "," + lost);
            samples.println("sem_par," + at + "," + orphans);
        } catch (IOException failed) {
            samples.println("falha_na_conferencia," + System.currentTimeMillis() + ",1");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void save() throws IOException {
        try (PrintWriter file = new PrintWriter(Files.newBufferedWriter(out.resolve("escritas.csv")))) {
            writes.forEach((id, w) -> file.println(id + "," + (w.order ? 1 : 0) + "," + w.client + "," + w.sent + ","
                + w.acked + "," + notified.getOrDefault(id, 0L)));
        }
        Files.write(out.resolve("janelas.csv"), windows);
    }

    // ------------------------------------------------------------------
    // veredito
    // ------------------------------------------------------------------

    private List<String[]> csv(String name) throws IOException {
        Path file = out.resolve(name);
        if (!Files.exists(file)) {
            return List.of();
        }
        return Files.readAllLines(file).stream().filter(l -> !l.isBlank()).map(l -> l.split(",")).toList();
    }

    private static boolean verdict(String criterion, boolean passed, String measured) {
        System.out.println("PILOTO " + (passed ? "APROVADO " : "REPROVADO ") + criterion + ": " + measured);
        return passed;
    }

    private boolean check() throws IOException {
        Map<String, Long> totals = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        for (String[] sample : csv("amostras.csv")) {
            totals.merge(sample[0], Long.parseLong(sample[2]), Long::sum);
            counts.merge(sample[0], 1, Integer::sum);
        }
        boolean ok = verdict("nenhuma escrita confirmada perdida",
            counts.containsKey("perdidos") && totals.get("perdidos") == 0,
            totals.get("perdidos") + " perdidas em " + counts.get("perdidos") + " conferências");
        ok &= verdict("nenhum pedido sem pagamento", counts.containsKey("sem_par") && totals.get("sem_par") == 0,
            String.valueOf(totals.get("sem_par")));
        ok &= verdict("conferências sem falha", !counts.containsKey("falha_na_conferencia"),
            counts.getOrDefault("falha_na_conferencia", 0) + " falhas");
        ok &= verdict("vencidos somem em até 2 minutos", totals.getOrDefault("vencidos", 0L) == 0,
            totals.getOrDefault("vencidos", 0L) + " encontrados além do prazo");

        // assinaturas
        Map<Integer, List<long[]>> windowsByClient = new HashMap<>();
        long slowest = 0;
        int never = 0;
        for (String[] window : csv("janelas.csv")) {
            long closed = Long.parseLong(window[1]);
            long back = Long.parseLong(window[2]);
            if (back == 0) {
                never++;
                back = Long.MAX_VALUE - 10_000;
            } else {
                slowest = Math.max(slowest, back - closed);
            }
            windowsByClient.computeIfAbsent(Integer.parseInt(window[0]), k -> new ArrayList<>())
                .add(new long[] {closed, back});
        }
        ok &= verdict("assinatura de volta em até 10 s", never == 0 && slowest <= 10_000,
            "mais lenta " + slowest + " ms, " + never + " que não voltaram");

        List<String[]> writeLines = csv("escritas.csv");
        List<Long> delays = new ArrayList<>();
        long missing = 0;
        for (String[] line : writeLines) {
            int client = Integer.parseInt(line[2]);
            long sent = Long.parseLong(line[3]);
            long acked = Long.parseLong(line[4]);
            long seen = Long.parseLong(line[5]);
            if (line[1].equals("1") || client >= SUBSCRIBED || acked == 0) {
                continue;
            }
            // a janela de falha vai de 5 s antes de a conexão cair até 1 s depois de assinar de novo
            boolean failure = windowsByClient.getOrDefault(client, List.of()).stream()
                .anyMatch(w -> sent >= w[0] - 5000 && sent <= w[1] + 1000);
            if (failure) {
                continue;
            }
            if (seen == 0) {
                missing++;
            } else {
                delays.add(seen - sent);
            }
        }
        Collections.sort(delays);
        long p99 = delays.isEmpty() ? -1 : delays.get((int) Math.min(delays.size() - 1L, delays.size() * 99L / 100));
        ok &= verdict("todos os avisos fora das janelas de falha", !delays.isEmpty() && missing == 0,
            missing + " faltando de " + (delays.size() + missing));
        ok &= verdict("p99 dos avisos abaixo de 1 s", p99 >= 0 && p99 < 1000, p99 + " ms");

        firstWrites(writeLines);
        ok &= disk();
        long confirmed = writeLines.stream().filter(l -> !l[4].equals("0")).count();
        System.out.println("PILOTO escritas enviadas " + writeLines.size() + ", confirmadas " + confirmed);
        return ok;
    }

    /** Só mede: quanto o shard derrubado demorou a confirmar a primeira escrita. */
    private void firstWrites(List<String[]> writeLines) throws IOException {
        Map<String, String> owners = new HashMap<>();
        csv("clientes.csv").forEach(l -> owners.put(l[0], l[1]));
        for (String[] kill : csv("quedas.csv")) {
            long at = Long.parseLong(kill[1]);
            long first = writeLines.stream()
                .filter(l -> kill[0].equals(owners.get(l[2])) && Long.parseLong(l[3]) >= at && !l[4].equals("0"))
                .mapToLong(l -> Long.parseLong(l[4])).min().orElse(0);
            System.out.println("PILOTO primeira escrita após a queda do líder de " + kill[0] + ": "
                + (first == 0 ? "nenhuma" : (first - at) + " ms"));
        }
    }

    /** O maior disco dos últimos 15 minutos não passa de 1,2 vez o dos 15 anteriores, em nenhum nó. */
    private boolean disk() throws IOException {
        List<String[]> samples = csv("disco.csv");
        if (samples.isEmpty()) {
            System.out.println("PILOTO disco: sem amostras");
            return true;
        }
        long start = samples.stream().mapToLong(s -> Long.parseLong(s[1])).min().orElse(0);
        Map<String, long[]> peaks = new LinkedHashMap<>();
        for (String[] sample : samples) {
            long minute = (Long.parseLong(sample[1]) - start) / 60_000;
            if (minute >= 30) {
                long[] peak = peaks.computeIfAbsent(sample[0], k -> new long[2]);
                int half = minute < 45 ? 0 : 1;
                peak[half] = Math.max(peak[half], Long.parseLong(sample[2]));
            }
        }
        boolean stable = !peaks.isEmpty() && peaks.values().stream()
            .allMatch(p -> p[0] > 0 && p[1] <= p[0] * 1.2);
        StringBuilder measured = new StringBuilder();
        peaks.forEach((node, p) -> measured.append(node).append(' ').append(p[0]).append("->").append(p[1])
            .append(" KB; "));
        return verdict("disco estável depois de 30 minutos", stable, measured.toString());
    }
}
