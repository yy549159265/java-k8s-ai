package com.k8s.ai.aitools.cluster;

public class ClusterDescription {

    public static final String KUBECTL_TOOL_DESCRIPTION =
            """
            ## 工具介绍：执行 kubectl 任何命令
           
            ## 使用场景：
            - 获取资源信息（get）
            - 查看资源详细信息（describe）
            - 获取容器日志（logs）
            
            ## 注意事项：
            - 仅限查询操作，严禁执行任何删除，修改，增加等命令
            - 命令执行结果会原样返回给用户
            
            ## 必须执行：
            - 内部抛出`TimeoutException`异常，说明工具调用超时程序自动重试3次，禁止结束对话
            - 内部抛出`CommandExecutionException`异常，说明本次工具调用失败禁止重试
            - 如果该步骤不是最后一步，禁止结束本次对话
            - 严格按照调用示例构建请求Json格式
            
            ## 调用示例：
            {"command": "kubectl get pods --all-namespaces"}
            """;

}
