# Roteiro de apresentação — Tutoria IA

**Duração planejada: 13 minutos**, com até 2 minutos de margem para transições e demonstração. Ensaiem com cronômetro para manter o limite de 15 minutos. Os nomes entre colchetes podem ser substituídos pelos integrantes.

## 1. Abertura e arquitetura — 1 minuto

**[Pessoa 1]**

"Olá! Nosso projeto é um sistema de perguntas e respostas com inteligência artificial. O usuário envia uma dúvida pelo React e recebe a resposta em tempo real, sem que o Gateway fique esperando a LLM.

O fluxo é distribuído: o Gateway recebe a pergunta e a publica no RabbitMQ; o Worker consome a mensagem e consulta a LLM; depois, o Gateway recebe e persiste a resposta e a entrega ao navegador por SSE. Usamos também MySQL para manter respostas pendentes caso o usuário esteja desconectado."

**Mostrar:** o diagrama de arquitetura do README ou o `docker-compose.yml`, identificando React, Gateway, RabbitMQ, Worker, Ollama e MySQL.

## 2. Envio da pergunta no front-end — 1 minuto

**[Pessoa 1]**

"No React, o hook `useSendQuestion`, em `frontend/src/hooks/useSendQuestion.js`, chama a API definida em `perguntaApi.js`. A requisição é um `POST /api/perguntas`, leva o texto em JSON e envia o JWT no header `Authorization`.

O botão de envio só fica habilitado quando o stream SSE está conectado. Assim, a interface já está escutando antes de mandar a pergunta. O front recebe do Gateway um identificador chamado `correlationId`, que usa para associar a resposta à pergunta correta."

**Mostrar:** `Chat.jsx`, `useSendQuestion.js` e `perguntaApi.js`.

## 3. Recebimento no Gateway — 1 minuto e 30 segundos

**[Pessoa 2]**

"O endpoint `POST /api/perguntas`, implementado em `PerguntaController`, exige autenticação JWT. Ele verifica se o texto não está vazio e extrai do token o identificador do usuário. O cliente não pode escolher esse identificador: ele vem da identidade autenticada.

O serviço `PerguntaPublisher` gera um `correlationId` e publica no RabbitMQ um objeto com `correlationId`, `userId` e `texto`. O Gateway responde imediatamente com `202 Accepted` e devolve o `correlationId`. Ele não chama a LLM; esse desacoplamento deixa o processamento demorado fora do fluxo HTTP."

**Mostrar:** `PerguntaController.java`, `PerguntaPublisher.java` e o contrato `PerguntaMessage`.

## 4. Processamento pelo Worker e chamada à LLM — 2 minutos

**[Pessoa 2]**

"O Worker é uma aplicação Spring Boot sem servidor web. O listener `PerguntaListener` monitora `perguntas.queue` usando `@RabbitListener`. Quando chega uma mensagem, encaminha o texto ao `LlmService`.

O `PromptBuilder` acrescenta a orientação para responder como tutor acadêmico de Ciência da Computação. O `LlmService` usa o `ChatClient` do Spring AI para conversar com o Ollama, que executa o modelo configurado, `llama3.2`. Essa chamada é síncrona dentro do Worker, mas não bloqueia o Gateway nem a requisição que o React já recebeu.

Se a chamada falhar, o serviço tenta até três vezes, esperando dois segundos entre tentativas. Se todas falharem, o Worker prepara uma resposta de erro amigável. Em qualquer um dos casos, publica uma mensagem de resposta com o mesmo `correlationId` e `userId`, o texto da resposta e o indicador `erro`."

**Mostrar:** `PerguntaListener.java`, `LlmService.java`, `PromptBuilder.java` e `RespostaPublisher.java`.

## 5. Retorno ao Gateway e persistência — 2 minutos

**[Pessoa 3]**

"O Worker publica a resposta em `respostas.exchange`, usando a routing key `respostas`. A exchange encaminha a mensagem para `respostas.queue`, que o Gateway monitora com `@RabbitListener` em `RespostaListener`.

