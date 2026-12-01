package com.example.gateway.repository;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.example.gateway.messaging.RespostaMessage;

@Repository
public class RespostaRepository {

    private final JdbcTemplate jdbcTemplate;

    public RespostaRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public void salvarPendente(RespostaMessage resposta) {
        LocalDateTime agora = LocalDateTime.now(ZoneOffset.UTC);
        try {
            jdbcTemplate.update("""
                    INSERT INTO respostas_pendentes
                        (correlation_id, user_id, texto, erro, created_at, expires_at)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """,
                    resposta.correlationId(),
                    resposta.userId(),
                    resposta.texto(),
                    resposta.erro(),
                    agora,
                    agora.plusHours(24));
        } catch (DuplicateKeyException duplicate) {
            Integer identicalRows = jdbcTemplate.queryForObject("""
                    SELECT COUNT(*)
                    FROM respostas_pendentes
                    WHERE correlation_id = ? AND user_id = ? AND texto = ? AND erro = ?
                    """,
                    Integer.class,
                    resposta.correlationId(),
                    resposta.userId(),
                    resposta.texto(),
                    resposta.erro());
            if (identicalRows == null || identicalRows != 1) {
                throw duplicate;
            }
        }
    }

    public List<RespostaMessage> buscarPendentes(String userId) {
        return jdbcTemplate.query("""
                SELECT correlation_id, user_id, texto, erro
                FROM respostas_pendentes
                WHERE user_id = ? AND expires_at > ?
                ORDER BY created_at, id
                """,
                (resultSet, rowNumber) -> new RespostaMessage(
                        resultSet.getString("correlation_id"),
                        resultSet.getString("user_id"),
                        resultSet.getString("texto"),
                        resultSet.getBoolean("erro")),
                userId,
                LocalDateTime.now(ZoneOffset.UTC));
    }

    @Transactional
    public boolean confirmarRecebimento(String userId, String correlationId) {
        return jdbcTemplate.update("""
                DELETE FROM respostas_pendentes
                WHERE user_id = ? AND correlation_id = ?
                """, userId, correlationId) > 0;
    }

    @Transactional
    public int removerExpiradas() {
        return jdbcTemplate.update("""
                DELETE FROM respostas_pendentes
                WHERE expires_at <= ?
                """, LocalDateTime.now(ZoneOffset.UTC));
    }
}
