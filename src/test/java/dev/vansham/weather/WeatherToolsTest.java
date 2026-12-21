package dev.vansham.weather;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.vansham.weather.api.WeatherController;
import dev.vansham.weather.mcp.WeatherTools;
import dev.vansham.weather.security.TokenAuthFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
class WeatherToolsTest {
    @Autowired WeatherController controller;
    @Autowired WeatherTools tools;
    private final ObjectMapper json = new ObjectMapper();

    @Test void seededCitiesListed() {
        assertTrue(controller.cities().size() >= 12);
        assertEquals("Bengaluru", controller.weather("bengaluru").city());
    }
    @Test void readRoleCannotWrite() throws Exception {
        var args = json.readTree("{\"city\":\"Testville\",\"temperatureC\":20,\"confirm\":true}");
        assertThrows(SecurityException.class,
            () -> tools.call("add_city", args, TokenAuthFilter.Role.READ));
    }
    @Test void writeWithoutConfirmIsPreviewOnly() throws Exception {
        var args = json.readTree("{\"city\":\"Previewtown\",\"country\":\"India\",\"temperatureC\":21}");
        var out = tools.call("add_city", args, TokenAuthFilter.Role.WRITE);
        assertTrue(out.path("preview").asBoolean());
        assertThrows(IllegalArgumentException.class, () -> controller.weather("Previewtown"));
    }
    @Test void writeWithConfirmAppliesAndValidates() throws Exception {
        var ok = json.readTree("{\"city\":\"Confirmtown\",\"country\":\"India\",\"temperatureC\":22,\"humidity\":55,\"condition\":\"SUNNY\",\"confirm\":true}");
        tools.call("add_city", ok, TokenAuthFilter.Role.WRITE);
        assertEquals(22, controller.weather("Confirmtown").temperatureC());
        var bad = json.readTree("{\"city\":\"Confirmtown\",\"humidity\":150,\"confirm\":true}");
        assertThrows(IllegalArgumentException.class,
            () -> tools.call("update_weather", bad, TokenAuthFilter.Role.WRITE));
    }
}
