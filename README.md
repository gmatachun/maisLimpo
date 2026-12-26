# 📌 +Limpo

[![CI](https://github.com/gmatachun/maisLimpo/actions/workflows/ci.yml/badge.svg)](https://github.com/gmatachun/maisLimpo/actions/workflows/ci.yml)

O **+Limpo** é uma aplicação web para denunciar lixo nas praias de Santos (SP). Ela aproxima quem encontra o problema de quem pode agir:

- **Voluntário:** escolhe a praia em um mapa e registra a denúncia.
- **ONG:** também denuncia e tem, na interface, um painel com todas as denúncias.

## 🚀 Funcionalidades

- Cadastro de Voluntário e ONG, com confirmação por um token enviado por e-mail (válido por 24 horas).
- Login, logout e opção "Lembrar de mim".
- "Esqueci minha senha", com token válido por 1 hora.
- Registro de denúncias por praia e painel de denúncias.

## 🛠️ Tecnologias

| Área | Tecnologia |
| --- | --- |
| Backend | Java 21, Spring Boot 3.4.5, Spring Data JPA, Bean Validation, Spring Mail, Lombok |
| Banco de dados | PostgreSQL 16, em container Docker |
| Senhas | jBCrypt |
| Frontend | HTML, CSS e JavaScript, servidos pelo próprio Spring Boot |
| Testes | JUnit 5, Mockito, MockMvc, Testcontainers, ArchUnit, JaCoCo |
| E-mail em desenvolvimento | Mailpit (opcional): captura as mensagens sem enviá-las |

## 🔧 Como rodar

### Pré-requisitos

- JDK 21 ou mais novo (o projeto compila para Java 21)
- Docker Desktop aberto
- Git

O Maven não precisa ser instalado: o projeto traz o Maven Wrapper (`mvnw`).

### 1. Clone o projeto

```powershell
git clone https://github.com/gmatachun/maisLimpo.git
cd maisLimpo
```

### 2. Crie o arquivo `.env`

```powershell
Copy-Item .env.example .env
```

Abra o `.env` e preencha:

| Variável | O que é |
| --- | --- |
| `DB_NAME`, `DB_USER`, `DB_PASSWORD` | Nome do banco, usuário e senha, à sua escolha. O container é criado com eles. |
| `DB_PORT` | Porta do banco no seu computador. Use `5433`. |
| `MAIL_USER` | Gmail que envia as mensagens. |
| `MAIL_PASSWORD` | Senha de app do Google: 16 letras, sem espaços. |

O `.env` está no `.gitignore`. Nunca o envie para o Git.

**Por que a porta 5433?** Um PostgreSQL instalado no Windows costuma ocupar a 5432. Com as duas na mesma porta, a aplicação poderia falar com o banco errado. Dentro do container, a porta continua sendo a 5432.

**Como criar a senha de app do Gmail**

1. Ative a verificação em duas etapas na sua conta Google.
2. Acesse <https://myaccount.google.com/apppasswords>.
3. Crie uma senha com um nome qualquer, como `maislimpo`.
4. Copie as 16 letras, sem os espaços, para `MAIL_PASSWORD`.

### 3. Suba o banco

```powershell
docker compose up -d
```

O `docker-compose.yml` sobe somente o PostgreSQL. A aplicação roda fora do Docker e cria as tabelas sozinha na primeira execução.

> Usuário, senha e nome do banco só valem na primeira subida. Se mudá-los depois, o container continuará com os antigos, guardados no volume `maislimpo-data`.

### 4. Rode a aplicação

**Pelo terminal**, na raiz do projeto:

```powershell
.\mvnw.cmd spring-boot:run
```

No Linux ou macOS, use `bash mvnw spring-boot:run`.

**Pelo VS Code:** com o *Extension Pack for Java*, abra a raiz do projeto e execute a classe `MaislimpoApplication`. A pasta aberta precisa ser a raiz, porque é nela que o Spring procura o `.env`.

Acesse <http://localhost:8080>.

### Opcional: rodar sem enviar e-mails reais

O Mailpit recebe as mensagens e as mostra em <http://localhost:8025>. As variáveis abaixo valem só para a janela atual do PowerShell e têm prioridade sobre o `.env`:

```powershell
docker run -d --name mailpit -p 1025:1025 -p 8025:8025 axllent/mailpit

$env:SPRING_MAIL_HOST = "localhost"
$env:SPRING_MAIL_PORT = "1025"
$env:SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH = "false"
$env:SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE = "false"
$env:MAIL_USER = "dev@example.com"
$env:MAIL_PASSWORD = "falsa"

.\mvnw.cmd spring-boot:run
```

Ao terminar, remova o container com `docker rm -f mailpit`.

## ✅ Testes

| Comando | O que faz |
| --- | --- |
| `.\mvnw.cmd test` | Testes rápidos, sem Docker: services, controllers e arquitetura |
| `.\mvnw.cmd clean verify` | Todos os testes, inclusive os de integração. Precisa do Docker aberto |
| `.\mvnw.cmd -Pseguranca -DskipTests verify` | Relatórios de segurança (OWASP Dependency-Check e SpotBugs com FindSecBugs) |

Os testes não usam o `.env`, o seu banco nem um servidor de e-mail real.

- **Unitários:** regras dos services e respostas dos controllers.
- **Integração (`*IT`):** a aplicação completa com um PostgreSQL 16 descartável.
- **Arquitetura:** camadas, nomes, ciclos entre pacotes e outras convenções.
- **Segurança:** autorização, tokens, cookies, exposição de dados e entradas maliciosas.

O build exige cobertura mínima de **70% das linhas nos services**. O relatório fica em `target/site/jacoco/index.html`.

Testes marcados com `@Disabled("BUG-n: ...")` registram falhas conhecidas. Depois de corrigir uma delas, remova a anotação para o teste passar a proteger a correção.

O perfil `seguranca` gera relatórios em `target/`. Vulnerabilidades encontradas não reprovam o build, mas ele falha se a base pública de vulnerabilidades (NVD) não puder ser baixada, para não mostrar um falso "0". O primeiro download é demorado e pode falhar sem uma chave gratuita da NVD, informada na variável de ambiente `NVD_API_KEY`.

## 📂 Estrutura

```plaintext
maisLimpo
├── .github/                    # CI e Dependabot
├── src/main/java/com/maislimpo
│   ├── controller/             # Recebe as requisições HTTP
│   ├── service/                # Regras de negócio e envio de e-mail
│   ├── repository/             # Acesso ao banco (Spring Data JPA)
│   ├── entity/                 # Classes que representam as tabelas
│   ├── DTO/                    # Dados que entram e saem da API
│   └── exception/              # Exceções e tratamento global de erros
├── src/main/resources
│   ├── static/                 # Frontend (HTML, CSS e JS)
│   └── application.properties
├── src/test/                   # Testes automatizados
├── .env.example                # Modelo do .env
├── docker-compose.yml          # PostgreSQL
├── Dockerfile
└── pom.xml
```

Uma requisição percorre as camadas nesta ordem:

```plaintext
Navegador → Controller → Service → Repository → PostgreSQL
```

### Docker

- **`docker-compose.yml`:** sobe o PostgreSQL 16 e guarda os dados em um volume.
- **`Dockerfile`:** copia o `.jar` já compilado para uma imagem baseada em `openjdk:21-jdk-slim`. Essa imagem base não está mais disponível no Docker Hub, então ele precisa ser atualizado antes do uso.

## 🛡️ Segurança

Comportamentos verificados pelos testes:

- As senhas são guardadas com BCrypt.
- Os tokens de confirmação e de redefinição expiram e só funcionam uma vez.
- O cookie de "Lembrar de mim" é `HttpOnly`, ou seja, o JavaScript da página não consegue lê-lo.
- "Esqueci minha senha" dá a mesma mensagem para e-mails cadastrados e não cadastrados.
- Tentativas de SQL injection no login e na denúncia foram tratadas como texto comum.

⚠️ **O projeto ainda não está pronto para uso público.** Há falhas conhecidas de autorização e de proteção de dados, listadas abaixo.

## 📈 Melhorias futuras

**Segurança**

- Exigir login e conferir o perfil no servidor nas rotas de denúncias
- Não devolver dados internos do usuário na resposta do login
- Escapar o texto das denúncias no painel
- Invalidar os acessos salvos no logout e na troca de senha
- Limitar tentativas de login e adicionar cabeçalhos de segurança

**Funcionamento**

- Manter a sessão de quem entra sem marcar "Lembrar de mim"
- Padronizar os erros da API em JSON
- Usar endereços relativos no frontend, no lugar de `http://localhost:8080`
- Enviar fotos nas denúncias (o campo existe na tela, mas o arquivo não é enviado)

**Infraestrutura**

- Atualizar o `Dockerfile`
- Documentar a API com Swagger
- Publicar em nuvem (AWS ou Azure)
- Melhorar a responsividade das telas

## 👨‍💻 Autor

Gustavo Matachun Domingues
[LinkedIn](https://www.linkedin.com/in/gustavo-matachun/) | gustavomatachun.domingues@gmail.com

## 🤖 Uso de IA neste projeto
Por transparência, estas são as formas como ferramentas de IA foram usadas:
- **Claude Code (Anthropic):** utilizado para **testes e validação**
  (testes automatizados unitários, de integração, de arquitetura e de
  segurança, varreduras de segurança e relatórios de achados), para a
  **documentação** (este README) e para ajustes de **configuração** de apoio
  (`application.properties`, `.env.example` e pipeline de CI). Ele **não
  escreveu nem alterou o código-fonte da aplicação** (Java, HTML, CSS e
  JavaScript em `src/main`), o `Dockerfile` nem o `docker-compose.yml`.
- **Assistentes e ferramentas de IA como apoio de estudo e orientação** na
  migração de integrações técnicas (por exemplo, a mudança de MySQL para
  PostgreSQL com Docker e o uso de variáveis de ambiente). As alterações no
  código da aplicação foram feitas por mim, com essa orientação.
