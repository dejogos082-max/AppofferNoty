# Arquivos de Desofuscação e Símbolos Nativos — AppofferNoty

Com a otimização R8 ativada (`isMinifyEnabled = true` e `isShrinkResources = true`) e símbolos nativos em nível completo (`debugSymbolLevel = "FULL"`), todo build de release do **AppofferNoty** gera arquivos de mapeamento essenciais para traduzir stack traces ofuscados e crashes C++ no painel do Play Console.

---

## 1. Onde os arquivos são gerados após o build de release

Após executar o build do App Bundle de release (`gradle :app:bundleRelease` ou pelo workflow **Android Build** no GitHub Actions):

| Artefato | Caminho gerado | Versão preservada pelo script |
| --- | --- | --- |
| **Desofuscação DEX/R8 (Kotlin/Java)** | `app/build/outputs/mapping/release/mapping.txt` | `app/build/outputs/mapping/release/mapping-v<versionCode>.txt` |
| **Símbolos de depuração nativos (C++ / `liblume_metrics.so`)** | `app/build/outputs/native-debug-symbols/release/native-debug-symbols.zip` | `app/build/outputs/native-debug-symbols/release/native-debug-symbols-v<versionCode>.zip` |

> **Nota sobre símbolos nativos:** O projeto contém código C++ em `app/src/main/cpp/` (`CMakeLists.txt`, `metrics_engine.cpp`, `mk_intelligence_engine.cpp`). Quando o build de release roda com NDK e CMake instalados (como no workflow **Android Build**), o Gradle gera automaticamente `native-debug-symbols.zip` e também inclui os símbolos dentro do AAB em `BUNDLE-METADATA/com.android.tools.build.debugsymbols/`.

---

## 2. Como guardar o `mapping.txt` por versão

Logo após gerar o build de release, execute na raiz do projeto:

```bash
bash scripts/copy-mapping.sh
```

O script lê automaticamente o `versionCode` de `app/build.gradle.kts` (também aceita o número como parâmetro, ex.: `bash scripts/copy-mapping.sh 5`) e cria:

- `app/build/outputs/mapping/release/mapping-v<versionCode>.txt`
- `app/build/outputs/native-debug-symbols/release/native-debug-symbols-v<versionCode>.zip` (quando presente)

Guarde uma cópia desses arquivos fora da pasta `build/` (ou baixe-os dos artefatos do GitHub Actions) para cada versão enviada em produção, pois um `clean` ou novo build sobrescreve `mapping.txt`.

---

## 3. Como enviar o `mapping.txt` no Play Console

1. Acesse o **Play Console** e selecione o app **AppofferNoty** (`com.frontmk.appoffer`).
2. No menu lateral esquerdo, acesse **Versões** (ou **Teste e lançamento > Explorador de pacotes de apps**).
3. Selecione o pacote de app correspondente ao **`versionCode`** exato do build enviado (por exemplo, `versionCode 5`).
4. Abra a aba **Downloads** / **Arquivos de desofuscação** (ou **Versões > Arquivos de desofuscação**).
5. Clique em **Fazer upload do arquivo de desofuscação do ProGuard/R8** e selecione o arquivo `mapping-v<versionCode>.txt` (ou `mapping.txt`) gerado **exatamente pelo mesmo build** do AAB enviado.
6. Caso o botão de **Símbolos de depuração nativos** esteja disponível para essa versão e não tenha sido preenchido automaticamente pelo AAB, faça também o upload de `native-debug-symbols-v<versionCode>.zip`.
7. Salve e confirme que o status do `versionCode` exibe o arquivo de mapeamento associado.

> **Importante:** Cada compilação de release produz um mapa de nomes diferente. Nunca reutilize o `mapping.txt` de um build antigo ou de outro `versionCode`.
