# A.O.Jarvis v1.12.0 (Build 33) — Notas de Release

Branch de desenvolvimento: `Upd-Friday` (merge para a `main` pelo mantenedor).

## Novidades

- **Central de Permissões completa**: as 3 listas do Android (acesso especial,
  permissões runtime em lote e outras permissões declaradas/documentadas), com
  ferramentas reais para a IA (SMS, ligação, chamadas, contatos, localização,
  Wi-Fi, notificações, Tasker, shell/root, bloquear tela).
- **Firebase opcional de verdade**: desligado por padrão; o app abre 100% local.
  Ativação manual em Configurações.
- **Modelo offline no próprio aparelho** (MediaPipe LLM Inference): baixar modelo
  `.task` com progresso/retomada, carregar e conversar offline, sem PC. Modo
  "Offline em LAN pelo PC" (Ollama) continua como opção separada.
- **Ponte PC v3 preparada**: cliente Android e protocolo documentado em
  `desktop_bridge/PROTOCOL.md` para a futura versão desktop.
- **Regras de IA** renomeadas para `.ai-crules` e revisadas (objetivo supremo,
  segurança de criação com IA, pendências de decisão).
- **Documentação**: justificativas de permissões para a Google Play Store
  preparadas em `docs/play-store-permission-justifications.md` (ainda não
  publicado na Google Play Store; distribuição por GitHub Releases e F-Droid),
  `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md` e página do GitHub Pages atualizada.

## Licença

MIT — ver [`LICENSE`](../LICENSE). Licenças de terceiros em
[`THIRD_PARTY_LICENSES.md`](../THIRD_PARTY_LICENSES.md).
