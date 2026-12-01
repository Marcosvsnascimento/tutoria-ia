import { useEffect, useRef, useState } from "react";
import { fetchEventSource } from "@microsoft/fetch-event-source";
import { API_URL } from "../utils/constants";
import { confirmarRecebimento } from "../api/respostaApi";

export function useAnswerStream(token, onResposta) {
  const [conectado, setConectado] = useState(false);

  // guarda o callback mais recente sem reabrir a conexão a cada render
  const callbackRef = useRef(onResposta);
  useEffect(() => {
    callbackRef.current = onResposta;
  }, [onResposta]);

  useEffect(() => {
    if (!token) return;
    const controller = new AbortController();

    fetchEventSource(`${API_URL}/api/stream`, {
      signal: controller.signal,
      headers: { Authorization: `Bearer ${token}` },
      openWhenHidden: true,
      onopen: async (res) => {
        if (!res.ok) {
          throw new Error(`Falha ao abrir stream (HTTP ${res.status})`);
        }
      },
      onmessage: (ev) => {
        if (ev.event === "conectado") {
          setConectado(true);
        } else if (ev.event === "resposta") {
          const resposta = JSON.parse(ev.data);
          callbackRef.current(resposta);
          confirmarRecebimento(resposta.correlationId, token).catch((err) => {
            console.warn("Falha ao confirmar recebimento da resposta:", err);
          });
        }
      },
      onclose: () => setConectado(false),
      onerror: (err) => {
        setConectado(false);
        console.warn("Erro no stream, tentando reconectar...", err);
      },
    });

    return () => controller.abort();
  }, [token]);

  return { conectado };
}