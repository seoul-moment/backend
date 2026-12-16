CREATE TABLE IF NOT EXISTS post (
    post_id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id     BIGINT        NOT NULL,
    resident_type VARCHAR(10)   NOT NULL,
    zone_id       BIGINT        NOT NULL,
    content       VARCHAR(1000) NOT NULL,
    latitude      DOUBLE        NOT NULL,
    longitude     DOUBLE        NOT NULL,
    status        VARCHAR(10)   NOT NULL,
    created_at    DATETIME(6)   NOT NULL,
    updated_at    DATETIME(6)   NOT NULL,
    CONSTRAINT fk_post_member FOREIGN KEY (member_id) REFERENCES member (member_id),
    CONSTRAINT fk_post_zone FOREIGN KEY (zone_id) REFERENCES zone (zone_id)
);

CREATE TABLE IF NOT EXISTS post_image (
    post_image_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    post_id       BIGINT       NOT NULL,
    image_url     VARCHAR(500) NOT NULL,
    display_order INT          NOT NULL,
    CONSTRAINT fk_post_image_post FOREIGN KEY (post_id) REFERENCES post (post_id)
);