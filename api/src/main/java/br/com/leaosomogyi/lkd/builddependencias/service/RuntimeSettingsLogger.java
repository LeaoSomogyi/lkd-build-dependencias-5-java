package br.com.leaosomogyi.lkd.builddependencias.service;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Loga no startup o heap máximo e os coletores. A partir deste post o {@code Dockerfile} fixa o G1
 * ({@code -XX:+UseG1GC}): com 2 CPUs e 1 GB, a JVM escolheria o SerialGC sozinha (achado do post #4). O CI confere
 * esta linha.
 */
@Component
public class RuntimeSettingsLogger {

    private static final Logger log = LoggerFactory.getLogger(RuntimeSettingsLogger.class);

    @EventListener(ApplicationReadyEvent.class)
    public void logMemorySettings() {
        String collectors = ManagementFactory.getGarbageCollectorMXBeans().stream()
                .map(GarbageCollectorMXBean::getName)
                .collect(Collectors.joining(", "));
        long maxHeap = Runtime.getRuntime().maxMemory();
        log.info("Memory: max heap = {} bytes ({} MiB), GC = [{}], availableProcessors = {}",
                maxHeap, maxHeap / (1024 * 1024), collectors, Runtime.getRuntime().availableProcessors());
    }
}
