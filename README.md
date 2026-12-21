# Weather MCP — Java / Spring Boot + Hibernate

A weather API service with a **controller-level MCP server** on top: an AI
assistant (Claude or any MCP client) can read weather *and* safely write it —
add a city, update a city's weather — without ever getting blanket access to
the system.

This is the pattern I use in production enterprise work: the product is
multiple services behind controllers, and the MCP layer calls **only the
controllers**. Each tool's description and schema define exactly what that
tool may do, so the AI gets scoped, least-privilege access instead of access
to everything, with agent orchestration on top.

## Architecture

```
                 ┌────────────────────────────────────────────┐
  REST client ──▶│  WeatherController  (/api/**)              │
                 │        ▲                                   │
  AI assistant ──┼─▶ McpController (/mcp, JSON-RPC)           │
     (MCP)       │        │                                   │
                 │   WeatherTools ──calls──▶ WeatherController│
                 │        (never service/repository)          │
                 │                    │                       │
                 │             WeatherService                 │
                 │        (validation, business rules)        │
                 │                    │                       │
                 │          CityRepository (Spring Data JPA)  │
                 │                    │                       │
                 │          Hibernate ──▶ H2 / PostgreSQL     │
                 └────────────────────────────────────────────┘
  TokenAuthFilter: READ token vs WRITE token · AuditLogger: every tool call
```

**Why controller-level MCP?** If MCP tools talked to the database or services
directly, the AI would inherit every capability underneath. By forcing tools
through the same controllers REST clients use, the AI's maximum access is the
public API surface — then tool descriptions, schemas, roles and confirm-flow
scope it down further.

## Stack

Java 17 · Spring Boot 3 · Spring Data JPA + **Hibernate** (`City`,
`WeatherReading` entities) · H2 in-memory by default · PostgreSQL profile ·
hand-rolled MCP JSON-RPC 2.0 over HTTP (no magic — the interesting part is
the trust boundary).

## Run it

```bash
mvn spring-boot:run
# or: docker build -t weather-mcp . && docker run -p 8080:8080 weather-mcp
```

Default profile uses H2 in-memory and seeds 12 cities (Bengaluru, Chandigarh,
Delhi, Mumbai, Chennai, Kolkata, Hyderabad, Pune, Jaipur, Kochi, Dubai,
Singapore) on every boot.

PostgreSQL instead:

```bash
DB_URL=jdbc:postgresql://localhost:5432/weather DB_USER=weather DB_PASSWORD=weather \
  mvn spring-boot:run -Dspring-boot.run.profiles=postgres
```

Tokens (override via `WEATHER_READ_TOKEN` / `WEATHER_WRITE_TOKEN`):
read = `read-demo-token`, write = `write-demo-token`.

## REST API (controllers)

```bash
curl -H "Authorization: Bearer read-demo-token" localhost:8080/api/cities
curl -H "Authorization: Bearer read-demo-token" localhost:8080/api/weather/Bengaluru
curl -H "Authorization: Bearer read-demo-token" localhost:8080/api/forecast/Bengaluru
curl -H "Authorization: Bearer read-demo-token" localhost:8080/api/alerts
curl -H "Authorization: Bearer read-demo-token" "localhost:8080/api/compare?cities=Bengaluru,Chandigarh"

# Writes need the write token (read token gets 403)
curl -X POST -H "Authorization: Bearer write-demo-token" -H "Content-Type: application/json" \
  -d '{"city":"Mysuru","country":"India","temperatureC":26,"humidity":58,"condition":"SUNNY","windKph":10}' \
  localhost:8080/api/cities
curl -X PUT -H "Authorization: Bearer write-demo-token" -H "Content-Type: application/json" \
  -d '{"temperatureC":23,"condition":"RAIN"}' localhost:8080/api/weather/Bengaluru
```

## MCP tools

| Tool | Type | Scope |
|---|---|---|
| `list_cities` | read | All cities + current weather |
| `get_weather` | read | One known city |
| `get_forecast` | read | 3-day forecast, one city |
| `compare_cities` | read | 2–5 cities |
| `get_alerts` | read | Fog / thunderstorm / heatwave / heavy-rain alerts |
| `add_city` | **write** | New city only; write role; confirm required |
| `update_weather` | **write** | Existing city only; write role; confirm required |

```bash
# tools/list
curl -X POST -H "Authorization: Bearer read-demo-token" -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}' localhost:8080/mcp

# read tool call
curl -X POST -H "Authorization: Bearer read-demo-token" -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"get_weather","arguments":{"city":"Bengaluru"}}}' \
  localhost:8080/mcp

# write tool WITHOUT confirm -> preview only, nothing changes
curl -X POST -H "Authorization: Bearer write-demo-token" -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"update_weather","arguments":{"city":"Bengaluru","temperatureC":23,"condition":"RAIN"}}}' \
  localhost:8080/mcp

# same call WITH confirm:true -> applied
curl -X POST -H "Authorization: Bearer write-demo-token" -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"update_weather","arguments":{"city":"Bengaluru","temperatureC":23,"condition":"RAIN","confirm":true}}}' \
  localhost:8080/mcp
```

MCP client config (remote HTTP server):

```json
{
  "mcpServers": {
    "weather": {
      "url": "http://localhost:8080/mcp",
      "headers": { "Authorization": "Bearer read-demo-token" }
    }
  }
}
```

## Write-tool safety design

Giving an AI write access is where MCP gets dangerous. Four layers here:

1. **Separate roles** — read token physically cannot write (403 / tool error),
   even if the model tries. Write token is a deliberate, separate grant.
2. **Confirm-before-write** — `add_city` / `update_weather` without
   `confirm:true` return a preview (before → after) and change nothing. The
   human/agent reviews, then re-calls to apply.
3. **Strict validation** — temperature −60..60 °C, humidity 0..100, wind
   0..300 km/h, condition enum, `additionalProperties:false` schemas. Bad
   input is rejected before it reaches the database.
4. **Audit trail** — every tool call logged with tool, role, SHA-256 hash of
   arguments (never raw args), outcome and duration.

Production version adds: OAuth2 resource-server JWTs instead of static
tokens, per-tool RBAC scopes, rate limiting, idempotency keys on writes,
and approval workflow for high-impact tools.

## Agent orchestration example

*"I'm flying Bengaluru → Chandigarh on Sunday, what should I pack?"*
The agent orchestrates multiple scoped tools in sequence:

1. `get_forecast(Bengaluru)` + `get_forecast(Chandigarh)` — departure/arrival
2. `get_alerts()` — fog in Chandigarh = possible delay warning
3. `compare_cities([Bengaluru, Chandigarh])` — 24 °C cloudy vs 11 °C foggy
4. Synthesises: "Pack a jacket — 13 °C colder on arrival, fog may delay
   landing."

Each step is a least-privilege tool call through the controller layer,
audited end to end. The agent never touches the database.

## Tests

```bash
mvn test
```

Covers seeded data, read-role write rejection, preview-without-confirm,
confirm-applies, and validation errors.

## Author

**Vansham Aggarwal** — Java full-stack + MCP server developer (Spring Boot,
React, Hibernate/JPA, AI tool integration). Portfolio:
https://vanshamaggarwal.vercel.app/

**Hire me:** I build MCP servers that connect Claude/AI assistants to your
existing controllers/APIs — scoped tools, auth, write-safety, audit logging,
agent orchestration. $18/hr, ~7 hrs/week, remote (IST, EU/US overlap).
