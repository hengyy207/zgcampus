package com.zgcampus.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 异步任务配置
 *
 * @EnableAsync 是 @Async 生效的开关，不加这个注解，方法照样同步执行
 * （而且不会报错，只是"异步不生效"，这是排查 @Async 时的第一嫌疑）
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    /**
     * 操作日志专用线程池
     *
     * 为什么要单独建一个，而不是复用 ⑨ 里的 taskScheduler：
     * 那个是**定时任务**的调度器（时间到了才跑），这个是**业务触发**的执行器（来一条日志就跑一条），
     * 两者混用的话，大量日志会挤占定时任务的时间片，浏览量回写就可能被拖慢。
     * 不同类型的任务用不同的池子，是线程池的基本纪律。
     *
     * 为什么要指定线程名前缀：线上排查问题时，
     * 日志里看到 op-log-1 / op-log-2 就知道是写操作日志的线程，
     * 不用去猜哪个线程池在干活。
     */
    @Bean("operationLogExecutor")
    public ThreadPoolTaskExecutor operationLogExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("op-log-");
        executor.setKeepAliveSeconds(60);

        // 拒绝策略：队列满了以后，改用【调用者线程】自己执行。
        // 也就是说日志堆积时，业务线程会短暂地变慢 —— 这是故意的。
        // 审计日志不能悄悄丢：丢了就查不到"谁删了东西"。
        // 反过来，如果这类日志不重要，可以用 DiscardPolicy 直接丢弃换取业务零影响。
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());

        // 停机时把队列里的日志写完再退出，避免关服瞬间丢日志
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(20);

        executor.initialize();
        return executor;
    }
}