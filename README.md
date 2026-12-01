# Tutoria IA: Sistema de Tutoria Assíncrono com IA

Sistema distribuído de perguntas e respostas em que o usuário envia uma dúvida por uma aplicação React e recebe a resposta de uma LLM em tempo real, sem que nenhuma parte do fluxo HTTP fique bloqueada esperando a IA.

Trabalho final da disciplina de Desenvolvimento Web (UFF).

**Integrantes:** _preencher com os nomes do grupo_

## Visão geral

```mermaid
flowchart LR
    R[React] -- "POST /api/perguntas (JWT)" --> G[Gateway<br/>Spring Boot]
    G -- publica --> PQ[(perguntas.queue)]
    PQ -- consome --> W[Worker<br/>Spring Boot + Spring AI]
    W -- chama --> L[LLM<br/>Ollama]
    W -- publica --> RX{{respostas.exchange}}
    RX --> RQ[(respostas.queue)]
    RQ -- "@RabbitListener" --> G
    G -- armazena pendente --> DB[(MySQL)]
    G -- "SSE /api/stream (JWT)" --> R
    R -- "POST /api/respostas/{id}/ack" --> G
```

1. O React envia a pergunta ao **Gateway** (`POST /api/perguntas`) com o token JWT.
2. O Gateway gera um `correlationId`, publica a pergunta em `perguntas.queue` e responde na hora com `202 Accepted`. Ele **não** chama a LLM.
3. O **Worker** consome a pergunta, monta o prompt de "tutor acadêmico", chama a LLM via Spring AI e publica a resposta em `respostas.exchange`.
4. A exchange roteia a mensagem para `respostas.queue`, que o Gateway escuta com `@RabbitListener`.
5. O Gateway salva a resposta pendente no MySQL e tenta enviá-la pela conexão **SSE** (`GET /api/stream`).
6. O React atualiza a tela e confirma o recebimento com `POST /api/respostas/{correlationId}/ack`; então o Gateway remove a resposta do MySQL.

## Tecnologias

| Camada | Tecnologia |
|---|---|
| Front-end | React 19, Vite, Tailwind CSS 4, `@microsoft/fetch-event-source` |
| Gateway | Spring Boot 4.2, Spring Web MVC, Spring Security (OAuth2 Resource Server / JWT), Spring AMQP |
| Persistência | MySQL 8.4, Spring JDBC, Flyway |
| Worker | Spring Boot 4.2 (sem Tomcat), Spring AMQP, Spring AI 2.1 (Ollama) |
| Broker | RabbitMQ 3 (com painel de gestão) |
| LLM | Ollama com o modelo `llama3.2` |
| Infra local | Docker Compose |

## Estrutura do repositório

```
tutoria-ia/
├── docker-compose.yml          # RabbitMQ e Ollama
├── gateway/                    # API HTTP, JWT, publica perguntas e entrega respostas por SSE
│   └── src/main/java/com/example/gateway/
│       ├── config/             # RabbitConfig, SecurityConfig (CORS + JWT)
│       ├── controller/         # AuthController, PerguntaController, StreamController
│       ├── dto/                # corpos de requisição e resposta HTTP
│       ├── messaging/          # contratos das mensagens (PerguntaMessage, RespostaMessage)
│       ├── repository/         # persistência de respostas pendentes no MySQL
│       ├── security/           # JwtConfig, JwtService, UsuarioStore
│       └── service/            # PerguntaPublisher, RespostaListener, SseEmitterRegistry
│   └── src/main/resources/db/migration/ # migrations Flyway
├── worker/                     # consome perguntas, chama a LLM, publica respostas
│   └── src/main/java/br/edu/tutoria/worker/
│       ├── config/             # RabbitConfig
│       ├── listener/           # PerguntaListener
│       ├── messaging/          # PerguntaMessage, RespostaMessage
│       └── service/            # LlmService (retry), PromptBuilder, RespostaPublisher
└── frontend/                   # aplicação React
    └── src/
        ├── api/                # authApi, perguntaApi
        ├── hooks/              # useSendQuestion, useAnswerStream
        ├── components/         # LoginForm
        ├── App.jsx             # decide entre login e chat
        └── Chat.jsx            # tela do chat
```

## Pré-requisitos

- **Java 21** (`java -version`)
- **Node.js 18 ou superior** (`node -v`)
- **Docker Desktop** aberto e rodando (`docker info`)
- **Git**

O Maven não precisa estar instalado: cada projeto Spring inclui o wrapper (`mvnw` / `mvnw.cmd`).

## Como executar tudo com Docker Compose

Na raiz do projeto:

```bash
docker compose up --build
```

O Compose sobe RabbitMQ, MySQL, Ollama, Gateway, Worker e front-end. Na primeira execução, o serviço `ollama-init` baixa automaticamente o modelo `llama3.2`; esse download pode levar alguns minutos e exige vários GB de espaço. O Flyway cria a tabela de respostas automaticamente.

