package dev.vansham.weather.service;
import dev.vansham.weather.domain.*;
import dev.vansham.weather.repository.CityRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
// Business rules + validation + entity<->DTO mapping. Controllers call this; MCP tools call controllers.
@Service
@Transactional
public class WeatherService {
    private final CityRepository repo;
    public WeatherService(CityRepository repo) { this.repo = repo; }
    @Transactional(readOnly = true)
    public List<Weather> cities() { return repo.findAllByOrderByNameAsc().stream().map(this::toDto).toList(); }
    @Transactional(readOnly = true)
    public Weather weather(String city) { return toDto(cityEntity(city)); }
    @Transactional(readOnly = true)
    public List<Weather.DayForecast> forecast(String city) { return weather(city).forecast(); }
    @Transactional(readOnly = true)
    public List<Weather> compare(List<String> cities) { return cities.stream().map(this::weather).toList(); }
    @Transactional(readOnly = true)
    public List<Weather.Alert> alerts() {
        return cities().stream().flatMap(w -> switch (w.condition()) {
            case THUNDERSTORM -> java.util.stream.Stream.of(new Weather.Alert(w.city(), "HIGH", "Thunderstorms expected, avoid outdoor plans"));
            case FOG -> java.util.stream.Stream.of(new Weather.Alert(w.city(), "MEDIUM", "Dense fog, low visibility for travel"));
            case HEATWAVE -> java.util.stream.Stream.of(new Weather.Alert(w.city(), "HIGH", "Heatwave, stay hydrated"));
            case RAIN -> w.windKph() > 18
                ? java.util.stream.Stream.of(new Weather.Alert(w.city(), "MEDIUM", "Heavy rain with strong winds"))
                : java.util.stream.Stream.empty();
            default -> java.util.stream.Stream.empty();
        }).toList();
    }
    public Weather addCity(Weather.CityInput in) {
        validate(in, true);
        if (repo.existsByNameIgnoreCase(in.city().trim()))
            throw new IllegalArgumentException("City already exists: " + in.city() + " (use update_weather)");
        City city = new City(in.city().trim(), in.country() == null ? "" : in.country());
        city.setReading(new WeatherReading(in.temperatureC(),
            in.humidity() == null ? 50 : in.humidity(), parseCondition(in.condition()),
            in.windKph() == null ? 0 : in.windKph(), defaultForecast(in)));
        return toDto(repo.save(city));
    }
    public Weather updateWeather(String cityName, Weather.CityInput in) {
        City city = cityEntity(cityName);
        WeatherReading r = city.getReading();
        var merged = new Weather.CityInput(city.getName(), city.getCountry(),
            in.temperatureC() != null ? in.temperatureC() : r.getTemperatureC(),
            in.humidity() != null ? in.humidity() : r.getHumidity(),
            in.condition() != null ? in.condition() : r.getCondition().name(),
            in.windKph() != null ? in.windKph() : r.getWindKph());
        validate(merged, true);
        r.update(merged.temperatureC(), merged.humidity(), parseCondition(merged.condition()), merged.windKph());
        return toDto(repo.save(city));
    }
    public void validate(Weather.CityInput in, boolean requireAll) {
        if (in.city() == null || in.city().isBlank() || in.city().length() > 60)
            throw new IllegalArgumentException("city is required (max 60 chars)");
        if (in.temperatureC() != null && (in.temperatureC() < -60 || in.temperatureC() > 60))
            throw new IllegalArgumentException("temperatureC must be between -60 and 60");
        if (requireAll && in.temperatureC() == null) throw new IllegalArgumentException("temperatureC is required");
        if (in.humidity() != null && (in.humidity() < 0 || in.humidity() > 100))
            throw new IllegalArgumentException("humidity must be between 0 and 100");
        if (in.windKph() != null && (in.windKph() < 0 || in.windKph() > 300))
            throw new IllegalArgumentException("windKph must be between 0 and 300");
        if (in.condition() != null) parseCondition(in.condition());
    }
    private City cityEntity(String name) {
        return repo.findByNameIgnoreCase(name.trim())
            .orElseThrow(() -> new IllegalArgumentException("Unknown city: " + name));
    }
    private Weather.Condition parseCondition(String s) {
        if (s == null) return Weather.Condition.SUNNY;
        try { return Weather.Condition.valueOf(s.trim().toUpperCase()); }
        catch (Exception e) { throw new IllegalArgumentException(
            "condition must be one of SUNNY, CLOUDY, RAIN, THUNDERSTORM, SNOW, FOG, HEATWAVE"); }
    }
    private List<WeatherReading.ForecastDay> defaultForecast(Weather.CityInput in) {
        double t = in.temperatureC(); var c = parseCondition(in.condition());
        return List.of(new WeatherReading.ForecastDay("Tue", t + 2, t - 5, c),
                       new WeatherReading.ForecastDay("Wed", t + 3, t - 4, c),
                       new WeatherReading.ForecastDay("Thu", t + 1, t - 6, Weather.Condition.SUNNY));
    }
    private Weather toDto(City city) {
        WeatherReading r = city.getReading();
        return new Weather(city.getName(), city.getCountry(), r.getTemperatureC(), r.getHumidity(),
            r.getCondition(), r.getWindKph(),
            r.getForecast().stream().map(f -> new Weather.DayForecast(
                f.getDay(), f.getHighC(), f.getLowC(), f.getCondition())).toList());
    }
}
