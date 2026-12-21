package dev.vansham.weather.audit;
import org.slf4j.*;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
// Every MCP tool call is audited: tool, role, hash of arguments (never raw args), outcome, duration.
@Component
public class AuditLogger {
    private static final Logger log = LoggerFactory.getLogger("AUDIT");
    public void record(String tool, String role, String argsJson, String outcome, long durationMs){
        log.info("tool={} role={} argsHash={} outcome={} durationMs={}", tool, role, hash(argsJson), outcome, durationMs);
    }
    static String hash(String s){
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
            .digest(s.getBytes(StandardCharsets.UTF_8))).substring(0,16); }
        catch (Exception e){ return "unavailable"; }
    }
}
