package com.k8s.ai.controller;


import com.k8s.ai.domain.entity.AiRequest;
import com.k8s.ai.service.K8SAIService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/ai")
public class K8SAIController {
    @Autowired
    private K8SAIService k8SAIService;


    @PostMapping(value = "/ask",produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter askQuestion(@Valid @RequestBody AiRequest aiRequest, HttpServletRequest httpRequest) {
        SseEmitter emitter = new SseEmitter(Long.MAX_VALUE);
        k8SAIService.askQuestion(emitter, aiRequest, httpRequest);
        return emitter;
    }


}