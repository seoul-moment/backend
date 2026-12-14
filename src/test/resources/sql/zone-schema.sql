-- 테스트용 테이블 DDL
CREATE TABLE IF NOT EXISTS zone (
    zone_id   BIGINT AUTO_INCREMENT PRIMARY KEY,
    zone_name VARCHAR(20) NOT NULL UNIQUE,
    boundary  MULTIPOLYGON NOT NULL SRID 4326,
    SPATIAL INDEX idx_zone_boundary (boundary)
);