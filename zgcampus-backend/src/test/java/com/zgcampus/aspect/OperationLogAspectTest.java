package com.zgcampus.aspect;

import com.zgcampus.annotation.OperationLog;
import com.zgcampus.common.BusinessException;
import com.zgcampus.dto.LoginDTO;
import com.zgcampus.entity.OperationLogRecord;
import com.zgcampus.service.OperationLogService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 操作日志切面单元测试
 *
 * 重点验证两件"出事会很严重"的事：
 * 1. 参数里的密码必须被脱敏（否则等于把明文密码存进数据库）
 * 2. 业务抛异常时，日志要记成失败并写上原因（审计最该看到的就是失败）
 */
@ExtendWith(MockitoExtension.class)
class OperationLogAspectTest {

    @Mock
    private OperationLogService operationLogService;

    @Mock
    private ProceedingJoinPoint joinPoint;

    @InjectMocks
    private OperationLogAspect operationLogAspect;

    private OperationLog logAnnotation;
    private OperationLog noParamAnnotation;

    @OperationLog("测试操作")
    private void sampleMethod() {
    }

    @OperationLog(value = "敏感操作", saveParams = false)
    private void sensitiveMethod() {
    }

    @BeforeEach
    void setUp() throws NoSuchMethodException {
        logAnnotation = OperationLogAspectTest.class
                .getDeclaredMethod("sampleMethod")
                .getAnnotation(OperationLog.class);
        noParamAnnotation = OperationLogAspectTest.class
                .getDeclaredMethod("sensitiveMethod")
                .getAnnotation(OperationLog.class);

        MethodSignature signature = mock(MethodSignature.class);
        lenient().when(joinPoint.getSignature()).thenReturn(signature);
        lenient().when(signature.getDeclaringTypeName()).thenReturn("com.zgcampus.TestController");
        lenient().when(signature.getName()).thenReturn("sampleMethod");
    }

    /** 取出切面交给异步服务的日志记录 */
    private OperationLogRecord captured() {
        ArgumentCaptor<OperationLogRecord> captor = ArgumentCaptor.forClass(OperationLogRecord.class);
        verify(operationLogService).saveAsync(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("参数脱敏：password 落库前必须变成 ***")
    void passwordIsMasked() throws Throwable {
        LoginDTO dto = new LoginDTO();
        dto.setUsername("alice");
        dto.setPassword("super-secret-123");
        when(joinPoint.getArgs()).thenReturn(new Object[]{dto});
        when(joinPoint.proceed()).thenReturn("ok");

        operationLogAspect.around(joinPoint, logAnnotation);

        String params = captured().getParams();
        assertThat(params).contains("alice");
        assertThat(params).contains("***");
        // 【关键】原文一个字都不能出现
        assertThat(params).doesNotContain("super-secret-123");
    }

    @Test
    @DisplayName("业务异常：日志要记成失败，并写下失败原因")
    void failureIsRecorded() throws Throwable {
        when(joinPoint.getArgs()).thenReturn(new Object[]{999L});
        when(joinPoint.proceed()).thenThrow(new BusinessException(404, "评论不存在"));

        assertThatThrownBy(() -> operationLogAspect.around(joinPoint, logAnnotation))
                .isInstanceOf(BusinessException.class);

        OperationLogRecord record = captured();
        assertThat(record.getSuccess()).isFalse();
        assertThat(record.getErrorMsg()).isEqualTo("评论不存在");
        // 异常必须原样抛出去，不能因为记日志把业务异常吞掉
        assertThat(record.getOperation()).isEqualTo("测试操作");
    }

    @Test
    @DisplayName("saveParams=false：完全不记录参数")
    void saveParamsCanBeDisabled() throws Throwable {
        // 注意这里故意不给 joinPoint.getArgs() 打桩：
        // saveParams=false 时切面根本不该去取参数（三元表达式直接短路），
        // 如果它擅自去取了，Mockito 严格模式会立刻报错
        when(joinPoint.proceed()).thenReturn("ok");

        operationLogAspect.around(joinPoint, noParamAnnotation);

        assertThat(captured().getParams()).isEmpty();
    }

    @Test
    @DisplayName("成功调用：success=true，耗时不为负")
    void successIsRecorded() throws Throwable {
        when(joinPoint.getArgs()).thenReturn(new Object[]{1L});
        when(joinPoint.proceed()).thenReturn("ok");

        Object result = operationLogAspect.around(joinPoint, logAnnotation);

        assertThat(result).isEqualTo("ok");
        OperationLogRecord record = captured();
        assertThat(record.getSuccess()).isTrue();
        assertThat(record.getErrorMsg()).isNull();
        assertThat(record.getCostTime()).isGreaterThanOrEqualTo(0L);
    }
}