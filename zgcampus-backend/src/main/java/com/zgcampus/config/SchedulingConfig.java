package com.zgcampus.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * 定时任务配置
 *
 * @EnableScheduling 是 @Scheduled 生效的开关，不加这个注解定时任务根本不会跑
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {

    /**
     * 定时任务线程池
     *
     * 为什么要自己配一个：
     * Spring Boot 默认给调度器的线程池只有 **1 个线程**。现在只有浏览量回写这一个任务，
     * 看起来够用；但一旦后面加上缓存预热、日志清理、消息推送（⑧）等任务，
     * 它们会挤在同一个线程里排队 —— 一个任务跑得慢，后面全部被推迟。
     * 多几个线程就能互不阻塞。
     *
     * bean 名字必须是 taskScheduler：Spring Boot 的自动配置就是按这个名字找调度器的，
     * 换成别的名字，这个线程池就只是个普通 bean，定时任务照样用默认单线程池。
     */
    @Bean
    public ThreadPoolTaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("zg-sched-");
        // 停机时等在跑的任务执行完再关闭。
        // 否则应用一停，正在回写的那批浏览量可能被硬砍掉（RENAME 已经换出但还没落库）
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        // 最长等 20 秒，避免任务卡死导致应用关不掉
        scheduler.setAwaitTerminationSeconds(20);
        return scheduler;
    }
}