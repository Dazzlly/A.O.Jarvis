# A.O.Jarvis v1.14.0 (build 35)

### Adicionado (Branch Upd-Friday: catálogo dinâmico de modelos)
- **Catálogo dinâmico de modelos** (decisão do Lucas, 2026-12-31, ponto 4 das regras), como Copilot/VS Code: o app puxa os nomes reais dos modelos das APIs com as chaves do usuário — Gemini (`/v1beta/models`), Anthropic (`/v1/models`) e provedores OpenAI-compatíveis (`/models`: OpenAI, DeepSeek, OpenRouter, Groq, custom) — ao abrir o app e ao abrir o seletor de modelo, com cache local de 6h.
- **Nomes inventados legados removidos** (ex.: "Gemini 4 Hydrogen/Argon", "Gemini 3.8"): modelo só é chamado pelo nome retornado pela API do provedor; sem chave/offline, fallback mínimo de modelos reais (`gemini-2.5-flash`, `gemini-2.5-flash-lite`, `gemini-2.5-pro`).
- **Chave de assinatura própria gerada** (ponto 3): keystore PKCS12 alias `dazzlly` entregue ao Lucas para download e cadastro nos GitHub Secrets; cópia criptografada guardada com a Sexta-feira, fora do repositório. Nenhuma senha no repo.

---

