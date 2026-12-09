# Skill: Code Reviewer (`invest-portfolio`)

Checklist técnico sob demanda para revisar alterações em Java/Spring Boot, PostgreSQL/Flyway, Redis e React/Tailwind antes de commit ou deploy.

## Fluxo de Revisão
1. Inspecionar escopo alterado: `git diff --name-only HEAD` (ou diff da branch).
2. Ler os arquivos modificados completos para entender contexto, transações e efeitos colaterais.
3. Aplicar o checklist abaixo filtrando pela camada alterada.
4. Classificar cada achado por severidade e propor correção objetiva com `arquivo:linha`.

## Critérios de Decisão
- **BLOQUEAR**: qualquer achado `CRITICAL` ou `HIGH` (ou build/testes quebrando).
- **APROVAR COM RESSALVAS**: apenas achados `MEDIUM`/`LOW`.
- **APROVAR**: sem pendências relevantes e validações verdes.

---

## 1. Spring Boot & Arquitetura em Camadas
- **[HIGH]** Regra de negócio ou acesso a `Repository` dentro de `@RestController` em vez de `@Service`.
- **[HIGH]** Entidade JPA (`@Entity`) retornada ou recebida diretamente em controller (obrigatório usar DTO em `com.invest.dto`).
- **[HIGH]** Ausência de `@Valid` e anotações Jakarta Validation nos DTOs de entrada.
- **[HIGH]** `@Transactional` mal posicionado: deve estar na camada `Service` (`readOnly = true` em consultas; read-write apenas em mutações).
- **[HIGH]** Self-invocation de métodos anotados com `@Transactional` ou `@Cacheable`/`@CacheEvict` na mesma classe (ignora proxy do Spring).
- **[MEDIUM]** Injeção de dependência via campo (`@Autowired`) em vez de construtor.
- **[MEDIUM]** Estado mutável em beans singleton (`@Service`, `@Component`), gerando race condition.
- **[CRITICAL]** Uso de `double`/`float` em cálculos financeiros em vez de `BigDecimal` com `RoundingMode` explícito.

## 2. Hibernate / JPA & PostgreSQL
- **[HIGH] Queries N+1**:
  - Coleções mapeadas com `FetchType.EAGER`.
  - Acesso a relacionamentos lazy dentro de loops (ex.: iterar `transactions` acessando `asset` ou `portfolio` sem `JOIN FETCH` ou `@EntityGraph`).
  - Conferir `open-in-view: false` preservado em `application.yml`.
- **[HIGH]** Consultas sem limite/paginação (`findAll()` sem filtro ou `Pageable` em tabelas crescentes como `transactions` e `quote_history`).
- **[HIGH]** `@Query` de escrita (`UPDATE`/`DELETE`) sem `@Modifying` + `@Transactional`.
- **[HIGH]** `CascadeType.ALL` ou `orphanRemoval = true` não intencional podendo apagar histórico financeiro.
- **[MEDIUM]** Alteração de schema sem nova migration Flyway imutável (nunca editar migration já aplicada em produção; manter paridade com `db/migration-sqlite/` quando usada nos testes).
- **[MEDIUM]** Ausência de índice em colunas frequentemente filtradas/ordenadas (`portfolio_id`, `asset_id`, `transaction_date`, `ticker`).

## 3. Cache Redis (`CacheConfig` e Services)
- **[HIGH]** Mutação de dados sem invalidação correspondente (`@CacheEvict` ou `@CachePut`) deixando cotações, câmbio ou resumos obsoletos (`quotes`, `currency_rates`, `cdi_rates`).
- **[HIGH]** Novo nome de cache sem TTL explícito ou sem suporte a fallback quando `spring.cache.type=simple`.
- **[MEDIUM]** Cacheamento de valores `null` ou respostas de erro transitório de provedores externos (Brapi, Finnhub, Yahoo, BCB).
- **[MEDIUM]** Chaves de cache ambíguas (ex.: ticker sem normalizar maiúsculas/espaços ou sem mercado/moeda quando necessário).

## 4. Tratamento Global de Exceções (`GlobalExceptionHandler`)
- **[HIGH]** Exceções engolidas em blocos `catch` vazios ou retornando `null`/zeros silenciosamente em cálculos financeiros.
- **[HIGH]** Respostas HTTP com status incorreto (ex.: 200 ou 500 para erro de validação/domínio que deveria ser 400/404/409).
- **[HIGH]** Falta de handler global de fallback (`@ExceptionHandler(Exception.class)`) que logue o erro internamente e devolva mensagem genérica segura ao cliente.
- **[MEDIUM]** Mensagens de erro sem contexto útil para o frontend ou incompatíveis com o formato `{ "message": "..." }`.

## 5. Testes Unitários (JUnit 5 + Mockito)
- **[HIGH]** Nova regra de negócio em `Service` ou `FinancialMathEngine` sem testes unitários correspondentes em `backend/src/test/java/com/invest/`.
- **[MEDIUM]** Uso de `@SpringBootTest` para testes puramente unitários (preferir `@ExtendWith(MockitoExtension.class)` para velocidade e isolamento).
- **[MEDIUM]** Falta de cenários de borda: quantidades fracionárias (8 casas), divisão por zero, venda total/parcial, split/desdobramento, lista vazia e falha de provedor externo.
- **[LOW]** Nomes de teste genéricos ou uso de `Thread.sleep()` em testes.

## 6. Frontend (React + Vite + Tailwind)
- **[HIGH]** Re-renders desnecessários e bugs de hooks:
  - Estado derivado duplicado em `useState` + `useEffect` (calcular durante o render ou usar `useMemo` para agregações pesadas).
  - Dependências faltantes ou instáveis em `useEffect`, `useMemo`, `useCallback` causando loops de requisição.
  - Criação de objetos/funções inline passados para componentes memoizados (`React.memo`) ou tabelas grandes (`AssetsTable`, gráficos).
  - Uso de índice do array como `key` em listas dinâmicas/ordenáveis.
- **[HIGH]** Fetch assíncrono sem tratamento de erro, sem estado de loading ou sem cancelamento/proteção contra race condition ao trocar filtros/carteira.
- **[MEDIUM]** Uso de `any` ou casts inseguros sobre respostas da API em `src/services/api.ts` e `src/types/`.
- **[MEDIUM]** Componentes acima de ~250 linhas misturando chamada HTTP, formatação e layout.

## Comandos de Verificação
```bash
# Backend
cd backend && mvn test

# Frontend
cd frontend && npm run lint && npm run build

# Checagens rápidas de antipadrões
grep -rn "FetchType.EAGER\|@Autowired" backend/src/main/java/
grep -rn "dangerouslySetInnerHTML\|: any\b" frontend/src/
```

## Formato do Relatório
```markdown
### [SEVERIDADE] Título curto
- **Arquivo:** `caminho/arquivo:linha`
- **Problema:** Descrição direta do defeito ou risco.
- **Impacto:** Consequência técnica/financeira.
- **Correção:** Mudança concreta recomendada.
```
