CREATE TABLE IF NOT EXISTS member (
    member_id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    email             VARCHAR(255) NOT NULL,
    nickname          VARCHAR(30)  NOT NULL,
    password          VARCHAR(255) NOT NULL,
    profile_image_url VARCHAR(500) NOT NULL,
    birth_date        DATE         NOT NULL,
    gender            VARCHAR(10)  NOT NULL,
    zone_id           BIGINT       NULL,
    status            VARCHAR(10)  NOT NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    deleted_at        DATETIME(6)  NULL,
    CONSTRAINT uk_member_email UNIQUE (email),
    CONSTRAINT uk_member_nickname UNIQUE (nickname),
    CONSTRAINT fk_member_zone FOREIGN KEY (zone_id) REFERENCES zone (zone_id)
);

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

CREATE TABLE IF NOT EXISTS post_like (
    post_like_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    post_id      BIGINT      NOT NULL,
    member_id    BIGINT      NOT NULL,
    created_at   DATETIME(6) NOT NULL,
    CONSTRAINT uk_post_like_post_member UNIQUE (post_id, member_id),
    CONSTRAINT fk_post_like_post FOREIGN KEY (post_id) REFERENCES post (post_id),
    CONSTRAINT fk_post_like_member FOREIGN KEY (member_id) REFERENCES member (member_id)
);