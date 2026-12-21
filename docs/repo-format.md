# Formato de repositório (GrapheneOS AppStore) — análise do código local

Baseado no código em `app/src/main/java/app/grapheneos/apps/core/` (principalmente `RepoRetriever.kt`, `Repo.kt`, `Dependencies.kt`, `FileVerifier.kt`). Nenhum campo abaixo é inventado; campos não citados como obrigatórios devem ser tratados como opcionais/condicionais conforme o código.

## 1. URL base e busca de metadados

- `REPO_BASE_URL` vem de `BuildConfig.REPO_BASE_URL` (`Repo.kt`).
- Constantes em `RepoRetriever.kt`: `METADATA_VERSION = 1`, `KEY_VERSION = BuildConfig.REPO_KEY_VERSION`, `PUBLIC_KEY = BuildConfig.REPO_PUBLIC_KEY`, `MIN_TIMESTAMP = 1_792_550_000L`.
- URL de metadados: `"$REPO_BASE_URL/metadata.$METADATA_VERSION.$KEY_VERSION.sjson"`.
- Fetch (`RepoRetriever.kt#fetchRepo`): se já há repo em cache, envia `If-None-Match` com o `ETag` anterior; aceita `200 OK` (parseia novo repo) ou `304 Not Modified` (reusa repo atual). Se repo é dummy (sem cache), faz GET simples e exige `200 OK`.
- O `ETag` da resposta HTTP é armazenado (`Repo.eTag`). O cache local também guarda `eTag` + JSON verificado (formato de cache interno, separado do formato do repo na rede).

## 2. Formato do arquivo `.sjson` e assinatura

Comentário/implementação em `RepoRetriever.kt#fetchInner`:

- O corpo baixado é: `JSON UTF-8` + `\n` (1 byte) + assinatura em base64 (campo de 100 bytes; "real size is 74 bytes") + `\n` (1 byte).
- O JSON verificado é `bytes[0 .. size-102)`; a assinatura é `bytes[size-101 .. size-1)` (string UTF-8, base64).
- A assinatura é verificada sobre os bytes do JSON (`FileVerifier.verifySignature(unverifiedJson, signature)`).
- `FileVerifier.kt`: chave pública Signify (base64, 42 bytes decodificados: algoritmo 2 bytes + key id 8 bytes + chave Ed25519 32 bytes). Assinatura Signify (base64, 74 bytes: algoritmo 2 bytes + key id 8 bytes + assinatura Ed25519 64 bytes). Algoritmo esperado: `"Ed"`. Verificação Ed25519 (BouncyCastle); falha lança `GeneralSecurityException`.
- Após verificar: parseia `JSONObject` do JSON. Rejeita downgrade se `repo.timestamp < minTimestamp` (`GeneralSecurityException("repo downgrade")`).

## 3. JSON de topo (`Repo.kt`)

Objeto lido por `Repo(json, eTag, isDummy)`:

- `time` (Long, **obrigatório**): timestamp do repo (`json.getLong("time")`).
- `packages` (objeto, **obrigatório**): mapa `nomeDoPacoteManifest -> objeto do pacote`.
- `fsVerityCerts` (objeto, opcional): mapa `id -> certificado X.509 em base64`; usado para selecionar um cert confiável (`FileIntegrityManager.isAppSourceCertificateTrusted`) e expor `repo.fsVerityCertificateId` (somente lógica SDK/instalador específica; pode ser omitido).

## 4. Pacote (`RPackageContainer`, entrada em `packages`)

Chave do objeto: nome do pacote no manifesto (`manifestPackageName`).

Campos lidos (principais):
- `signatures` (array de strings hex SHA-256, **obrigatório**): digests de certificados de assinatura válidos (`json.getJSONArray("signatures")`; cada um vira 32 bytes). Nome histórico no JSON: `"signatures"`.
- `variants` (objeto, **obrigatório**): mapa `versionCode(string) -> objeto da variante`.
- `originalPackage` (string, opcional): nome original do pacote (suporte a rename via original-package para apps de sistema).
- `description` (string, opcional).
- `source` (string, opcional): enum `PackageSource` (`GrapheneOS`, `GrapheneOS_build`, `Mirror`, `Google`); default `GrapheneOS_build` se ausente.
- `noCode` (bool, opcional, default `false`).
- `isTopLevel` (bool, opcional, default `true`).
- `showAutoUpdateNotifications` (bool, opcional, default `!noCode`).
- `isSharedLibrary` (bool, opcional, default `false`).
- `packagesAllowedToTriggerUpdate` (array de strings, opcional).
- `iconType` (string, opcional): se presente, ícone em `"$REPO_BASE_URL/packages/$manifestPackageName/icon.$iconType"`.
- `iconSha256` (string, obrigatório quando há `iconType`) e `iconSize` (int, obrigatório quando há `iconType`).
- `group` (string, opcional): agrupa pacotes para canal de release compartilhado.
- `deps2` / `deps` (array de strings, opcional): dependências dinâmicas (ver `Dependencies.kt`).
- `hasFsVeritySignatures` (bool, opcional, default `false`; relevante só em SDK < 35).
- `requestUpdateOwnership` (bool, opcional, default `true`).
- `optOutOfBulkUpdates` (bool, opcional, default `false`).
- Filtros estáticos (`checkStaticDeps`): `supportedDevices` (array de strings; compara com `Build.DEVICE`), `requiredSystemFeatures` (array de strings, formato de dependência complexa), `staticDeps` (array de strings, formato de dependência complexa). Se não passarem, o pacote/variante é ignorado.

