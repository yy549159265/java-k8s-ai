package com.k8s.ai.service;

import cn.hutool.core.util.StrUtil;
import com.k8s.ai.client.AiClient;
import com.k8s.ai.domain.entity.AiRequest;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * AI 业务处理服务类
 * 专门用于处理 AI 相关的业务逻辑
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class K8SAIService {

    private final AiClient aiClient;


    @Value("#{'${ai.api-keys}'.split(',')}")
    private List<String> apikeys;

    private final AtomicInteger keyIndex = new AtomicInteger(0);
    private final static String Unknown_IP = "0.0.0.0";

    public void askQuestion(SseEmitter emitter, AiRequest aiRequest, HttpServletRequest httpRequest) {
        String clientIp = getClientIp(httpRequest);
        if (StrUtil.isBlank(clientIp)){
            aiRequest.setUserIp(Unknown_IP);
        }
        String currentApiKey = apikeys.get(keyIndex.getAndIncrement() % apikeys.size());
        aiRequest.setApiKey(currentApiKey);

        // 用于标记连接是否已关闭
        AtomicBoolean isCompleted = new AtomicBoolean(false);

        // 心跳调度器
        ScheduledExecutorService heartbeatScheduler = Executors.newScheduledThreadPool(1);

        // 注册连接断开的回调
        emitter.onCompletion(() -> isCompleted.set(true));
        emitter.onError((ex) -> isCompleted.set(true));
        emitter.onTimeout(() -> isCompleted.set(true));

        CompletableFuture.runAsync(() -> {
            try {
                // 检查连接是否已经断开
                if (isCompleted.get()) {
                    log.info("客户端连接已断开，取消处理请求");
                    return;
                }
                // 启动心跳机制 - 每10秒发送一次心跳
                heartbeatScheduler.scheduleAtFixedRate(() -> {
                    if (!isCompleted.get()) {
                        try {
                            emitter.send("[HEARTBEAT]");
                        } catch (Exception e) {
                            log.warn("发送心跳失败，可能客户端已断开连接", e);
                            isCompleted.set(true);
                            heartbeatScheduler.shutdown();
                        }
                    }
                }, 10, 10, TimeUnit.SECONDS);
                // 执行AI请求
                Flux<String> stringFlux = aiClient.sendRequest(aiRequest);

                // 创建缓冲区来累积数据
                StringBuilder buffer = new StringBuilder();

                // 订阅Flux并处理数据
                // 1.处理正常数据流中的每个元素 2.处理数据流中的错误 3.处理数据流完成事件
                stringFlux.subscribe(
                        data -> {
                            // 检查连接是否已经断开
                            if (isCompleted.get()) {
                                log.info("客户端连接已断开，取消发送数据");
                                return;
                            }

                            try {
                                // 将数据添加到缓冲区
                                buffer.append(data);

                                // 当缓冲区达到50个字符或者包含换行符时发送数据
                                if (buffer.length() >= 50 || buffer.indexOf("\n") != -1) {
                                    emitter.send(buffer.toString());
                                    buffer.setLength(0); // 清空缓冲区
                                }
                            } catch (IOException e) {
                                log.warn("发送数据失败，客户端可能已断开连接", e);
                                isCompleted.set(true);
                            } catch (Exception e) {
                                log.error("发送数据时发生未知错误", e);
                                isCompleted.set(true);
                                emitter.completeWithError(e);
                            }
                        },
                        error -> {
                            // 检查连接是否已经断开
                            if (isCompleted.get()) {
                                log.info("客户端连接已断开，忽略错误");
                                return;
                            }

                            log.error("AI处理过程中发生错误", error);
                            emitter.completeWithError(error);
                        },
                        () -> {
                            // 检查连接是否已经断开
                            if (isCompleted.get()) {
                                log.info("客户端连接已断开，取消发送结束事件");
                                // 即使连接断开也标记为完成
                                emitter.complete();
                                return;
                            }

                            try {
                                // 发送缓冲区中剩余的数据
                                if (buffer.length() > 0) {
                                    emitter.send(buffer.toString());
                                }

                                // 不再手动发送结束标记，让AI模型根据提示词规范自行发送[DONE]标记
                                emitter.complete();
                            } catch (IOException e) {
                                log.warn("发送结束事件失败，客户端可能已断开连接", e);
                                emitter.complete();
                            } catch (Exception e) {
                                log.error("发送结束事件时发生未知错误", e);
                                emitter.completeWithError(e);
                            } finally {
                                isCompleted.set(true);
                            }
                        }
                );
            } catch (Exception e) {
                log.error("处理AI请求时发生异常", e);
                if (!isCompleted.get()) {
                    emitter.completeWithError(e);
                }
            }
        });

    }



    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Real-IP"); // 某些 CDN/代理优先用这个
        if (StrUtil.isBlank(ip)) {
            ip = request.getHeader("X-Forwarded-For");
        }
        if (StrUtil.isBlank(ip) || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("Proxy-Client-IP");
        }
        if (StrUtil.isBlank(ip) || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("WL-Proxy-Client-IP");
        }
        if (StrUtil.isBlank(ip)) {
            ip = request.getRemoteAddr();
        }
        // 处理 IPv6 localhost
        if ("127.0.0.1".equals(ip) || "::1".equals(ip)) {
            ip = "localhost";
        }
        // 如果 X-Forwarded-For 是多级代理（如 "1.1.1.1, 2.2.2.2"），取第一个
        if (ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return ip;
    }
}