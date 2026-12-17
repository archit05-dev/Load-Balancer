import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URI;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class LoadBalancer {

    public static void main(String[] args) throws Exception {

        HttpServer server = HttpServer.create(
                new InetSocketAddress(8080), 0);

        String[] backendServers = {
                "http://localhost:8081",
                "http://localhost:8082",
                "http://localhost:8083"
        };

        AtomicBoolean[] serverHealth = {
                new AtomicBoolean(true),
                new AtomicBoolean(true),
                new AtomicBoolean(true)
        };

        AtomicInteger currentServer = new AtomicInteger(0);

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();

        ScheduledExecutorService scheduler =
                Executors.newScheduledThreadPool(1);

        scheduler.scheduleAtFixedRate(() -> {

            for (int i = 0; i < backendServers.length; i++) {

                String backend = backendServers[i];

                HttpRequest healthRequest = HttpRequest.newBuilder()
                        .uri(URI.create(backend + "/health"))
                        .timeout(Duration.ofSeconds(3))
                        .GET()
                        .build();

                try {
                    HttpResponse<String> response = client.send(
                            healthRequest,
                            HttpResponse.BodyHandlers.ofString()
                    );

                    boolean healthy = response.statusCode() == 200
                            && response.body().equals("OK");

                    serverHealth[i].set(healthy);

                } catch (IOException e) {

                    serverHealth[i].set(false);

                } catch (InterruptedException e) {

                    Thread.currentThread().interrupt();
                    return;
                }

                System.out.println(
                        backend + " health: " + serverHealth[i].get()
                );
            }

        }, 0, 5, TimeUnit.SECONDS);

        server.createContext("/hello", exchange -> {

            System.out.println("Incoming request: " + exchange.getRequestURI());

            for (int i = 0; i < backendServers.length; i++) {

                int index = currentServer.getAndUpdate(
                        value -> (value + 1) % backendServers.length
                );

                String backend = backendServers[index];

                System.out.println("Trying backend: " + backend);

                if (!serverHealth[index].get()) {

                    System.out.println("Skipping unhealthy backend: " + backend);
                    continue;

                }

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(backend + "/hello"))
                        .timeout(Duration.ofSeconds(3))
                        .GET()
                        .build();


                HttpResponse<String> response;
                try {

                     response = client.send(
                            request,
                            HttpResponse.BodyHandlers.ofString()
                    );



                } catch (IOException e) {

                    System.out.println("Backend failed: " + backend);
                    continue;

                } catch (InterruptedException e) {

                    Thread.currentThread().interrupt();
                    throw new IOException(e);
                }

                String responseBody = response.body();

                byte[] responseData = responseBody.getBytes(
                        StandardCharsets.UTF_8
                );

                exchange.sendResponseHeaders(
                        response.statusCode(),
                        responseData.length
                );

                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(responseData);
                }
                return;

            }

            String errorMessage = "All backend servers are unavailable";

            byte[] errorData = errorMessage.getBytes(
                    StandardCharsets.UTF_8
            );

            exchange.sendResponseHeaders(503, errorData.length);

            try (OutputStream os = exchange.getResponseBody()) {
                os.write(errorData);
            }
        });

        server.start();

        System.out.println("Load Balancer started on port 8080");
    }
}