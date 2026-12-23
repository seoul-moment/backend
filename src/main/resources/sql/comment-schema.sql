CREATE TABLE IF NOT EXISTS comment (
    comment_id        BIGINT AUTO_INCREMENT PRIMARY KEY,
    post_id           BIGINT       NOT NULL,
    member_id         BIGINT       NOT NULL,
    resident_type     VARCHAR(10)  NOT NULL,
    parent_comment_id BIGINT       NULL,
    content           VARCHAR(500) NOT NULL,
    status            VARCHAR(10)  NOT NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    CONSTRAINT fk_comment_post FOREIGN KEY (post_id) REFERENCES post (post_id),
    CONSTRAINT fk_comment_member FOREIGN KEY (member_id) REFERENCES member (member_id),
    CONSTRAINT fk_comment_parent FOREIGN KEY (parent_comment_id) REFERENCES comment (comment_id)
);