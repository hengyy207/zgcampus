package com.zgcampus.aspect;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.zgcampus.annotation.OperationLog;
import com.zgcampus.entity.OperationLogRecord;
import com.zgcampus.entity.User;
import com.zgcampus.security.SecurityUtils;
import com.zgcampus.service.OperationLogService;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 操作日志切面
 *
 * 和限流切面（RateLimitAspect）是同一套 AOP 思路，区别在于：
 * - 限流切面：在方法**执行前**决定"让不让进"
 * - 日志切面：包住方法**整个过程**，记录"谁进来了、干了什么、成没成、花了多久"
 * 所以这里用 @Around（而不是 @Before / @AfterReturning），
 * 一个环绕通知就能同时拿到"成功"和"失败"两种情况。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OperationLogAspect {

    /** 参数 JSON 的最大长度：超长截断，避免一条 SQL 塞进几十 KB 的报错堆栈 */
    private static final int MAX_PARAM_LENGTH = 1000;

    /** 失败原因的最大长度（要和数据库 error_msg 字段长度对齐） */
    private static final int MAX_ERROR_LENGTH = 480;

    /** 序列化请求参数用；注册 JavaTimeModule 以防参数里有时间类型 */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule());

    private final OperationLogService operationLogService;

    @Around("@annotation(operationLog)")
    public Object around(ProceedingJoinPoint joinPoint, OperationLog operationLog) throws Throwable {
        long start = System.currentTimeMillis();

        // 【关键】用户信息和请求信息必须在**当前(请求)线程**里先抓下来。
        // 原因：SecurityContextHolder 和 RequestContextHolder 底层都是 ThreadLocal，
        // 一旦切到 @Async 的异步线程，这两个 ThreadLocal 都是空的，
        // 那时候再取只会拿到 null —— 日志里就变成"谁都不知道"。
        // 这是 @Async 与 Web 上下文配合时最经典的坑。
        User currentUser = SecurityUtils.getCurrentUserOrNull();
        String ip = resolveClientIp();
        String method = joinPoint.getSignature().getDeclaringTypeName()
                + "." + joinPoint.getSignature().getName();

        boolean success = true;
        String errorMsg = null;
        try {
            return joinPoint.proceed();
        } catch (Throwable e) {
            // 失败也要留痕：比如"某人尝试删除别人的帖子被拒"，这正是审计最该看到的记录
            success = false;
            errorMsg = e.getMessage();
            throw e;   // 异常必须原样往外抛，日志记完不能吞掉
        } finally {
            long cost = System.currentTimeMillis() - start;

            OperationLogRecord record = new OperationLogRecord();
            record.setUserId(currentUser != null ? currentUser.getId() : null);
            record.setUsername(currentUser != null ? currentUser.getUsername() : "匿名");
            record.setOperation(operationLog.value());
            record.setMethod(method);
            record.setParams(operationLog.saveParams() ? serializeParams(joinPoint.getArgs()) : "");
            record.setIp(ip);
            record.setCostTime(cost);
            record.setSuccess(success);
            record.setErrorMsg(truncate(errorMsg, MAX_ERROR_LENGTH));
            record.setCreateTime(LocalDateTime.now());

            // 异步写库：日志是旁路需求，绝不能拖慢主业务
            // （这里调的是另一个 bean 的 @Async 方法，才会真正异步）
            try {
                operationLogService.saveAsync(record);
            } catch (Exception e) {
                // 连提交异步任务都失败（比如线程池拒绝），也不能影响业务返回
                log.error("提交操作日志失败：operation={}，原因：{}", operationLog.value(), e.getMessage());
            }
        }
    }

    /**
     * 把方法参数序列化成 JSON 字符串
     * 两个必须处理的问题：
     * 1. 文件/请求对象不能直接序列化（会抛出巨大的二进制或循环引用）
     * 2. 参数里可能有密码、token，必须脱敏后才能落库
     */
    private String serializeParams(Object[] args) {
        if (args == null || args.length == 0) {
            return "";
        }
        List<Object> loggable = new ArrayList<>();
        for (Object arg : args) {
            if (arg == null) {
                continue;
            }
            // 文件、Request/Response 对象一律跳过，只留一个占位说明
            if (arg instanceof MultipartFile || arg instanceof ServletRequest || arg instanceof ServletResponse) {
                loggable.add("[文件或请求对象，已忽略]");
                continue;
            }
            loggable.add(arg);
        }
        try {
            JsonNode node = OBJECT_MAPPER.valueToTree(loggable);
            maskSensitive(node);
            String json = OBJECT_MAPPER.writeValueAsString(node);
            return json.length() > MAX_PARAM_LENGTH
                    ? json.substring(0, MAX_PARAM_LENGTH) + "...(已截断)"
                    : json;
        } catch (Exception e) {
            return "[参数序列化失败：" + e.getClass().getSimpleName() + "]";
        }
    }

    /**
     * 递归脱敏：字段名里带 password / token / secret 的，值一律换成 ***
     */
    private void maskSensitive(JsonNode node) {
        if (node == null) {
            return;
        }
        if (node.isObject()) {
            ObjectNode obj = (ObjectNode) node;
            List<String> fieldNames = new ArrayList<>();
            obj.fieldNames().forEachRemaining(fieldNames::add);
            for (String name : fieldNames) {
                if (isSensitiveField(name)) {
                    obj.put(name, "***");
                } else {
                    maskSensitive(obj.get(name));
                }
            }
        } else if (node.isArray()) {
            node.forEach(this::maskSensitive);
        }
    }

    private boolean isSensitiveField(String fieldName) {
        String lower = fieldName.toLowerCase();
        return lower.contains("password") || lower.contains("token") || lower.contains("secret");
    }

    private String truncate(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() > maxLength ? text.substring(0, maxLength) + "..." : text;
    }

    /** 取客户端 IP（口径与限流切面保持一致，同样不采信可伪造的 X-Forwarded-For） */
    private String resolveClientIp() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return "unknown";
        }
        HttpServletRequest request = attributes.getRequest();
        String ip = request.getRemoteAddr();
        return "0:0:0:0:0:0:0:1".equals(ip) ? "127.0.0.1" : ip;
    }
}