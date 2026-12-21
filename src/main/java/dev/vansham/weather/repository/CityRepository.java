package dev.vansham.weather.repository;
import dev.vansham.weather.domain.City;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
// Spring Data JPA (Hibernate). Only the service layer uses this — never controllers, never MCP tools.
public interface CityRepository extends JpaRepository<City, Long> {
    Optional<City> findByNameIgnoreCase(String name);
    boolean existsByNameIgnoreCase(String name);
    List<City> findAllByOrderByNameAsc();
}
