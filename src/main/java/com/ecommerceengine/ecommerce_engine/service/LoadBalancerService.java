package com.ecommerceengine.ecommerce_engine.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

@Service
@Slf4j
public class LoadBalancerService {

    private final List<String> nodes = new CopyOnWriteArrayList<>();
    private final AtomicInteger counter = new AtomicInteger(0);

    public LoadBalancerService() {

        nodes.add("Node-1 (Port 8080)");
        nodes.add("Node-2 (Port 8081)");
        nodes.add("Node-3 (Port 8082)");
        log.info("[LOAD-BALANCER] تم تهيئة {} عُقد: {}", nodes.size(), nodes);
    }


    public String distributeTask(String taskId) {
        if (nodes.isEmpty()) {
            throw new RuntimeException("لا توجد عُقد متاحة");
        }

        int index = counter.getAndIncrement() % nodes.size();
        String selectedNode = nodes.get(index);

        log.info("[LOAD-BALANCER] المهمة {} → العقدة {} (Round-Robin)", taskId, selectedNode);
        return selectedNode;
    }


    public String distributeWeighted(String taskId, int nodeWeights[]) {
        if (nodes.isEmpty() || nodeWeights.length != nodes.size()) {
            throw new RuntimeException("إعدادات الـLoad Balancer غير صحيحة");
        }

        int totalWeight = 0;
        for (int w : nodeWeights) totalWeight += w;

        int randomValue = (int) (Math.random() * totalWeight);
        int cumulative = 0;
        int selectedIndex = 0;

        for (int i = 0; i < nodeWeights.length; i++) {
            cumulative += nodeWeights[i];
            if (randomValue < cumulative) {
                selectedIndex = i;
                break;
            }
        }

        String selectedNode = nodes.get(selectedIndex);
        log.info("[LOAD-BALANCER] المهمة {} → العقدة {} (Weighted, weight={})",
                taskId, selectedNode, nodeWeights[selectedIndex]);
        return selectedNode;
    }


    @Async
    public void distributeBatchTasks(List<String> tasks, Consumer<String> processor) {
        tasks.parallelStream().forEach(task -> {
            String node = distributeTask(task);
            log.info("[LOAD-BALANCER] تنفيذ {} على {}", task, node);
            processor.accept(task);
        });
    }

    public List<String> getAvailableNodes() {
        return List.copyOf(nodes);
    }
}
