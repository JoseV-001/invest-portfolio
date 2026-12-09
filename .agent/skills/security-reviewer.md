# Skill: Security Reviewer (`invest-portfolio`)

Checklist de segurança sob demanda para auditar endpoints, integrações financeiras (B3/Brapi, Nomad/Finnhub, Mercado Pago, BCB, TradingAgents), banco de dados, Redis e frontend React.

## Quando Executar
- Sempre que criar/alterar endpoints REST, DTOs, queries SQL/JPQL, configurações de CORS/auth, integrações externas ou dependências (`pom.xml`, `package.json`).
- Antes de qualquer deploy relevante no homelab (`192.168.0.200`).

---

## 1. Gestão de Segredos e Configuração
- **[CRITICAL]** Verificar ausência total de chaves, tokens ou senhas hardcoded no código, testes ou `docker-compose.yml` (atenção especial a `BRAPI_TOKEN`, `FINNHUB_API_KEY`, credenciais Mercado Pago, Nomad, B3, `POSTGRES_PASSWORD`, senhas Redis).
- **[CRITICAL]** Confirmar que `.env` e arquivos com credenciais reais estão listados no `.gitignore` e nunca aparecem em `git status` ou `git diff --cached`.
- **[CRITICAL]** Garantir que nenhum segredo seja exposto ao bundle do cliente via variáveis prefixadas (`VITE_*` ou `NEXT_PUBLIC_*`).
- **[HIGH]** Revisar `CORS_ALLOWED_ORIGINS`: evitar wildcard `*` em produção/homelab exposto; restringir às origens esperadas (`http://192.168.0.200:3002`, `http://localhost:3000`, domínio reverso).

## 2. Validação de Entrada e Injeção
- **[CRITICAL]** Todo endpoint que recebe body, path variable ou query param deve validar entrada na borda (`@Valid`, limites de tamanho `@Size`, faixas numéricas `@Positive`/`@DecimalMin`, regex para tickers).
- **[CRITICAL] SQL/JPQL Injection**: toda query em `Repository` deve usar parâmetros nomeados (`:param`) ou `?1`. Proibido concatenar strings do usuário em `@Query`, `nativeQuery = true` ou `EntityManager`.
- **[CRITICAL] SSRF em provedores externos**: nunca passar URL fornecida pelo usuário para `RestClient`/`RestTemplate`/`WebClient`. Validar/sanitizar tickers e parâmetros antes de compor chamadas para Brapi, Finnhub, Yahoo, BCB ou TradingAgents.
- **[HIGH]** Proteção em endpoints em lote (`/transactions/batch`, upload/importação): limitar quantidade máxima de itens por requisição e tamanho de payload para evitar DoS de memória/CPU.
- **[HIGH]** Exportação CSV (`/export/csv`): neutralizar *CSV Injection* em campos textuais iniciados por `=`, `+`, `-`, `@`.

## 3. Autenticação, Autorização e Isolamento de Dados
- **[CRITICAL] Controle de acesso e IDOR**: ao suportar múltiplos usuários ou exposição fora da LAN, validar em toda rota (`/portfolios/{id}/...`, `/transactions/{id}`, `/positions/{assetId}`) se o recurso pertence ao usuário autenticado na camada `Service`.
- **[CRITICAL]** Nunca confiar em `userId`/`portfolioId` enviado no body/frontend sem checar ownership no backend.
- **[CRITICAL]** Se houver autenticação (JWT/sessão): usar algoritmo forte e biblioteca padrão (Spring Security), senhas com `BCrypt`/`Argon2`, cookies `HttpOnly` + `Secure` + `SameSite` (nunca guardar token de sessão em `localStorage`).
- **[HIGH]** Proteger endpoints custosos (`/ai/chat`, `/ai/analyze/{ticker}`, `refresh=true`) contra abuso/flood com rate limiting ou controle de intervalo mínimo.

## 4. Proteção de Logs e Respostas HTTP
- **[CRITICAL]** Proibido logar tokens, `Authorization`, chaves de API, senhas ou dados financeiros sensíveis completos em `log.info/warn/error`.
- **[HIGH]** `GlobalExceptionHandler` (`@RestControllerAdvice`) nunca deve expor stack traces, nomes de classes Java, SQL ou mensagens internas de exceção (`ex.getMessage()` bruto de JDBC/HTTP) em respostas 5xx.
- **[HIGH]** Confirmar `server.error.include-stacktrace: never` e `spring.jpa.show-sql: false` fora de debug local.
- **[MEDIUM]** Validar cabeçalhos de segurança HTTP (via proxy reverso ou filtro Spring): `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, CSP adequada.

## 5. Segurança no Frontend (React + Vite + Tailwind)
- **[CRITICAL]** Proibir `dangerouslySetInnerHTML` com conteúdo não sanitizado (se estritamente necessário, sanitizar no ponto de uso com DOMPurify em modo allowlist).
- **[HIGH]** Validar esquema de URLs dinâmicas em `href`/`src` (aceitar apenas `http:` e `https:`; bloquear `javascript:` e `data:`).
- **[MEDIUM]** Todo link com `target="_blank"` deve incluir `rel="noopener noreferrer"`.
- **[MEDIUM]** Evitar espalhar JSON não validado diretamente em estado React (`{ ...state, ...rawJson }`); mapear apenas campos esperados.

## 6. Revisão de Dependências e Containers
- **[HIGH]** Auditar vulnerabilidades conhecidas periodicamente:
  - Backend: `cd backend && mvn dependency:tree` e checagem de CVEs (Spring Boot, PostgreSQL driver, Jackson, Flyway).
  - Frontend: `cd frontend && npm audit --audit-level=high`.
- **[MEDIUM]** Containers no homelab: revisar portas publicadas no `docker-compose.yml` (evitar expor PostgreSQL `5432` e Redis `6379` para redes não confiáveis; usar senhas fortes no `.env`, nunca padrões fracos em produção).

## Comandos de Auditoria Rápida
```bash
# Busca por possíveis segredos ou padrões perigosos
grep -rnE "(api[_-]?key|token|secret|password)\s*[:=]\s*['\"][^'\"]{8,}" backend/src frontend/src
grep -rn "dangerouslySetInnerHTML\|nativeQuery\s*=\s*true" backend/src frontend/src

# Auditoria de dependências
cd frontend && npm audit --audit-level=high
cd backend && mvn dependency:tree -DoutputType=text
```

## Critério de Bloqueio
Qualquer vulnerabilidade **CRITICAL** ou **HIGH** bloqueia merge e deploy até correção verificada. Se houver suspeita de exposição de credencial em commit/log, exigir rotação imediata da chave.
