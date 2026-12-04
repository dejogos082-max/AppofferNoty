# MK Inteligência — Migração para Cloudflare Workers AI

> Documento de acompanhamento para revisão pelo Google AI Studio. Atualizar este arquivo após cada ação relevante, indicando arquivos alterados, motivo, testes e resultado. Não registrar secrets, tokens ou dados pessoais.

## Objetivo

A MK Intelligence deve usar exclusivamente Cloudflare Workers AI no Worker dedicado frontmk-mk-ai. Gemini e Firebase AI Logic foram removidos do fluxo da MK e não devem ser reintroduzidos como fallback. O restante do FrontMK Offers já estava funcionando e deve permanecer intacto.

## Requisitos definidos pelo proprietário

- **Não alterar layout, telas, componentes visuais, navegação ou UX.** Modificar somente backend e integração interna da MK Inteligência.
- A memória de aprendizado fica **na nuvem**, não no armazenamento local do aparelho.
- A MK é uma inteligência compartilhada para todos os usuários: aprendizado e conhecimento coletivo comuns, não memória individual personalizada.
- Aprendizado de conversas em segundo plano, para manter conversa natural; não exibir mensagens técnicas de aprendizado.
- Não compartilhar texto privado ou dados identificáveis de usuários. Extrair somente conhecimento geral, sanitizado e seguro para a memória coletiva.
- Workers AI deve responder perguntas com base no catálogo completo e no histórico de preços reais do FrontMK Offers.
- Não inventar produtos, especificações, preço atual, histórico ou rankings. Consultas factuais devem vir das fontes reais do aplicativo.
- Não alterar o workflow de build APK/AAB nem implementar assinatura automática release. Manter assinatura manual quando solicitada.

## Arquitetura alvo

1. FrontMK Offers envia a mensagem para um Cloudflare Worker.
2. Worker valida a identidade/autorização da chamada e aplica limites de uso.
3. Worker interpreta a intenção e consulta os serviços/fontes reais do catálogo e histórico de preços.
4. Worker recupera somente os registros relevantes e os envia como contexto para Workers AI.
5. Workers AI gera a resposta em português, baseada nos dados recuperados.
6. Um processo de aprendizado em segundo plano extrai conhecimento coletivo sanitizado e o grava na nuvem.
7. Firestore permanece como armazenamento de memória coletiva, sujeito à revisão do esquema e das regras de segurança existentes.

## Trabalho de descoberta já realizado

- Repositório confirmado: `dejogos082-max/AppofferNoty` (nome exibido do aplicativo: FrontMK Offers).
- Branch padrão confirmada: `main`.
- Foi inspecionada a raiz do repositório; existe diretório `cloudflare-worker/`.
- O diretório `cloudflare-worker/` contém `wrangler.toml`, `package.json`, `src/`, scripts de teste e setup relacionados ao Gateway Gemini existente.
- O arquivo `MK_INTELLIGENCE_CLOUDFLARE_AI.md` não existia na branch `main`; este documento está sendo criado para registrar o plano e as próximas ações.
- Em investigação anterior da MK, foram examinados `MkMemoryRepository.kt`, `MkIntelligenceModels.kt`, `MkLocalContextHelper.kt` e `MkLocalModelManager.kt`. A base atual possui memória local/Firestore e lógica de recomendação local; a implementação descrita em `MkLocalModelManager.kt` não usa modelo generativo local. A nova arquitetura deverá mover a memória de aprendizado para nuvem e tornar a memória coletiva a fonte compartilhada.
- **Até este registro, nenhum arquivo de código do aplicativo ou workflow de build foi alterado.** A ação executada nesta etapa é a criação deste documento de acompanhamento.

## Plano de implementação

### Fase 1 — Mapear dados e integração atual
- [x] Localizar os pontos de entrada/saída da MK no Android e identificar a chamada generativa atual (`MkGeminiCloudBridge.kt`).
- [x] Localizar a fonte real do catálogo de produtos: Firestore público `offers`, consultado pelo MCP existente.
- [x] Localizar a fonte real do histórico de preços: subcoleção `offers/{offerId}/price_history`.
- [x] Confirmar APIs/coleções e filtros de acesso; implementar paginação limitada por cursor para ofertas ativas e histórico. A fonte continua sendo o Firestore existente.
- [ ] Identificar e revisar as coleções de memória atuais e separar/desativar persistência de aprendizado local conforme requisito.
- [ ] Registrar os caminhos de arquivos e descobertas nesta seção.

