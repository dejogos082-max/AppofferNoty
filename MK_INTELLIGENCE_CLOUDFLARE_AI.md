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
- O arquivo `MK_INTELLIGENCE_CLOUDFLARE_AI.md` não existia na branch `main); este documento está sendo criado para registrar o plano e as próximas ações.
- Em investigação anterior da MK, foram examinados `MkMemoryRepository.kt`, `MkIntelligenceModels.kt`, `MkLocalContextHelper.kt` e `MkLocalModelManager.kt`. A base atual possui memória local/Firestore e lógica de recomendação local; a implementação descrita em `MkLocalModelManager.kt` não usa modelo generativo local. A nova arquitetura deverá mover a memória de aprendizado para nuvem e tornar a memória coletiva a fonte compartilhada.
- **Até este registro, nenhum arquivo de código do aplicativo ou workflow de build foi alterado.** A ação executada nesta etapa é a criação deste documento de acompanhamento.

## Plano de implementação

### Fase 1 — Mapear dados e integração atual
- [ ] Localizar os pontos de entrada/saída da MK no Android e identificar a chamada generativa atual.
- [ ] Localizar a fonte real do catálogo de produtos.
- [ ] Localizar a fonte real do histórico de preços por produto.
- [ ] Confirmar APIs/coleções, campos, paginação, filtros e regras de acesso; não duplicar catálogo sem necessidade.
- [ ] Identificar e revisar as coleções de memória atuais e separar/desativar persistência de aprendizado local conforme requisito.
- [ ] Registrar os caminhos de arquivos e descobertas nesta seção.

### Fase 2 — Cloudflare Worker + Workers AI
- [ ] Revisar `cloudflare-worker/wrangler.toml` e o Worker existente antes de editar.
- [ ] Adicionar binding de Workers AI e selecionar um modelo disponível após testar qualidade em português, contexto, latência e consumo.
- [ ] Implementar endpoint de chat da MK sem alterar UI.
- [ ] Manter chaves/credenciais somente em secrets do servidor; nunca embutir no APK.
- [ ] Adicionar validação de entrada, CORS restrito, rate limit, limites de tokens/contexto e respostas de erro seguras.

### Fase 3 — Catálogo e histórico
- [ ] Implementar ferramentas/funções de backend para busca de produtos, detalhes, comparação, consulta de histórico e ranking.
- [ ] Fazer o Worker buscar dados reais e relevantes antes da geração.
- [ ] Garantir que preço/histórico sejam citados como dados do catálogo e que ausências sejam informadas, não inventadas.
- [ ] Criar índice/cache apenas se necessário, com invalidação e fonte de verdade definida.

### Fase 4 — Memória coletiva e aprendizado
- [ ] Definir esquema de memória coletiva no Firestore.
- [ ] Criar pipeline em segundo plano para extrair fatos gerais úteis de interações.
- [ ] Sanitizar/anonimizar e bloquear segredos, identificadores, dados pessoais e conteúdo privado antes de gravar.
- [ ] Deduplicar, atribuir confiança/origem, expiração e revisão para evitar aprendizagem incorreta ou envenenamento.
- [ ] Fazer o aprendizado atualizar conhecimento coletivo; não criar memória pessoal por usuário.
- [ ] Manter regras de segurança Firestore e acesso server-side compatíveis com o novo fluxo.

### Fase 5 — Integração e testes
- [ ] Trocar somente a implementação backend usada pela MK; preservar layout e comportamento visual.
- [ ] Testar chat básico em português.
- [ ] Testar busca de produto, especificações, histórico, comparação e ranking.
- [ ] Testar dados ausentes, preços desatualizados, falha do modelo, limite gratuito e timeout.
- [ ] Testar isolamento de dados privados e sanitização da memória coletiva.
- [ ] Verificar que nenhum dado de aprendizado permanente é gravado no aparelho.
- [ ] Confirmar que workflows APK/AAB não foram alterados.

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
