# AppStore (fork)

Fork do [GrapheneOS AppStore](https://github.com/GrapheneOS/AppStore) (licença MIT), mantendo a interface (UI) e a marcação visual do projeto original.

## Mudanças neste fork

- **Catálogo padrão removido**: o repositório de apps da GrapheneOS não vem configurado por padrão (o app inicia sem um repositório padrão).
- **Tradução pt-BR**: adicionada localização em português do Brasil (`values-pt-rBR`).

## Objetivo

Servir como base para uma loja de aplicativos com foco em **privacidade**, permitindo apontar o cliente para um repositório de apps próprio/curado.

## Configurar o repositório de apps

A configuração do repositório é feita em tempo de compilação via campos do `BuildConfig` (lidos de variáveis de ambiente no build):

- `REPO_BASE_URL` — URL base do repositório de apps (ex.: `https://exemplo.invalid/apps/`). Padrão: vazio.
- `REPO_PUBLIC_KEY` — chave pública do repositório (formato esperado pelo cliente). Padrão: vazio.
- `REPO_KEY_VERSION` — versão da chave do repositório. Padrão: `0`.

Exemplo (defina os valores do **seu** repositório; não use/compartilhe segredos em commits):

```bash
export REPO_BASE_URL="https://seu-servidor.exemplo/repo/"
export REPO_PUBLIC_KEY="SUA_CHAVE_PUBLICA_AQUI"
export REPO_KEY_VERSION="1"
./gradlew assembleDebug
```

> Observação: sem um `REPO_BASE_URL`/chave válidos configurados, o app não terá um catálogo padrão para listar/instalar.

## Como compilar

### Pré-requisitos

- JDK 17
- Android SDK 37.0 (Build Tools 37.0.0, `compileSdk`/`targetSdk` 37)
- NDK 30.0.16248370
- Rust com targets Android instalados (para as dependências nativas usadas pelo projeto, ex. via `rustup target add ...` para os alvos Android necessários)

### Build

```bash
./gradlew assembleDebug
```

O APK de debug será gerado em `app/build/outputs/apk/debug/`.

## Licença

Este projeto mantém a licença do upstream: [MIT](LICENSE) (GrapheneOS).
