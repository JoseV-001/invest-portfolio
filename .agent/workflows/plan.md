---
description: Planejar features complexas ou refatorações mapeando backend, banco/migrations, Redis e frontend, listando riscos e aguardando confirmação antes de editar código.
---

# Workflow `/plan` — Planejamento Estruturado

Use este workflow antes de implementar qualquer feature complexa, nova integração, mudança de schema ou refatoração que toque múltiplas camadas do `invest-portfolio`.

**Regra absoluta:** não criar, editar ou remover arquivos de código antes de apresentar o plano completo e receber confirmação explícita do usuário.

## Etapa 1 — Alinhamento de Requisitos
1. Reenunciar o objetivo da feature em 2–3 frases claras.
2. Listar requisitos funcionais, critérios de aceite e restrições (ex.: precisão `BigDecimal`, compatibilidade com perfil `sqlite` e `dev`/PostgreSQL).
3. Se houver ambiguidade crítica de regra de negócio, perguntar antes de fechar o plano.

## Etapa 2 — Investigação do Código Existente
1. Ler os módulos diretamente relacionados em `backend/src/main/java/com/invest/` e `frontend/src/`.
2. Identificar convenções já usadas no projeto (DTOs, `GlobalExceptionHandler`, `CacheConfig`, `api.ts`, migrations Flyway existentes) para espelhá-las sem reinventar padrões.

## Etapa 3 — Mapeamento de Arquivos Afetados
Listar explicitamente cada arquivo a criar, alterar ou remover separado por camada:

### 1. Backend (Java + Spring Boot)
- `controller/` (novos endpoints, contratos HTTP, validações `@Valid`)
- `dto/` (requests/responses imutáveis)
- `service/` (regras de negócio, `@Transactional`, cálculos financeiros)
- `repository/` e `domain/` (entidades, enums, queries otimizadas sem N+1)
- `provider/` e `config/` (se houver nova integração externa ou config)
- `src/test/java/com/invest/` (testes unitários JUnit 5 + Mockito e integração)

### 2. Banco de Dados e Migrations (PostgreSQL + Flyway)
- Nova migration versionada em `backend/src/main/resources/db/migration/V{N}__*.sql`.
- Verificar necessidade de espelho em `backend/src/main/resources/db/migration-sqlite/` para manter testes locais verdes.
- Avaliar índices, constraints, tipos numéricos (`NUMERIC(19,8)` / `NUMERIC(19,4)`) e compatibilidade com dados existentes em produção no homelab.

### 3. Cache Redis
- Mapear caches afetados (`quotes`, `currency_rates`, `cdi_rates` ou novo cache em `CacheConfig.java`).
- Definir TTL, formato de chave e exatamente quais operações devem executar `@CacheEvict`/`@CachePut`.

### 4. Frontend (React + Vite + Tailwind)
- `frontend/src/types/` (novos tipos/interfaces alinhados aos DTOs)
- `frontend/src/services/api.ts` (novas funções de cliente HTTP e tratamento de erro)
- `frontend/src/components/` e páginas (componentes afetados, estados de `loading`, `error` e `empty`)

## Etapa 4 — Ordem de Execução e Validação
Definir fases incrementais (ex.: 1. Migration/Domain -> 2. Service/Cache/Testes -> 3. Controller/DTO -> 4. Frontend -> 5. Validação final):
- Comandos de verificação: `mvn test`, `npm run lint`, `npm run build`.

## Etapa 5 — Riscos e Pontos de Atenção
Listar em tabela ou bullets objetivos:
- **Risco** (ex.: quebra de migration em dados existentes, regressão no cálculo de preço médio, cache stale no Redis, limite de rate em API externa, impacto em performance/N+1).
- **Mitigação** concreta para cada risco.

## Etapa 6 — Pausa Obrigatória para Confirmação
Encerrar a resposta apresentando o plano estruturado e perguntar explicitamente:
> "Plano pronto. Posso iniciar a implementação conforme descrito acima ou deseja ajustar algum ponto?"

Somente iniciar edições após a aprovação do usuário.
