---
description: Validar build e testes locais, atualizar o invest-portfolio no homelab via SSH, reconstruir invest-backend e invest-frontend com Docker Compose e validar healthcheck e logs.
---

# Workflow `/deploy` — Deploy no Homelab (`192.168.0.200`)

Fluxo padronizado para publicar atualizações do `invest-portfolio` no servidor Ubuntu (`ssh leaphaz@homelab`, diretório `/home/leaphaz/apps/invest-portfolio`).

## 1. Pré-checagens e Validação Local
Antes de enviar qualquer alteração ao homelab, executar localmente na raiz do repositório:

1. **Conferir Git e segredos:**
   ```bash
   git status
   git diff --stat
   ```
   - Garantir que `.env` não está rastreado nem modificado indevidamente no commit.
   - Garantir que não há chaves/tokens hardcoded no diff.

2. **Validar Backend (testes + build Maven):**
   ```bash
   cd backend
   mvn test
   ```
   - Bloquear o deploy se qualquer teste unitário ou de integração falhar.

3. **Validar Frontend (lint + build de produção):**
   ```bash
   cd frontend
   npm run lint
   npm run build
   ```
   - Bloquear o deploy em caso de erro de TypeScript, lint crítico ou falha de build.

## 2. Sincronizar Código com o Homelab
O diretório `/home/leaphaz/apps/invest-portfolio` no servidor mantém seu próprio `.env` de produção (senhas, portas e chaves de API). **Nunca sobrescrever o `.env` do servidor.**

- **Se o diretório no servidor estiver conectado ao Git:**
  ```bash
  ssh leaphaz@homelab "cd /home/leaphaz/apps/invest-portfolio && git pull --ff-only"
  ```
- **Se sincronizar a partir da máquina local (diretório sem `.git` no servidor):**
  - Sincronizar `backend/`, `frontend/`, `infra/` e `docker-compose.yml` excluindo `.env`, `.git/`, `backend/target/`, `frontend/node_modules/`, `frontend/.next/`, `frontend/dist/` e `*.db`.
  - Exemplo com `tar` sobre SSH (funciona nativamente no Windows/PowerShell e Linux):
    ```bash
    tar --exclude=.git --exclude=.env --exclude=backend/target --exclude=frontend/node_modules --exclude=frontend/.next --exclude=frontend/dist --exclude='*.db' -czf - backend frontend infra docker-compose.yml | ssh leaphaz@homelab "tar -xzf - -C /home/leaphaz/apps/invest-portfolio"
    ```

## 3. Reconstruir e Subir os Containers
Reconstruir apenas os serviços de aplicação (`backend` e `frontend`) preservando os containers e volumes de dados (`invest-postgres` e `invest-redis`):

```bash
ssh leaphaz@homelab "cd /home/leaphaz/apps/invest-portfolio && docker compose up -d --build backend frontend"
```

> Nunca rodar `docker compose down -v` no homelab (apagaria os volumes `pgdata` e `redisdata`).

## 4. Validação Pós-Deploy (Healthcheck e Logs)
Executar imediatamente após os containers subirem:

1. **Status dos containers:**
   ```bash
   ssh leaphaz@homelab "cd /home/leaphaz/apps/invest-portfolio && docker compose ps"
   ```
   Confirmar `invest-postgres` (`healthy`), `invest-redis` (`healthy`), `invest-backend` (`Up`) e `invest-frontend` (`Up`).

2. **Conferir logs de inicialização (Flyway, Redis, porta 8080/3000):**
   ```bash
   ssh leaphaz@homelab "docker logs --tail 80 invest-backend && echo '--- FRONTEND ---' && docker logs --tail 40 invest-frontend"
   ```
   Verificar ausência de exceções de startup, erro de migration Flyway ou falha de conexão com Postgres/Redis.

3. **Smoke test HTTP na LAN (`192.168.0.200`):**
   ```bash
   ssh leaphaz@homelab "curl -fsS -o /dev/null -w 'Backend API: %{http_code}\n' http://192.168.0.200:8080/api/v1/assets && curl -fsS -o /dev/null -w 'Frontend: %{http_code}\n' http://192.168.0.200:3002"
   ```
   - Caso o Spring Actuator seja habilitado futuramente, validar também `http://192.168.0.200:8080/api/v1/actuator/health`.
   - Conferir se os monitores `Invest Backend` e `Invest Frontend` permanecem verdes (`UP`) no Uptime Kuma (`http://192.168.0.200:3010`).

## 5. Rollback em Caso de Falha
Se o backend falhar ao subir ou retornar erros 5xx:
1. Coletar logs completos (`docker logs --tail 200 invest-backend`).
2. Reverter para o commit anterior estável, resincronizar e rodar novamente `docker compose up -d --build backend frontend`.
3. Se uma migration Flyway falhou pela metade, corrigir no PostgreSQL (`flyway_schema_history`) antes de subir nova versão.
