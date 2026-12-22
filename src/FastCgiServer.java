import com.fastcgi.FCGIInterface;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class FastCgiServer {
    private final PointService service = new PointService();

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getProperty("FCGI_PORT", "0"));
        if (port < 1024 || port > 65535) throw new IllegalArgumentException("Set -DFCGI_PORT=1024..65535");
        try (ServerSocket listener = new ServerSocket(port, 16, InetAddress.getByName("127.0.0.1"))) {
            new FastCgiServer().serve(listener);
        }
    }

    void serve(ServerSocket listener) throws IOException {
        // The course JAR normally opens a wildcard socket. Supply a loopback listener instead.
        FCGIInterface fcgi = new FCGIInterface();
        FCGIInterface.startupProps = new Properties(System.getProperties());
        FCGIInterface.srvSocket = listener;
        FCGIInterface.isFCGI = true;
        FCGIInterface.acceptCalled = true;
        while (fcgi.FCGIaccept() >= 0) {
            Properties params = FCGIInterface.request.params;
            String method = params.getProperty("REQUEST_METHOD", "");
            String type = params.getProperty("CONTENT_TYPE", "");
            byte[] body = method.equals("POST") ? System.in.readNBytes(4097) : new byte[0];
            PointService.Response response = body.length > 4096
                ? PointService.error(413, "Content Too Large", "Form too large.", System.nanoTime())
                : service.handle(Map.of("REQUEST_METHOD", method, "CONTENT_TYPE", type), body);
            byte[] json = response.body().getBytes(StandardCharsets.UTF_8);
            String headers = "Status: " + response.status() + " " + response.reason() + "\r\n"
                + "Content-Type: application/json; charset=utf-8\r\nCache-Control: no-store\r\n"
                + (response.status() == 405 ? "Allow: GET, POST\r\n" : "")
                + "Content-Length: " + json.length + "\r\n\r\n";
            System.out.write(headers.getBytes(StandardCharsets.US_ASCII));
            System.out.write(json);
            System.out.flush();
        }
    }
}
