# Política de Privacidade e Conformidade LGPD — A.O.Jarvis

**Última atualização:** Dezembro de 2026  
**Aplicativo:** A.O.Jarvis Android (`com.aistudio.openjarvis.vkmqrx`)  
**Projeto / Controlador Open Source:** Dazzlly (`https://github.com/Dazzlly/A.O.Jarvis`)  
**Portal Oficial:** `https://dazzlly.github.io/A.O.Jarvis/#privacidade`

---

## 1. Compromisso com Transparência e Soberania de Dados

O **A.O.Jarvis** foi projetado com arquitetura *local-first* e controle granular pelo titular. Você pode usar o aplicativo integralmente em **Modo Local (sem conta Google)** e com **modelos locais/offline via Ollama**, sem enviar seus dados para servidores de nuvem, ou optar por habilitar provedores específicos de acordo com a sua necessidade.

Este documento descreve **quais dados são coletados, com quem podem ser compartilhados, para qual finalidade, qual a base legal aplicável** e **como baixar (exportar) ou excluir todos os seus dados diretamente dentro do aplicativo**.

---

## 2. Mapa Completo de Dados Compartilhados e Uso

| Categoria | Dados Tratados | Destino / Operador | Finalidade | Base Legal (LGPD — Lei nº 13.709/2018) | Retenção e Controle |
|---|---|---|---|---|---|
| **1. Conversas, Histórico de Voz e Memórias Locais** | Mensagens de chat, sessões, histórico de comandos de voz, logs de telemetria local e memórias salvas | Armazenamento local criptografado pelo Android (SQLite / Room) no próprio dispositivo | Continuidade de conversas, memória de preferências e histórico pesquisável | Art. 7º, V (execução de funcionalidade solicitada pelo titular) | Permanece apenas no dispositivo até o usuário apagar em *Privacidade e Segurança* ou desinstalar o app |
| **2. Conta Google & Sincronização em Nuvem (Opcional)** | Nome público, e-mail, UID Firebase e backup sincronizado de sessões, memórias e comandos de voz | Google LLC — Firebase Authentication & Cloud Firestore (`/users/{uid}/...`, isolado por regras zero-trust) | Login opcional e backup/restauração entre dispositivos do mesmo titular | Art. 7º, I (consentimento expresso ao clicar em "Entrar com Google") | Exclusão imediata pelo botão *Apagar Backup na Nuvem* ou *Apagar Todos os Meus Dados* no app |
| **3. Inferência Gemini Cloud & Gemini Live (Opcional)** | Texto digitado/falado, áudio ao vivo (quando Gemini Live está ativo) e captura de tela (somente quando o usuário aciona "Compartilhar Tela") | Google LLC — Firebase AI Logic (Gemini API) protegido por Firebase App Check | Geração de respostas multimodais, pesquisa web grounding e conversação em tempo real | Art. 7º, I e V (execução da solicitação ativa do usuário) | Processado em trânsito sob demanda; pode ser desativado alternando para Ollama Local/Offline |
| **4. APIs Externas Configuradas pelo Usuário (Opcional)** | Prompts, histórico enviado ao provedor e arquivos abertos no AutoCode | Provedor escolhido pelo próprio usuário (Anthropic Claude, OpenAI, DeepSeek, Groq, OpenRouter ou servidor compatível) | Inferência em provedores externos usando a API Key pessoal do titular | Art. 7º, I e V (configuração voluntária do titular) | Chaves armazenadas apenas localmente no cofre Android Keystore (AES-256-GCM) |
| **5. Modelos Locais / Ollama (LAN ou Offline)** | Prompts, imagens ou áudio enviados ao endereço Ollama configurado | Servidor local do próprio usuário (`127.0.0.1` ou IP da rede Wi-Fi doméstica) | Execução 100% privada, local ou offline (Gemma 3n/4, Qwen3.5, Llama 3.2, Moondream, etc.) | Art. 7º, V (processamento local sob domínio exclusivo do titular) | Nenhum dado sai da rede local do usuário; arquivos `.gguf` removíveis pelo botão *Apagar* |
| **6. Pesquisa na Web & Leitura de Links (Opcional)** | Termos de busca ou URLs HTTPS informadas pelo usuário | DuckDuckGo, Wikipedia ou domínio público consultado via HTTPS | Fornecer informações atualizadas da internet para qualquer motor de IA | Art. 7º, V (pesquisa solicitada pelo titular) | Nenhuma conta pessoal é enviada; apenas a consulta necessária para obter o resultado |
| **7. Automações, Casa Inteligente, Webhooks & WhatsApp Meta (Opcional)** | Comandos de dispositivos, payloads JSON configurados, mensagens recebidas/enviadas via Meta Cloud API | Endpoints configurados pelo usuário (Home Assistant, Hue, n8n, Webhooks HTTP, Meta Platforms WhatsApp Cloud API, GitHub API) | Execução de rotinas, controle residencial, fluxos automatizados e integrações | Art. 7º, I e V (consentimento explícito ao configurar cada integração) | Credenciais e payloads removíveis a qualquer momento em *Privacidade e Segurança* |
| **8. Diagnóstico de Estabilidade (Crashlytics — Opcional)** | Relatórios técnicos de falha (*stack traces*), modelo do aparelho e versão do Android (sem conteúdo de conversas ou chaves) | Google LLC — Firebase Crashlytics (somente quando `google-services.json` estiver ativo) | Identificação e correção de travamentos e estabilidade do aplicativo | Art. 7º, IX (legítimo interesse para segurança e estabilidade do software) | Sem coleta de prompts, senhas ou dados bancários; logs técnicos sujeitos à política do Firebase |

