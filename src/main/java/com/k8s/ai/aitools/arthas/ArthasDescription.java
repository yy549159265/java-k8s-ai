package com.k8s.ai.aitools.arthas;

public class ArthasDescription {


    /**
     * 启动Arthas工具描述
     */
    public static final String START_ARTHAS_TOOL_DESCRIPTION =
            """
            ## 工具介绍：启动Arthas诊断工具。
            
            ## 使用场景：
            - 初始化Arthas诊断环境
            - 准备对Java应用进行性能分析
            
            ## 参数说明：
            - step="start"
            - command="start"
            
            ## 注意事项：
            - 需要传入Pod的命名空间、名称、容器名称
            - 必须先执行该工具启动Arthas后，才能执行其他Arthas命令
            - 进程号如果是1，禁止执行其他Arthas命令，直接执行stopArthas
            
            ## 必须执行：
            - 内部抛出`TimeoutException`异常，说明工具调用超时程序自动重试3次，禁止结束对话
            - 内部抛出`CommandExecutionException`异常，说明本次工具调用失败禁止重试
            - 如果该步骤不是最后一步，禁止结束本次对话
            - 严格按照调用示例构建请求Json格式
            
            ## 调用示例：
            {"podName": "example-pod", "namespace": "default", "containerName": "app-container"}
            """;

    /**
     * 执行Arthas命令工具描述
     */
    public static final String EXECUTE_ARTHAS_COMMAND_TOOL_DESCRIPTION = """
            用于在已启动Arthas的Kubernetes Pod中执行具体的Arthas诊断命令。
            
            ## 使用场景：
            - 分析Java应用性能问题
            - 诊断内存泄漏问题
            - 查看线程状态和死锁情况
            - 监控GC活动
            - 实时监控方法执行情况
            
            ## 参数说明：
            - type: 命令类型，可选值为"continuous" 或"instant"
              1. instant类型 - 直接返回结果的命令（如thread、memory、dashboard、jvm等）
              2. continuous类型 - 持续输出的命令（如monitor、trace、watch、tt、profiler等）
            - second:
              1. type="continuous"，second设置1-20
              2. type="instant"，second="0"
            - step="start"
            
            ## 注意事项：
            - 根据调用需求，可以多次调用Arthas命令工具传入不同指令辅助检查
            
            
            ## 必须执行：
            - 内部抛出`TimeoutException`异常，说明工具调用超时程序自动重试3次，禁止结束对话
            - 内部抛出`CommandExecutionException`异常，说明本次工具调用失败禁止重试
            - 如果该步骤不是最后一步，禁止结束本次对话
            - 严格按照调用示例构建请求Json格式
            - 如果本次是最后一次调用executeArthasCommand工具，那么必须再次调用stopArthas工具关闭Arthas以释放资源
            
            ## 调用示例：
            {"podName": "example-pod", "namespace": "default", "containerName": "app-container", "command": "dashboard", "type": "instant", "second": "0"}
            {"podName": "example-pod", "namespace": "default", "containerName": "app-container", "command": "trace com.example.Test test", "type": "continuous", "second": "30"}
            """;

    /**
     * 关闭Arthas工具描述
     */
    public static final String STOP_ARTHAS_TOOL_DESCRIPTION = """
            用于在Kubernetes Pod中关闭已启动的Arthas诊断工具，释放相关资源。
            
            ## 使用场景：
            - 完成Arthas诊断后清理资源
            - 结束Arthas会话
            
            ## 参数说明：
            - step="stop"
            - command="stop"
            
            ## 注意事项：
            - 应在完成所有Arthas诊断命令后调用
            - 需要传入Pod的命名空间、名称、容器名称
            
            ## 必须执行：
            - 内部抛出`TimeoutException`异常，说明工具调用超时程序自动重试3次，禁止结束对话
            - 内部抛出`CommandExecutionException`异常，说明本次工具调用失败禁止重试
            - 如果该步骤不是最后一步，禁止结束本次对话
            - 严格按照调用示例构建请求Json格式
            ## 调用示例：
            {"podName": "example-pod", "namespace": "default", "containerName": "app-container"}
            """;
}