Formato de dependências:
- Dinâmica (`deps`/`deps2`, `Dependencies.kt`): `"nome [minVersion] [flags]"` (separado por espaço). `minVersion` default `0`. Flags conhecidas: `SkipIfMissing` (separadas por vírgula); flags desconhecidas são ignoradas (compatibilidade).
- Estática/complexa (`staticDeps`, `requiredSystemFeatures`, `ComplexDependency`): `"lhs"` ou `"lhs op version"` onde `op` pode ser `>=`, `==`, `<`.

## 5. Variante (`RPackage`, entrada em `variants`)

A chave do objeto é o `versionCode` (string parseada para `Long`).

Campos lidos:
- `label` (string, **obrigatório**).
- `apks` (array de strings, **obrigatório**): nomes dos APKs/splits (ex.: `base.apk`, `config.arm64_v8a.apk`).
- `apkHashes` (array hex SHA-256, **obrigatório**).
- `apkSizes` (array de inteiros/long, **obrigatório**): tamanho descompactado.
- `apkBrSizes` (array de inteiros/long, **obrigatório**): tamanho comprimido (Brotli, usado para download).
- `apkBrHashes` (array hex SHA-256, **obrigatório**): hash do conteúdo comprimido.
- `versionName` (string, opcional; default = `versionCode.toString()`).
- `description` (string, opcional; fallback para o do container).
- `releaseNotes` (string, opcional).
- `deps2` / `deps` (array, opcional; fallback para o do container).
- `channel` (string, opcional; default `stable`). Valores do enum `ReleaseChannel`: `alpha`, `beta`, `stable` (ordem de estabilidade crescente; seleção escolhe a variante com canal >= canal preferido, ou a última).
- `availableDeltaVersions` (array de long, opcional; default vazio).
- Deltas (opcionais; se presentes, comprimentos devem ser consistentes): `apkDeltaSrcHashes`, `apkDeltaSizes`, `apkDeltaHashes` (comprimento = `numDeltas * numApks`).
- Assinaturas v4/fsv (opcionais, condicionadas por SDK): `v4SignatureSizes`, `v4SignatureHashes`, `fsvSignatureSizes`, `fsvSignatureHashes`.
- `hasV4Signatures` (bool, opcional, default `false`; relevante SDK >= 35).
- Filtros: `minSdk` (int), `maxSdk` (int), `abis` (array de strings), além de `staticDeps`/`requiredSystemFeatures`/`supportedDevices` também aceitos no nível da variante.

Observações do código:
- Todos os arrays por-APK devem ter o mesmo comprimento (`names/hashes/sizes/brSizes/brHashes/...`).
- O tipo do APK é inferido pelo nome: sem `config.` => `UNCONDITIONAL`; sufixo `dpi` => density; ABI conhecida (`armeabi_v7a`, `x86`, `arm64_v8a`, `x86_64`) => ABI; caso contrário => LANGUAGE.
- URL de download de arquivo APK: `"$REPO_BASE_URL/packages/${pkg.manifestPackageName}/${pkg.versionCode}/${fileName}"`.

## 6. Exemplo mínimo (esqueleto) — 1 app fictício de privacidade

> Esqueleto ilustrativo (valores de hash/tamanho são placeholders com formato esperado). Inclui apenas campos que o código lê; os marcados como obrigatórios acima estão presentes. Sem deltas, sem ícone, canal `stable`.

```json
{
  "time": 1792550000,
  "packages": {
    "com.example.privacyshield": {
      "description": "Exemplo fictício de app de privacidade (esqueleto).",
      "source": "GrapheneOS_build",
      "isTopLevel": true,
      "signatures": [
        "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
      ],
      "variants": {
        "100": {
          "label": "Privacy Shield",
          "versionName": "1.0.0",
          "channel": "stable",
          "releaseNotes": "Versão inicial.",
          "apks": [
            "base.apk"
          ],
          "apkHashes": [
            "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
          ],
          "apkSizes": [
            1234567
          ],
          "apkBrSizes": [
            900000
          ],
          "apkBrHashes": [
            "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
          ]
        }
      }
    }
  }
}
```

### O que o cliente esperaria além do JSON (para funcionar de verdade)

- Servir o metadado em `REPO_BASE_URL/metadata.1.<KEY_VERSION>.sjson` com o formato de assinatura Signify descrito acima (JSON assinado pela chave Ed25519 correspondente a `BuildConfig.REPO_PUBLIC_KEY`).
- Servir os APKs em `REPO_BASE_URL/packages/com.example.privacyshield/100/base.apk` (e splits, se houver), com hashes/tamanhos coerentes com os arrays.
- `signatures` deve conter o digest SHA-256 (hex) do certificado de assinatura real do APK; caso contrário a instalação/verificação falhará.
- Campos/URLs opcionais omitidos no exemplo: `iconType`/`iconSha256`/`iconSize` (ícone), deltas (`availableDeltaVersions` + `apkDelta*`), `v4Signature*`/`fsvSignature*`, `fsVerityCerts`, `deps`/`deps2`, `staticDeps`.

## 7. Lacunas / notas (o que o código não define aqui)

- O valor real de `REPO_BASE_URL`, `REPO_PUBLIC_KEY` e `REPO_KEY_VERSION` vem de `BuildConfig` (não está definido nestes arquivos). O formato/uso está claro; os valores concretos dependem do build.
- O processo externo de geração do `.sjson` (ferramenta que assina e monta o arquivo) não está neste repositório; a verificação/consumo está em `RepoRetriever.kt`/`FileVerifier.kt`.
- O exemplo é um esqueleto estrutural mínimo; hashes/tamanhos/assinatura devem ser gerados a partir dos artefatos reais. 
