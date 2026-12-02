-- 拉黑关系独立成表：拉黑不再覆盖 friendships，解除拉黑后好友关系仍保留。
CREATE TABLE IF NOT EXISTS friend_blocks (
    blocker_id BIGINT    NOT NULL,
    blocked_id BIGINT    NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    PRIMARY KEY (blocker_id, blocked_id)
);

-- 兼容上一版把 status=3 写进 friendships 的数据：迁移后删除这些行。
INSERT INTO friend_blocks (blocker_id, blocked_id, created_at)
SELECT requester_id, addressee_id, COALESCE(updated_at, now())
FROM friendships
WHERE status = 3
ON CONFLICT DO NOTHING;

DELETE FROM friendships WHERE status = 3;
