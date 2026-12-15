import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URI;

public class LoadBalancer {

    public static void main(String[] args) throws Exception {

        HttpServer server = HttpServer.create(
                new InetSocketAddress(8080), 0);

        String[] backendServers = {
                "http://localhost:8081",
                "http://localhost:8082",
                "http://localhost:8083"
        };

        AtomicInteger currentServer = new AtomicInteger(0);

        HttpClient client = HttpClient.newHttpClient();

        server.createContext("/hello", exchange -> {

            System.out.println("Incoming request: " + exchange.getRequestURI());

            for (int i = 0; i < backendServers.length; i++) {

                int index = currentServer.getAndUpdate(
                        value -> (value + 1) % backendServers.length
                );

                String backend = backendServers[index];

                System.out.println("Trying backend: " + backend);

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(backend + "/hello"))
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