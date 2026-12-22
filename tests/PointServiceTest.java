import java.math.BigDecimal;
import java.util.Map;
import java.nio.charset.StandardCharsets;

public class PointServiceTest {
    private static void hit(String x, int y, int r, boolean expected) {
        if (PointService.hit(new BigDecimal(x), y, r) != expected) throw new AssertionError("Unexpected hit: " + x + "," + y + "," + r);
    }
    private static PointService.Response post(PointService service, String body) {
        return service.handle(Map.of("REQUEST_METHOD", "POST", "CONTENT_TYPE", "application/x-www-form-urlencoded"), body.getBytes(StandardCharsets.UTF_8));
    }
    private static void status(PointService service, String data, int expected) {
        var response = post(service, data);
        if (response.status() != expected) throw new AssertionError(data + " => " + response);
    }
    public static void main(String[] args) {
        // Rectangle, circle, triangle, origin and their exact boundaries.
        hit("4", 2, 4, true); hit("4.0001", 2, 4, false); hit("2", 3, 4, false);
        hit("-2", 0, 4, true); hit("-2", 1, 4, false); hit("-1", 1, 4, true);
        hit("-3", -1, 4, true); hit("-3.0001", -1, 4, false); hit("-4", 0, 4, true);
        hit("0", -4, 4, true); hit("0", 0, 1, true); hit("2", -1, 4, false);
        hit("-1.2", 1, 2, false); hit("0", 1, 2, true);
        PointService service = new PointService();
        status(service, "x=1.5&y=1&r=1&r=4", 200);
        status(service, "x=-4.9&y=-4&r=5", 200);
        status(service, "x=0%2C5&y=0&r=2", 200);
        for (String bad : new String[]{"x=5&y=0&r=1", "x=-5&y=0&r=1", "x=NaN&y=0&r=1", "x=1e2&y=0&r=1", "x=1&y=5&r=1", "x=1&y=0.5&r=1", "x=1&y=0&r=6", "x=1&y=0&r=1&r=1", "x=1&y=0", "x=1&x=2&y=0&r=1", "x=%PP&y=0&r=1", "x=1&y=0&r=1&r=6"}) status(service, bad, 400);
        var history = service.handle(Map.of("REQUEST_METHOD", "GET"), new byte[0]);
        int count = history.body().split("\"hit\":", -1).length - 1;
        if (count != 4) throw new AssertionError(history.body());
        if (!history.body().contains("\"serverTime\"") || !history.body().contains("\"executionMs\"")) throw new AssertionError("Missing timing");
        System.out.println("All PointService tests passed (geometry, validation, history, timing).");
    }
}
