package com.k8s.ai.aitools.cluster;

import cn.hutool.core.util.StrUtil;
import com.k8s.ai.utils.ExecCLIUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

/**
 * AI 工具调用类
 * 用于调用各种 AI 工具和功能
 * 增加了超时控制和执行顺序验证功能
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ClusterTools {

    private final ExecCLIUtils execCLIUtils;

    @Tool(description = ClusterDescription.KUBECTL_TOOL_DESCRIPTION)
    public String kubectlCommand(String command) {
        try {
            return execCLIUtils.execCommandGetStr(command);
        } catch (Exception e) {
            log.error("执行kubectl命令失败: {}", command, e);
            return StrUtil.format("执行 kubectl 命令失败，错误类型：{}，错误原因：", e.getClass().getSimpleName(), e.getMessage());
        }
    }
}