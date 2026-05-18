package com.ecommerceengine.ecommerce_engine.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.ThreadMXBean;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * خدمة مراقبة الموارد (Resource Monitoring).
 * تُسجل إحصائيات استخدام الموارد بشكل دوري:
 * - ذاكرة الهيب (Heap Memory)
 * - حالة الخيوط (Thread Pool)
 * - ضغط النظام (System Load)
 *
 * تُساعد في اكتشاف الاختناقات وإدارة القدرة (Capacity Control).
 */
@Service
@Slf4j
public class ResourceMonitorService {

    private final ThreadPoolExecutor asyncExecutor;

    public ResourceMonitorService(org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor taskExecutor) {
        this.asyncExecutor = taskExecutor.getThreadPoolExecutor();
    }

    /**
     * مراقبة دورية كل 30 ثانية
     */
    @Scheduled(fixedRate = 30000)
    public void monitorResources() {
        logMemoryUsage();
        logThreadPoolStats();
        logSystemLoad();
    }

    private void logMemoryUsage() {
        MemoryMXBean memoryMXBean = ManagementFactory.getMemoryMXBean();
        MemoryUsage heap = memoryMXBean.getHeapMemoryUsage();
        MemoryUsage nonHeap = memoryMXBean.getNonHeapMemoryUsage();

        long heapUsedMB = heap.getUsed() / (1024 * 1024);
        long heapMaxMB = heap.getMax() / (1024 * 1024);
        long heapCommittedMB = heap.getCommitted() / (1024 * 1024);
        double heapUsagePercent = heapMaxMB > 0 ? ((double) heapUsedMB / heapMaxMB) * 100 : 0;

        long nonHeapUsedMB = nonHeap.getUsed() / (1024 * 1024);

        log.info("[RESOURCE-MONITOR] الذاكرة: Heap={}MB/{}MB ({}%) | NonHeap={}MB | Committed={}MB",
                heapUsedMB, heapMaxMB, String.format("%.1f", heapUsagePercent), nonHeapUsedMB, heapCommittedMB);

        if (heapUsagePercent > 80) {
            log.warn("[RESOURCE-MONITOR] ⚠️ تحذير: استخدام الذاكرة عالٍ جداً (>80%)!");
        }
    }

    private void logThreadPoolStats() {
        int active = asyncExecutor.getActiveCount();
        int poolSize = asyncExecutor.getPoolSize();
        long completed = asyncExecutor.getCompletedTaskCount();
        int queueSize = asyncExecutor.getQueue().size();
        int queueRemaining = asyncExecutor.getQueue().remainingCapacity();
        int maxPoolSize = asyncExecutor.getMaximumPoolSize();

        log.info("[RESOURCE-MONITOR] ThreadPool: Active={} | PoolSize={}/{} | Completed={} | Queue={}/{} (remaining={})",
                active, poolSize, maxPoolSize, completed, queueSize, queueSize + queueRemaining, queueRemaining);

        if (queueSize > 0 && queueRemaining < 10) {
            log.warn("[RESOURCE-MONITOR] ⚠️ تحذير: Queue ممتلئة تقريباً (remaining={})!", queueRemaining);
        }
    }

    private void logSystemLoad() {
        ThreadMXBean threadMXBean = ManagementFactory.getThreadMXBean();
        int threadCount = threadMXBean.getThreadCount();
        int peakThreadCount = threadMXBean.getPeakThreadCount();

        double systemLoad = ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage();

        log.info("[RESOURCE-MONITOR] النظام: Threads={} | PeakThreads={} | LoadAvg={}",
                threadCount, peakThreadCount, systemLoad < 0 ? "N/A" : String.format("%.2f", systemLoad));
    }

    /**
     * التحقق مما إذا كان النظام تحت ضغط (Under Stress)
     */
    public boolean isSystemUnderStress() {
        MemoryMXBean memoryMXBean = ManagementFactory.getMemoryMXBean();
        MemoryUsage heap = memoryMXBean.getHeapMemoryUsage();
        double heapUsagePercent = ((double) heap.getUsed() / heap.getMax()) * 100;

        int queueSize = asyncExecutor.getQueue().size();
        int queueCapacity = asyncExecutor.getQueue().remainingCapacity() + queueSize;
        double queueUsagePercent = ((double) queueSize / queueCapacity) * 100;

        return heapUsagePercent > 85 || queueUsagePercent > 90;
    }
}
