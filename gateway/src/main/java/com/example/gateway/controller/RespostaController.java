package com.example.gateway.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.gateway.repository.RespostaRepository;

@RestController
@RequestMapping("/api/respostas")
public class RespostaController {

    private final RespostaRepository repository;

    public RespostaController(RespostaRepository repository) {
        this.repository = repository;
    }

    @PostMapping("/{correlationId}/ack")
    public ResponseEntity<Void> confirmarRecebimento(
            @PathVariable String correlationId,
            @AuthenticationPrincipal Jwt jwt) {
        repository.confirmarRecebimento(jwt.getSubject(), correlationId);
        return ResponseEntity.noContent().build();
    }
}
