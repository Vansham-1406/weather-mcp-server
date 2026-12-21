package dev.vansham.weather.api;
import dev.vansham.weather.domain.Weather;
import dev.vansham.weather.security.TokenAuthFilter;
import dev.vansham.weather.service.WeatherService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;
// THE controller layer. REST clients and MCP tools both go through here —
// nothing outside this class talks to the service or JPA repository directly.
@RestController
@RequestMapping("/api")
public class WeatherController {
    private final WeatherService service;
    public WeatherController(WeatherService service) { this.service = service; }

    @GetMapping("/cities") public List<Weather> cities() { return service.cities(); }
    @GetMapping("/weather/{city}") public Weather weather(@PathVariable String city) { return service.weather(city); }
    @GetMapping("/forecast/{city}") public List<Weather.DayForecast> forecast(@PathVariable String city) { return service.forecast(city); }
    @GetMapping("/alerts") public List<Weather.Alert> alerts() { return service.alerts(); }
    @GetMapping("/compare") public List<Weather> compare(@RequestParam List<String> cities) { return service.compare(cities); }

    @PostMapping("/cities")
    public ResponseEntity<Weather> addCity(@RequestBody Weather.CityInput in, HttpServletRequest req) {
        requireWrite(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addCity(in));
    }
    @PutMapping("/weather/{city}")
    public Weather updateWeather(@PathVariable String city, @RequestBody Weather.CityInput in, HttpServletRequest req) {
        requireWrite(req);
        return service.updateWeather(city, in);
    }
    // Role-checked entry points used by MCP write tools (same rules as REST writes).
    public Weather addCityAs(Weather.CityInput in, TokenAuthFilter.Role role) {
        requireWrite(role); return service.addCity(in);
    }
    public Weather updateWeatherAs(String city, Weather.CityInput in, TokenAuthFilter.Role role) {
        requireWrite(role); return service.updateWeather(city, in);
    }
    public void validateInput(Weather.CityInput in) { service.validate(in, true); }
    private void requireWrite(HttpServletRequest req) {
        requireWrite((TokenAuthFilter.Role) req.getAttribute(TokenAuthFilter.ROLE_ATTR));
    }
    private void requireWrite(TokenAuthFilter.Role role) {
        if (role != TokenAuthFilter.Role.WRITE)
            throw new SecurityException("Write access required: read token cannot modify weather data");
    }
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<String> badRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
            .body("{\"error\":\"" + e.getMessage().replace("\"", "'") + "\"}");
    }
    @ExceptionHandler(SecurityException.class)
    ResponseEntity<String> forbidden(SecurityException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
            .body("{\"error\":\"" + e.getMessage() + "\"}");
    }
}
