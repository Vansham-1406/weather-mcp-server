package dev.vansham.weather.security;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
// Two roles: READ token can only read; WRITE token can also use write tools / POST / PUT.
@Component
public class TokenAuthFilter extends OncePerRequestFilter {
    public enum Role { READ, WRITE }
    public static final String ROLE_ATTR = "authRole";
    private final String readToken, writeToken;
    public TokenAuthFilter(@Value("${weather.read-token:read-demo-token}") String readToken,
                           @Value("${weather.write-token:write-demo-token}") String writeToken){
        this.readToken = readToken; this.writeToken = writeToken;
    }
    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String header = req.getHeader("Authorization");
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7) : "";
        Role role = constantTimeEquals(token, writeToken) ? Role.WRITE
                  : constantTimeEquals(token, readToken) ? Role.READ : null;
        if (role == null) { res.setStatus(401); res.setContentType("application/json");
            res.getWriter().write("{\"error\":\"missing or invalid bearer token\"}"); return; }
        req.setAttribute(ROLE_ATTR, role);
        chain.doFilter(req, res);
    }
    private boolean constantTimeEquals(String a, String b){
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
