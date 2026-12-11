# 장소(Zone)

위치 기반 피드가 묶이는 영역 단위. 사용자의 현재 좌표가 어느 Zone에 속하는지로 위치 인증을 판단한다.

## 결정 사항

- 구역 단위: **서울시 자치구 (25개)**
- 위치 판정 방식: **행정구역 경계 폴리곤**에 사용자 좌표가 포함되는지 판정 (Point-in-Polygon)
- DB: **MySQL 8** (공간 타입 및 `ST_Contains` 사용)

## 필드

- zone_id: 장소 Id (PK)
- zone_name: 구역 명 (Unique) (예: 강남구)
- boundary: 자치구 경계 폴리곤 (`MULTIPOLYGON`, SRID 4326 / WGS84)

## 규칙

- 하나의 좌표는 **최대 하나의 Zone**에 속한다.
- 좌표가 어느 Zone에도 속하지 않으면 (서울 밖, 경계선 위 등) 위치 인증에 실패한다.
- 데이터 오차로 여러 Zone이 매칭되면 `zone_id`가 가장 작은 Zone으로 결정한다.
- Zone 경계 데이터는 단순화(simplify)하지 않은 원본을 사용하며, 적재 시 Zone 간 겹침이 없음을 검증한다.

## 구현 참고

### 테이블 정의

```sql
CREATE TABLE zone (
    zone_id   BIGINT AUTO_INCREMENT PRIMARY KEY,
    zone_name VARCHAR(20) NOT NULL UNIQUE,
    boundary  MULTIPOLYGON NOT NULL SRID 4326,
    SPATIAL INDEX idx_zone_boundary (boundary)
);
```

- `SRID 4326`을 명시해야 공간 인덱스를 생성할 수 있다.
- 공간 인덱스 컬럼은 `NOT NULL`이어야 한다.
- 자치구 대부분은 단일 폴리곤이지만, 공공 경계 데이터가 MultiPolygon으로 배포되는 경우가 많아 `MULTIPOLYGON`으로 통일한다.

### 위치 판정 쿼리

```sql
SELECT zone_id, zone_name
FROM zone
WHERE ST_Contains(
    boundary,
    ST_GeomFromText('POINT(127.0276 37.4979)', 4326, 'axis-order=long-lat')
)
ORDER BY zone_id
LIMIT 1;
```

### ⚠️ 주의사항

- **축 순서:** MySQL은 SRID 4326 좌표를 기본적으로 (위도, 경도) 순서로 해석한다. GeoJSON/WKT 관례는 (경도, 위도)이므로 텍스트로 점을 생성할 때 반드시 `'axis-order=long-lat'` 옵션을 명시한다.
- **좌표계 변환:** 공공 경계 데이터(통계청 SGIS 등)는 UTM-K(EPSG:5179) 등 투영 좌표계로 제공될 수 있으므로, 적재 전 WGS84(EPSG:4326)로 변환한다.
- **MyBatis 매핑:** geometry 타입은 MyBatis 기본 매핑이 없으므로, 판정은 SQL(`ST_Contains`)에서 처리하고 결과로 `zone_id`만 조회한다.
