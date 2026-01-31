package com.k8s.ai.domain.entity;


import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ArthasExecRequest {

    private String namespace;
    private String podName;
    private String containerName;
    private String command;
    private String step; // start启动，stop停止，execute执行
    private String type; // continuous持续输出，instant直接返回结果
    private String second; // continuous使用，超时秒数
}
