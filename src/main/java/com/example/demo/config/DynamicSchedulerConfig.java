package com.example.demo.config;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.scheduling.support.CronTrigger;

import com.example.demo.service.ReportScheduler;
import com.example.demo.service.SystemSettingService;

@Configuration
public class DynamicSchedulerConfig implements SchedulingConfigurer {

    private static final Logger log = LoggerFactory.getLogger(DynamicSchedulerConfig.class);

    private final SystemSettingService systemSettingService;
    private final ReportScheduler reportScheduler;

    @Autowired
    public DynamicSchedulerConfig(SystemSettingService systemSettingService, ReportScheduler reportScheduler) {
        this.systemSettingService = systemSettingService;
        this.reportScheduler = reportScheduler;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar taskRegistrar) {
        taskRegistrar.addTriggerTask(
            () -> {
                log.info("Dinamik zamanlayıcı otomatik rapor derleme görevini tetikliyor...");
                reportScheduler.compileWeeklyReportsScheduled();
            },
            triggerContext -> {
                String cronExpression = systemSettingService.getDeadlineCron();
                log.info("Dinamik zamanlayıcı için belirlenen güncel Cron ifadesi: {}", cronExpression);
                CronTrigger trigger = new CronTrigger(cronExpression);
                Instant nextExecution = trigger.nextExecution(triggerContext);
                log.info("Bir sonraki otomatik rapor derleme zamanı: {}", nextExecution);
                return nextExecution;
            }
        );
    }
}
