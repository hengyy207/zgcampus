package com.zgcampus.config;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Redis 配置
 * key 用字符串序列化，value 用 JSON 序列化，方便阅读和调试
 */
@Configuration
public class RedisConfig {

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);

        // key 用字符串序列化
        StringRedisSerializer keySerializer = new StringRedisSerializer();
        template.setKeySerializer(keySerializer);
        template.setHashKeySerializer(keySerializer);

        // value 用 JSON 序列化（自定义 ObjectMapper，正确处理 LocalDateTime 等时间类型）
        GenericJackson2JsonRedisSerializer valueSerializer = buildJsonSerializer();
        template.setValueSerializer(valueSerializer);
        template.setHashValueSerializer(valueSerializer);

        template.afterPropertiesSet();
        return template;
    }

    /**
     * 构建 JSON 序列化器，四处关键配置：
     * 1. 注册 JavaTimeModule：没有它，PostDetailVO 里的 LocalDateTime 无法正确序列化/反序列化，
     *    导致帖子详情接口在读写缓存时报 500（默认 ObjectMapper 不认识 java.time 类型）
     * 2. 关闭"时间写成数字数组"：让 Redis 里存 ISO 字符串（如 2024-03-06T19:00:00），方便阅读调试
     * 3. 开启默认类型信息：把类名写进 JSON，读取时才能还原成原始对象；
     *    否则取出来是 LinkedHashMap，强转 PostDetailVO 会直接报错
     * 4. 反序列化时忽略 JSON 里多出来的字段：缓存对象（如 PostDetailVO）会随版本演进增删字段，
     *    若保持 Jackson 默认的严格校验，改完代码后旧缓存一读就抛异常。
     *    虽然业务代码有 try/catch 兜底回源数据库，但会刷一堆 warn 日志，不如直接放开
     */
    private GenericJackson2JsonRedisSerializer buildJsonSerializer() {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        objectMapper.activateDefaultTyping(
                objectMapper.getPolymorphicTypeValidator(),
                ObjectMapper.DefaultTyping.NON_FINAL,
                JsonTypeInfo.As.PROPERTY);
        return new GenericJackson2JsonRedisSerializer(objectMapper);
    }

    /**
     * 字符串专用模板，点赞计数等简单场景使用
     */
    @Bean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory factory) {
        return new StringRedisTemplate(factory);
    }
}