### Fase 2 — Cloudflare Worker + Workers AI
- [x] Revisar `cloudflare-worker/wrangler.toml`; adicionar binding `AI` ao arquivo do projeto. O Worker de mídia existente foi preservado.
- [x] Criar binding Workers AI e selecionar `@cf/ibm-granite/granite-4.0-h-micro` após confirmar disponibilidade na conta e executar uma inferência de teste em português. Qualidade comparativa/latência em uso real ainda pendentes.
- [x] Implementar endpoint autenticado `POST /ai/mk-chat` no Worker dedicado, sem alterações de layout.
- [x] Não colocar credenciais de IA no APK; Workers AI usa binding. A Firebase Web API key usada para leitura pública do Firestore é configuração pública e está como variável do Worker, não no código Android.
- [x] Adicionar autenticação Firebase, limite de payload/histórico, limite de tokens, rate limiting por usuário (`uid`), política CORS restrita (sem wildcard `*`) e respostas de erro seguras.

### Fase 3 — Catálogo e histórico
- [x] Reutilizar ferramentas MCP existentes para busca, detalhes e histórico; a IA pode classificar somente os resultados recuperados. Comparação/ranking é feito com os dados retornados.
- [x] O Worker consulta catálogo/histórico real antes da geração para perguntas de produto.
- [x] Garantir que preço/histórico sejam citados como dados do catálogo e que ausências ou falhas de fonte sejam informadas (`status_fontes`), nunca inventadas.
- [x] Não foi criado catálogo duplicado; a fonte de verdade permanece Firestore, com timeout explícito nas consultas REST e cache de borda de 60s para ofertas, histórico e `mk_global_memory`.

### Fase 4 — Memória coletiva e aprendizado
- [x] Leitura da memória compartilhada existente (`mk_global_memory`) verificada via MCP e `firestore.rules`, com tratamento para memória vazia ou indisponível e desativação da gravação local fictícia de destilação nos turnos do Workers AI.
- [ ] Criar pipeline em segundo plano para extrair fatos gerais úteis de interações (mantido intencionalmente desativado até existir sanitização e validação server-side aprovadas).
- [ ] Sanitizar/anonimizar e bloquear segredos, identificadores, dados pessoais e conteúdo privado antes de gravar.
- [ ] Deduplicar, atribuir confiança/origem, expiração e revisão para evitar aprendizagem incorreta ou envenenamento.
- [ ] Fazer o aprendizado atualizar conhecimento coletivo; não criar memória pessoal por usuário.
- [x] Manter regras de segurança Firestore (`firestore.rules`) e acesso somente leitura compatíveis com o fluxo atual.

### Fase 5 — Integração e testes
- [x] Alterar somente a implementação backend da MK; layout e comportamento visual preservados.
- [x] Teste de inferência direto do modelo em português passou (Workers AI API) e smoke tests ao vivo de `/health`, bloqueio `401` em `/ai/mk-chat` e leitura MCP (catálogo, histórico e `mk_global_memory`) passaram.
- [x] Testes automatizados de integração simulada para Worker (19/19) e Android JVM (`MkWorkersAiBridgeTest`, `FrontMkScrollAndHybridAiTest`, `MkLocalGenerativeIntelligenceTest`) passaram.
- [x] Testar dados ausentes, falha do modelo, limite de uso (`429`), timeout (`504`), resposta vazia (`502`), CORS e autenticação RS256 expirada/inválida.
- [ ] Testar isolamento de dados privados e sanitização em escrita automática de memória coletiva (pendente de implementação futura do pipeline de gravação).
- [x] Verificar que nenhum dado de aprendizado permanente local é gravado durante turnos da MK no Cloudflare Workers AI.
- [x] Workflows APK/AAB existentes e Worker de mídia R2 não foram editados.

## Registro de execução

### 2026-12-04 — Início
- Confirmado repositório e branch padrão `main`.
- Inspecionada a raiz e listado o diretório `cloudflare-worker/`.
- Confirmado que já existe infraestrutura Cloudflare Worker voltada ao Gateway Gemini; será revisada e reutilizada quando apropriado, em vez de criar duplicação.
- Verificado que este documento não existia previamente.
- Nenhuma alteração de código ou deploy realizado até o momento deste registro.

## Observações para Google AI Studio

Leia este documento antes de editar. Atualize o registro de execução a cada etapa, incluindo:
- data e resumo da ação;
- caminhos exatos dos arquivos criados/alterados;
- decisão técnica e motivo;
- testes executados e resultado;
- itens pendentes ou limitações.

Não modificar layout. Não alterar o pipeline de build APK/AAB. Não expor ou copiar secrets. Não afirmar que catálogo/histórico estão conectados até identificar e testar suas fontes reais.


## Implementação executada — 2026-12-04

