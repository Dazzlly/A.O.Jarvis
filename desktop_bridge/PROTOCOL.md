# A.O.Jarvis Desktop ↔ Android LAN Bridge Protocol (v2)

A porta interna configurável (padrão `TCP 8765`, faixa `1024–65535`) expõe uma API JSON sobre HTTP/1.1 + **Server-Sent Events (SSE)** compatível com qualquer linguagem no Desktop/Notebook (**Python, Node.js/TypeScript, Go, Rust, C#**).

## Descoberta Automática na Rede Local (mDNS / DNS-SD)
- Tipo de serviço: `_aojarvis._tcp.`
- Nome: `AOJarvis-Android`
- TXT records: `protocol=2`, `app=aojarvis`, `auth=hmac-sha256` (nenhum token é divulgado via mDNS).

## Fluxo de Autenticação Segura (HMAC-SHA256)
1. `POST /v1/pair/challenge` → retorna `challenge_id`, `nonce` (válido por 60s).
2. No Desktop, calcule `HMAC-SHA256(key=pairing_token, msg="<challenge_id>:<nonce>:<device_id>:<unix_ts_sec>")`.
3. `POST /v1/pair/verify` com `{ challenge_id, device_id, device_name, timestamp, signature }` → retorna `session_token` exclusivo (256 bits).
4. Envie `Authorization: Bearer <session_token>` nas chamadas subsequentes.

## Rotas Disponíveis
| Método | Rota | Função |
| --- | --- | --- |
| `GET` | `/health` | Verificação mínima de disponibilidade e versão do protocolo |
| `POST` | `/v1/pair/challenge` | Gera desafio criptográfico de uso único |
| `POST` | `/v1/pair/verify` | Valida HMAC-SHA256 e emite `session_token` |
| `GET` | `/v1/status` | Status do aparelho, motores ativos, peers pareados e fila pendente |
| `GET` | `/v1/events` | Stream SSE persistente (heartbeats 15s) para comandos Celular → PC e eventos em tempo real |
| `POST` | `/v1/commands/dispatch` | Comandos unilaterais PC → Celular (`prompt`, `speak`, `pause`, `resume`, `new_session`, `ping`) |
| `GET` | `/v1/commands/outbox` | Busca comandos pendentes enviados unilateralmente pelo Celular → PC |
| `POST` | `/v1/commands/ack` | Confirma recebimento/execução de comando (`{"command_id": "..."}`) |
| `GET` | `/v1/sync/pull?since=<ms>` | Puxa sessões, mensagens recentes, memórias e comandos do celular |
| `POST` | `/v1/sync/push` | Envia memórias, comandos ou notas do Desktop para o Room local do celular |

## Segurança Implementada
- Comparação em tempo constante (`MessageDigest.isEqual`) para tokens e assinaturas HMAC.
- Proteção contra replay (nonce de uso único + janela de ±120s).
- Rate-limiting por IP (HTTP 429 após 10 falhas em 60s).
- Validação estrita RFC1918 para `callback_url` (anti-SSRF) e ausência de CORS curinga.

---

# Preparação para a versão PC (v3, Upd-Friday)

Objetivo: quando a versão desktop do Jarvis existir, ela entra na mesma
ponte sem retrabalho. Dois sentidos, mesmo contrato:

| Sentido | Servidor | Cliente | Estado |
| --- | --- | --- | --- |
| PC → Celular | Android (`LocalNetworkTriggerServer`, porta 8765) | `jarvis_desktop_client.py` ou a futura versão PC | **Funcionando (v2)** |
| Celular → PC | Futura versão PC (mesmas rotas abaixo) | Android (`HttpDesktopBridgeClient`, interface `DesktopBridgeClient`) | **Cliente pronto; aguardando o servidor PC** |

## Negociação de capacidades (v3)
No `POST /v1/pair/verify`, o cliente anuncia `capabilities: string[]`
(ex.: `prompt`, `speak`, `notify`, `sync`, `events_sse`, `ondevice_llm`,
`device_tools`, `notifications_read`). O servidor responde com as suas em
`capabilities` e `protocol_version`. Quem não entender um campo, ignora —
compatibilidade para frente é obrigatória.

## Schemas de mensagem (JSON)

Comando (`POST /v1/commands/dispatch`):
```json
{ "command_id": "opcional-idempotente", "action": "prompt|speak|ping|open_url|clipboard|notify|sync_hint|custom",
  "payload": { "text": "..." } }
```
Resposta: `{ "success": true, "message": "...", "payload": { } }`

Evento SSE (`GET /v1/events`, `event:` + `data:`):
```json
{ "id": "...", "type": "desktop_command|voice_transcript|assistant_reply|sync_updated|peer_paired",
  "payload": { }, "timestamp_ms": 0 }
```
Heartbeat a cada 15s (`: ping`). Cliente reconecta com backoff e usa o
último `id` recebido para não duplicar comandos (idempotência por `command_id`).

## Sincronização
- `GET /v1/sync/pull?since=<epoch_ms>` → `{ "sessions": [], "messages": [], "memories": [], "commands": [], "server_time_ms": 0 }`
- `POST /v1/sync/push` com o mesmo formato parcial. Conflito: vence o
  `updated_at_ms` maior; exclusões viajam como `{ "id": "...", "deleted": true, "updated_at_ms": 0 }`.
- Segredos (chaves de API, tokens) NUNCA sincronizam.

## Descoberta e pareamento (resumo operacional)
1. PC e celular na mesma LAN; descoberta mDNS `_aojarvis._tcp.` (TXT sem token).
2. Token de pareamento exibido no aparelho servidor; o cliente prova posse
   via HMAC-SHA256 (challenge de uso único, janela ±120s, rate-limit por IP).
3. `session_token` de 256 bits por par de aparelhos; revogável no servidor.
4. Somente rede local (RFC1918); nada de exposição à internet sem túnel
   autenticado explícito do usuário.

## Checklist para a futura versão PC
- [ ] Servir as rotas v2 acima na porta configurável (padrão 8765).
- [ ] Anunciar mDNS `_aojarvis._tcp.` com `protocol=3`, `app=aojarvis-pc`, `auth=hmac-sha256`.
- [ ] Implementar challenge/verify HMAC idêntico (ver `jarvis_desktop_client.py`).
- [ ] SSE com heartbeat 15s e `command_id` idempotente.
- [ ] Sync pull/push com `updated_at_ms` e tombstones de exclusão.
- [ ] Nunca aceitar comando sem `Authorization: Bearer <session_token>` válido.

---

# Protocolo v4 — canais e vínculo seguro (DECIDIDO 8, 2027-01-01)

Plano completo: `docs/communication-plan.md`.

- Cada app tem seu canal principal próprio; o **vínculo** PC↔celular é um
  canal de ligação nomeado pelas pontas ("S23+Dazzlly ↔ MC-Oficina").
- Transporte do vínculo: **WSS** (WebSocket sobre TLS) contínuo para
  comandos/eventos (eventos nomeados + ack + `command_id` idempotente),
  **HTTPS** para sincronização pesada, **mDNS** para descoberta,
  reconexão com backoff e fila de comandos.
- Segurança: certificado autoassinado com **pinning** no pareamento,
  HMAC-SHA256 + token de sessão revogável, código visual de pareamento e
  **MAC real** de cada aparelho registrado como segunda trava (mudou →
  recusar e reparear; orientar MAC real na rede, avisar se aleatório).
- Canais externos (WhatsApp/Instagram/Telegram) via MCP/conectores/APIs,
  estrutura pronta no Android (`channels/JarvisChannel.kt`).
- Rota do vínculo: `GET /v1/link` (upgrade WebSocket, header
  `Authorization: Bearer <session_token>` e `X-Jarvis-Link: A ↔ B`).
- Estado: cliente Android preparado; servidor PC aguardando a versão
  desktop. HTTP puro (v2) fica como legado local até o servidor v4 existir.
