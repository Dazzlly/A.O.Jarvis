# Contribuindo — A.O.Jarvis

Obrigado pelo interesse em contribuir com o **A.O.Jarvis**, assistente pessoal de IA
em código aberto para Android (licença MIT — ver [`LICENSE`](./LICENSE)).

## Antes de começar

- Leia o arquivo de regras do projeto: [`.ai-crules`](./.ai-crules) (A.I. Creation Rules).
  Ele define objetivo, segurança de criação com IA, versionamento e pendências de decisão.
- Segurança e reporte de vulnerabilidades: [`SECURITY.md`](./SECURITY.md).
- Privacidade: [`PRIVACY.md`](./PRIVACY.md). Licenças de terceiros: [`THIRD_PARTY_LICENSES.md`](./THIRD_PARTY_LICENSES.md).

## Fluxo

1. Abra uma issue descrevendo problema/proposta antes de mudança grande.
2. Trabalhe numa branch própria; não commite direto na `main`.
3. Mantenha o app funcional sem Firebase e sem chaves de API (nuvem é opcional).
4. Nunca commite segredo, chave, token ou `google-services.json`.
5. Atualize, junto com o código: `CHANGELOG.md`, notas de release, licenças de
   terceiros (se entrar dependência), README/docs e a página do GitHub Pages (`docs/`)
   quando o comportamento visível mudar. Permissão nova exige justificativa em
   `docs/play-store-permission-justifications.md`.
6. Rode os testes JVM e o build; se o seu ambiente não compila, declare isso no PR
   em vez de afirmar sucesso.

## Commits e Pull Requests

- Mensagens claras, no padrão já usado no histórico (ex.: `feat(escopo): descrição`).
- PR pequeno e revisável, com o que mudou, como testou e o que ficou pendente.
