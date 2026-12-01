package com.example.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.example.gateway.messaging.RespostaMessage;
import com.example.gateway.repository.RespostaRepository;

@SpringBootTest
class GatewayApplicationTests {

	@Autowired
	private RespostaRepository respostas;

	@Test
	void contextLoads() {
	}

	@Test
	void pendingAnswerIsScopedToItsUserAndDeletedAfterAcknowledgment() {
		RespostaMessage resposta = new RespostaMessage(
				UUID.randomUUID().toString(), "aluno-teste", "Resposta de teste", false);

		respostas.salvarPendente(resposta);
		respostas.salvarPendente(resposta);

		assertEquals(List.of(resposta), respostas.buscarPendentes("aluno-teste"));
		assertFalse(respostas.confirmarRecebimento("outro-usuario", resposta.correlationId()));
		assertTrue(respostas.confirmarRecebimento("aluno-teste", resposta.correlationId()));
		assertTrue(respostas.buscarPendentes("aluno-teste").isEmpty());
	}

}