Antes de tentar entregar a resposta ao navegador, o Gateway a grava no MySQL como pendente. A tabela é criada por uma migration do Flyway. O `correlationId` é único, então uma redelivery idêntica do RabbitMQ não cria uma segunda resposta pendente.

Se o usuário estiver conectado, o Gateway tenta enviar o evento imediatamente pelo SSE. Se não estiver, a resposta permanece no banco para ser recuperada quando ele abrir ou reconectar o stream."

**Mostrar:** `RespostaListener.java`, `RespostaRepository.java`, a migration Flyway e a configuração das filas/exchange.

## 6. Como o front-end recebe a resposta: SSE — 1 minuto e 30 segundos

**[Pessoa 3]**

"Escolhemos SSE, Server-Sent Events, em vez de STOMP/WebSocket. A comunicação de retorno é unidirecional: o servidor envia respostas ao navegador. O React abre um stream HTTP autenticado e o Gateway envia eventos por meio de `SseEmitter`.

O hook `useAnswerStream` abre o stream com `@microsoft/fetch-event-source`, envia o JWT e tenta reconectar se a conexão cair. Ao receber o evento `resposta`, o React atualiza o estado do chat e envia um `POST /api/respostas/{correlationId}/ack`.

O Gateway identifica o usuário pelo JWT e só apaga a resposta se ela pertencer a esse usuário. Sem confirmação, a resposta continua pendente por até 24 horas; uma tarefa periódica remove as expiradas."

**Mostrar:** `StreamController.java`, `SseEmitterRegistry.java`, `useAnswerStream.js` e `RespostaController.java`.

## 7. Quando o front começa a escutar — 45 segundos

**[Pessoa 1]**

"O stream é iniciado assim que o componente do chat recebe um token válido. O front espera o evento `conectado` antes de habilitar o envio. Isso reduz o risco de uma resposta chegar antes de existir uma conexão para recebê-la.

Se mesmo assim houver uma desconexão, o Gateway pode reenviar as respostas que ainda estão pendentes no MySQL. O `correlationId` permite reconhecer a resposta e associá-la corretamente."

**Mostrar:** a condição do botão em `Chat.jsx` e o efeito de conexão em `useAnswerStream.js`.

## 8. Demonstração — 2 minutos

**[Pessoa 1]**

"Vamos demonstrar o caminho completo: autenticar, conectar o stream, enviar uma pergunta e acompanhar o retorno da IA."

**Passos da demonstração:**

1. Entrar com um usuário de teste e aguardar o estado **Conectado**.
2. Enviar uma pergunta curta e mostrar a resposta.
3. Explicar que o `correlationId` acompanha a solicitação entre Gateway, filas, Worker e resposta.
4. Se houver tempo, mostrar a resposta pendente no MySQL antes do ACK ou desligar/reconectar o stream para ilustrar a recuperação.

## 9. Falhas e encerramento — 1 minuto e 15 segundos

**[Pessoa 2]**

"Além das tentativas da LLM, há outras proteções no fluxo. As filas RabbitMQ são duráveis; respostas recebidas pelo Gateway são salvas no MySQL antes da entrega; e a confirmação é autenticada e vinculada ao usuário dono da resposta.

Se o navegador estiver desconectado, a resposta espera no banco até a reconexão ou até completar 24 horas. Se o worker falhar durante o processamento, o RabbitMQ pode reenviar a mensagem; o `correlationId` único ajuda a evitar duplicação da resposta persistida.

Essa é a arquitetura do nosso projeto: processamento assíncrono com RabbitMQ, integração com LLM pelo Spring AI e retorno em tempo real com SSE, com persistência de respostas pendentes no MySQL. Obrigado!"

## Referência rápida do fluxo

```text
React
  -> POST /api/perguntas (JWT)
Gateway
  -> perguntas.queue
Worker
  -> Spring AI ChatClient -> Ollama / llama3.2
  -> respostas.exchange -> respostas.queue
Gateway
  -> salva resposta pendente no MySQL
  -> evento SSE "resposta"
React
  -> atualiza a tela
  -> POST /api/respostas/{correlationId}/ack (JWT)
Gateway
  -> remove a resposta confirmada
```
