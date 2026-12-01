import { useState, useCallback } from "react";
import { useSendQuestion } from "./hooks/useSendQuestion";
import { useAnswerStream } from "./hooks/useAnswerStream";

export default function Chat({ token, usuario }) {
  const [texto, setTexto] = useState("");
  const [perguntas, setPerguntas] = useState([]); // [{ correlationId, texto }]
  const [respostas, setRespostas] = useState({}); // { [correlationId]: { texto, erro } }

  const onResposta = useCallback((r) => {
    setRespostas((prev) => ({
      ...prev,
      [r.correlationId]: { texto: r.texto, erro: r.erro },
    }));
  }, []);

  const { conectado } = useAnswerStream(token, onResposta);
  const { enviar, enviando, erro } = useSendQuestion(token);
  const correlationIdsConhecidos = new Set(
    perguntas.map((pergunta) => pergunta.correlationId)
  );

  async function handleSubmit(e) {
    e.preventDefault();
    const t = texto.trim();
    if (!t) return;
    const correlationId = await enviar(t);
    if (correlationId) {
      setPerguntas((prev) => [...prev, { correlationId, texto: t }]);
      setTexto("");
    }
  }

  return (
    <div className="mx-auto flex h-screen max-w-3xl flex-col font-sans">
      <header className="flex items-center justify-between border-b border-gray-200 px-4 py-3">
        <h1 className="text-lg font-semibold">Tutor com IA</h1>
        <div className="flex items-center gap-3">
          <span className="text-sm text-gray-600">{usuario}</span>
          <span
            className={`rounded-full px-3 py-0.5 text-xs ${
              conectado
                ? "bg-green-100 text-green-700"
                : "bg-red-100 text-red-700"
            }`}
          >
            {conectado ? "Conectado" : "Conectando..."}
          </span>
        </div>
      </header>

      <main className="flex flex-1 flex-col gap-4 overflow-y-auto p-4">
        {perguntas.length === 0 && (
          <p className="mt-10 text-center text-gray-400">
            Faça uma pergunta para começar.
          </p>
        )}
        {perguntas.map((p) => {
          const r = respostas[p.correlationId];
          return (
            <div key={p.correlationId} className="flex flex-col gap-2">
              <div className="max-w-[85%] self-end whitespace-pre-wrap rounded-xl bg-blue-600 px-4 py-2 text-white">
                {p.texto}
              </div>
              <div
                className={`max-w-[85%] self-start whitespace-pre-wrap rounded-xl px-4 py-2 ${
                  r?.erro
                    ? "bg-red-100 text-red-700"
                    : "bg-gray-100 text-gray-800"
                }`}
              >
                {r ? r.texto : "Pensando..."}
              </div>
            </div>
          );
        })}
        {Object.entries(respostas)
          .filter(([correlationId]) => !correlationIdsConhecidos.has(correlationId))
          .map(([correlationId, resposta]) => (
            <div
              key={correlationId}
              className="max-w-[85%] self-start whitespace-pre-wrap rounded-xl bg-gray-100 px-4 py-2 text-gray-800"
            >
              Resposta recuperada: {resposta.texto}
            </div>
          ))}
      </main>

      {erro && <p className="px-4 text-sm text-red-700">{erro}</p>}

      <form
        onSubmit={handleSubmit}
        className="flex gap-2 border-t border-gray-200 p-3"
      >
        <input
          value={texto}
          onChange={(e) => setTexto(e.target.value)}
          placeholder="Digite sua dúvida..."
          disabled={enviando}
          className="flex-1 rounded-lg border border-gray-300 px-3 py-2 focus:outline-none focus:ring-2 focus:ring-blue-500"
        />
        <button
          type="submit"
          disabled={enviando || !conectado}
          className="rounded-lg bg-blue-600 px-5 py-2 text-white hover:bg-blue-700 disabled:cursor-not-allowed disabled:bg-blue-300"
        >
          {enviando ? "Enviando..." : "Enviar"}
        </button>
      </form>
    </div>
  );
}
