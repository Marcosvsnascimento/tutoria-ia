package com.example.gateway.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.example.gateway.config.RabbitConfig;
import com.example.gateway.messaging.RespostaMessage;
import com.example.gateway.repository.RespostaRepository;

@Component
public class RespostaListener {

    private static final Logger log = LoggerFactory.getLogger(RespostaListener.class);

    private final SseEmitterRegistry registry;
    private final RespostaRepository repository;

    public RespostaListener(SseEmitterRegistry registry, RespostaRepository repository) {
        this.registry = registry;
        this.repository = repository;
    }

    @RabbitListener(queues = RabbitConfig.RESPOSTAS_QUEUE)
    public void receber(RespostaMessage resposta) {
        log.info("Resposta recebida [{}] para o usuário {}", resposta.correlationId(), resposta.userId());
        repository.salvarPendente(resposta);
        boolean entregue = registry.enviar(resposta.userId(), "resposta", resposta);
        if (!entregue) {
            log.info("Resposta [{}] mantida no MySQL até o usuário {} reconectar",
                    resposta.correlationId(), resposta.userId());
        }
    }
}