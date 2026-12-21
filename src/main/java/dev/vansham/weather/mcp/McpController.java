package dev.vansham.weather.mcp;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import dev.vansham.weather.audit.AuditLogger;
import dev.vansham.weather.security.TokenAuthFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
// MCP over HTTP: JSON-RPC 2.0 at POST /mcp (initialize, ping, tools/list, tools/call).
@RestController
public class McpController {
    private final WeatherTools tools;
    private final AuditLogger audit;
    private final ObjectMapper json = new ObjectMapper();
    public McpController(WeatherTools tools, AuditLogger audit) { this.tools = tools; this.audit = audit; }

    @PostMapping("/mcp")
    public ResponseEntity<JsonNode> handle(@RequestBody JsonNode req, HttpServletRequest http) {
        JsonNode id = req.path("id");
        String method = req.path("method").asText("");
        var role = (TokenAuthFilter.Role) http.getAttribute(TokenAuthFilter.ROLE_ATTR);
        try {
            JsonNode result = switch (method) {
                case "initialize" -> initializeResult();
                case "notifications/initialized" -> null;
                case "ping" -> json.createObjectNode();
                case "tools/list" -> toolsList();
                case "tools/call" -> toolsCall(req.path("params"), role);
                default -> throw new RpcError(-32601, "Method not found: " + method);
            };
            if (result == null) return ResponseEntity.status(HttpStatus.ACCEPTED).build();
            ObjectNode out = json.createObjectNode();
            out.put("jsonrpc", "2.0"); out.set("id", id); out.set("result", result);
            return ResponseEntity.ok(out);
        } catch (RpcError e) {
            return ResponseEntity.ok(error(id, e.code, e.getMessage()));
        }
    }
    private JsonNode initializeResult() {
        ObjectNode r = json.createObjectNode();
        r.put("protocolVersion", "2024-11-05");
        r.putObject("capabilities").putObject("tools");
        ObjectNode info = r.putObject("serverInfo");
        info.put("name", "weather-mcp"); info.put("version", "1.0.0");
        return r;
    }
    private JsonNode toolsList() {
        ObjectNode r = json.createObjectNode();
        ArrayNode arr = r.putArray("tools");
        for (var def : tools.definitions()) {
            ObjectNode t = arr.addObject();
            t.put("name", def.name()); t.put("description", def.description());
            t.set("inputSchema", def.inputSchema());
        }
        return r;
    }
    private JsonNode toolsCall(JsonNode params, TokenAuthFilter.Role role) {
        String name = params.path("name").asText("");
        JsonNode args = params.path("arguments");
        if (args.isMissingNode() || args.isNull()) args = json.createObjectNode();
        long start = System.currentTimeMillis();
        ObjectNode r = json.createObjectNode();
        try {
            JsonNode value = tools.call(name, args, role);
            r.putArray("content").addObject().put("type", "text").put("text", value.toString());
            r.put("isError", false);
            audit.record(name, role.name(), args.toString(), "ok", System.currentTimeMillis() - start);
        } catch (SecurityException | IllegalArgumentException e) {
            r.putArray("content").addObject().put("type", "text").put("text", e.getMessage());
            r.put("isError", true);
            audit.record(name, role.name(), args.toString(), "rejected: " + e.getMessage(),
                System.currentTimeMillis() - start);
        }
        return r;
    }
    private JsonNode error(JsonNode id, int code, String message) {
        ObjectNode out = json.createObjectNode();
        out.put("jsonrpc", "2.0"); out.set("id", id);
        ObjectNode err = out.putObject("error");
        err.put("code", code); err.put("message", message);
        return out;
    }
    static class RpcError extends RuntimeException {
        final int code;
        RpcError(int code, String message) { super(message); this.code = code; }
    }
}
