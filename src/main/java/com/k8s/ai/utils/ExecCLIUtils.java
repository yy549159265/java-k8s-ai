package com.k8s.ai.utils;

import cn.hutool.core.util.StrUtil;
import com.k8s.ai.exception.CommandExecutionException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.function.Function;

/**
 * 命令工具类，不支持重定向操作
 */
@Slf4j
@Component
public class ExecCLIUtils {

    // 命令执行超时时间（秒）
    @Value("${ai.tools.timeoutSeconds:10}")
    private long timeoutSeconds;



    /**
     * 执行命令并返回字符串结果
     */
    @Retryable(maxAttemptsExpression = "${ai.tools.maxAttempts:3}", backoff = @Backoff(delayExpression = "${ai.tools.retry-interval-millis:1000}"), retryFor = TimeoutException.class)
    public String execCommandGetStr(String command) throws TimeoutException {
        return executeWithTimeout(command, this::processStringResult);
    }

    /**
     * 执行命令并返回退出码
     */
    @Retryable(maxAttemptsExpression = "${ai.tools.maxAttempts:3}", backoff = @Backoff(delayExpression = "${ai.tools.retry-interval-millis:1000}"), retryFor = TimeoutException.class)
    public Integer execCommandGetInt(String command) throws TimeoutException {
        return executeWithTimeout(command, this::processExitCode);
    }

    /**
     * 执行命令并返回Process对象
     */
    @Retryable(maxAttemptsExpression = "${ai.tools.maxAttempts:3}", backoff = @Backoff(delayExpression = "${ai.tools.retry-interval-millis:1000}"), retryFor = TimeoutException.class)
    public Process execCommandGetProcess(String command) throws TimeoutException {
        return executeWithTimeout(command, process -> process);
    }

    private <T> T executeWithTimeout(String command, Function<Process, T> processor) throws TimeoutException {
        ExecutorService executor = null;
        Process process = null;

        try {
            // 验证命令
            if (StrUtil.isBlank(command)) {
                log.warn("执行命令失败: 命令为空");
                throw new CommandExecutionException("命令不能为空");
            }

            // 创建执行器和进程
            executor = Executors.newSingleThreadExecutor();
            ProcessBuilder processBuilder = new ProcessBuilder("/bin/sh", "-c", command);
            process = processBuilder.start();

            // 提交处理任务
            Process finalProcess = process;
            Future<T> future = executor.submit(() -> processor.apply(finalProcess));

            // 等待结果（带超时）
            try {
                T result = future.get(timeoutSeconds, TimeUnit.SECONDS);
                log.info("执行命令成功: {}", command);
                return result;
            } catch (TimeoutException e) {
                // 标记超时，由@Retryable处理重试
                future.cancel(true);
                throw e;
            } catch (ExecutionException e) {
                // 执行异常，包装后抛出
                Throwable cause = e.getCause();
                log.error("执行命令失败: {}", command, cause);
                throw new CommandExecutionException("执行命令时发生错误: " + command, cause);
            } catch (InterruptedException e) {
                // 线程中断
                Thread.currentThread().interrupt();
                log.warn("命令执行被中断: {}", command);
                throw new CommandExecutionException("命令执行被中断: " + command, e);
            }

        } catch (TimeoutException e) {
            // 超时异常，清理资源并重新抛出
            cleanupProcess(process);
            log.warn("执行命令超时: {} (超时时间: {}秒)", command, timeoutSeconds);
            throw e;
        } catch (Exception e) {
            // 其他异常，清理资源并重新抛出
            cleanupProcess(process);
            log.error("执行命令异常: {}", command, e);
            throw new CommandExecutionException("执行命令时发生错误: " + command, e);
        } finally {
            shutdownExecutor(executor);
        }
    }

    /**
     * 处理字符串结果
     */
    private String processStringResult(Process process) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {

            StringBuilder output = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append(System.lineSeparator());
            }

            // 等待进程结束，获取退出码
            int exitCode = process.waitFor();

            if (exitCode != 0) {
                // 读取错误流
                String errorOutput = readErrorStream(process);
                log.warn("命令执行返回非零退出码: {}, 错误: {}", exitCode, errorOutput);
                throw new CommandExecutionException("命令执行失败，退出码: " + exitCode +
                        (StrUtil.isNotBlank(errorOutput) ? ", 错误信息: " + errorOutput : ""));
            }

            // 删除末尾多余的换行符
            if (!output.isEmpty()) {
                output.setLength(output.length() - System.lineSeparator().length());
            }

            return output.toString();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CommandExecutionException("读取命令输出时被中断", e);
        } catch (Exception e) {
            throw new CommandExecutionException("读取命令输出失败", e);
        }
    }

    /**
     * 处理退出码
     */
    private Integer processExitCode(Process process) {
        try {
            return process.waitFor();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CommandExecutionException("等待进程退出时被中断", e);
        }
    }

    /**
     * 读取错误流
     */
    private String readErrorStream(Process process) {
        try (BufferedReader errorReader = new BufferedReader(
                new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {

            StringBuilder errorOutput = new StringBuilder();
            String errorLine;
            while ((errorLine = errorReader.readLine()) != null) {
                errorOutput.append(errorLine).append(System.lineSeparator());
            }

            if (errorOutput.length() > 0) {
                errorOutput.setLength(errorOutput.length() - System.lineSeparator().length());
            }

            return errorOutput.toString();
        } catch (Exception e) {
            log.warn("读取错误流失败", e);
            return "";
        }
    }

    /**
     * 清理进程资源
     */
    private void cleanupProcess(Process process) {
        if (process != null) {
            try {
                if (process.isAlive()) {
                    process.destroy();
                    // 等待一小段时间，如果还没结束则强制终止
                    if (!process.waitFor(3, TimeUnit.SECONDS)) {
                        process.destroyForcibly();
                    }
                }
            } catch (Exception e) {
                log.warn("清理进程资源时发生异常", e);
            }
        }
    }

    /**
     * 关闭执行器
     */
    private void shutdownExecutor(ExecutorService executor) {
        if (executor != null && !executor.isShutdown()) {
            try {
                executor.shutdown();
                if (!executor.awaitTermination(3, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }


    // 可选的：添加一些便捷方法

    /**
     * 执行命令并检查是否成功（退出码为0）
     */
    public boolean execCommandCheckSuccess(String command) throws TimeoutException {
        Integer exitCode = execCommandGetInt(command);
        return exitCode != null && exitCode == 0;
    }

    /**
     * 执行命令并忽略错误，返回字符串结果（失败返回空字符串）
     */
    public String execCommandSilently(String command) {
        try {
            return execCommandGetStr(command);
        } catch (Exception e) {
            log.debug("执行命令失败（静默模式）: {}", command, e);
            return "";
        }
    }


    public String getK8SExecCommand(String podName, String namespace, String container, String command) {
        return StrUtil.format("kubectl exec {} -n {} -c {} -- sh -c \"{}\"",
                podName,
                namespace,
                container,
                command);
    }
}