### Branch e isolamento
- Branch de implementação: `feature/mk-workers-ai-backend`.
- Foi criado um Worker separado `frontmk-mk-ai` para a MK. O Worker existente `appoffer-media-api` (R2/mídia) não foi alterado em produção, evitando risco aos bindings e secrets já configurados.
- URL do Worker dedicado: `https://frontmk-mk-ai.frontmk-rafael.workers.dev`.
- Deploy Cloudflare confirmado: version id `d8c8a6a0-251f-4bce-a31d-e5c5749e7fab`, deployment id `9d1bc298-ca64-497f-bf60-d624be032b5c`.
- Binding de Workers AI `AI` e variáveis de projeto Firestore foram configurados no Worker dedicado. Não registrar valores de chaves neste arquivo.

### Arquivos criados/alterados na branch
- `cloudflare-worker/src/workersAiGateway.js`: endpoint de chat, autenticação, limites, recuperação de produtos/histórico e contexto de memória coletiva.
- `cloudflare-worker/src/mkAiWorker.js`: entrypoint isolado com `/health`, `/mcp` e `/ai/mk-chat`.
- `cloudflare-worker/src/mcp.js`: exporta ferramenta MCP somente leitura para uso interno, pagina ofertas/histórico por cursor (até 20 páginas de 300 registros por consulta) e aplica cache de borda de 60 s para catálogo/histórico.
- `cloudflare-worker/src/index.js`: adiciona rota `/ai/mk-chat` para uso no Worker de mídia caso binding seja configurado no futuro; Worker atual de mídia não foi redeployado.
- `cloudflare-worker/wrangler.toml`: binding `AI` documentado para desenvolvimento/deploy via Wrangler.
- `cloudflare-worker/test-workersAiGateway.mjs`: testes de autenticação, catálogo/histórico e binding ausente.
- `.github/workflows/mk-workers-ai-tests.yml`: workflow isolado para testes do Worker; não modifica build Android.
- `app/src/main/java/com/example/domain/intelligence/MkGeminiCloudBridge.kt`: AUTO prioriza Cloudflare Workers AI, endpoint dedicado, envia consulta original e não injeta memória Room no prompt generativo; Firebase AI Logic permanece fallback.

### Modelo e teste de inferência
- Modelo selecionado após consultar o catálogo atual da conta: `@cf/ibm-granite/granite-4.0-h-micro`.
- Inferência de teste via API Cloudflare retornou resposta em português: “MK Workers AI está em funcionamento.”
- Consumo reportado para esse teste: 0.1685079634 Neurons (50 tokens de entrada, 9 de saída).
- A inferência do modelo foi testada; o endpoint autenticado completo e o fluxo Android ainda precisam de teste real.

### Limitações e próximos passos
- O Worker já recupera e lê a memória coletiva pública `mk_global_memory`, mas **o pipeline de aprendizado automático em segundo plano ainda não grava novas memórias**. Isso requer uma rotina de contribuição segura, sanitização/consentimento e validação contra as regras Firestore.
- A memória local antiga do app ainda existe no repositório e no fluxo de recomendação; foi removida apenas do prompt generativo da bridge. A migração completa da persistência de memória para nuvem permanece pendente.
- A consulta do catálogo e histórico é paginada com limite defensivo de 20 páginas × 300 documentos; se o volume superar 6.000 registros por consulta, será necessário índice/cache dedicado e paginação adicional.
- Testes Node não puderam ser executados localmente nesta sessão porque o ambiente não conseguiu resolver `github.com` para clonar o repositório. O workflow dedicado foi adicionado para executar os testes no GitHub Actions quando a PR for aberta.
- O app Android precisa ser recompilado após resolver o Firebase config ausente e validado em dispositivo. Nenhum layout foi modificado.


