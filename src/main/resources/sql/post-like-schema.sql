CREATE TABLE IF NOT EXISTS post_like (
    post_like_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    post_id      BIGINT      NOT NULL,
    member_id    BIGINT      NOT NULL,
    created_at   DATETIME(6) NOT NULL,
    CONSTRAINT uk_post_like_post_member UNIQUE (post_id, member_id),
    CONSTRAINT fk_post_like_post FOREIGN KEY (post_id) REFERENCES post (post_id),
    CONSTRAINT fk_post_like_member FOREIGN KEY (member_id) REFERENCES member (member_id)
);