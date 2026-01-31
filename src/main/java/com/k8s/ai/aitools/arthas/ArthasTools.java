package com.k8s.ai.aitools.arthas;

import cn.hutool.core.util.StrUtil;
import com.k8s.ai.domain.entity.ArthasExecRequest;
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
public class ArthasTools {

    private final ExecCLIUtils execCLIUtils;

    private static final String PodArthasPath = "/tmp/arthas";
    private static final String PodArthasJARPath = "/tmp/arthas/arthas-boot.jar";
    @Tool(description = ArthasDescription.START_ARTHAS_TOOL_DESCRIPTION)
    public String startArthas(ArthasExecRequest arthasExecRequest) {
        String namespace = arthasExecRequest.getNamespace();
        String podName = arthasExecRequest.getPodName();
        String container = arthasExecRequest.getContainerName();

        if (StrUtil.isBlank(namespace) || StrUtil.isBlank(podName) || StrUtil.isBlank(container)){
            return "参数错误：请传入Pod的命名空间、名称、容器名称";
        }else if (!"start".equals(arthasExecRequest.getStep())){
            return "执行顺序错误：step必须为start";
        }

        // 1 cp到目标容器里面
        String cpArthasCommand = StrUtil.format("kubectl cp {} {}/{}:/tmp/ -c {}",
                PodArthasPath,
                namespace,
                podName,
                container);
        try {
            if (execCLIUtils.execCommandCheckSuccess(cpArthasCommand)) {
                log.debug("成功将arthas-4.1.5.jar复制到" + arthasExecRequest.getPodName() + " 的/tmp/目录下");

                // 检测是否有java进程
                String jpsCommand = StrUtil.format("jps | grep jar | awk '{print \\$1}' | head -n 1");
                String javaPid = execCLIUtils.execCommandSilently(execCLIUtils.getK8SExecCommand(podName,namespace,container,jpsCommand));
                if (!StrUtil.isBlank(javaPid) && !StrUtil.equals(javaPid,"1")){
                    // 获取进程号
                    String arthasStartCommand = StrUtil.format("java -jar {} --target-ip 127.0.0.1 --telnet-port 3658 {} -c '{}'",
                            PodArthasJARPath,
                            javaPid,
                            arthasExecRequest.getCommand());
                    if (execCLIUtils.execCommandCheckSuccess(execCLIUtils.getK8SExecCommand(podName,namespace,container,arthasStartCommand))){
                        return "成功启动Arthas，请执行executeArthasCommand";
                    }else {
                        return "启动arthas失败，请使用其他方式检查";
                    }
                }else {
                    return "未能获取有效的Java进程ID或者进程ID为1，无法执行命令";
                }
            } else {
                return "复制arthas失败";
            }
        } catch (Exception e) {
            return "执行过程中发生异常: " + e.getMessage();
        }
    }

    @Tool(description = ArthasDescription.EXECUTE_ARTHAS_COMMAND_TOOL_DESCRIPTION)
    public String executeArthasCommand(ArthasExecRequest arthasExecRequest) {
        String namespace = arthasExecRequest.getNamespace();
        String podName = arthasExecRequest.getPodName();
        String container = arthasExecRequest.getContainerName();
        if (StrUtil.isBlank(namespace) || StrUtil.isBlank(podName) || StrUtil.isBlank(container)){
            return "参数错误：请传入Pod的命名空间、名称、容器名称";
        }else if (!"execute".equals(arthasExecRequest.getStep())){
            return "执行顺序错误：step必须为execute";
        }

        String arthasCommand = arthasExecRequest.getCommand();
        String type = arthasExecRequest.getType();
        try {
            // 先检测是否有java进程
            String jpsCommand = StrUtil.format("jps | grep jar | awk '{print \\$1}' | head -n 1");
            String javaPid = execCLIUtils.execCommandGetStr(execCLIUtils.getK8SExecCommand(podName,namespace,container,jpsCommand));

            if (!StrUtil.isBlank(javaPid) && !StrUtil.equals(javaPid,"1")){
                // 执行命令
                String arthasExecCommand;
                if (StrUtil.equals("continuous",type)){
                    arthasExecCommand = StrUtil.format("timeout {} java -jar {} --target-ip 127.0.0.1 --telnet-port 3658 {} -c '{}'",
                            arthasExecRequest.getSecond(),
                            PodArthasJARPath,
                            javaPid,
                            arthasCommand);
                }else {
                    arthasExecCommand = StrUtil.format("java -jar {} --target-ip 127.0.0.1 --telnet-port 3658 {} -c '{}'",
                            PodArthasJARPath,
                            javaPid,
                            arthasCommand);
                }

                String arthasExecResult = execCLIUtils.execCommandGetStr(execCLIUtils.getK8SExecCommand(podName,namespace,container,arthasExecCommand));
                log.debug("arthas执行结果如下：" + arthasExecResult);
                return "arthas执行结果如下：" + arthasExecResult;
            }else {
                return "未能获取有效的Java进程ID或者进程ID为1，无法执行命令";
            }
        } catch (Exception e) {
            return "执行过程中发生异常: " + e.getMessage();
        }
    }

    @Tool(description = ArthasDescription.STOP_ARTHAS_TOOL_DESCRIPTION)
    public String stopArthas(ArthasExecRequest arthasExecRequest) {
        String namespace = arthasExecRequest.getNamespace();
        String podName = arthasExecRequest.getPodName();
        String container = arthasExecRequest.getContainerName();

        if (StrUtil.isBlank(namespace) || StrUtil.isBlank(podName) || StrUtil.isBlank(container)){
            return "参数错误：请传入Pod的命名空间、名称、容器名称";
        }else if (!"stop".equals(arthasExecRequest.getStep())){
            return "执行顺序错误：step必须为stop";
        }

        try {
            // 先检测是否有java进程
            String jpsCommand = StrUtil.format("jps | grep jar | awk '{print \\$1}' | head -n 1");
            String javaPid = execCLIUtils.execCommandGetStr(execCLIUtils.getK8SExecCommand(podName,namespace,container,jpsCommand));

            if (!StrUtil.isBlank(javaPid) && !StrUtil.equals(javaPid,"1")){
                // 执行停止命令
                String arthasStopCommand = StrUtil.format("java -jar {} --target-ip 127.0.0.1 --telnet-port 3658 {} -c '{}'",
                        PodArthasJARPath,
                        javaPid,
                        arthasExecRequest.getCommand());
                String stopArthasCommand = execCLIUtils.getK8SExecCommand(podName, namespace, container, arthasStopCommand);
                if (execCLIUtils.execCommandCheckSuccess(stopArthasCommand)){
                    execCLIUtils.execCommandSilently(execCLIUtils.getK8SExecCommand(podName,namespace,container,StrUtil.format("rm -f {}",PodArthasPath)));
                    return "成功关闭Arthas";
                }else {
                    return StrUtil.format("关闭arthas失败，手动执行 {} 关闭命令",stopArthasCommand);
                }
            }else {
                return "未能获取有效的Java进程ID或者进程ID为1，无法执行命令";
            }
        } catch (Exception e) {
            return "执行过程中发生异常: " + e.getMessage();
        }
    }
}