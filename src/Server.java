import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public class Server {

    public static void main(String[] args) throws Exception {

        int port = Integer.parseInt(args[0]);
        String serverName = args[1];

        HttpServer server = HttpServer.create(
                new InetSocketAddress(port), 0);

        server.createContext("/hello", exchange -> {

            String response = serverName + " is responding!";

            byte[] data = response.getBytes(StandardCharsets.UTF_8);

            exchange.sendResponseHeaders(200, data.length);

            try (OutputStream os = exchange.getResponseBody()) {
                os.write(data);
            }
        });

        server.createContext("/health", exchange -> {

            String response = "OK";

            byte[] data = response.getBytes(StandardCharsets.UTF_8);

            exchange.sendResponseHeaders(200, data.length);

            try (OutputStream os = exchange.getResponseBody()) {
                os.write(data);
            }
        });

        server.start();

        System.out.println(serverName + " started on port " + port);
    }
}
