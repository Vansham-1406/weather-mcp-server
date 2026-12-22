package dev.vansham.weather.domain;
import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;
@Entity
@Table(name = "weather_readings")
public class WeatherReading {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "city_id", nullable = false, unique = true)
    private City city;
    private double temperatureC;
    private int humidity;
    @Enumerated(EnumType.STRING)
    private Weather.Condition condition;
    private double windKph;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "forecast_days", joinColumns = @JoinColumn(name = "reading_id"))
    private List<ForecastDay> forecast = new ArrayList<>();
    @Embeddable
    public static class ForecastDay {
        @Column(name = "forecast_day") private String day; // 'day' is reserved in H2
        private double highC; private double lowC;
        @Enumerated(EnumType.STRING) private Weather.Condition condition;
        protected ForecastDay() {}
        public ForecastDay(String day, double highC, double lowC, Weather.Condition condition) {
            this.day = day; this.highC = highC; this.lowC = lowC; this.condition = condition;
        }
        public String getDay() { return day; }
        public double getHighC() { return highC; }
        public double getLowC() { return lowC; }
        public Weather.Condition getCondition() { return condition; }
    }
    protected WeatherReading() {}
    public WeatherReading(double temperatureC, int humidity, Weather.Condition condition, double windKph,
                          List<ForecastDay> forecast) {
        this.temperatureC = temperatureC; this.humidity = humidity; this.condition = condition;
        this.windKph = windKph; this.forecast = forecast;
    }
    public void update(double temperatureC, int humidity, Weather.Condition condition, double windKph) {
        this.temperatureC = temperatureC; this.humidity = humidity;
        this.condition = condition; this.windKph = windKph;
    }
    public City getCity() { return city; }
    void setCity(City city) { this.city = city; }
    public double getTemperatureC() { return temperatureC; }
    public int getHumidity() { return humidity; }
    public Weather.Condition getCondition() { return condition; }
    public double getWindKph() { return windKph; }
    public List<ForecastDay> getForecast() { return forecast; }
}
