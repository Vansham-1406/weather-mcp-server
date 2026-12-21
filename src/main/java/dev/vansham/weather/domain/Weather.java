package dev.vansham.weather.domain;
import java.util.List;
// API/MCP view object. JPA entities (City, WeatherReading) never leak past the service layer.
public record Weather(String city, String country, double temperatureC, int humidity,
                      Condition condition, double windKph, List<DayForecast> forecast) {
    public enum Condition { SUNNY, CLOUDY, RAIN, THUNDERSTORM, SNOW, FOG, HEATWAVE }
    public record DayForecast(String day, double highC, double lowC, Condition condition) {}
    public record Alert(String city, String level, String message) {}
    public record CityInput(String city, String country, Double temperatureC, Integer humidity,
                            String condition, Double windKph) {}
}
