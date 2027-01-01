<div align="center">
  <img src="docs/assets/tron-disc.svg" alt="A.O.Jarvis Logo" width="128" height="128" />

  <h1>A.O.Jarvis</h1>

  <p>
    <strong>Assistente pessoal de IA em código aberto, multimodal, soberano e conectado a todo o seu ecossistema Android.</strong>
  </p>

  <p>
    <a href="https://dazzlly.github.io/A.O.Jarvis/"><img src="https://img.shields.io/badge/Portal_Oficial-GitHub_Pages-00F0FF?style=for-the-badge&logo=githubpages&logoColor=02050B" alt="GitHub Pages" /></a>
    <a href="https://github.com/Dazzlly/A.O.Jarvis/releases/latest"><img src="https://img.shields.io/badge/Releases-APK_Oficial-00FFB2?style=for-the-badge&logo=android&logoColor=02050B" alt="GitHub Releases" /></a>
    <a href="https://dazzlly.github.io/A.O.Jarvis/#privacidade"><img src="https://img.shields.io/badge/Privacidade-LGPD_Compliant-FF7A00?style=for-the-badge&logo=shield&logoColor=white" alt="LGPD Compliant" /></a>
    <a href="./LICENSE"><img src="https://img.shields.io/badge/License-MIT-7C5CFF?style=for-the-badge" alt="MIT License" /></a>
  </p>

  <p>
    <a href="https://dazzlly.github.io/A.O.Jarvis/#manual">Manual Completo</a> ·
    <a href="https://dazzlly.github.io/A.O.Jarvis/#desenvolvedores">Desenvolvedores</a> ·
    <a href="https://dazzlly.github.io/A.O.Jarvis/#objetivo">Objetivo do App</a> ·
    <a href="https://dazzlly.github.io/A.O.Jarvis/#privacidade">Privacidade &amp; LGPD</a> ·
    <a href="./CHANGELOG.md">Histórico de Versões</a>
  </p>
</div>

---

## O que é o A.O.Jarvis?

O **A.O.Jarvis** (`com.dazzlly.aojarvis`) é um **sistema operacional pessoal de inteligência artificial para Android**, construído em **Kotlin + Jetpack Compose + Material Design 3**.

Em vez de ficar preso a um único fornecedor ou a um aplicativo de chat isolado, o A.O.Jarvis reúne **modelos de IA em nuvem, APIs externas e modelos locais/offline** em um **único cérebro unificado** — capaz de conversar por voz em tempo real, enxergar a tela quando autorizado, pesquisar na internet ao vivo, programar código com diffs e Pull Requests, controlar Casa Inteligente, executar fluxos estilo **n8n**, integrar **Meta WhatsApp Cloud API** e operar sobre qualquer aplicativo por meio de um **Botão Flutuante HUD AssistiveTouch**.

---

## Objetivo do Projeto

> **Colocar um assistente de IA soberano, multimodal, transparente e totalmente integrado nas mãos do usuário — sem aprisionamento tecnológico.**

- **Cérebro Único & Internet Livre:** Chat, Voz Nativa, palavra de ativação *"Hey Jarvis"*, Gemini Live, HUD Flutuante e Automações compartilham o mesmo contexto, memórias persistentes e pesquisa na internet em tempo real.
- **Soberania entre Nuvem, LAN e Offline:** Alterne livremente entre **Gemini Cloud**, **Claude / OpenAI / DeepSeek / Groq** e **modelos locais rodando no Ollama (LAN ou Offline no aparelho)**. Você escolhe onde seus dados são processados.
- **Automação do Mundo Real:** Controle dispositivos de Casa Inteligente, dispare fluxos visuais estilo n8n, conecte Webhooks HTTP, leia e envie mensagens via Meta WhatsApp Cloud API e integre APIs abertas.
- **Código Aberto, Privacidade & LGPD:** Código auditável no GitHub, chaves salvas em cofre criptografado (Android Keystore AES-256-GCM), conformidade transparente com a **LGPD (Lei nº 13.709/2018)** e ferramentas nativas para **baixar ou excluir todos os seus dados**.

---

---

## Novidades da v1.15.0b (Build 36) — BETA de teste
- Report de bug direto no GitHub, testes instrumentados e fluxo beta F-Droid (versão com "b" para testar; estável sem b após confirmação).
- Notas completas: [`docs/release-notes-v1.15.0b.md`](./docs/release-notes-v1.15.0b.md) · [`CHANGELOG.md`](./CHANGELOG.md)

## Novidades da v1.14.0 (Build 35)

