package dev.vansham.weather.service;
import dev.vansham.weather.domain.*;
import dev.vansham.weather.repository.CityRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import java.util.List;
import static dev.vansham.weather.domain.Weather.Condition.*;
// Seeds ~12 cities on first boot (H2 in-memory by default, so every restart reseeds).
@Component
public class SeedData implements CommandLineRunner {
    private final CityRepository repo;
    public SeedData(CityRepository repo) { this.repo = repo; }
    @Override public void run(String... args) {
        if (repo.count() > 0) return;
        seed("Bengaluru","India",24,62,CLOUDY,14); seed("Chandigarh","India",11,71,FOG,8);
        seed("Delhi","India",14,58,FOG,10); seed("Mumbai","India",29,74,SUNNY,18);
        seed("Chennai","India",30,79,CLOUDY,16); seed("Kolkata","India",22,66,SUNNY,12);
        seed("Hyderabad","India",26,55,SUNNY,13); seed("Pune","India",25,48,SUNNY,11);
        seed("Jaipur","India",18,40,SUNNY,9); seed("Kochi","India",28,84,RAIN,20);
        seed("Dubai","UAE",27,45,SUNNY,15); seed("Singapore","Singapore",29,86,THUNDERSTORM,17);
    }
    private void seed(String name, String country, double t, int h, Weather.Condition c, double wind) {
        City city = new City(name, country);
        city.setReading(new WeatherReading(t, h, c, wind, List.of(
            new WeatherReading.ForecastDay("Tue", t + 2, t - 5, c),
            new WeatherReading.ForecastDay("Wed", t + 3, t - 4, c == RAIN ? CLOUDY : c),
            new WeatherReading.ForecastDay("Thu", t + 1, t - 6, SUNNY))));
        repo.save(city);
    }
}