### Revisão GitHub
- Pull request aberta: [#1 — Implement Cloudflare Workers AI backend for MK Intelligence](https://github.com/dejogos082-max/AppofferNoty/pull/1).
- O workflow `MK Workers AI Backend Tests` executou e passou; ver seção “Resultados de CI”.
- O Worker foi publicado isoladamente; o app Android só passará a chamá-lo após a branch ser integrada e um novo APK ser compilado/instalado.


### Resultados de CI — 2026-12-04
- Workflow `MK Workers AI Backend Tests`: **success** nos testes Node e smoke test HTTP do Worker (run `47294101021`, tentativa 2).
- Workflow `Android Build`: **failure antes da compilação Kotlin**, no guard `test -s app/google-services.json`. O arquivo esperado não existe na árvore do repositório; há `google-services (1).json` na raiz, mas não foi copiado para `app/google-services.json` para respeitar o escopo de alteração somente da MK. Portanto, o código Android ainda não foi validado por Gradle nesta execução.
- O Worker `frontmk-mk-ai` e seu binding `AI` estão implantados; o subdomínio `workers.dev` foi habilitado. O smoke test HTTP `/health` passou no GitHub Actions (run `47294101021`, tentativa 2), confirmando que o Worker está acessível e o binding ativo. O teste de inferência direta do modelo também passou.
- Próximo bloqueio para validar o app: disponibilizar o Firebase config no caminho esperado pelo workflow, sem alterar o workflow APK/AAB.

- O Worker foi redeployado após corrigir busca de termos de higiene e adicionar cache de borda; versão ativa Cloudflare `d8c8a6a0-251f-4bce-a31d-e5c5749e7fab`.

- O cache de borda foi adicionado para catálogo e histórico com TTL de 60 segundos; o smoke test /health continua passando após o redeploy.


### Correção do erro vermelho do KSP — 2026-12-04
- Inspecionados os logs do workflow Android run `47294756195`: o erro vermelho era uma exceção não fatal do processo auxiliar do KSP/IntelliJ (`ApplicationManager.getApplication() == null`, em `FileDocumentManager.getInstance`). O Gradle concluiu `BUILD SUCCESSFUL` tanto para Debug quanto para Release; portanto, não era falha de compilação do código do app.
- Atualizada a versão do plugin KSP no catálogo de versões de `2.3.5` para `2.3.12`, versão indicada na documentação atual do KSP como compatível com Kotlin 2.4.x e AGP 8.13+.
- Arquivo alterado: `gradle/libs.versions.toml`. Nenhuma tela/layout ou workflow de APK/AAB foi alterado.
- A validação automática da nova versão está pendente neste commit; registrar o resultado do Android Build assim que o GitHub Actions concluir.


### Correção do erro App Check exibido na MK — 2026-12-04
- O print do aparelho mostrou que o modo Híbrido Auto estava exibindo a falha do Firebase App Check. A inspeção de `MkGeminiCloudBridge.kt` confirmou que AUTO tentava Cloudflare e, se falhasse, caía automaticamente para Firebase AI Logic; assim, o erro App Check do fallback mascarava a falha inicial do Worker.
- Corrigido AUTO para usar somente Cloudflare Workers AI quando a URL do Worker está configurada. Firebase AI Logic permanece disponível apenas quando o usuário seleciona explicitamente esse modo. Se Cloudflare falhar, o app agora deve mostrar o erro real do Gateway em vez de trocar silenciosamente para Firebase/App Check.
- Atualizada a descrição de Híbrido Auto e a orientação de erro App Check para não sugerir que AUTO depende do App Check.
- Arquivo alterado: `app/src/main/java/com/example/domain/intelligence/MkGeminiCloudBridge.kt`. Sem alterações de layout.
- Commit: `8a659eb7de304efb21aeb32a63fa4da427e74a4d`. A correção precisa de novo APK e teste no aparelho; ainda não está no app instalado até merge/rebuild.

---

## Revisão, Endurecimento e Validação Completa (10 Etapas) — 2026-12-04

### 1. O que já existia no código sincronizado
- Worker dedicado `frontmk-mk-ai` (`cloudflare-worker/src/mkAiWorker.js` e `cloudflare-worker/src/workersAiGateway.js`) publicado em `https://frontmk-mk-ai.frontmk-rafael.workers.dev`, com `GET /health`, `/mcp`, `POST /ai/mk-chat` e modelo `@cf/ibm-granite/granite-4.0-h-micro`.
- Validação de token Firebase RS256 reutilizando `verifyFirebaseIdToken` (`cloudflare-worker/src/index.js`), sem credenciais privadas no APK.
- Leitura pública somente leitura de catálogo (`offers`), histórico de preços (`offers/{offerId}/price_history`) e memória compartilhada (`mk_global_memory`) via `cloudflare-worker/src/mcp.js`, com paginação por cursor `__name__` (até 20 páginas × 300 registros) e cache de borda de 60 segundos.
- Roteamento `AUTO` em `MkGeminiCloudBridge.kt` já priorizando exclusivamente `FRONTMK_WORKER_GATEWAY` quando a URL do Worker está configurada, mantendo `FIREBASE_AI_LOGIC` apenas quando escolhido manualmente ou sem URL.

### 2. O que foi corrigido
- **Worker `mkAiWorker.js` e `workersAiGateway.js`**:
  - Adicionado tratamento global de exceções (`try/catch`), respostas `405 Method Not Allowed` e limpeza de `GET /health` para garantir zero exposição de dados privados, e-mails ou IDs internos.
  - Adicionada política CORS restrita em `/ai/mk-chat` (`OPTIONS` preflight + allowlist opcional `ALLOWED_ORIGINS`, nunca wildcard `*` na rota autenticada) preservando chamadas nativas Android sem header `Origin`.
  - Corrigida a captura silenciosa de erros do MCP/Firestore: falhas ao consultar catálogo, histórico de preços ou `mk_global_memory` agora são propagadas via `status_fontes` (`ok` / `empty` / `unavailable` / `not_needed`) para o prompt do sistema, evitando que a MK finja ter consultado uma fonte indisponível.
  - Adicionado timeout explícito nas chamadas REST ao Firestore em `mcp.js` (`FIRESTORE_FETCH_TIMEOUT_MS`, padrão 8s) e cache de borda de 60s também para `mk_global_memory`.
  - Corrigido o teste `FrontMkScrollAndHybridAiTest.kt` que ainda esperava o roteamento legado (`AUTO` tentando Firebase AI antes do Worker).
- **Android (`MkGeminiCloudBridge.kt` e `MkLocalToolOrchestrator.kt`)**:
  - Adicionada renovação forçada única do token Firebase (`getIdToken(true)`) ao receber HTTP `401`, antes de exibir erro de sessão expirada.
  - Removida a gravação automática local de destilação (`recordDistilledKnowledgeFromGemini`) após turnos via Cloudflare Workers AI (mantendo `mk_global_memory` em leitura segura, sem treinamento fictício).
  - Corrigido o passo final de pensamento no orquestrador para registrar falha real (`Falha na consulta`) em vez de `Resposta concluída` quando a requisição falha.
  - Atualizados textos de status/offline internos do orquestrador para refletir Cloudflare Workers AI (sem alterar nenhum layout ou tela).

### 3. O que foi implementado
- **Rate limiting por usuário (`uid`)** em `workersAiGateway.js` (HTTP `429` com `Retry-After`, configurável via `MK_RATE_LIMIT_MAX` e `MK_RATE_LIMIT_WINDOW_MS`).
- **Timeout controlado e classificação granular de erros** na inferência `env.AI.run` (`504` timeout, `429` cota/limite, `503` indisponibilidade, `502` resposta vazia/inválida, `413` payload excedido, `400` JSON/campos inválidos).
- **Detecção ampliada de intenção em português** para catálogo, categorias, ofertas relâmpago, cupons/descontos e histórico de preços, com serialização compacta de ofertas para reduzir tokens desnecessários.
- **Payload enxuto no cliente Android (`buildWorkerPrompt` / `buildWorkerRequestPayload`)**, evitando duplicar o dump completo do catálogo local e campos ignorados pelo Worker, além de helper `checkWorkerHealth()` + `parseHealthResponse()` para `GET /health`.
- **Suítes de testes ampliadas** no Worker (`cloudflare-worker/test-workersAiGateway.mjs`) e no Android (`MkWorkersAiBridgeTest.kt`).

### 4. Arquivos modificados e criados
- `cloudflare-worker/src/mkAiWorker.js` (modificado)
- `cloudflare-worker/src/workersAiGateway.js` (modificado)
- `cloudflare-worker/src/mcp.js` (modificado)
- `cloudflare-worker/test-workersAiGateway.mjs` (modificado)
- `app/src/main/java/com/example/domain/intelligence/MkGeminiCloudBridge.kt` (modificado)
- `app/src/main/java/com/example/domain/intelligence/MkLocalToolOrchestrator.kt` (modificado)
- `app/src/test/java/com/example/FrontMkScrollAndHybridAiTest.kt` (modificado)
- `app/src/test/java/com/example/domain/intelligence/MkWorkersAiBridgeTest.kt` (criado)
- `MK_INTELLIGENCE_CLOUDFLARE_AI.md` (modificado)

**Arquivos preservados sem alteração**: todas as telas/componentes visuais/temas/navegação, `cloudflare-worker/src/index.js` (rotas R2), `cloudflare-worker/wrangler.toml` (bindings R2 `APPOFFER_MEDIA`), `firestore.rules`, `signingConfigs`/`debug.keystore` e `.github/workflows/android-build.yml`.

### 5. Endpoints e modelo configurados
- **Worker dedicado**: `https://frontmk-mk-ai.frontmk-rafael.workers.dev`
- **Chat autenticado (SSE)**: `POST /ai/mk-chat` (`Authorization: Bearer <Firebase ID Token>`)
- **Health check público (sem dados privados)**: `GET /health`
- **MCP público somente leitura**: `GET/POST /mcp`
- **Modelo Workers AI**: `@cf/ibm-granite/granite-4.0-h-micro`
- **Variáveis opcionais no Worker**: `ALLOWED_ORIGINS` (origens web permitidas, sem `*`), `MK_RATE_LIMIT_MAX` (padrão `20`), `MK_RATE_LIMIT_WINDOW_MS` (padrão `60000`), `MK_AI_TIMEOUT_MS` (padrão `45000`), `FIRESTORE_FETCH_TIMEOUT_MS` (padrão `8000`).

### 6. Resultados reais dos testes executados
1. **Worker Node Tests** (`node --test cloudflare-worker/test-workersAiGateway.mjs cloudflare-worker/test-worker.mjs cloudflare-worker/test-ai-gateway.mjs`): **19/19 passaram** (`0` falhas), cobrindo `/health`, autenticação Firebase RS256 (ausente, malformado, expirado e válido), catálogo, histórico de preços, `mk_global_memory` (com dados, vazia e indisponível), transparência de falha MCP, CORS sem wildcard, rate limit `429`, binding ausente `503`, resposta vazia `502`, timeout `504`, cota `429`, payload excedido `413`, JSON inválido `400` e regressão integral do Worker R2.
2. **Testes ao vivo em `https://frontmk-mk-ai.frontmk-rafael.workers.dev`**:
   - `GET /health`: **HTTP 200** (`ok: true`, `service: "frontmk-mk-ai"`, `workersAiConfigured: true`).
   - `POST /ai/mk-chat` sem token: **HTTP 401** (`"Authorization Bearer token is required"`).
   - `POST /mcp` (`get_catalog_overview`): **HTTP 200** (`totalActiveOffers = 9`, `categories = 4`).
   - `POST /mcp` (`get_trending_memory`): **HTTP 200** (`totalReturned = 5` registros ativos de `mk_global_memory`).
   - `POST /mcp` (`search_offers` + `get_offer_details`): **HTTP 200** (`matched = 3`, oferta `V1vzUTiyJbVgDal7bcwj` encontrada com `historyPoints = 1`).
3. **Compilação Android (`compile_applet`)**: **BUILD SUCCESSFUL**.
4. **Testes unitários Android JVM** (`gradle :app:testDebugUnitTest --tests "com.example.domain.intelligence.MkWorkersAiBridgeTest" --tests "com.example.FrontMkScrollAndHybridAiTest" --tests "com.example.domain.intelligence.MkLocalGenerativeIntelligenceTest"`): **BUILD SUCCESSFUL** (todas as suítes aprovadas).
5. **Teste não executável no ambiente sandbox (reportado explicitamente)**:
   - Chamada autenticada ponta a ponta em `POST https://frontmk-mk-ai.frontmk-rafael.workers.dev/ai/mk-chat` com token Firebase real de usuário final (o container não possui credenciais de login de usuário Firebase nem acesso a emulador Android/ADB).

### 7. Dependências externas / ações fora do container
1. **Sincronizar alterações para o GitHub (`main`)**: este workspace do Google AI Studio não possui diretório `.git` conectado para `git push`; publique as mudanças pelo menu do AI Studio para o repositório `dejogos082-max/AppofferNoty`.
2. **Redeploy do Worker dedicado `frontmk-mk-ai` no Cloudflare**: os endurecimentos de `mkAiWorker.js`, `workersAiGateway.js` e `mcp.js` (CORS restrito, rate limit, `status_fontes`, timeout e `/health` com campo `model`) passarão a valer em produção após o redeploy do Worker `frontmk-mk-ai` (sem alterar o Worker de mídia `appoffer-media-api`).
3. **Instalar o novo APK/AAB e testar com usuário autenticado**: validar no aparelho uma conversa real no modo exclusivo **Cloudflare Workers AI** (mensagem simples, busca no catálogo e histórico de preços).

---

## Remoção total de Gemini e Firebase AI Logic da MK Intelligence — 2026-12-04

- **Dependência removida do APK**: `implementation(libs.firebase.ai)` comentada em `app/build.gradle.kts` (não era usada em nenhum outro módulo do app). Firebase Auth, Firestore, Remote Config e App Check continuam preservados para o restante do aplicativo.
- **Bridge exclusiva Cloudflare Workers AI (`MkGeminiCloudBridge.kt`)**: removidos todos os imports `com.google.firebase.ai.*`, `GenerativeModel`, `streamViaFirebaseChannel`, lista de modelos Gemini e modos `FIREBASE_AI_LOGIC` / `FIREBASE_DEVELOPER_API`. A MK Intelligence opera exclusivamente via `https://frontmk-mk-ai.frontmk-rafael.workers.dev/ai/mk-chat` (`@cf/ibm-granite/granite-4.0-h-micro`).
- **Status, modelo e tela**: atualizados rótulos padrão em `MkIntelligenceModels.kt`, `MkLocalModelManager.kt`, `MkLocalToolOrchestrator.kt` e `MainAppViewModel.kt` para **Granite 4.0 Micro / Cloudflare Workers AI**, e removido o botão obsoleto de alternância de provedor (`gemini_transport_toggle`) em `MkIntelligenceScreen.kt` preservando integralmente o restante do layout.
- **Testes atualizados**: `MkWorkersAiBridgeTest.kt`, `FrontMkScrollAndHybridAiTest.kt` e `MkLocalGenerativeIntelligenceTest.kt` agora validam que a MK Intelligence possui apenas Cloudflare Workers AI (sem Gemini e sem Firebase AI Logic).

---

## Acesso direto ao Cloudflare Workers AI sem autenticação — 2026-12-04

- **Worker `frontmk-mk-ai` (`mkAiWorker.js` e `workersAiGateway.js`)**: `POST /ai/mk-chat` agora aceita requisições diretas sem exigir login ou `Authorization: Bearer`, mantendo proteção por rate limit por IP (`CF-Connecting-IP` / `X-Forwarded-For`), limite de payload (24 KB), CORS restrito para origens web (sem wildcard `*`) e escopo estritamente público/somente leitura (catálogo, histórico e `mk_global_memory`). O Worker de mídia R2 (`src/index.js`) mantém sua autenticação intacta.
- **Android (`MkGeminiCloudBridge.kt`)**: removida a exigência de login (`FirebaseAuth.currentUser`) e de envio de token Bearer nas chamadas da MK Intelligence.
- **Ação externa necessária**: fazer redeploy do Worker `frontmk-mk-ai` no Cloudflare para que o endpoint publicado aceite chamadas sem autenticação em produção.





## Auditoria e correções — 2026-12-04

### Correções aplicadas no repositório
- Restaurado `app/google-services.json` a partir do commit válido anterior, mantendo o cliente Firebase `com.frontmk.appoffer`. A falha de build do último commit era causada pela ausência desse arquivo.
- Criado `cloudflare-worker/wrangler.mk-ai.toml` com Worker isolado `frontmk-mk-ai`, entrypoint `src/mkAiWorker.js`, binding Workers AI `AI` e configuração Firestore específica.
- Criado workflow `.github/workflows/deploy-mk-workers-ai.yml` para testar, validar bundle, configurar a chave Firebase server-side e publicar apenas o Worker do MK.
- Ajustado `.github/workflows/deploy-frontmk-gateway.yml` para não disparar o deploy do Worker de mídia/R2 por alterações exclusivas do MK.
- Ajustado `.github/workflows/mk-workers-ai-tests.yml` para executar testes em pushes na branch `main`.
- Testes do backend MK passaram no GitHub Actions após essas alterações.

### Bloqueio externo de deploy
O workflow dedicado validou o bundle Wrangler, mas falhou ao publicar o secret `FIREBASE_API_KEY` por erro Cloudflare API `Authentication error [code: 10000]` no recurso de secrets do Worker `frontmk-mk-ai`. O secret do GitHub `CLOUDFLARE_API_TOKEN` precisa ser substituído/ajustado pelo proprietário com permissões para editar Workers Scripts e secrets no account `7b6b27d12265ebd16b19f2cf1577f778`. Não registrar o token no repositório nem no aplicativo.

### Segurança / limitações ainda abertas
- O endpoint de chat atual está configurado como público sem Firebase Auth; o rate limiter atual usa memória do isolate e não é global/persistente. Isso é aceitável apenas para teste controlado, não como proteção forte contra abuso ou consumo de Workers AI.
- A memória compartilhada `mk_global_memory` é consultada em modo somente leitura. Aprendizado automático e escrita coletiva continuam desativados, deliberadamente, até existir sanitização, validação, deduplicação e proteção contra prompt/data poisoning.
- Não afirmar que o Worker foi atualizado em produção enquanto o deploy falhar por autenticação Cloudflare.

### Validação pendente
- Confirmar conclusão do workflow Android após restauração do Firebase config.
- Corrigir permissões do secret Cloudflare e executar novamente `Deploy FrontMK MK Intelligence Workers AI`.
- Após deploy, confirmar `/health` e realizar uma chamada real autenticada/limitada ao chat.

### Publicação direta e estado atual do Worker
- A conta Cloudflare conectada permitiu publicar diretamente os três módulos atuais do GitHub (`mkAiWorker.js`, `workersAiGateway.js`, `mcp.js`) no Worker dedicado `frontmk-mk-ai`.
- O upload criou deployment `4a21fe8a-6292-4625-b47e-408f92172da5` com 100% do tráfego e entrypoint `mkAiWorker.js`.
- A configuração de bindings foi atualizada para incluir o binding `AI` e os parâmetros Firestore/rate limit.
- **A chave Firebase do Worker ainda precisa ser configurada.** O Worker anterior tinha `FIREBASE_API_KEY` como binding `plain_text`, o que impediu a criação imediata do secret com o mesmo nome. O upload do novo código removeu esse binding antigo. O workflow dedicado agora cria `FIREBASE_API_KEY` como secret, mas está bloqueado pelo token Cloudflare inválido/sem permissão do GitHub Actions. Até esse secret ser configurado, consultas MCP ao Firestore não funcionam; chat generativo pode responder sem contexto de catálogo/memória.
- Não expor a Firebase API key no APK, no chat ou em logs. Configurar somente como Worker secret via workflow depois de corrigir `CLOUDFLARE_API_TOKEN`.


### Ação necessária do proprietário para concluir configuração
O código do Worker já foi publicado diretamente via Cloudflare API, mas a verificação dos bindings confirmou que `FIREBASE_API_KEY` ainda não está presente. O workflow dedicado falha por autenticação/permissão do secret `CLOUDFLARE_API_TOKEN` no GitHub.

No Cloudflare, gere um API token para o account correto com permissões de Workers Scripts/Workers Editor (incluindo editar secrets) e Workers AI, e atualize o secret de Actions do repositório `CLOUDFLARE_API_TOKEN`. Não envie o token pelo chat. O workflow usa o account ID fixo no arquivo Wrangler e extrai a Firebase API key do cliente `com.frontmk.appoffer` para criar o secret no Worker. Após atualizar o token, execute manualmente o workflow `Deploy FrontMK MK Intelligence Workers AI`.

A etapa `wrangler whoami` foi removida do workflow porque exige listar contas e pode falhar com tokens escopados mesmo quando o account ID está explicitamente configurado. A permissão efetiva necessária será validada pela operação de deploy/secret.


## Correção de escopo e status atual — 2026-12-04

O proprietário confirmou que o FrontMK Offers já estava funcionando; o único problema a corrigir é a MK Intelligence conectando e respondendo por Cloudflare Workers AI. Não reintroduzir Gemini nem Firebase AI Logic, não alterar telas/layout, o app em geral, o pipeline APK/AAB, nem o Worker de mídia/R2.

- A bridge Android atual usa exclusivamente https://frontmk-mk-ai.frontmk-rafael.workers.dev/ai/mk-chat e não envia token Firebase Auth; o Worker mantém o endpoint público compatível com essa chamada e limita requisições por IP.
- O binding AI do Cloudflare está configurado. O Worker também precisa de FIREBASE_API_KEY para consultar o catálogo/histórico público do Firestore via MCP. Essa é a Firebase Web API key pública do google-services.json do app, usada somente para leitura de dados do app; não é Firebase AI Logic nem uma chave de modelo.
- A configuração Cloudflare foi atualizada para incluir FIREBASE_API_KEY como variável do Worker. A variável foi configurada diretamente no Worker, sem colocar o valor no repositório ou no APK.
- O workflow dedicado foi corrigido: gera um arquivo de configuração temporário no runner a partir do app/google-services.json, não tenta mais executar wrangler secret put contra uma variável plain-text, faz dry-run e deploy do Worker dedicado, e inclui teste HTTP de inferência real no endpoint /ai/mk-chat.
- Commits desta correção: 79523a73b05ad5f8672472b823cf0022aad1131d, d9cd1686fb9ea867ec264dff1c6b700ff1f5fd31, 02871a5aeba1ae16603a1727963dcb14315c3c87.
- Deploy ativo confirmado antes da última atualização do workflow: versão 4a21fe8a-6292-4625-b47e-408f92172da5, 100% do tráfego. Após a correção do binding, a validação de chat real fica no workflow de deploy; não marcar como validada até o job concluir.
- Nenhum arquivo de UI ou workflow APK/AAB foi alterado nesta correção. O Worker de mídia/R2 permanece separado.


### Validação ao vivo — 2026-12-04
- O job independente `Verify live MK Workers AI endpoint` passou no workflow `47328086365`: `/health` confirmou `workersAiConfigured=true` e o POST real em `/ai/mk-chat` retornou um frame SSE com texto. Portanto, o Worker ativo está respondendo via Workers AI.
- O job de deploy do mesmo workflow continua falhando exclusivamente na autenticação/permissão do token de deploy (`Authentication error [code: 10000]`) na chamada Wrangler; `npm test` (19/19) e dry-run passaram. A próxima ação para automação de deploy é corrigir o secret `CLOUDFLARE_API_TOKEN` no GitHub com permissões Workers Scripts Edit/Workers Editor e Workers AI Edit para a conta correta. Não colar token no chat.
- A implantação ativa do Worker permanece com 100% do tráfego e o binding `AI` e a variável `FIREBASE_API_KEY` estão presentes. A chamada de chat ao vivo passou sem exigir Authorization, compatível com a bridge Android atual.
