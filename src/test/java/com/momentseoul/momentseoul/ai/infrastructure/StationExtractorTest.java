package com.momentseoul.momentseoul.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.momentseoul.momentseoul.ai.domain.Station;
import com.momentseoul.momentseoul.ai.domain.StationMentions;
import com.momentseoul.momentseoul.ai.infrastructure.StationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class StationExtractorTest {

    private final StationExtractor stationExtractor = new StationExtractor(new StationRepository());

    @ParameterizedTest
    @CsvSource({
            "선릉역 근처 카페 추천해줘, 선릉",
            "선릉 역 근처 카페 추천해줘, 선릉",
            "선릉 역에서는 뭐 먹지?, 선릉",
            "선릉역맛집 알려줘, 선릉",
            "강남역삼겹살 맛집, 강남",
            "서울 숲역 산책 코스, 서울숲",
            "서울역 맛집, 서울",
            "홍대입구역 카페, 홍대입구",
            "신금호역 카페, 신금호",
            "4.19 민주묘지역 근처, 419민주묘지",
            "강남 역삼역 카페, 역삼",
            "동대문역사문화공원역 야경, 동대문역사문화공원"
    })
    @DisplayName("질문에 역 이름이 있으면 띄어쓰기가 달라도 해당 역을 찾는다.")
    void extract_knownStation_findsStation(String question, String expectedName) {
        // given & when
        StationMentions mentions = stationExtractor.extract(question);

        // then
        assertThat(mentions.stations()).extracting(Station::name).containsExactly(expectedName);
        assertThat(mentions.hasUnknown()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "이 지역 맛집 추천해줘",
            "강남지역에서 놀 만한 곳",
            "가까운 지하철역 어디야?",
            "근처 역 주변 카페",
            "금연구역이 어디야?",
            "성수동전역에서 유명한 빵집",
            "강남 역시 맛집이 많네",
            "성수 역대급 맛집",
            "강남 역삼동 카페",
            "강남역삼동 카페",
            "동대문역사문화공원 근처 산책",
            "조용한 카페 추천해줘"
    })
    @DisplayName("역 이름이 아닌 말만 있으면 역을 언급하지 않은 질문으로 본다.")
    void extract_noStation_returnsEmpty(String question) {
        // given & when
        StationMentions mentions = stationExtractor.extract(question);

        // then
        assertThat(mentions.isEmpty()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "호그와트역 근처 카페",
            "호그와트역 근처 이 지역 맛집",
            "대전역 빵집",
            "동대구역 맛집",
            "신강남역 카페"
    })
    @DisplayName("역 데이터에 없는 역을 언급하면 알 수 없는 역이 있다고 표시한다.")
    void extract_unknownStation_marksUnknown(String question) {
        // given & when
        StationMentions mentions = stationExtractor.extract(question);

        // then
        assertThat(mentions.stations()).isEmpty();
        assertThat(mentions.hasUnknown()).isTrue();
    }

    @Test
    @DisplayName("여러 역을 언급하면 중복 없이 모두 찾는다.")
    void extract_multipleStations_findsDistinctStations() {
        // given
        String question = "강남역이랑 역삼역 중 어디가 좋아? 강남역이 더 가까워";

        // when
        StationMentions mentions = stationExtractor.extract(question);

        // then
        assertThat(mentions.stations()).extracting(Station::name).containsExactly("강남", "역삼");
    }
}