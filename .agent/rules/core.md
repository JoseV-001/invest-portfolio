# Regras Core — invest-portfolio

Contexto: monorepo `invest-portfolio` (`backend/` Java 17 + Spring Boot 3 + PostgreSQL + Flyway + Redis; `frontend/` React + TypeScript + Vite/Next + Tailwind CSS), deploy no homelab `192.168.0.200` (`ssh leaphaz@homelab`).

## 1. Arquitetura Backend (Spring Boot)
- **Controllers enxutos (`com.invest.controller`)**: apenas roteamento HTTP, status codes e validação de entrada com Jakarta Validation (`@Valid`, `@NotNull`, `@NotBlank`, `@Positive`, `@DecimalMin`). Nunca colocar regra de negócio ou acesso direto a `Repository`.
- **DTOs obrigatórios (`com.invest.dto`)**: nunca expor entidades JPA (`@Entity`) diretamente em requests ou responses. Preferir `record` ou DTOs imutáveis.
- **Services (`com.invest.service`)**: concentram regras de negócio, cálculos financeiros e controle transacional (`@Transactional` em escritas; `@Transactional(readOnly = true)` em leituras). Usar injeção via construtor (sem `@Autowired` em campo).
- **Precisão financeira**: usar sempre `BigDecimal` com escala/arredondamento explícito (`RoundingMode.HALF_UP`) para preços, quantidades fracionárias, câmbio e proventos; nunca `float` ou `double`.
- **Repositories e Banco (`com.invest.repository`)**: `spring.jpa.open-in-view=false` é obrigatório. Evitar `FetchType.EAGER` em coleções; usar `JOIN FETCH`, `@EntityGraph` ou projeções DTO para eliminar N+1. Toda alteração de schema deve ir em migration Flyway versionada (`V{N}__descricao.sql`).
- **Cache Redis (`CacheConfig`)**: definir TTL explícito e invalidar caches (`@CacheEvict`/`@CachePut`) em qualquer mutação que altere dados derivados. Nunca cachear valores `null`.
- **Erros**: centralizar tratamento em `GlobalExceptionHandler` (`@RestControllerAdvice`) retornando payload padronizado sem vazar stack traces ou detalhes internos.

## 2. Frontend (React + Vite + Tailwind)
- **Componentização limpa**: componentes funcionais pequenos e coesos em `frontend/src/components/`. Extrair lógica complexa para hooks customizados ou utilitários em `src/utils/`.
- **Estados explícitos**: toda chamada assíncrona deve tratar explicitamente `loading`, `error` (com mensagem amigável e opção de retry quando aplicável) e estado vazio (`empty`).
- **Contratos da API**: centralizar chamadas HTTP em `frontend/src/services/api.ts` com tipagem forte em `frontend/src/types/` e validação/defesa contra campos nulos ou formatos inesperados antes de renderizar.
- **Estado e performance**: evitar `useEffect` para estado derivado (calcular no render ou com `useMemo` quando custoso). Nunca usar índice de array como `key` em listas mutáveis.
- **Estilização**: utilitários Tailwind consistentes; evitar CSS global desnecessário e estilos inline mágicos.

## 3. Segurança Obrigatória
- **Zero segredos no código**: nunca hardcodar chaves, tokens, senhas ou credenciais (B3/Brapi, Nomad/Finnhub, Mercado Pago, PostgreSQL, Redis). Ler exclusivamente de variáveis de ambiente.
- **`.env` protegido**: confirmar sempre que `.env` e `*.env` estejam no `.gitignore`; versionar apenas `.env.example` com placeholders seguros. Nunca expor segredos em variáveis públicas do frontend (`VITE_*` / `NEXT_PUBLIC_*`).
- **Logs sanitizados**: nunca logar tokens, headers `Authorization`, credenciais ou dados financeiros sensíveis do usuário (saldos completos, CPF, chaves de corretoras).
- **Integrações externas**: aplicar timeouts explícitos, fallback seguro e nunca concatenar entrada do usuário em URLs ou queries SQL/JPQL.

## 4. Qualidade, Testes e Git
- **Testes**: cobrir regras financeiras e services críticos com JUnit 5 + Mockito (`@ExtendWith(MockitoExtension.class)`) + AssertJ; validar `mvn test` e `npm run build` antes de concluir alterações.
- **Commits semânticos curtos** (imperativo, máx. ~72 caracteres):
  - `feat: adicionar cálculo de dividend yield por classe`
  - `fix: invalidar cache de cotações após atualização manual`
  - `refactor: extrair mapeamento de posição para DTO`
  - `chore: ajustar healthcheck no docker-compose`
