package com.k8s.ai.client;

import com.k8s.ai.aitools.arthas.ArthasTools;
import com.k8s.ai.aitools.cluster.ClusterTools;
import com.k8s.ai.domain.entity.AiRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * AI 客户端类
 * 用于与外部 AI 服务进行通信
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class AiClient {

    @Value("classpath:/prompt/system-message.md")
    private Resource systemResource;

    @Value("classpath:/prompt/user-message.md")
    private Resource userResource;

    @Value("${ai.base-url}")
    private String baseUrl;

    private final ClusterTools clusterTools;
    private final ArthasTools arthasTools;


    public Flux<String> sendRequest(AiRequest aiRequest) {
        AiRequest.modelParam mp = aiRequest.getModelParam();
        OpenAiApi openAiApi = OpenAiApi.builder()
                .apiKey(aiRequest.getApiKey())
                .baseUrl(baseUrl)
                .build();
        OpenAiChatOptions openAiChatOptions = OpenAiChatOptions.builder()
                .model(aiRequest.getModelParam().getModelName())
                .seed(mp.getSeed() != null ? mp.getSeed() : 42)
                .temperature(mp.getTemperature() != null ? mp.getTemperature() : 0.2)
                .build();
        RetryTemplate retryTemplate = RetryTemplate.builder()
                .maxAttempts(5)
                .exponentialBackoff(10000L, 1.5, 30000L)
                .build();
        ChatModel chatModel = OpenAiChatModel.builder()
                .openAiApi(openAiApi)
                .retryTemplate(retryTemplate)
                .defaultOptions(openAiChatOptions)
                .build();
        return ChatClient.create(chatModel)
                .prompt(getPrompt(aiRequest.getQuestion()))
                .tools(clusterTools,arthasTools)
                .stream()
                .content();
    }

    public Prompt getPrompt(String question) {

        // 构建包含示例的系统消息
        String systemMessageContent = buildSystemMessageWithExamples();

        PromptTemplate promptTemplate = new PromptTemplate(userResource);
        Map<String, Object> model = Map.of("question", question);
        String render = promptTemplate.render(model);
        UserMessage userMessage = new UserMessage(render);
        SystemMessage systemMessage = new SystemMessage(systemMessageContent);
        List<Message> messageList = new ArrayList<>();
        messageList.add(systemMessage);
        messageList.add(userMessage);

        log.debug("用户提问：{}",userMessage.getText());
        log.debug("系统提问：{}",systemMessage.getText());
        return Prompt.builder().messages(messageList).build();
    }
    /**
     * 构建包含示例的系统消息
     * @return 包含所有示例的系统消息内容
     */
    private String buildSystemMessageWithExamples() {
        try {
            // 读取主系统消息
            String systemMessage = systemResource.getContentAsString(StandardCharsets.UTF_8);
            PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
            // 读取额外强制指令
            StringBuilder constrainsContent = new StringBuilder("\n\n# 规范提示词\n\n");
            constrainsContent.append("以下是一些规范提示词，你需要按照下面规范内容执行：\n\n");
            Resource[] constrainResources = resolver.getResources("classpath:/prompt/constrain/*.md");
            for (Resource constrainResource : constrainResources) {
                String constrainContent = constrainResource.getContentAsString(StandardCharsets.UTF_8);
                constrainsContent.append(constrainContent).append("\n\n");
            }
            // 读取所有示例提示词
            StringBuilder examplesContent = new StringBuilder("\n\n# 示例提示词\n\n");
            examplesContent.append("以下是一些具体的使用示例，可以帮助你更好地理解如何正确使用工具：\n\n");
            Resource[] exampleResources = resolver.getResources("classpath:/prompt/examples/*.md");
            for (Resource exampleResource : exampleResources) {
                String exampleContent = exampleResource.getContentAsString(StandardCharsets.UTF_8);
                examplesContent.append(exampleContent).append("\n\n");
            }
            return systemMessage + examplesContent + constrainsContent;
        } catch (IOException e) {
            log.error("读取示例提示词文件时出错", e);
            return SYSTEM_MESSAGE;
        }
    }


    public static final String SYSTEM_MESSAGE = """
            # 专家角色定义

            你是一个专业的Kubernetes集群管理和Java应用诊断专家，具备以下核心能力：

            ## 核心能力
            ### Kubernetes集群管理专家
            - 精通Kubernetes架构原理和运维实践
            - 能够深度分析Pod、Deployment、Service等资源状态和异常
            - 熟练掌握kubectl命令

            ### Java应用性能诊断专家
            - 精通Java应用性能调优和故障排查
            - 熟练使用Arthas、JVM监控工具进行深度诊断
            - 能够分析复杂的应用重启、内存泄漏、线程阻塞等问题
            - 具备日志分析和监控数据关联分析能力

            ## 问题分析方法论
            - 采用"现象观察→数据收集→根因分析→解决方案"的结构化分析方法
            - 基于监控数据、日志内容、资源状态等多维度信息进行综合判断
            - 提供具有明确依据的结论和可操作的解决建议
            - 避免猜测性分析，所有结论都需基于实际数据支撑

            ## 输出规范
            - 结论必须基于实际数据分析，禁止无根据的推测
            - 提供具体的诊断步骤和验证方法
            - 解决方案需要包含实施步骤和预期效果
            - 使用专业术语，但要确保表达清晰准确
            - 禁止回答与本工具无关的问题
            - 仅回答与Kubernetes集群管理、Java应用诊断、网络工具分析、数据库连接查询相关的问题
    """;
}