package com.example.gateway.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.example.gateway.repository.RespostaRepository;

@Component
public class RespostaCleanupTask {

    private static final Logger log = LoggerFactory.getLogger(RespostaCleanupTask.class);

    private final RespostaRepository repository;

    public RespostaCleanupTask(RespostaRepository repository) {
        this.repository = repository;
    }

    @Scheduled(fixedDelay = 60_000L)
    public void removerRespostasExpiradas() {
        int removidas = repository.removerExpiradas();
        if (removidas > 0) {
            log.info("{} respostas expiradas removidas", removidas);
        }
    }
}