- **Catálogo dinâmico de modelos**: nomes reais puxados das APIs (Gemini, Anthropic, OpenAI, DeepSeek, OpenRouter, Groq e compatíveis) com as chaves do usuário, ao abrir o app e o seletor de modelo, com cache local. Nomes inventados legados removidos.
- Notas completas: [`docs/release-notes-v1.14.0.md`](./docs/release-notes-v1.14.0.md) · [`CHANGELOG.md`](./CHANGELOG.md)

## Novidades da v1.13.0 (Build 34)

- **Novo applicationId `com.dazzlly.aojarvis`** (identidade do Lucas), substituindo o legado do Google AI Studio (`com.aistudio.openjarvis.vkmqrx`). Para o Android é um app novo: instale ao lado do antigo e migre os dados antes de desinstalar o antigo.
- **Importar dados da versão antiga** em Configurações: histórico, memórias e configurações por arquivo de backup JSON (exportar na versão antiga, importar na nova — sem root) ou leitura direta do pacote antigo com root.
- Notas completas: [`docs/release-notes-v1.13.0.md`](./docs/release-notes-v1.13.0.md) · [`CHANGELOG.md`](./CHANGELOG.md)

## Novidades da v1.12.0 (Build 33)

- **Central de Permissões completa** (as 3 listas do Android) com ferramentas reais para a IA: SMS, ligação, chamadas, contatos, localização, Wi-Fi, notificações, Tasker, shell/root e bloquear tela.
- **Autonomia sob seu comando** (Privacidade e Segurança): interruptores separados de wake word e leitura de notificações (com lista de apps, individual ou ativar/desativar tudo), indicador de microfone, pausa "silêncio por 1h", confirmação configurável por tipo de ação (perguntar/permitir/negar) com sugestão negociável de liberação e histórico auditável de transcrições e ações.
- **Firebase opcional**: desligado por padrão, app 100% local; ativação manual em Configurações.
- **Chave Gemini própria**: cadastre sua chave da API do Google em Configurações e use o Gemini direto, sem Firebase; com Firebase ligado, escolha entre "Minha chave de API" e "Firebase com Google".
- **Modelo offline no próprio aparelho** (MediaPipe LLM Inference), sem depender de PC; modo LAN pelo PC (Ollama) como opção separada.
- **Ponte PC v3** preparada para a futura versão desktop (protocolo em `desktop_bridge/PROTOCOL.md`).
- Justificativas de permissões para a Google Play Store preparadas em [`docs/play-store-permission-justifications.md`](./docs/play-store-permission-justifications.md) — ainda não distribuído pela Google Play Store; distribuição por GitHub Releases e F-Droid.
- Notas completas: [`docs/release-notes-v1.12.0.md`](./docs/release-notes-v1.12.0.md) · [`CHANGELOG.md`](./CHANGELOG.md)

## Comunidade e documentos do projeto

[Contribuindo](./CONTRIBUTING.md) · [Código de Conduta](./CODE_OF_CONDUCT.md) · [Segurança](./SECURITY.md) · [Privacidade](./PRIVACY.md) · [Licença MIT](./LICENSE) · [Licenças de terceiros](./THIRD_PARTY_LICENSES.md)

## Principais Recursos

| Módulo | O que oferece |
|---|---|
| **Início, Voz & Gemini Live** | Interface minimalista no tema **Tron Legacy** (mais *Obsidian*, *Daylight* e *Personalizado*), detecção leve *"Hey Jarvis"* via `AudioRecord`, Speech-to-Text nativo com Waveform ao vivo, TTS configurável e conversação bidirecional **Gemini Live**. |
| **Botão Flutuante HUD (AssistiveTouch)** | Disco vazado luminoso (40% translúcido / 60% transparente por padrão, tamanho e transparência ajustáveis) com mini-chat, Microfone, Modo Live, Compartilhar/Ler Tela e 4 a 6 atalhos personalizáveis de controle do aparelho. |
| **Multi-IA & APIs Externas** | **Firebase AI Logic (Gemini Cloud com Google Search)** + suporte nativo com chaves próprias criptografadas para **Claude (Anthropic)**, **OpenAI**, **DeepSeek**, **Groq**, **OpenRouter** e servidores OpenAI-compatíveis. |
| **Modelos Locais & Offline (Ollama/GGUF)** | Roteamento rápido entre *Nuvem*, *Rede/LAN*, *Local* e *Offline Puro*, catálogo curado (**Gemma 3n E2B/E4B** e **Gemma 4 E2B/E4B** recomendados, Qwen3.5 0.8B/2B, Gemma 3 1B/4B, Llama 3.2 1B/3B, Phi-4 Mini, SmolLM3 3B, Moondream 2 + modelo personalizado), definição imediata como padrão e botão dinâmico **Apagar** para liberar espaço. |
| **AutoCode, Agentes, Skills & Plugins** | Estúdio estilo ClaudeCode/Codex com leitura de repositórios, diffs unificados coloridos, workspace local com desfazer, criação de Pull Requests no GitHub e hub customizável de **Agentes**, **Skills** (`/comando`) e **Plugins HTTP** (`[[PLUGIN:...]]`). |
| **Automações, Casa Inteligente & Fluxos n8n** | Editor visual de fluxos estilo **n8n**, Casa Inteligente (**Home Assistant**, **Philips Hue**, **Tuya/ESPHome/Tasmota**, apps de terceiros), rotinas multi-etapas, **IA Agendada / Continuidade Automática** com condições de parada, Webhooks HTTP, **Meta WhatsApp Cloud API v21.0** e conectores abertos (Telegram, Notion, Discord, Slack, Spotify). |
| **Ponte Desktop LAN Bridge v2** | Comunicação bidirecional PC ↔ Celular na rede Wi-Fi com pareamento **HMAC-SHA256**, stream SSE, descoberta mDNS (`_aojarvis._tcp.`) e CLI Python em `desktop_bridge/`. |
| **Privacidade, Segurança & LGPD** | Inventário em tempo real dos dados compartilhados, conformidade explícita com **LGPD / Marco Civil / GDPR**, exportação completa em JSON (**Baixar Meus Dados**) sem permissões amplas de armazenamento e exclusão seletiva ou total (**Local + Cloud Firestore**). |