- Front-end: http://localhost:5173
- API do Gateway: http://localhost:8080
- Painel do RabbitMQ: http://localhost:15672
- MySQL: `localhost:3306` (banco `tutoria`)
- Ollama: http://localhost:11434

Para encerrar, use `Ctrl+C` e depois `docker compose down`. Os dados do RabbitMQ, MySQL e os modelos do Ollama ficam nos volumes nomeados e são preservados. O modelo pode ser alterado definindo `OLLAMA_MODEL`; credenciais do RabbitMQ/MySQL e segredo JWT também podem ser sobrescritos por `RABBITMQ_USER`, `RABBITMQ_PASSWORD`, `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD` e `JWT_SECRET`.

## Execução manual (fora do Docker Compose)

Use um terminal para cada processo. Os comandos abaixo são para o PowerShell do Windows. No Linux ou macOS, troque `.\mvnw.cmd` por `./mvnw`.

### 1. Clonar o repositório

```powershell
git clone https://github.com/Marcosvsnascimento/tutoria-ia.git
cd tutoria-ia
```

### 2. Subir o RabbitMQ e o Ollama

```powershell
docker compose up -d rabbitmq mysql ollama
docker compose exec ollama ollama pull llama3.2
```

O download do modelo é feito uma vez e pesa alguns GB. Em computadores mais fracos, use um modelo menor (por exemplo `llama3.2:1b`) e ajuste `spring.ai.ollama.chat.options.model` em `worker/src/main/resources/application.yml`.

- Painel do RabbitMQ: http://localhost:15672 (usuário `tutoria`, senha `tutoria-dev-password`)
- API do Ollama: http://localhost:11434

### 3. Subir o Worker

```powershell
cd worker
.\mvnw.cmd spring-boot:run
```

Aguarde o log `Started WorkerApplication`. As filas `perguntas.queue` e `respostas.queue` serão criadas e aparecem no painel do RabbitMQ.

### 4. Subir o Gateway (outro terminal)

```powershell
cd gateway
.\mvnw.cmd spring-boot:run
```

Aguarde `Started GatewayApplication`. A API fica em http://localhost:8080.

### 5. Subir o front-end (outro terminal)

```powershell
cd frontend
npm install
npm run dev
```

Abra http://localhost:5173.

### 6. Usar

1. Entre com um dos usuários de teste abaixo.
2. Espere o selo ficar verde (**Conectado**). Isso indica que o stream SSE está aberto.
3. Faça uma pergunta. Aparece "Pensando..." e, alguns segundos depois, a resposta da IA.

Para ver o isolamento entre usuários, abra uma **janela anônima** e entre com outro usuário.

## Usuários de teste

Os usuários ficam fixos em memória (`UsuarioStore`), apenas para o trabalho.

| Usuário | Senha |
|---|---|
| `aluno1` | `senha1` |
| `aluno2` | `senha2` |
| `aluno3` | `senha3` |
| `aluno4` | `senha4` |

## API do Gateway

| Método | Rota | Autenticação | Descrição |
|---|---|---|---|
| `POST` | `/api/auth/login` | pública | Recebe `{ "usuario", "senha" }` e devolve `{ "token", "usuario" }`. Retorna `401` se as credenciais forem inválidas. |
| `POST` | `/api/perguntas` | JWT | Recebe `{ "texto" }`, publica em `perguntas.queue` e devolve `202` com `{ "correlationId" }`. |
| `GET` | `/api/stream` | JWT | Abre o stream SSE do usuário autenticado. |
| `POST` | `/api/respostas/{correlationId}/ack` | JWT | Confirma o recebimento da resposta do próprio usuário e a remove do MySQL. Retorna `204`, mesmo se já tiver sido removida. |

Eventos enviados em `/api/stream`:

- `conectado` (dado `ok`): confirma que a conexão foi aberta.
- `resposta` (dado JSON): `{ "correlationId", "userId", "texto", "erro" }`.

Respostas não confirmadas ficam no MySQL por até 24 horas e são reenviadas quando o usuário abre ou reconecta o stream. Uma confirmação só pode remover uma resposta pertencente ao usuário autenticado.

Todas as rotas protegidas exigem o header `Authorization: Bearer <token>`.

## Contrato das mensagens (RabbitMQ)

Mensagens em JSON, persistentes, em filas duráveis.

```json
// perguntas.queue
{ "correlationId": "uuid", "userId": "aluno1", "texto": "O que é escopo?" }

// respostas.queue
{ "correlationId": "uuid", "userId": "aluno1", "texto": "...resposta...", "erro": false }
```

Topologia:

- A pergunta é publicada direto em `perguntas.queue` (exchange padrão).
- O Worker publica em `respostas.exchange` (direct, routing key `respostas`), que está ligada a `respostas.queue`.

## Decisões de projeto

