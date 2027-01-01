# Licenças de Terceiros e Modelos — A.O.Jarvis

O aplicativo **A.O.Jarvis** é distribuído sob a licença **MIT** (consulte [`LICENSE`](./LICENSE)).  
Abaixo estão listadas as bibliotecas de código aberto, SDKs e famílias de modelos de IA suportadas/integradas pelo projeto, com seus respectivos termos e licenças originais.

---

## 1. Bibliotecas Android, Kotlin & Jetpack

| Componente | Licença | Projeto / Referência |
|---|---|---|
| Kotlin Standard Library & Coroutines | Apache License 2.0 | `https://github.com/JetBrains/kotlin` |
| Jetpack Compose, Material 3, Activity, Core KTX, Lifecycle | Apache License 2.0 | `https://developer.android.com/jetpack` |
| AndroidX Room (SQLite ORM) & DataStore | Apache License 2.0 | `https://developer.android.com/jetpack/androidx` |
| AndroidX Credentials & Google Identity (`googleid`) | Apache License 2.0 | `https://developer.android.com/training/sign-in/credential-manager` |
| OkHttp & Retrofit | Apache License 2.0 | `https://square.github.io/okhttp/` |
| Moshi JSON | Apache License 2.0 | `https://github.com/square/moshi` |
| Firebase Android SDK (AI Logic, Auth, Firestore, App Check, Crashlytics) | Apache License 2.0 | `https://github.com/firebase/firebase-android-sdk` |
| MediaPipe Tasks GenAI (LLM Inference no aparelho) | Apache License 2.0 | `https://github.com/google-ai-edge/mediapipe` |
| JUnit 4 & Robolectric (Testes JVM) | EPL 1.0 / MIT | `https://robolectric.org/` |

---

## 2. Motores e Modelos Locais / Offline (Catálogo Ollama & GGUF)

O A.O.Jarvis **não embute pesos de modelos dentro do APK**. Quando o usuário escolhe baixar um modelo na aba *Modelos Locais*, o download ocorre diretamente da fonte escolhida (instância Ollama do usuário ou URL configurada) e permanece sujeito à licença original do respectivo modelo:

| Família / Runtime | Licença / Termos | Referência |
|---|---|---|
| **Ollama** | MIT License | `https://github.com/ollama/ollama` |
| **Google Gemma** (Gemma 2, Gemma 3, Gemma 3n, Gemma 4) | Gemma Terms of Use | `https://ai.google.dev/gemma/terms` |
| **Qwen / Qwen3 / Qwen3.5** (Alibaba Cloud) | Apache License 2.0 | `https://github.com/QwenLM/Qwen` |
| **Meta Llama 3.2** | Llama 3.2 Community License | `https://www.llama.com/llama3_2/license/` |
| **Microsoft Phi-4 Mini** | MIT License | `https://huggingface.co/microsoft` |
| **HuggingFace SmolLM3** | Apache License 2.0 | `https://huggingface.co/HuggingFaceTB` |
| **Moondream 2** | Apache License 2.0 | `https://github.com/vikhyat/moondream` |

---

## 3. Serviços Externos Opcionais (Configurados pelo Usuário)

O uso de serviços em nuvem opcionais (Google Firebase / Gemini, Anthropic Claude, OpenAI, DeepSeek, Groq, OpenRouter, Meta WhatsApp Cloud API, GitHub API, Home Assistant, Philips Hue, Telegram, Notion, Discord, Slack, Spotify) está sujeito aos respectivos Termos de Serviço e Políticas de Privacidade de cada provedor escolhido pelo usuário.

---

## 4. Fontes & Recursos Visuais

- **Inter**, **Space Grotesk** e **JetBrains Mono** (utilizadas no portal GitHub Pages): SIL Open Font License 1.1 (OFL).
- **Ícones Material Symbols / Material Icons Extended**: Apache License 2.0.
