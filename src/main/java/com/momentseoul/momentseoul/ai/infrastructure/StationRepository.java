package com.momentseoul.momentseoul.ai.infrastructure;

import com.momentseoul.momentseoul.ai.domain.Coordinate;
import com.momentseoul.momentseoul.ai.domain.Station;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * 역 좌표 파일(data/subway-station.csv)을 애플리케이션 시작 시 한 번 읽어 메모리에 보관한다.
 */
@Component
public class StationRepository {

    private final Map<String, Station> stationsByName;

    public StationRepository() {
        this.stationsByName = load(new ClassPathResource("data/subway-station.csv"));
    }

    public Set<String> findAllNames() {
        return stationsByName.keySet();
    }

    public Optional<Station> findByName(String name) {
        return Optional.ofNullable(stationsByName.get(name));
    }

    private Map<String, Station> load(ClassPathResource resource) {
        // 같은 이름의 역은 노선별 좌표를 하나로 모은다
        Map<String, List<Coordinate>> coordinatesByName = new LinkedHashMap<>();
        readLines(resource).stream()
                .skip(1)
                .filter(line -> !line.isBlank())
                .map(line -> line.split(","))
                .forEach(columns -> coordinatesByName
                        .computeIfAbsent(columns[0], name -> new ArrayList<>())
                        .add(new Coordinate(Double.parseDouble(columns[2]), Double.parseDouble(columns[3]))));

        Map<String, Station> stations = new LinkedHashMap<>();
        coordinatesByName.forEach((name, coordinates) -> stations.put(name, new Station(name, coordinates)));
        return Map.copyOf(stations);
    }

    private List<String> readLines(ClassPathResource resource) {
        try {
            return resource.getContentAsString(StandardCharsets.UTF_8).lines().toList();
        } catch (IOException e) {
            throw new UncheckedIOException("역 좌표 파일을 읽을 수 없습니다.", e);
        }
    }
}