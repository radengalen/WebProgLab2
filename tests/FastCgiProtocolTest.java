import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

/** Tests real FastCGI framing without needing a network socket. */
public class FastCgiProtocolTest {
    private static void record(DataOutputStream out, int type, int id, byte[] data) throws IOException {
        out.writeByte(1); out.writeByte(type); out.writeShort(id); out.writeShort(data.length);
        out.writeByte(0); out.writeByte(0); out.write(data);
    }
    private static void param(ByteArrayOutputStream out, String name, String value) {
        var n = name.getBytes(StandardCharsets.UTF_8); var v = value.getBytes(StandardCharsets.UTF_8);
        out.write(n.length); out.write(v.length); out.writeBytes(n); out.writeBytes(v);
    }
    private static void request(DataOutputStream out, int id, String method, String body) throws IOException {
        record(out, 1, id, new byte[]{0, 1, 0, 0, 0, 0, 0, 0});
        ByteArrayOutputStream params = new ByteArrayOutputStream();
        param(params, "REQUEST_METHOD", method);
        param(params, "CONTENT_TYPE", "application/x-www-form-urlencoded");
        byte[] all = params.toByteArray();
        record(out, 4, id, java.util.Arrays.copyOfRange(all, 0, 9));
        record(out, 4, id, java.util.Arrays.copyOfRange(all, 9, all.length));
        record(out, 4, id, new byte[0]);
        if (!body.isEmpty()) {
            byte[] data = body.getBytes(StandardCharsets.UTF_8);
            record(out, 5, id, java.util.Arrays.copyOfRange(data, 0, 2));
            record(out, 5, id, java.util.Arrays.copyOfRange(data, 2, data.length));
        }
        record(out, 5, id, new byte[0]);
    }
    public static void main(String[] args) throws IOException {
        ByteArrayOutputStream input = new ByteArrayOutputStream();
        var out = new DataOutputStream(input);
        request(out, 1, "POST", "x=1.5&y=1&r=1&r=4");
        request(out, 2, "GET", "");
        request(out, 3, "POST", "x=9&y=0&r=2");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        var oldIn = System.in;
        var oldOut = System.out;
        var oldErr = System.err;
        var oldProps = System.getProperties();
        var wire = new DataInputStream(new ByteArrayInputStream(input.toByteArray()));
        try (var listener = new ServerSocket() {
            public Socket accept() throws IOException {
                if (wire.available() == 0) throw new EOFException();
                var packet = new ByteArrayOutputStream();
                while (true) {
                    byte[] header = wire.readNBytes(8);
                    int length = (header[4] & 255) * 256 + (header[5] & 255);
                    packet.write(header);
                    packet.write(wire.readNBytes(length));
                    if (header[1] == 5 && length == 0) break;
                }
                return new Socket() {
                    final InputStream stream = new ByteArrayInputStream(packet.toByteArray());
                    public InputStream getInputStream() { return stream; }
                    public OutputStream getOutputStream() { return output; }
                };
            }
        }) {
            new FastCgiServer().serve(listener);
        } finally {
            System.setIn(oldIn); System.setOut(oldOut); System.setErr(oldErr); System.setProperties(oldProps);
        }
        var in = new DataInputStream(new ByteArrayInputStream(output.toByteArray()));
        var data = new StringBuilder[]{null, new StringBuilder(), new StringBuilder(), new StringBuilder()};
        int ends = 0, terminators = 0;
        while (in.available() > 0) {
            if (in.readUnsignedByte() != 1) throw new AssertionError("Version");
            int type = in.readUnsignedByte(), id = in.readUnsignedShort(), length = in.readUnsignedShort(), padding = in.readUnsignedByte();
            in.readUnsignedByte();
            byte[] content = in.readNBytes(length); in.skipNBytes(padding);
            if (type == 6) { data[id].append(new String(content, StandardCharsets.UTF_8)); if (length == 0) terminators++; }
            if (type == 3) { if (content.length != 8 || content[4] != 0) throw new AssertionError("End status"); ends++; }
        }
        for (int id = 1; id <= 2; id++) {
            String result = data[id].toString();
            if (!result.startsWith("Status: 200 OK\r\n") || !result.contains("\"hit\":false") || !result.contains("\"hit\":true")) throw new AssertionError(result);
        }
        if (!data[3].toString().startsWith("Status: 400 Bad Request\r\n") || ends != 3 || terminators != 3) throw new AssertionError("Invalid FastCGI response");
        System.out.println("FastCGI protocol tests passed: split records, POST, GET history, invalid input, response framing, separate connections.");
    }
}
