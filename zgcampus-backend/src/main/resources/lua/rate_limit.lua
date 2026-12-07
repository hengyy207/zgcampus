-- 滑动窗口限流（Redis ZSet 实现）
--
-- KEYS[1] : 限流的 key（一个「维度 + 接口」一把锁，例如 rate:limit:UserController.login:ip:127.0.0.1）
-- ARGV[1] : 当前时间戳（毫秒）
-- ARGV[2] : 窗口大小（毫秒）
-- ARGV[3] : 窗口内允许的最大请求次数
-- ARGV[4] : 本次请求的唯一标识（作为 ZSet 的 member）
-- 返回     : 1 = 放行，0 = 拒绝
--
-- 数据结构：ZSet（有序集合）
--   member = 一次请求的唯一标识
--   score  = 这次请求发生的时间戳
-- 于是「过去 window 毫秒内有多少次请求」= ZSet 里 score 落在窗口内的元素个数
--
-- 为什么必须整段放进 Lua：
-- 这三步（清理过期记录 → 数个数 → 记录本次请求）如果拆成 3 次 Redis 调用，
-- 两个并发请求可能同时读到 count = 9，都认为「还没超限」于是都放行，
-- 结果 10 次的上限被突破成 11 次。
-- Redis 执行 Lua 是单线程原子的，判断和写入之间不会被打断，才能真正卡死上限。

local key = KEYS[1]
local now = tonumber(ARGV[1])
local window = tonumber(ARGV[2])
local limit = tonumber(ARGV[3])
local member = ARGV[4]

-- 1. 把窗口之外的历史记录删掉（滑动窗口的「滑动」就发生在这一步）
redis.call('ZREMRANGEBYSCORE', key, 0, now - window)

-- 2. 数一下窗口内还剩多少次请求
local count = redis.call('ZCARD', key)

-- 3. 没超限就记一笔，并把 key 的过期时间刷新为一个窗口长度
--    （这样长期没人访问的 key 会自动消失，不会在 Redis 里越积越多）
if count < limit then
    redis.call('ZADD', key, now, member)
    redis.call('PEXPIRE', key, window)
    return 1
end

return 0