- **SSE em vez de STOMP/WebSocket.** O fluxo de volta é unidirecional (só o servidor envia dados), então o SSE atende com menos configuração: não exige plugin STOMP no RabbitMQ nem autenticação no broker. O front continua sem se conectar diretamente ao RabbitMQ.
- **Uma conexão SSE por usuário.** O `SseEmitterRegistry` guarda um `SseEmitter` por `userId` e o mantém aberto entre perguntas, para não reconectar a cada resposta. Por isso o emitter não é fechado com `complete()` após cada mensagem. Se o usuário reconectar, a conexão antiga é substituída.
- **JWT.** O Gateway valida o token (HS256) e usa o `subject` como `userId`. É o que vincula o stream e as perguntas ao usuário autenticado e impede que alguém leia a resposta de outro. Como o `EventSource` nativo não envia headers, o front usa `@microsoft/fetch-event-source`.
- **Front só envia depois de conectar.** O botão **Enviar** fica desabilitado até o evento `conectado` chegar, para nenhuma resposta ser perdida. As respostas são guardadas por `correlationId`, então não há problema se uma delas chegar antes de o `POST` terminar de retornar.
- **Worker sem servidor web.** O projeto não tem `spring-boot-starter-web` e usa `web-application-type: none`.
- **Jackson dos dois lados.** O `JacksonJsonMessageConverter` (Jackson 3, usado no Spring Boot 4) está configurado no Gateway e no Worker com `TypePrecedence.INFERRED`, para cada lado desserializar para a própria classe, mesmo com pacotes diferentes.

## Resiliência e fluxos de falha

| Situação | Comportamento |
|---|---|
| LLM falha ou atinge rate limit | O Worker tenta até 3 vezes, esperando 2 s entre as tentativas (`LlmService`). |
| Tentativas esgotadas | O Worker publica uma resposta com `erro=true` e uma mensagem amigável; o front mostra a bolha em vermelho. |
| Worker fora do ar | As perguntas ficam em `perguntas.queue` (durável) e são processadas quando o Worker volta. |
| Mensagem em processamento quando o Worker cai | Sem ack, o RabbitMQ reentrega a mensagem. |
| Usuário desconectado quando a resposta chega | O Gateway mantém a resposta no MySQL e a envia quando o usuário reconectar. |
| Front-end não confirma a resposta | Ela permanece no MySQL até a confirmação ou até expirar após 24 horas. |
| Token ausente, inválido ou expirado | O Gateway responde `401`. |
| Conexão SSE cai | O `fetch-event-source` tenta reconectar sozinho. |

### Como testar as falhas

- **LLM fora do ar:** `docker compose stop ollama`, envie uma pergunta e acompanhe no log do Worker as tentativas; depois `docker compose start ollama`.
- **Worker parado:** pare o Worker (Ctrl+C), envie uma pergunta e veja 1 mensagem pronta em `perguntas.queue` no painel; suba o Worker e a resposta chega sozinha.

## Testando o backend sem o front (PowerShell)

```powershell
# login
$r = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/auth/login `
  -ContentType "application/json" -Body '{"usuario":"aluno1","senha":"senha1"}'

# abrir o stream em outro terminal (substitua <token>)
curl.exe -N -H "Authorization: Bearer <token>" http://localhost:8080/api/stream

# enviar uma pergunta
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/perguntas `
  -Headers @{ Authorization = "Bearer $($r.token)" } `
  -ContentType "application/json" -Body '{"texto":"O que e escopo?"}'
```

> No Windows PowerShell 5, o `Invoke-RestMethod` não envia o corpo em UTF-8 e acentos podem causar `400`. Nos testes manuais, escreva sem acento ou converta o corpo com `[System.Text.Encoding]::UTF8.GetBytes(...)`. No navegador isso não acontece.

## Problemas comuns

- **`failed to connect to the docker API`:** o Docker Desktop não está aberto.
- **Selo fica em "Conectando...":** confira se o Gateway está no ar e se o token foi gerado; abra o F12 → Network e veja o status da requisição `stream` (`401` indica token inválido; erro de CORS indica Gateway desatualizado).
- **Tela de login não avança:** verifique se o Gateway está rodando em `http://localhost:8080`.
- **Worker não responde:** confira se o modelo foi baixado (`docker compose exec ollama ollama list`).
- **`PRECONDITION_FAILED` no RabbitMQ:** uma fila foi redeclarada com propriedades diferentes. Mantenha o `RabbitConfig` igual nos dois projetos ou apague a fila no painel.

## Limitações conhecidas

- Os usuários são fixos em memória, sem cadastro nem banco de dados.
- O token JWT fica só em memória no front: recarregar a página exige novo login.
- Respostas não confirmadas expiram após 24 horas; o histórico completo do chat não é persistido.
- O segredo do JWT tem um valor padrão para desenvolvimento. Em produção, defina a variável de ambiente `JWT_SECRET` com pelo menos 32 caracteres.
- Se o token expirar com o chat aberto, o stream tenta reconectar sem parar em vez de levar o usuário de volta ao login.