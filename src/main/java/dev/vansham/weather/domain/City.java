package dev.vansham.weather.domain;
import jakarta.persistence.*;
@Entity
@Table(name = "cities", uniqueConstraints = @UniqueConstraint(columnNames = "name"))
public class City {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 60)
    private String name;
    @Column(length = 60)
    private String country;
    @OneToOne(mappedBy = "city", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private WeatherReading reading;
    protected City() {}
    public City(String name, String country) { this.name = name; this.country = country; }
    public Long getId() { return id; }
    public String getName() { return name; }
    public String getCountry() { return country; }
    public WeatherReading getReading() { return reading; }
    public void setReading(WeatherReading reading) { this.reading = reading; reading.setCity(this); }
}
