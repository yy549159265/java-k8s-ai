package com.k8s.ai.domain.entity;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class AiRequest {

    /**
     * 会话ID
     */
    private String sessionId;

    /**
     * 用户IP
     */
    private String userIp;

    /**
     * 问题
     */
    @NotBlank(message = "问题内容不能为空")
    private String question;

    private String apiKey;

    private modelParam modelParam;

    /**
     * 会话信息
     */
    @Data
    @Builder
    // 参数
    public static class modelParam {
        @NotBlank(message = "模型名称不能为空")
        private String modelName;


        private Integer seed;
        private Double temperature;




    }
}
