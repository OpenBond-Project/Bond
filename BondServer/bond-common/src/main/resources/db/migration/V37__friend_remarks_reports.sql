-- 好友备注：按“当前用户 -> 好友”存，双方可以各自设置不同备注。
CREATE TABLE IF NOT EXISTS friend_remarks (
    user_id        BIGINT       NOT NULL,
    friend_user_id BIGINT       NOT NULL,
    remark         VARCHAR(50)  NOT NULL,
    updated_at     TIMESTAMP    NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, friend_user_id)
);

-- 好友举报：只做记录，管理端后续可查询处理。
CREATE TABLE IF NOT EXISTS friend_reports (
    id             BIGINT       PRIMARY KEY,
    reporter_id    BIGINT       NOT NULL,
    target_user_id BIGINT       NOT NULL,
    reason         VARCHAR(500) NOT NULL,
    created_at     TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_friend_reports_target
    ON friend_reports (target_user_id, created_at DESC);