---

## 3. Conformidade com LGPD, GDPR, Marco Civil e Google Play

### 3.1 LGPD — Lei Geral de Proteção de Dados (Lei nº 13.709/2018 — Brasil)
O A.O.Jarvis atende diretamente aos direitos do titular previstos no **Art. 18 da LGPD**:
- **Confirmação e Acesso (Art. 18, I e II):** a aba *Privacidade e Segurança* exibe em tempo real o inventário quantitativo de todas as categorias de dados armazenadas (sessões, mensagens, memórias, histórico de voz, chaves externas, automações, WhatsApp e conta conectada).
- **Portabilidade e Cópia dos Dados (Art. 18, V):** o botão **"Baixar Meus Dados (JSON)"** exporta um arquivo UTF-8 estruturado diretamente para o local escolhido pelo usuário via Android Storage Access Framework (sem exigir permissões amplas de armazenamento). Chaves de API e tokens sensíveis são automaticamente omitidos (`[OMITIDA POR SEGURANÇA]`) para evitar vazamento acidental.
- **Eliminação dos Dados e Revogação do Consentimento (Art. 18, VI e IX):** o usuário pode excluir categorias individualmente (Conversas e Logs, Memórias, Chaves e Tokens, Automações e WhatsApp, Backup na Nuvem Firestore) ou acionar **"Apagar Todos os Meus Dados (Local + Nuvem)"** com confirmação explícita e efeito imediato.
- **Transparência sobre Compartilhamento (Art. 9º e Art. 18, VII):** toda integração externa é *opt-in*, documentada no aplicativo e neste documento com finalidade e destino explícitos.
- **Segurança da Informação (Art. 46):** cofres criptografados em hardware (Android Keystore AES-256-GCM), autenticação HMAC-SHA256 na ponte LAN, regras zero-trust no Cloud Firestore e transporte HTTPS/TLS.

### 3.2 Marco Civil da Internet (Lei nº 12.965/2014) e GDPR (UE)
- Respeito ao sigilo das comunicações privadas, minimização de dados (*data minimization*), privacidade desde a concepção (*Privacy by Design*) e portabilidade em formato aberto legível por máquina (`application/json`).
- **Não vendemos dados pessoais**, não exibimos anúncios comportamentais e não incorporamos SDKs de rastreamento publicitário de terceiros.

### 3.3 Google Play Data Safety & Permissões
- **Zero permissões amplas de armazenamento:** exportações usam `ActivityResultContracts.CreateDocument` (SAF) e seleção de mídia utiliza o Android Photo Picker.
- **Permissões sensíveis sob demanda:** Microfone, Compartilhamento de Tela (`MediaProjection`), Sobreposição HUD, Localização, Contatos e Agenda só são solicitadas quando o usuário ativa o respectivo recurso.

---

## 4. Como Baixar ou Excluir Seus Dados no Aplicativo

1. Abra o **A.O.Jarvis** e toque no ícone **`#`** (menu lateral, canto superior esquerdo).
2. Selecione **Privacidade e Segurança** (acima de *Sobre o App*).
3. Para **baixar uma cópia completa** dos seus dados, toque em **Baixar Meus Dados (JSON)** e escolha onde salvar o arquivo.
4. Para **excluir dados**, escolha uma das opções de exclusão seletiva ou toque em **Apagar Todos os Meus Dados (Local + Nuvem)** para remover os dados locais e todos os documentos em `/users/{uid}/...` no Cloud Firestore.

Caso deseje solicitar suporte adicional relacionado à privacidade ou exercer direitos fora do aplicativo (por exemplo, se não tiver mais acesso ao dispositivo), abra um chamado em:
- **GitHub Issues (Privacidade / LGPD):** `https://github.com/Dazzlly/A.O.Jarvis/issues`

---

## 5. Alterações nesta Política

Sempre que uma nova integração ou categoria de dados for adicionada ao A.O.Jarvis, esta Política de Privacidade, a aba *Privacidade e Segurança* no aplicativo e a seção `#privacidade` no GitHub Pages serão atualizadas simultaneamente e registradas no `CHANGELOG.md`.
