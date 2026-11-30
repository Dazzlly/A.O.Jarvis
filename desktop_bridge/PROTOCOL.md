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
