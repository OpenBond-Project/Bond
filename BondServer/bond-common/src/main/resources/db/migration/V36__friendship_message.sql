-- 好友申请留言：此前 API 接收 message 但未落库，收件箱永远显示默认文案。
ALTER TABLE friendships
    ADD COLUMN IF NOT EXISTS message VARCHAR(200);
