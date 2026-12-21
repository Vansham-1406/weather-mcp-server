package dev.vansham.weather.mcp;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import dev.vansham.weather.api.WeatherController;
import dev.vansham.weather.domain.Weather;
import dev.vansham.weather.security.TokenAuthFilter;
import org.springframework.stereotype.Component;
import java.util.*;
// MCP tools. CRITICAL DESIGN RULE: tools call WeatherController only.
// They never see WeatherService or CityRepository — the AI's access is exactly
// the controller surface, scoped further by each tool description below.
@Component
public class WeatherTools {
    private final WeatherController controller;
    private final ObjectMapper json = new ObjectMapper();
    public WeatherTools(WeatherController controller) { this.controller = controller; }

    public record ToolDef(String name, String description, ObjectNode inputSchema, boolean write) {}
    public List<ToolDef> definitions() {
        return List.of(
          new ToolDef("list_cities", "List all cities with current weather. Read-only.", schema(Map.of(), List.of()), false),
          new ToolDef("get_weather", "Get current weather for ONE known city by name. Read-only.", schema(Map.of("city", str("City name, e.g. Bengaluru")), List.of("city")), false),
          new ToolDef("get_forecast", "Get 3-day forecast for ONE known city. Read-only.", schema(Map.of("city", str("City name")), List.of("city")), false),
          new ToolDef("compare_cities", "Compare current weather across 2-5 known cities. Read-only.", schema(Map.of("cities", arr("City names")), List.of("cities")), false),
          new ToolDef("get_alerts", "List active weather alerts (fog, thunderstorm, heatwave, heavy rain). Read-only.", schema(Map.of(), List.of()), false),
          new ToolDef("add_city", "WRITE: add a NEW city with its weather. Requires write role. "
              + "Without confirm:true returns a preview only and changes nothing. "
              + "temperatureC -60..60, humidity 0..100, condition one of SUNNY/CLOUDY/RAIN/THUNDERSTORM/SNOW/FOG/HEATWAVE.",
              schema(writeProps(true), List.of("city", "temperatureC")), true),
          new ToolDef("update_weather", "WRITE: update weather fields of an EXISTING city. Requires write role. "
              + "Without confirm:true returns a preview (before -> after) and changes nothing. Same validation ranges as add_city.",
              schema(writeProps(false), List.of("city")), true)
        );
    }
    public JsonNode call(String name, JsonNode args, TokenAuthFilter.Role role) {
        return switch (name) {
            case "list_cities" -> json.valueToTree(controller.cities());
            case "get_weather" -> json.valueToTree(controller.weather(text(args, "city")));
            case "get_forecast" -> json.valueToTree(controller.forecast(text(args, "city")));
            case "compare_cities" -> json.valueToTree(controller.compare(stringList(args, "cities")));
            case "get_alerts" -> json.valueToTree(controller.alerts());
            case "add_city" -> addCity(args, role);
            case "update_weather" -> updateWeather(args, role);
            default -> throw new IllegalArgumentException("Unknown tool: " + name);
        };
    }
    private JsonNode addCity(JsonNode args, TokenAuthFilter.Role role) {
        requireWriteRole(role, "add_city");
        Weather.CityInput in = input(args);
        controller.validateInput(in);
        if (!confirmed(args)) return preview("add_city", null, in);
        return json.valueToTree(controller.addCityAs(in, role));
    }
    private JsonNode updateWeather(JsonNode args, TokenAuthFilter.Role role) {
        requireWriteRole(role, "update_weather");
        String city = text(args, "city");
        Weather before = controller.weather(city);
        Weather.CityInput in = input(args);
        if (!confirmed(args)) {
            var after = new Weather.CityInput(before.city(), before.country(),
                in.temperatureC() != null ? in.temperatureC() : before.temperatureC(),
                in.humidity() != null ? in.humidity() : before.humidity(),
                in.condition() != null ? in.condition() : before.condition().name(),
                in.windKph() != null ? in.windKph() : before.windKph());
            controller.validateInput(after);
            return preview("update_weather", before, after);
        }
        return json.valueToTree(controller.updateWeatherAs(city, in, role));
    }
    private void requireWriteRole(TokenAuthFilter.Role role, String tool) {
        if (role != TokenAuthFilter.Role.WRITE)
            throw new SecurityException("Tool '" + tool + "' requires the write role; read token cannot write");
    }
    private boolean confirmed(JsonNode args) { return args.path("confirm").asBoolean(false); }
    private JsonNode preview(String tool, Object before, Object after) {
        ObjectNode out = json.createObjectNode();
        out.put("preview", true); out.put("tool", tool);
        out.put("message", "No change made. Re-call with confirm:true to apply.");
        if (before != null) out.set("before", json.valueToTree(before));
        out.set("after", json.valueToTree(after));
        return out;
    }
    private Weather.CityInput input(JsonNode a) {
        return new Weather.CityInput(textOrNull(a, "city"), textOrNull(a, "country"),
            a.hasNonNull("temperatureC") ? a.get("temperatureC").asDouble() : null,
            a.hasNonNull("humidity") ? a.get("humidity").asInt() : null,
            textOrNull(a, "condition"),
            a.hasNonNull("windKph") ? a.get("windKph").asDouble() : null);
    }
    private String text(JsonNode a, String field) {
        String v = textOrNull(a, field);
        if (v == null || v.isBlank()) throw new IllegalArgumentException(field + " is required");
        return v;
    }
    private String textOrNull(JsonNode a, String field) {
        return a.hasNonNull(field) ? a.get(field).asText() : null;
    }
    private List<String> stringList(JsonNode a, String field) {
        List<String> out = new ArrayList<>();
        a.path(field).forEach(n -> out.add(n.asText()));
        if (out.size() < 2 || out.size() > 5)
            throw new IllegalArgumentException(field + " must contain 2-5 city names");
        return out;
    }
    private Map<String, ObjectNode> writeProps(boolean withCountry) {
        Map<String, ObjectNode> p = new LinkedHashMap<>();
        p.put("city", str("City name"));
        if (withCountry) p.put("country", str("Country"));
        p.put("temperatureC", num("Temperature in Celsius, -60..60"));
        p.put("humidity", num("Humidity percent, 0..100"));
        p.put("condition", str("SUNNY|CLOUDY|RAIN|THUNDERSTORM|SNOW|FOG|HEATWAVE"));
        p.put("windKph", num("Wind speed km/h, 0..300"));
        ObjectNode confirm = json.createObjectNode();
        confirm.put("type", "boolean");
        confirm.put("description", "Must be true to apply; omit/false returns preview only");
        p.put("confirm", confirm);
        return p;
    }
    private ObjectNode str(String d) { var n = json.createObjectNode(); n.put("type", "string"); n.put("description", d); return n; }
    private ObjectNode num(String d) { var n = json.createObjectNode(); n.put("type", "number"); n.put("description", d); return n; }
    private ObjectNode arr(String d) {
        var n = json.createObjectNode(); n.put("type", "array"); n.put("description", d);
        n.set("items", str("City name")); return n;
    }
    private ObjectNode schema(Map<String, ObjectNode> props, List<String> required) {
        ObjectNode s = json.createObjectNode();
        s.put("type", "object"); s.put("additionalProperties", false);
        ObjectNode p = s.putObject("properties");
        props.forEach(p::set);
        var req = s.putArray("required"); required.forEach(req::add);
        return s;
    }
}
