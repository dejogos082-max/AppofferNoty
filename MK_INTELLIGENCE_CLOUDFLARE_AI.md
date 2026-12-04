# MK Inteligência — Migração para Cloudflare Workers AI

> Documento de acompanhamento para revisão pelo Google AI Studio. Atualizar este arquivo após cada ação relevante, indicando arquivos alterados, motivo, testes e resultado. Não registrar secrets, tokens ou dados pessoais.

## Objetivo

Substituir o backend generativo atual da MK (Firebase AI Logic/Gemini e Gateway FrontMK, que foram reportados como não funcionais) por Cloudflare Workers AI, mantendo a experiência de conversa e a interface existentes do FrontMK Offers.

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
- [x] Adicionar autenticação Firebase, limite de payload/histórico, limite de tokens e respostas de erro seguras. Rate limiting dedicado e política CORS restrita ainda pendentes.

### Fase 3 — Catálogo e histórico
- [x] Reutilizar ferramentas MCP existentes para busca, detalhes e histórico; a IA pode classificar somente os resultados recuperados. Comparação/ranking é feito com os dados retornados.
- [x] O Worker consulta catálogo/histórico real antes da geração para perguntas de produto.
- [ ] Garantir que preço/histórico sejam citados como dados do catálogo e que ausências sejam informadas, não inventadas.
- [x] Não foi criado catálogo duplicado; a fonte de verdade permanece Firestore. Cache/índice adicional não foi necessário nesta etapa.

### Fase 4 — Memória coletiva e aprendizado
- [ ] Definir esquema de memória coletiva no Firestore.
- [ ] Criar pipeline em segundo plano para extrair fatos gerais úteis de interações.
- [ ] Sanitizar/anonimizar e bloquear segredos, identificadores, dados pessoais e conteúdo privado antes de gravar.
- [ ] Deduplicar, atribuir confiança/origem, expiração e revisão para evitar aprendizagem incorreta ou envenenamento.
- [ ] Fazer o aprendizado atualizar conhecimento coletivo; não criar memória pessoal por usuário.
- [ ] Manter regras de segurança Firestore e acesso server-side compatíveis com o novo fluxo.

### Fase 5 — Integração e testes
- [x] Alterar somente a implementação backend da MK na branch de PR; layout e comportamento visual preservados.
- [x] Teste de inferência direto do modelo em português passou (Workers AI API). Teste ponta a ponta do Worker/app ainda pendente.
- [x] Testes automatizados de integração simulada para busca e histórico executados via GitHub Actions e passaram (run `47293593986`).
- [ ] Testar dados ausentes, preços desatualizados, falha do modelo, limite gratuito e timeout.
- [ ] Testar isolamento de dados privados e sanitização da memória coletiva.
- [ ] Verificar que nenhum dado de aprendizado permanente é gravado no aparelho.
- [x] Workflows APK/AAB existentes não foram editados; foi adicionado workflow separado apenas para testes do Worker.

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
