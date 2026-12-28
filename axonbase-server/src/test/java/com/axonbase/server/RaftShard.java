package com.axonbase.server;

import com.axonbase.core.cluster.ClusterConfig;
import com.axonbase.core.cluster.ClusterRuntime;
import com.axonbase.core.cluster.TcpRaftCommitCoordinator;
import com.axonbase.core.engine.Datastore;
import com.axonbase.core.storage.MemoryBackend;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Um shard de três nós Raft no mesmo processo, cada um com o próprio servidor HTTP, ligado como o Main liga. */
final class RaftShard implements AutoCloseable {

    record Node(String id, ClusterRuntime cluster, Datastore ds, AxonServer server) {
        String endpoint() {
            return "http://127.0.0.1:" + server.port();
        }
    }

    final List<Node> nodes = new ArrayList<>();
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    static RaftShard start(Path dir, String cluster, String secret) throws Exception {
        List<InetSocketAddress> addresses = new ArrayList<>();
        List<ServerSocket> reserved = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            ServerSocket socket = new ServerSocket(0);
            reserved.add(socket);
            addresses.add(new InetSocketAddress("127.0.0.1", socket.getLocalPort()));
        }
        for (ServerSocket socket : reserved) {
            socket.close();
        }
        RaftShard shard = new RaftShard();
        for (int i = 0; i < 3; i++) {
            String id = cluster + "-n" + i;
            List<InetSocketAddress> peers = new ArrayList<>(addresses);
            peers.remove(i);
            MemoryBackend backend = new MemoryBackend();
            Datastore ds = new Datastore(backend);
            ClusterRuntime runtime = new ClusterRuntime(new ClusterConfig(id, cluster, addresses.get(i), peers, false),
                dir.resolve(id), backend);
            runtime.appliedBatchListener(ds.appliedBatchListener());
            ds.commitCoordinator(new TcpRaftCommitCoordinator(runtime), id);
            AxonServer server = AxonServer.startRandomPort(ds, "segredo-de-teste");
            server.shardSecret(secret);
            server.clusterStatus(runtime);
            shard.nodes.add(new Node(id, runtime, ds, server));
        }
        return shard;
    }

    List<String> endpoints() {
        return nodes.stream().map(Node::endpoint).toList();
    }

    /** O nó que lidera e já pode gravar; espera a eleição. */
    Node leader() throws InterruptedException {
        long limit = System.nanoTime() + 60_000_000_000L;
        while (System.nanoTime() < limit) {
            for (Node node : nodes) {
                if (ready(node)) {
                    return node;
                }
            }
            Thread.sleep(50);
        }
        throw new AssertionError("nenhum líder");
    }

    private static boolean ready(Node node) throws InterruptedException {
        try {
            HttpResponse<String> answer = HTTP.send(HttpRequest.newBuilder(URI.create(node.endpoint() + "/ready"))
                .build(), HttpResponse.BodyHandlers.ofString());
            return answer.statusCode() == 200 && answer.body().contains("\"LEADER\"");
        } catch (IOException down) {
            return false;
        }
    }

    void stop(Node node) {
        try {
            node.server().stop();
            node.cluster().close();
            nodes.remove(node);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        List.copyOf(nodes).forEach(this::stop);
    }
}
