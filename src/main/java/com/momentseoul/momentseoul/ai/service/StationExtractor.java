package com.momentseoul.momentseoul.ai.service;

import com.momentseoul.momentseoul.ai.domain.Station;
import com.momentseoul.momentseoul.ai.domain.StationMentions;
import com.momentseoul.momentseoul.ai.infrastructure.StationRepository;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 질문에서 'OO역'을 찾는다.
 */
@Component
public class StationExtractor {

    // 단어의 시작 ('수원시청역'에서 '시청역'을 찾지 않도록 한다)
    private static final String WORD_START = "(?<![가-힣A-Za-z0-9])";

    // '역' 뒤에 올 수 있는 말: 조사, 위치 표현, 단어의 끝 ('강남 역시', '강남 역대급'은 역이 아니다)
    private static final String AFTER_STATION = "(?=(?:에|에서|까지|부터|으로|로|하고|이랑)?(?:은|는|이|을|의|과|도|만)?(?![가-힣])"
            + "|쪽|앞|옆|뒤|안|근처|주변|인근|부근|출구|맛집|카페)";

    // 역 이름이 아니지만 '역'으로 끝나는 말 ('홍대입구역', '대구역', '대전역'은 역 이름이므로 제외하지 않는다)
    private static final String NOT_STATION = "(?:[가-힣A-Za-z0-9]*(?:지|권|영|번|통|무|지하철|전철|기차|환승|종착|(?<![입대])구|(?<!대)전)"
            + "|무슨|어느|어떤|근처|주변|인근|부근|가까운|다음|이번)";

    private final StationRepository stationRepository;
    private final Pattern knownStation;
    private final Pattern unknownStation;

    public StationExtractor(StationRepository stationRepository) {
        this.stationRepository = stationRepository;
        this.knownStation = createKnownStationPattern(stationRepository.findAllNames());
        this.unknownStation = Pattern.compile(
                WORD_START + "(?!" + NOT_STATION + "역" + AFTER_STATION + ")[가-힣A-Za-z0-9]{2,}역" + AFTER_STATION);
    }

    public StationMentions extract(String question) {
        // 1. 역 데이터에 있는 역을 찾는다
        Set<Station> stations = new LinkedHashSet<>();
        Matcher matcher = knownStation.matcher(question);
        while (matcher.find()) {
            stationRepository.findByName(removeSeparators(matcher.group("name"))).ifPresent(stations::add);
        }

        // 2. 찾은 역을 지운 나머지에서 역 데이터에 없는 역을 찾는다
        String remaining = matcher.reset().replaceAll(" ");
        return new StationMentions(List.copyOf(stations), unknownStation.matcher(remaining).find());
    }

    private Pattern createKnownStationPattern(Collection<String> names) {
        // '동대문역사문화공원'이 '동대문'보다 먼저 일치하도록 긴 이름부터 나열한다
        String nameAlternatives = names.stream()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .map(this::toNamePattern)
                .collect(Collectors.joining("|"));

        // 붙여 쓴 '강남역삼동', '동대문역사문화공원'의 '역'은 앞 단어의 역이 아니다
        return Pattern.compile(WORD_START + "(?<name>" + nameAlternatives + ")"
                + "(?:역(?!삼(?!겹)|촌|사문화)|\\s+역" + AFTER_STATION + ")");
    }

    /**
     * 세 글자 이상인 이름은 '서울 숲'처럼 이름 안에서 띄어 써도 찾는다.
     * 두 글자 이름까지 허용하면 '이 대역' 같은 일반 문장이 역으로 잘못 인식된다.
     */
    private String toNamePattern(String name) {
        String separator = name.length() >= 3 ? "[\\s.·]*" : "";
        return name.codePoints()
                .mapToObj(Character::toString)
                .map(Pattern::quote)
                .collect(Collectors.joining(separator));
    }

    private String removeSeparators(String name) {
        return name.replaceAll("[\\s.·]", "");
    }
}