# Plano de comunicação PC↔celular (DECIDIDO 8 — Lucas, 2027-01-01)

## Arquitetura de canais
- **Canal principal de cada app**: Android e desktop têm, cada um, sua
  conversa principal própria com o usuário. Nenhum é o principal do outro.
- **Canal de vínculo**: ligação própria PC↔celular, nomeada pelo dispositivo
  de cada ponta (ex.: "S23+Dazzlly ↔ MC-Oficina"). Por ele sincronizam
  histórico, memórias, comandos e eventos.
- **Canais externos**: WhatsApp, Instagram, Telegram etc. preparados para
  conectar via MCP/conectores/APIs. O que não der agora fica com a estrutura
  pronta (`channels/JarvisChannel.kt`: tipos PRINCIPAL/VINCULO/EXTERNO,
  registro central, provedores previstos) para terminar depois sem refazer
  a base. Mensagem chega pelo canal, resposta volta pelo mesmo canal.

## Transporte
- **WSS (WebSocket sobre TLS)**: canal contínuo do vínculo, dois sentidos,
  tempo real. Disciplina de webhook nas mensagens: eventos nomeados,
  confirmação de recebimento (ack), idempotência por `command_id`.
- **HTTPS**: sincronização pesada (histórico, memórias).
- **mDNS** (`_aojarvis._tcp.`): descoberta automática na LAN, sem token no TXT.
- Reconexão com backoff e fila de comandos: comando espera o outro lado
  voltar, sem perder nem duplicar.

## Segurança
- Certificado autoassinado do PC com **pinning** fixado no pareamento.
- **HMAC-SHA256** no pareamento + token de sessão revogável por par.
- **Código visual** de pareamento igual nos dois aparelhos.
- **MAC Address real** de cada aparelho registrado no pareamento como
  segunda trava: se mudar, recusar e pedir pareamento novo. Orientar
  configurar a rede em questão para usar o MAC real (Android/Windows
  randomizam por padrão); o app avisa se detectar MAC aleatório.
  MAC é trava adicional/rastreio, não substitui o pinning.
- Segredos (chaves de API, tokens) nunca sincronizam.
- Botão "tudo aberto para debug": só ideia futura do Lucas, **não
  implementar** sem nova decisão dele.

## Pareamento passo a passo
1. PC e celular na mesma rede; descoberta via mDNS.
2. Servidor exibe token + código visual; usuário confere o código nos dois.
3. Cliente prova posse via HMAC-SHA256 (challenge de uso único, ±120s).
4. Registram-se: nome de cada ponta, MAC real de cada aparelho e pin
   SHA-256 do certificado. Emite-se token de sessão revogável.
5. Vínculo sobe em WSS com pinning; sync pesado via HTTPS com o mesmo pin.
6. MAC ou certificado diferentes do registrado → recusar e reparear.

## Estado honesto
Cliente Android: interface de canais + esqueleto WSS com pinning prontos
(`voice/WssDesktopBridgeClient.kt`, atrás de `DesktopBridgeClient`).
Servidor PC ainda não existe — aguardando a versão desktop. Nada finge
conexão sem servidor.
