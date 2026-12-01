import { API_URL } from "../utils/constants";

export async function confirmarRecebimento(correlationId, token) {
  const res = await fetch(
    `${API_URL}/api/respostas/${encodeURIComponent(correlationId)}/ack`,
    {
      method: "POST",
      headers: { Authorization: `Bearer ${token}` },
    }
  );

  if (!res.ok) {
    throw new Error(`Erro ao confirmar resposta (HTTP ${res.status})`);
  }
}