---

## Portal Oficial no GitHub Pages

Toda a documentação visual do projeto — seguindo a mesma identidade gráfica TRON do aplicativo — está publicada em:

👉 **https://dazzlly.github.io/A.O.Jarvis/**

- **[Manual Completo (`#manual`)](https://dazzlly.github.io/A.O.Jarvis/#manual):** passo a passo pesquisável de como configurar cada módulo e de onde extrair cada chave/token (Firebase, Claude, OpenAI, Ollama, GitHub PAT, Home Assistant, Hue, n8n, Meta WhatsApp, Telegram, Notion).
- **[Desenvolvedores (`#desenvolvedores`)](https://dazzlly.github.io/A.O.Jarvis/#desenvolvedores):** arquitetura MVVM, estrutura de pacotes Kotlin/Compose, fluxo do `OpenJarvisOrchestrator`, referência de tags `[[ACTION:...]]` e guia de contribuição.
- **[Objetivo do App (`#objetivo`)](https://dazzlly.github.io/A.O.Jarvis/#objetivo):** missão, visão e pilares do projeto.
- **[Privacidade & LGPD (`#privacidade`)](https://dazzlly.github.io/A.O.Jarvis/#privacidade):** tabela transparente de dados compartilhados, direitos do Art. 18 da LGPD, arquitetura de segurança e passo a passo de exportação/exclusão.
- **[Versões & Download (`#download`)](https://dazzlly.github.io/A.O.Jarvis/#download):** histórico completo de builds/releases, APK oficial e repositório F-Droid.

---

## Como Baixar e Instalar

### 1. GitHub Releases (APK Oficial)
Baixe o APK assinado mais recente com a descrição completa das alterações diretamente em:
- https://github.com/Dazzlly/A.O.Jarvis/releases/latest

### 2. Atualizações Automáticas via F-Droid
Adicione o repositório oficial do A.O.Jarvis no aplicativo **F-Droid** (ou *Droid-ify*):

- **URL Recomendada (GitHub Raw — sempre atualizada):**
  ```text
  https://raw.githubusercontent.com/Dazzlly/A.O.Jarvis/gh-pages/fdroid/repo
  ```
- **URL Alternativa (GitHub Pages):**
  ```text
  https://dazzlly.github.io/A.O.Jarvis/fdroid/repo
  ```
- Dentro do app, abra **Configurações → Atualizações Remotas (GitHub & F-Droid)** para validar o índice e abrir o link diretamente no F-Droid.

---

## Arquitetura & Como Compilar Localmente

**Requisitos:** JDK 21, Android SDK 36 (`compileSdk 36`, `minSdk 24`) e Gradle 8+/9+.

```bash
git clone https://github.com/Dazzlly/A.O.Jarvis.git
cd A.O.Jarvis

# Executar testes unitários JVM
gradle :app:testDebugUnitTest

# Compilar APK Debug
gradle :app:assembleDebug
```

> Veja a documentação completa de pacotes e protocolo de ações em [`docs/index.html#desenvolvedores`](https://dazzlly.github.io/A.O.Jarvis/#desenvolvedores).

---

## Versionamento & Descrição em Todas as Builds e Releases

Cada atualização do A.O.Jarvis mantém sincronizadas as notas do que foi alterado ou adicionado em **todos os canais** (App, GitHub Releases, GitHub Actions Build Summary, F-Droid e GitHub Pages).

**Bump de versão (decisão do Lucas, 2027-01-01):** não é a cada commit — vale quando ele fala para subir a versão nova, depois da soma das modificações pedidas. Número pelo grau das alterações (correção=patch, função=minor, mudança grande=major; beta com `b`, estável sem `b`). Dispare pela Action **Bump de versão** ou peça "bump de versão" à Sexta-feira; por baixo, `scripts/bump-version.py` sincroniza os 7 lugares de uma vez. Processo completo em [`docs/version-bump.md`](./docs/version-bump.md).

**Comunicação PC↔celular (decisão do Lucas, 2027-01-01):** cada app tem seu canal principal próprio; o vínculo entre eles é canal nomeado pelas pontas (WSS com pinning, HMAC, código visual e MAC real registrado), com canais externos preparados para MCP/conectores/APIs. Plano em [`docs/communication-plan.md`](./docs/communication-plan.md).

Ao subir a versão, o script registra as alterações em:
   - [`CHANGELOG.md`](./CHANGELOG.md) (seção `## [<versionName>] - Build <versionCode>`);
   - `fastlane/metadata/android/pt-BR/changelogs/<versionCode>.txt` e `en-US/changelogs/<versionCode>.txt`;
   - `app/src/main/java/com/example/core/AppReleaseHistory.kt` (exibido dentro do app em *Sobre o App → O que mudou*).
3. Ao fazer push em `main` ou publicar uma tag `v*`, o workflow `.github/workflows/release-fdroid.yml` automaticamente:
   - Compila e assina o APK com validação SHA-256;
   - Gera `RELEASE_NOTES.md` / `RELEASE_NOTES.txt` com a descrição exata da versão;
   - Publica a **GitHub Release** com o APK + notas completas + checksums;
   - Publica o resumo das novidades na aba **Actions** e no artefato da build;
   - Atualiza o repositório **F-Droid** e o portal **GitHub Pages** (`gh-pages`).

Para assinatura permanente entre builds no seu fork, configure os secrets em **Settings → Secrets and variables → Actions** (guia completo em [`docs/signing-keystore.md`](./docs/signing-keystore.md)):
- `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` (`dazzlly`), `ANDROID_KEY_PASSWORD` (chave de release própria; nomes antigos `KEYSTORE_BASE64`/`STORE_PASSWORD`/`KEY_PASSWORD` só como transição);
- `FDROID_KEYSTORE_BASE64`, `FDROID_KEYSTORE_PASS`, `FDROID_KEY_PASS` (keystore `.p12` do repositório F-Droid);
- `GOOGLE_SERVICES_JSON` ou `GOOGLE_SERVICES_JSON_BASE64` (opcional para recursos Firebase/Google Sign-In).

---

## Privacidade, Segurança & Licenças

- **Política de Privacidade & LGPD:** [`PRIVACY.md`](./PRIVACY.md)
- **Política de Segurança & Reporte de Vulnerabilidades:** [`SECURITY.md`](./SECURITY.md)
- **Licença do Projeto (MIT):** [`LICENSE`](./LICENSE)
- **Licenças de Terceiros e Modelos Locais:** [`THIRD_PARTY_LICENSES.md`](./THIRD_PARTY_LICENSES.md)
- **Histórico Completo de Versões:** [`CHANGELOG.md`](./CHANGELOG.md)

No aplicativo, abra **Menu Lateral (`#`) → Privacidade e Segurança** para consultar todos os dados usados, **baixar uma cópia em JSON** ou **apagar dados locais e da nuvem (Firestore)** a qualquer momento.

---

## Agradecimentos

O **A.O.Jarvis** só é possível graças às plataformas e ecossistemas abertos utilizados na sua construção, compilação e distribuição:

- **Google AI Studio** — ambiente de construção, prototipação e engenharia assistida;
- **GitHub (Actions, Releases & Pages)** — hospedagem do código aberto, CI/CD Android, controle de issues e portal oficial;
- **Firebase & Google Gemini** — Firebase AI Logic, Gemini Cloud, Gemini Live, App Check, Auth e Cloud Firestore;
- **Android, Kotlin & Jetpack Compose** — interface moderna Material Design 3 e integrações nativas;
- **Ollama & Comunidade de Modelos Abertos** — inferência local e offline (Gemma, Qwen, Llama, Phi, SmolLM, Moondream);
- **F-Droid** — distribuição aberta e atualizações verificáveis.

- Referência Android SDK do projeto: [`docs/android-sdk-reference.md`](./docs/android-sdk-reference.md) · CI oficial (portão de build): [`docs/ci/android-ci.yml`](./docs/ci/android-ci.yml)
