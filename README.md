### Store

Fork do [GrapheneOS/AppStore](https://github.com/GrapheneOS/AppStore) com catálogo próprio.

### O que este fork faz

- Usa um catálogo próprio (`repo/metadata.1.json`) em vez do catálogo padrão da GrapheneOS.
- Gera/atualiza o catálogo com `tools/generate_repo.py` (GitHub releases + pacotes copiados do espelho da GrapheneOS).
- Suporta metadata sem assinatura (quando `REPO_PUBLIC_KEY` está vazio) e APKs por URL absoluta.

### Apps no catálogo

- Markup (GrapheneOS)
- Vanadium + WebView/Config (GrapheneOS)
- Accrescent (GrapheneOS mirror)
- Gramophone (GitHub)
- microG Services / Companion (GitHub)
- Aurora Store (F-Droid)

### Build

Requisitos: JDK 17, Android SDK (API/Build-Tools 37), NDK, Rust (`aarch64-linux-android`, `x86_64-linux-android`).

```bash
./gradlew assembleRelease
```

Configuração opcional (build):

- `REPO_BASE_URL` (padrão: `https://raw.githubusercontent.com/WF-DT-Sapphire/AppStore/main/repo`)
- `REPO_PUBLIC_KEY` (padrão: vazio)
- `REPO_KEY_VERSION` (padrão: `0`)

### Assinatura (release)

Crie `keystore.properties` na raiz (não versionar):

```properties
storeFile=/caminho/appstore.jks
storePassword=...
keyAlias=...
keyPassword=...
```
