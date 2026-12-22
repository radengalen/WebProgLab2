import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Locale;
import java.util.regex.Pattern;

/** Validates the HTTP form, computes hits, and maintains server-side history. */
public final class PointService {
    private static final Pattern DECIMAL = Pattern.compile("[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)");
    private static final BigDecimal FIVE = BigDecimal.valueOf(5);
    private final List<Result> history = new ArrayList<>();

    public record Response(int status, String reason, String body) { }
    private record Result(BigDecimal x, int y, int r, boolean hit, Instant time, double executionMs) {
        String toJson() {
            return "{\"x\":" + x.stripTrailingZeros().toPlainString() + ",\"y\":" + y + ",\"r\":" + r
                + ",\"hit\":" + hit + ",\"time\":\"" + time + "\",\"executionMs\":" + ms(executionMs) + "}";
        }
    }

    /** Exact geometry, including all edges. */
    public static boolean hit(BigDecimal x, int yValue, int rValue) {
        BigDecimal y = BigDecimal.valueOf(yValue);
        BigDecimal r = BigDecimal.valueOf(rValue);
        BigDecimal half = r.divide(BigDecimal.valueOf(2));
        boolean rectangle = x.signum() >= 0 && x.compareTo(r) <= 0
            && y.signum() >= 0 && y.compareTo(half) <= 0;
        boolean circle = x.signum() <= 0 && y.signum() >= 0
            && x.multiply(x).add(y.multiply(y)).compareTo(half.multiply(half)) <= 0;
        boolean triangle = x.signum() <= 0 && y.signum() <= 0
            && x.add(y).compareTo(r.negate()) >= 0;
        return rectangle || circle || triangle;
    }

    public synchronized Response handle(Map<String, String> params, byte[] body) {
        long start = System.nanoTime();
        String method = params.getOrDefault("REQUEST_METHOD", "");
        try {
            if (method.equals("POST")) {
                String contentType = params.getOrDefault("CONTENT_TYPE", "");
                if (!contentType.split(";", 2)[0].trim().equalsIgnoreCase("application/x-www-form-urlencoded")) {
                    return error(415, "Unsupported Media Type", "Expected application/x-www-form-urlencoded.", start);
                }
                Map<String, List<String>> values = parseForm(new String(body, StandardCharsets.UTF_8));
                String inputX = one(values, "x").trim().replace(',', '.');
                if (inputX.length() > 120 || !DECIMAL.matcher(inputX).matches()) {
                    throw new IllegalArgumentException("X must be a decimal number.");
                }
                BigDecimal x = new BigDecimal(inputX);
                if (x.compareTo(FIVE.negate()) <= 0 || x.compareTo(FIVE) >= 0) {
                    throw new IllegalArgumentException("X must be strictly between -5 and 5.");
                }
                String inputY = one(values, "y");
                if (!inputY.matches("(?:-[1-4]|[0-4])")) {
                    throw new IllegalArgumentException("Y must be an integer from -4 to 4.");
                }
                int y = Integer.parseInt(inputY);
                List<String> rawR = values.getOrDefault("r", List.of());
                if (rawR.isEmpty() || rawR.size() > 5) {
                    throw new IllegalArgumentException("Select between one and five R values.");
                }
                Set<Integer> radii = new LinkedHashSet<>();
                for (String value : rawR) {
                    if (!value.matches("[1-5]")) throw new IllegalArgumentException("R must be one of 1, 2, 3, 4, 5.");
                    if (!radii.add(Integer.parseInt(value))) throw new IllegalArgumentException("Duplicate R values are not allowed.");
                }
                // Validate all input before updating any history.
                List<Boolean> hits = new ArrayList<>();
                for (int r : radii) hits.add(hit(x, y, r));
                Instant time = Instant.now();
                double processingMs = elapsed(start);
                int i = 0;
                for (int r : radii) history.add(new Result(x, y, r, hits.get(i++), time, processingMs));
            } else if (!method.equals("GET")) {
                return error(405, "Method Not Allowed", "Only GET (history) and POST (point check) are supported.", start);
            }
            StringBuilder rows = new StringBuilder("[");
            for (Result result : history) {
                if (rows.length() > 1) rows.append(',');
                rows.append(result.toJson());
            }
            rows.append(']');
            String json = "{\"results\":" + rows + ",\"serverTime\":\"" + Instant.now()
                + "\",\"executionMs\":" + ms(elapsed(start)) + "}";
            return new Response(200, "OK", json);
        } catch (IllegalArgumentException ex) {
            return error(400, "Bad Request", ex.getMessage(), start);
        }
    }

    private static Map<String, List<String>> parseForm(String body) {
        Map<String, List<String>> values = new LinkedHashMap<>();
        if (body.isEmpty()) throw new IllegalArgumentException("Missing form data.");
        for (String field : body.split("&", -1)) {
            String[] pair = field.split("=", 2);
            if (pair.length != 2) throw new IllegalArgumentException("Invalid form data.");
            final String key, value;
            try {
                key = URLDecoder.decode(pair[0], StandardCharsets.UTF_8);
                value = URLDecoder.decode(pair[1], StandardCharsets.UTF_8);
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Invalid URL encoding.");
            }
            if (!Set.of("x", "y", "r").contains(key)) throw new IllegalArgumentException("Unexpected form field.");
            values.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
        }
        return values;
    }

    private static String one(Map<String, List<String>> values, String name) {
        List<String> list = values.get(name);
        if (list == null || list.size() != 1) throw new IllegalArgumentException("Exactly one " + name.toUpperCase(Locale.ROOT) + " is required.");
        return list.get(0);
    }

    static Response error(int status, String reason, String message, long start) {
        String safe = message.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
        return new Response(status, reason, "{\"error\":\"" + safe + "\",\"serverTime\":\"" + Instant.now()
            + "\",\"executionMs\":" + ms(elapsed(start)) + "}");
    }

    private static double elapsed(long start) { return (System.nanoTime() - start) / 1_000_000.0; }
    private static String ms(double value) { return String.format(Locale.ROOT, "%.6f", value); }
}
