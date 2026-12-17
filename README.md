# lkd-build-dependencias-5-java · Build e dependências no Spring Boot 4 (Maven)

[![CI](https://github.com/LeaoSomogyi/lkd-build-dependencias-5-java/actions/workflows/ci.yml/badge.svg)](https://github.com/LeaoSomogyi/lkd-build-dependencias-5-java/actions/workflows/ci.yml)

![Java 25](https://img.shields.io/badge/Java-25-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot 4.2](https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F?logo=springboot&logoColor=white)
![Maven 3.9](https://img.shields.io/badge/Maven-3.9-C71A36?logo=apachemaven&logoColor=white)
![CycloneDX 1.6](https://img.shields.io/badge/SBOM-CycloneDX%201.6-6B5FC7)
![MongoDB 8](https://img.shields.io/badge/MongoDB-8-47A248?logo=mongodb&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-compose-2496ED?logo=docker&logoColor=white)
![k6](https://img.shields.io/badge/k6-load%20test-7D64FF?logo=k6&logoColor=white)
![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)

Este repositório é o **post #5** da série **"ASP.NET Core vs Spring Boot"** no LinkedIn. A ideia da série
**não é eleger um vencedor**: é mostrar, com código rodando, como cada stack resolve o mesmo problema e
onde cada uma brilha. Este é o lado **Java 25 + Spring Boot 4.2 (Spring MVC) + Maven 3.9**. O repo irmão, com o
**mesmo contrato HTTP e o mesmo formato de dados no MongoDB**, é o
[`lkd-build-dependencias-5-net`](https://github.com/LeaoSomogyi/lkd-build-dependencias-5-net) (.NET 10 + ASP.NET Core +
NuGet/MSBuild). O índice da série e os textos dos posts ficam no
[`lkd-java-vs-net-posts`](https://github.com/LeaoSomogyi/lkd-java-vs-net-posts).

Tema deste post: **build e dependências**. O `pom.xml` e o `.csproj` respondem à mesma pergunta, **"de que o meu app é
feito?"**, com ênfases diferentes:

- **Maven + Spring Boot** entrega uma **lista curada** (um BOM com centenas de versões testadas juntas) e um **SBOM
  pronto, servido pelo próprio app** em runtime.
- **NuGet + .NET** entrega **restore reprodutível** (lock file com hash) e **auditoria de vulnerabilidades dentro do
  restore**.

O que falta em cada lado dá para escrever em poucas linhas, e está escrito nos dois repos.

---

## Sumário

1. [O que este repo demonstra](#1-o-que-este-repo-demonstra)
2. [Arquitetura](#2-arquitetura)
3. [Como rodar](#3-como-rodar)
4. [Tour pelo código](#4-tour-pelo-código)
5. [Anatomia do arquivo de build](#5-anatomia-do-arquivo-de-build)
6. [Conflito de versões](#6-conflito-de-versões)
7. [Pronto x à mão](#7-pronto-x-à-mão)
8. [Build reprodutível e camadas da imagem](#8-build-reprodutível-e-camadas-da-imagem)
9. [Pegadinhas](#9-pegadinhas)
10. [Lado a lado com o .NET](#10-lado-a-lado-com-o-net)
11. [O que vem aí](#11-o-que-vem-aí)
12. [Testes](#12-testes)
13. [Performance (k6 e build-bench)](#13-performance-k6-e-build-bench)
14. [Estrutura de pastas](#14-estrutura-de-pastas)
15. [Licença](#15-licença)

---

## 1. O que este repo demonstra

| Peça | Onde ver | No Java |
|---|---|---|
| 1. Identidade do build (versão + commit no artefato) | `GET /api/build/info` | goal `build-info` + bean `BuildProperties` |
| 2. O que está **realmente** rodando | `GET /api/build/dependencies` | lido do SBOM dentro do jar |
| 3. "Por que este pacote está aqui?" | `GET /api/build/dependencies/why?name=X` | busca em largura no grafo (em linha de comando: `mvn dependency:tree -Dincludes`) |
| 4. SBOM CycloneDX | `GET /api/build/sbom/application` | **pronto**: plugin + Actuator, zero código Java |
| 5. Lock file | `GET /api/build/lock` + build que quebra | **à mão**: `api/dependencies.lock` + `DependencyLockTest` |
| 6. Conflito de versões | [`demos/conflito`](demos/conflito) | "a mais próxima vence", em silêncio; o enforcer quebra |
| 7. Auditoria de vulnerabilidades | passo do CI | **à mão**: [`scripts/audit.sh`](scripts/audit.sh) (SBOM → OSV.dev) |
| 8. Build reprodutível | passo do CI | `project.build.outputTimestamp` fixo |
| 9. Tempo de build | [`scripts/build-bench.sh`](scripts/build-bench.sh) | idêntico ao do .NET, só muda o `.env` |

Por baixo, o mesmo domínio dos posts anteriores: CRUD de produtos, **MVC + Repository** (`MongoTemplate`), documento no
Mongo compatível com o app .NET (sem `_class`, `price` em `decimal128`), **ProblemDetail (RFC 9457)** com
`correlationId`, **API key** nas escritas, **Swagger** e **k6**.

---

## 2. Arquitetura

### Módulos

Dois módulos, porque multi-módulo é parte do tema. O `core` é uma biblioteca pura, com **zero dependências de runtime**.

```mermaid
flowchart LR
    AGG["pom.xml (agregador)<br/><i>versões, enforcer, módulos</i>"]
    subgraph API["api · lkd-build-dependencias-5-java"]
        direction TB
        BC[BuildController] --> BI[BuildInfoService]
        BC --> DS[DependencyService]
        ACT["Actuator: endpoint sbom<br/><i>nenhuma linha nossa</i>"]
        PC[ProductController] --> PS[ProductService] --> PR[ProductRepository]
    end
    subgraph CORE["core · lkd-build-core"]
        direction TB
        DG["DependencyGraph<br/><i>BFS</i>"]
        LV[LockVerifier]
    end
    AGG -. herança .-> API
    AGG -. herança .-> CORE
    DS --> DG
    DS --> LV
    PR --> DB[(MongoDB<br/>lkd.products)]
```

### Do arquivo de dependências ao artefato

```mermaid
flowchart LR
    POM["pom.xml<br/><i>5 dependências diretas<br/>de terceiros</i>"] --> MVN{{"Maven resolve<br/>a árvore"}}
    BOM["BOM do Spring Boot<br/><i>lista curada de versões</i>"] --> MVN
    MVN --> SBOM["cyclonedx-maven-plugin<br/><i>application.cdx.json</i>"]
    MVN --> INFO["build-info<br/><i>versão + commit</i>"]
    SBOM --> TEST{"DependencyLockTest<br/>SBOM == dependencies.lock?"}
    LOCK["api/dependencies.lock<br/><i>commitado</i>"] --> TEST
    TEST -- não --> RED([build quebrado])
    TEST -- sim --> JAR["app.jar<br/><i>nosso código + framework +<br/>SBOM + build-info + lock</i>"]
    JAR --> RT(["/api/build/*<br/>o app se descreve"])
```

### Onde mora o framework

O Java **empacota o framework dentro do jar**: Tomcat, Spring e Jackson aparecem em `/api/build/dependencies`. O .NET usa
o **framework compartilhado** (`Microsoft.AspNetCore.App`), que fica na imagem base e **não aparece** na lista dele. Por
isso a contagem dos dois lados é tão diferente, e isso **não quer dizer que o .NET tem menos código**. O que muda é **quem
atualiza**: aqui, subir a versão do Boot e gerar um jar novo; lá, trocar a imagem base/runtime. Num CVE, os dois precisam
de correção e de deploy.

---

## 3. Como rodar

**Pré-requisito: só Docker** (com Docker Compose v2). Nada de JDK ou Maven na máquina.

```bash
git clone https://github.com/LeaoSomogyi/lkd-build-dependencias-5-java.git
cd lkd-build-dependencias-5-java
SOURCE_COMMIT=$(git rev-parse HEAD) docker compose up --build     # sem SOURCE_COMMIT, o commit sai "unknown"
```

A API sobe em **http://localhost:8081** (o repo .NET usa a 8082, então dá para rodar os dois juntos).

**Swagger UI: http://localhost:8081/swagger** (documento OpenAPI em
[`/openapi/v1.json`](http://localhost:8081/openapi/v1.json)). Para testar uma escrita por lá:

1. Clique em **Authorize**.
2. Informe `lkd-demo-key`, confirme em **Authorize** e feche a janela.
3. Abra `POST /api/products`, clique em **Try it out** e em **Execute** (o corpo de exemplo já vem preenchido).

| Variável | Default | Para quê |
|---|---|---|
| `MONGODB_URI` | `mongodb://localhost:27017/lkd` (no compose: `mongodb://mongo:27017/lkd`) | conexão com o Mongo |
| `APP_API_KEY` | `lkd-demo-key` | chave exigida em POST/PUT/DELETE |
| `SOURCE_COMMIT` (no **build** da imagem) | `unknown` | o commit gravado no jar |

### Testando todos os endpoints com `curl`

```bash
BASE=http://localhost:8081
KEY=lkd-demo-key

curl -s $BASE/health                                   # {"status":"UP","stack":"spring-boot-4"}

# --- Peça 1: quem é este artefato? ---
curl -s $BASE/api/build/info
# {"name":"lkd-build-dependencias-5-java","version":"1.0.0","commit":"<sha>","stack":"spring-boot-4",
#  "buildTool":"maven","runtime":"Java 25.x"}

# --- Peça 2: o que está rodando (limit corta só os itens; total e direct não mudam) ---
curl -s "$BASE/api/build/dependencies?limit=3"
curl -s $BASE/api/build/dependencies | jq '[.items[] | select(.direct) | .name]'

# --- Peça 3: por que este pacote está aqui? ---
curl -s "$BASE/api/build/dependencies/why?name=org.mongodb:bson" | jq -c .path
curl -s "$BASE/api/build/dependencies/why?name=nao-existe"       # 404 "Dependency not found"
curl -s "$BASE/api/build/dependencies/why"                       # 400 "Missing parameter"

# --- Peça 4: o SBOM inteiro ---
curl -s $BASE/api/build/sbom/application | jq '{bomFormat, specVersion, componentes: (.components | length)}'
# Licenças que vão para produção (o SBOM do Maven traz; o .deps.json do .NET não):
curl -s $BASE/api/build/sbom/application \
  | jq -r '.components[].licenses[]? | .license.id // .license.name // .expression' | sort | uniq -c | sort -rn

# --- Peça 5: o que roda bate com o lock? ---
curl -s $BASE/api/build/lock

# --- CRUD + API key ---
curl -s -X POST $BASE/api/products -H 'Content-Type: application/json' \
  -d '{"name":"Teclado","sku":"KB-001","price":199.90,"stock":10}'                      # 401 (sem chave)
curl -s -X POST $BASE/api/products -H 'Content-Type: application/json' -H "X-Api-Key: $KEY" \
  -d '{"name":"","sku":"","price":0,"stock":-1}'                                        # 400 com "errors"
ID=$(curl -s -X POST $BASE/api/products -H 'Content-Type: application/json' -H "X-Api-Key: $KEY" \
  -d '{"name":"Teclado","sku":"KB-001","price":199.90,"stock":10}' | jq -r .id)         # 201
curl -s $BASE/api/products
curl -s $BASE/api/products/$ID
curl -s -X PUT $BASE/api/products/$ID -H 'Content-Type: application/json' -H "X-Api-Key: $KEY" \
  -d '{"name":"Teclado 2","sku":"KB-001","price":149.90,"stock":5}'
curl -s -o /dev/null -w '%{http_code}\n' -X DELETE $BASE/api/products/$ID -H "X-Api-Key: $KEY"   # 204
```

**Pelo IntelliJ (debug):** abra o projeto como Maven e rode a configuração compartilhada **Application**
([`.run/Application.run.xml`](.run/Application.run.xml)). Ela executa antes o `mvn process-resources`, que gera os três arquivos
que o app lê do classpath: `META-INF/build-info.properties` (vira o bean `BuildProperties`), o SBOM e o lock. O "Build" do
IntelliJ não roda plugins do Maven, e sem esses arquivos o app cai com `BuildProperties ... could not be found`. Pela linha de
comando, o equivalente é `mvn -pl api -am process-resources`.
Precisa de um MongoDB em `localhost:27017` (`docker compose up -d mongo`).

O mesmo roteiro, automatizado, está em [`scripts/smoke.sh`](scripts/smoke.sh) (idêntico ao do repo .NET):

```bash
SOURCE_COMMIT=$(git rev-parse HEAD) docker compose up --build -d --wait mongo app
BASE_URL=http://localhost:8081 EXPECTED_COMMIT=$(git rev-parse HEAD) ./scripts/smoke.sh
```

**O que o CI mediu neste app:** `total` 82 pacotes em execução, 5 diretos; SBOM com 83
componentes (os 82 + o nosso `core`) e 214.293 bytes; caminho do `logback-classic`: app → `spring-boot-starter-actuator` →
`spring-boot-starter` → `spring-boot-starter-logging` → `logback-classic`. No repo .NET, o mesmo CI contou 10 pacotes (4
diretos) e um SBOM de 4.754 bytes: lá o ASP.NET Core mora no runtime compartilhado, não na lista.

---

## 4. Tour pelo código

| Peça | Arquivo | O que faz |
|---|---|---|
| 1. Identidade | [`api/pom.xml`](api/pom.xml) + [`BuildInfoService`](api/src/main/java/br/com/leaosomogyi/lkd/builddependencias/service/BuildInfoService.java) | `build-info` grava `META-INF/build-info.properties`; o Boot transforma em `BuildProperties` |
| 2 e 3. Dependências | [`DependencyService`](api/src/main/java/br/com/leaosomogyi/lkd/builddependencias/service/DependencyService.java), [`Sbom`](api/src/main/java/br/com/leaosomogyi/lkd/builddependencias/build/Sbom.java) | lê o SBOM do classpath uma vez e transforma em grafo |
| 2 e 3. Grafo | [`DependencyGraph`](core/src/main/java/br/com/leaosomogyi/lkd/builddependencias/core/DependencyGraph.java) | nós, arestas, raiz e o caminho mais curto (BFS, vizinhos em ordem ordinal) |
| 4. SBOM | [`api/pom.xml`](api/pom.xml) + [`application.yml`](api/src/main/resources/application.yml) | uma `<plugin>` e três propriedades. Não há classe Java |
| 5. Lock | [`LockFile`](api/src/main/java/br/com/leaosomogyi/lkd/builddependencias/build/LockFile.java), [`DependencyLockTest`](api/src/test/java/br/com/leaosomogyi/lkd/builddependencias/build/DependencyLockTest.java) | formato do arquivo e o teste que quebra o build |
| 5. Em execução | [`LockVerifier`](core/src/main/java/br/com/leaosomogyi/lkd/builddependencias/core/LockVerifier.java) | compara o lock embutido com o que está rodando |
| 6. Conflito | [`demos/conflito`](demos/conflito) e o enforcer no [`pom.xml`](pom.xml) | os dois modos, conferidos por script |
| 7. Auditoria | [`scripts/audit.sh`](scripts/audit.sh) | `purl` do SBOM → `querybatch` do OSV.dev |
| 8. Reprodutível | [`scripts/reproducible.sh`](scripts/reproducible.sh) | dois builds, um SHA-256; se diferir, mostra qual entrada do jar mudou |
| Rotas | [`BuildController`](api/src/main/java/br/com/leaosomogyi/lkd/builddependencias/controller/BuildController.java) | peças 1, 2, 3 e 5 (a 4 é do Actuator) |
| Erros | [`GlobalExceptionHandler`](api/src/main/java/br/com/leaosomogyi/lkd/builddependencias/web/GlobalExceptionHandler.java) | ProblemDetail com `correlationId` |
| Imagem | [`Dockerfile`](Dockerfile) | camada de dependências no build e um `COPY` por camada no runtime |

---

## 5. Anatomia do arquivo de build

São três: o **agregador** ([`pom.xml`](pom.xml)), o [`core/pom.xml`](core/pom.xml) e o [`api/pom.xml`](api/pom.xml).

### O parent: lista curada + plugins configurados

```xml
<parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>4.2.0</version>
</parent>
```

É a linha mais importante do projeto. Dela vêm as versões de centenas de bibliotecas **testadas juntas** (por isso quase
nenhuma `<dependency>` aqui tem `<version>`) e a configuração dos plugins: compilador, testes, o empacotamento e até o SBOM.
Atualizar o Boot atualiza o conjunto inteiro de uma vez. No NuGet não há um BOM curado equivalente: o repo irmão centraliza
as próprias versões no `Directory.Packages.props`, uma a uma.

### `dependencyManagement`: "se alguém pedir, a versão é esta"

```xml
<dependencyManagement>
    <dependencies>
        <dependency> ... lkd-build-core ... ${project.version} </dependency>
        <dependency> ... springdoc-openapi-starter-webmvc-ui ... ${springdoc.version} </dependency>
    </dependencies>
</dependencyManagement>
```

Não adiciona nada ao classpath: só fixa a versão, **inclusive das transitivas**. Aqui entra apenas o que está fora do BOM do
Boot. É o par do CPM (`Directory.Packages.props` com `CentralPackageTransitivePinningEnabled`).

### `modules`: o agregador

`<modules>` diz o que construir e o Maven descobre a ordem (o `core` antes do `api`). O mesmo arquivo serve de **parent**
(herança) e de **agregador** (lista): são dois papéis diferentes que, por costume, moram juntos. No .NET, o `.sln` lista e o
`Directory.Build.props` é herdado pela posição na pasta, sem ninguém declarar.

### `dependencies`: as diretas

No `api`: cinco de terceiros (quatro starters e o springdoc) mais o nosso `core`. Um **starter** é um pacote sem código:
existe só para puxar outros. Todo o resto da lista chega por transitividade.

### `build/plugins`: o que acontece em cada fase

| Fase | Plugin | O que faz aqui |
|---|---|---|
| `validate` | `maven-enforcer-plugin` | Maven ≥ 3.9, Java ≥ 25 e nenhuma versão rebaixada sem justificativa |
| `generate-resources` | `cyclonedx-maven-plugin` | grava o SBOM em `target/classes/META-INF/sbom` |
| `generate-resources` | `spring-boot-maven-plugin:build-info` | grava versão e commit |
| `process-resources` | `maven-resources-plugin` | copia o `dependencies.lock` para dentro do artefato |
| `compile` / `test` | `maven-compiler-plugin` / `maven-surefire-plugin` | compila; roda os testes (e o lock) |
| `package` | `maven-jar-plugin` + `spring-boot-maven-plugin:repackage` | jar comum → jar executável, com as bibliotecas dentro |

`mvn verify` significa "rode todas as fases até `verify`". No MSBuild, a ideia parecida são os *targets* com dependência
entre si (`Restore`, `Build`, `Publish`), que você aciona pelo nome.

---

## 6. Conflito de versões

Você pede o `bson` 5.5.0. O driver do Mongo que você também pediu quer o 5.5.1. Quem ganha?

```text
demo-conflito ─> bson 5.5.0                               (direto, antigo)
            └──> mongodb-driver-sync 5.5.1 ─> bson 5.5.1  (o driver quer o mais novo)
```

- **Maven: a mais próxima da raiz vence.** Fica o **5.5.0**, **sem aviso nenhum**: o driver roda com uma versão mais antiga
  do que a que ele pediu. Para quebrar o build, é preciso ligar o enforcer (`requireUpperBoundDeps`).
- **NuGet: a menor versão que serve a todos, e a direta manda.** O mesmo conflito é detectado como *downgrade* e vira o
  erro **NU1605** já no restore, por padrão.

```bash
./demos/conflito/run.sh      # roda os dois modos e falha se algum não se comportar como descrito (passo do CI)
```

### E no app de verdade? O enforcer achou três

O agregador liga o `requireUpperBoundDeps` para os dois módulos, e ele tem o que dizer sobre este projeto. O
`swagger-core` 3.0.0 (que vem do springdoc 3.2.1) pede o **Jackson 3.2.3** e as **anotações 2.22**; o BOM do Boot 4.2.0
**rebaixa** para a **3.1.8** e a **2.21** (no log do build: `Ignoring requireUpperBoundDeps in ...`, uma
linha para cada um dos três, confirmadas no CI). Não é descuido: o
[arquivo de versões do Boot](https://github.com/spring-projects/spring-boot/blob/v4.2.0/platform/spring-boot-dependencies/build.gradle)
proíbe a linha 3.2 do Jackson com o motivo escrito, "*it is not LTS*". É a lista curada trabalhando.

Então o [`pom.xml`](pom.xml) tem três `<exclude>` comentados (`jackson-databind`, `jackson-dataformat-yaml` e
`jackson-annotations`). A diferença para o silêncio do Maven puro é esta: agora a exceção está **escrita, com motivo**, e a
próxima que aparecer quebra o build.

**Por que não o `dependencyConvergence`?** Ele exige que **todos** peçam exatamente a mesma versão. Numa árvore deste
tamanho sempre há quem peça uma versão um pouco mais antiga de algo, sem problema nenhum; você passaria o dia escrevendo
exclusões. O `requireUpperBoundDeps` só reclama do caso perigoso: rodar com **menos** do que alguém pediu.

---

## 7. Pronto x à mão

| Recurso | Spring Boot + Maven | .NET + NuGet |
|---|---|---|
| **SBOM servido pelo app** | **pronto**: declarar o plugin e expor o endpoint `sbom` | à mão: `CycloneDxDocument` a partir do `.deps.json` + controller |
| **Lock file** | à mão: `dependencies.lock` + `DependencyLockTest` | **pronto**: `packages.lock.json` + `--locked-mode` (NU1004) |
| **Auditoria de vulnerabilidades** | à mão: `scripts/audit.sh` (SBOM → OSV.dev) | **pronto**: `NuGetAudit` em todo restore (NU1901 a NU1904) |

### O que o Spring tem pronto: o SBOM em runtime

Isto é a peça 4 **inteira**:

```xml
<plugin>
    <groupId>org.cyclonedx</groupId>
    <artifactId>cyclonedx-maven-plugin</artifactId>
</plugin>
```

```yaml
management:
  endpoints:
    web:
      base-path: /api/build      # só para a rota ser a mesma do repo .NET (o padrão é /actuator)
      exposure:
        include: sbom
```

A versão do plugin, a fase, o formato e o destino já estão no parent do Boot; o Actuator encontra o arquivo no classpath e o
serve com o `Content-Type` certo. O documento traz licenças e hashes de cada jar. No .NET existem ferramentas que geram o
arquivo no CI, mas nenhuma é servida pelo framework: veja a seção *"O que o .NET não tem pronto (e tudo bem)"* no
[README do repo irmão](https://github.com/LeaoSomogyi/lkd-build-dependencias-5-net#readme).

### O que o Spring não tem pronto (e tudo bem)

**1. Lock file.** O Maven não tem. Com versões fixas no POM e um BOM fixo, a resolução já é bastante estável, mas nada
**prova** que a árvore de hoje é a de ontem: basta trocar a versão do parent para dezenas de transitivas mudarem sem
aparecer no diff. Aqui o [`DependencyLockTest`](api/src/test/java/br/com/leaosomogyi/lkd/builddependencias/build/DependencyLockTest.java)
compara o SBOM recém-gerado com o `api/dependencies.lock` commitado, uma linha por artefato:

```text
org.mongodb:bson:<versão> sha256:<hash do jar>
```

Mudou a versão **ou** o hash? O build quebra dizendo o que mudou. Se a mudança é intencional:

```bash
mvn -B verify -Dlock.update=true      # regrava o api/dependencies.lock; revise o diff e commite
```

Sem Maven na máquina, o passo "Lock que o CI geraria" imprime o arquivo novo quando o build falha.

> **Honestidade: este lock NÃO é equivalente ao do NuGet.** O `packages.lock.json` é conferido **antes** de compilar; o
> nosso, só na fase de **testes**, quando o Maven já baixou tudo. Ele não cobre **plugins** nem **dependências de teste**, e
> `-DskipTests` pula a conferência. O que ele pega é a mudança silenciosa de versão, que é o caso comum. Quem precisa de
> mais pode olhar o plugin de terceiros [`maven-lockfile`](https://github.com/chains-project/maven-lockfile/), do projeto chains.

**2. Auditoria de vulnerabilidades.** No .NET ela roda em todo restore. Aqui, o [`scripts/audit.sh`](scripts/audit.sh) lê os
`purl` do SBOM com `jq` e pergunta à API pública do [OSV.dev](https://osv.dev) em um único POST:

```bash
mvn -B verify && ./scripts/audit.sh            # informa
./scripts/audit.sh --strict                    # sai com 1 se achar algo
```

No CI ele é só informativo: num repo de estudo, um CVE novo quebraria o build sozinho, sem ninguém ter mexido em nada. Num
projeto de trabalho, as opções usuais são o [OWASP dependency-check](https://owasp.org/www-project-dependency-check/) no
build e o **Dependabot** no repositório. Resultado no CI de 17/12/2026:
`Nenhuma vulnerabilidade conhecida em 82 pacotes.`

---

## 8. Build reprodutível e camadas da imagem

**Mesmo commit, mesmo jar, byte a byte.** Por padrão isso não acontece no Maven: cada entrada do jar carrega a hora do
build. Uma propriedade resolve, e o `build-info`, o plugin do SBOM e o repackage a respeitam:

```xml
<project.build.outputTimestamp>2026-12-18T00:00:00Z</project.build.outputTimestamp>
```

O CI compila duas vezes do zero e compara ([`scripts/reproducible.sh`](scripts/reproducible.sh)). No CI, os
dois jars saíram com o mesmo SHA-256 (o passo imprime os dois e falha se diferirem). No .NET, `Deterministic=true` já é o padrão.

**Camadas.** O jar do Spring Boot leva o framework junto, mas a imagem não precisa reenviá-lo a cada deploy. O `Dockerfile`
separa o jar com a ferramenta embutida nele e faz um `COPY` por camada, da que menos muda para a que mais muda:

| Camada | Conteúdo | Muda quando |
|---|---|---|
| `dependencies` | `lib/*.jar` de terceiros | você mexe no POM |
| `spring-boot-loader` | vazia neste formato (só com `--launcher`) | nunca |
| `snapshot-dependencies` | dependências `SNAPSHOT` (não há) | a cada snapshot |
| `application` | `app.jar` (nosso código, SBOM, build-info, lock) e o `lkd-build-core` | a cada commit |

Tamanhos no CI: camada `dependencies` 35,4 MB, camada `application` 139 kB. Imagem final: 149 MB
(`docker image inspect`). Um deploy que só muda o nosso código reenvia os 139 kB.

---

## 9. Pegadinhas

0. **A IDE não gera os arquivos do build.** `build-info`, SBOM e lock nascem em plugins do Maven; rodar a classe `Application` direto
   no IntelliJ sem `process-resources` falha por falta de `BuildProperties`. A configuração em `.run/` já cuida disso (seção 3).
1. **`spring-boot-maven-plugin` no agregador quebra o `core`.** O `repackage` move as classes para `BOOT-INF/classes`, e o
   `api` deixa de enxergá-las. Ele fica só no módulo que vira aplicação.
2. **`<resources>` no filho apaga os do pai.** O Maven **substitui** a lista, não soma. Declarar um `<resource>` para o lock
   desligaria a configuração que o parent do Boot faz para o `application.yml`. Por isso o lock entra por uma execução à parte
   do `maven-resources-plugin`.
3. **`maven.deploy.skip=true` faz o SBOM sumir.** O `cyclonedx-maven-plugin` pula módulos que não são publicados
   (`skipNotDeployed`, ligado por padrão) e avisa só com um `INFO`. É uma propriedade comum em apps que não vão para um
   repositório Maven.
4. **O nosso `info` e o do Actuator querem a mesma rota.** Com `base-path: /api/build`, expor também o endpoint `info` do
   Actuator disputaria o `GET /api/build/info` com o nosso controller. Só o `sbom` está exposto.
5. **Peça o SBOM sem `Accept`, ou com `*/*`.** O endpoint devolve um `Resource` e, na negociação, se declara
   `application/octet-stream`; o `application/vnd.cyclonedx+json` só aparece na **resposta**. Mandar
   `Accept: application/vnd.cyclonedx+json` dá **406** (há um teste para isso).
6. **O SBOM conta mais do que o jar.** Os starters estão no SBOM, mas o `repackage` **não** os coloca em `BOOT-INF/lib`: o
   manifesto deles diz `Spring-Boot-Jar-Type: dependencies-starter` e não há classe nenhuma lá dentro. Por isso o `libraries`
   do build-bench é menor que o `total` do endpoint (72 x 82 no CI; com o nosso `core`, são 73 jars).
7. **Use `mvn verify`, não `mvn test`.** Até a fase `test`, o `core` ainda é uma pasta (`core/target/classes`), não um jar: o
   SBOM sai sem o hash dele. E numa IDE, num checkout limpo, o SBOM nem existe: o app se recusa a subir, com a explicação.
8. **`mvn -pl api` sozinho não funciona** num checkout limpo: o `core` não está em repositório nenhum. Use
   `mvn -pl api -am verify` (*also make*).
9. **`mvn dependency:go-offline` e multi-módulo.** Ele tentaria baixar o nosso `core` do Maven Central. No Dockerfile, quem
   aquece a camada de dependências é um `package` só com os `pom.xml`.
10. **A ergonomia da JVM escolhe o GC por você.** Com 2 CPUs e 1 GB, ela usaria o SerialGC. O [`Dockerfile`](Dockerfile) fixa
    o G1 (veja a [seção 13](#13-performance-k6-e-build-bench)).
11. **Lições dos posts anteriores**: `@MockitoBean` e `@TestBean`; `@ApiResponse` 201/204; springdoc com versão fixa; o Maven
    Central às vezes responde `429` no `docker build` do CI (é só *re-run* do job).

---

## 10. Lado a lado com o .NET

| Conceito | Maven (este repo) | NuGet / MSBuild (repo irmão) |
|---|---|---|
| Arquivo do projeto | `pom.xml` | `.csproj` |
| Configuração herdada | `<parent>` + `<pluginManagement>` | `Directory.Build.props` + o próprio SDK |
| Versões centralizadas | BOM / `<dependencyManagement>` | `Directory.Packages.props` (CPM) |
| Lista de projetos | `<modules>` | `.sln` |
| Referência entre projetos | `<dependency>` no módulo irmão | `ProjectReference` |
| Identidade do pacote | `groupId:artifactId` | package id |
| Cache local | `~/.m2/repository` | `~/.nuget/packages` |
| Dependência só de teste | `<scope>test</scope>` | projeto de teste separado |
| Só para compilar | `<scope>provided</scope>` | `ExcludeAssets="runtime"` |
| Só para rodar | `<scope>runtime</scope>` | `ExcludeAssets="compile"` |
| Não repassar a quem me usa | `<optional>true</optional>` | `PrivateAssets="all"` |
| Conflito de versões | a **mais próxima** da raiz vence | a **menor aplicável**; a direta vence |
| Rebaixar uma transitiva | silêncio (enforcer para quebrar) | erro **NU1605** por padrão |
| Versão em desenvolvimento | `1.0.0-SNAPSHOT` (mutável) | `1.0.0-beta.1` (sufixo de pré-release, imutável) |
| Espelhos e repositórios | `settings.xml` (`<mirrors>`) | `nuget.config` + *package source mapping* |
| Etapas do build | fases do ciclo de vida | *targets* do MSBuild |
| "Por que isto está aqui?" | `mvn dependency:tree -Dincludes=g:a` | `dotnet nuget why` |
| Listar tudo | `mvn dependency:tree` | `dotnet list package --include-transitive` |
| O que está desatualizado | `mvn versions:display-dependency-updates` | `dotnet list package --outdated` |
| Fixar a ferramenta | enforcer (`requireMavenVersion`, `requireJavaVersion`) | `global.json` |
| Lock file | não tem (à mão aqui) | `packages.lock.json` |
| Auditoria | não tem (à mão aqui) | `NuGetAudit` |
| SBOM em runtime | Actuator + CycloneDX | não tem (à mão lá) |
| Commit no artefato | `build-info` + `-Dbuild.commit` (ou `git-commit-id-maven-plugin`) | automático: `1.0.0+<sha>` no `AssemblyInformationalVersion` |
| Jar/DLL reprodutível | `project.build.outputTimestamp` | `Deterministic` (padrão) |
| Onde fica o framework | dentro do jar | runtime compartilhado |

---

## 11. O que vem aí

**Maven 4** (ainda *release candidate*, a 4.0.0-rc-7; este repo usa o 3.9): separa o **build POM** (modelo 4.1.0, o que você
escreve) do **consumer POM** (o que é publicado), troca `<modules>` por `<subprojects>` e cria o packaging `bom`. Exige Java 17
para rodar. **Continua sem lock file.**
([notas da rc-7](https://maven.apache.org/docs/4.0.0-rc-7/release-notes.html),
[novidades do Maven 4](https://maven.apache.org/whatsnewinmaven4.html))

**.NET 10** (já disponível): **package pruning** ligado por padrão, que tira do grafo os pacotes que o framework já traz (a
Microsoft fala em 70% menos avisos de vulnerabilidade transitiva e restore até 50% mais rápido por projeto), auditoria também
das transitivas e o `dotnet package update --vulnerable`.
([pruning](https://devblogs.microsoft.com/dotnet/nuget-package-pruning-in-dotnet-10/),
[NuGet 7.0](https://learn.microsoft.com/nuget/release-notes/nuget-7.0))

---

## 12. Testes

Nenhum teste depende de Mongo no ar. O job `docker-smoke` do CI cobre o Mongo de verdade.

| Teste | Cobre |
|---|---|
| [`DependencyGraphTest`](core/src/test/java/br/com/leaosomogyi/lkd/builddependencias/core/DependencyGraphTest.java) | BFS: direta, transitiva, empate pela ordem ordinal, ciclo, inexistente, aresta para nó desconhecido |
| [`LockVerifierTest`](core/src/test/java/br/com/leaosomogyi/lkd/builddependencias/core/LockVerifierTest.java) | em dia, versão diferente, ausente, sobra no lock não é drift |
| [`DependencyLockTest`](api/src/test/java/br/com/leaosomogyi/lkd/builddependencias/build/DependencyLockTest.java) | **o nosso lock file**: SBOM deste build x `api/dependencies.lock` |
| [`LockFileTest`](api/src/test/java/br/com/leaosomogyi/lkd/builddependencias/build/LockFileTest.java), [`SbomTest`](api/src/test/java/br/com/leaosomogyi/lkd/builddependencias/build/SbomTest.java) | formato do lock, a mensagem de mudança, SBOM → grafo |
| [`DependencyServiceTest`](api/src/test/java/br/com/leaosomogyi/lkd/builddependencias/service/DependencyServiceTest.java) | lock adulterado aparece como drift; limites |
| [`BuildApiTest`](api/src/test/java/br/com/leaosomogyi/lkd/builddependencias/BuildApiTest.java) | as rotas `/api/build/**` com os arquivos reais do build, inclusive o SBOM do Actuator |
| [`ProductApiTest`](api/src/test/java/br/com/leaosomogyi/lkd/builddependencias/ProductApiTest.java), [`ProductControllerTest`](api/src/test/java/br/com/leaosomogyi/lkd/builddependencias/controller/ProductControllerTest.java) | CRUD ponta a ponta com repository em memória (`@TestBean`) e o slice `@WebMvcTest` |
| [`OpenApiTest`](api/src/test/java/br/com/leaosomogyi/lkd/builddependencias/config/OpenApiTest.java) | documento, esquema `ApiKey` só nas escritas, rotas do `/api/build` |

Com JDK 25 e Maven 3.9 instalados:

```bash
mvn verify
```

Ou só com Docker, sem instalar nada:

```bash
docker run --rm -v "$PWD":/workspace -w /workspace maven:3.9-eclipse-temurin-25 mvn -B verify
```

> O build da imagem usa `-DskipTests` de propósito: ele não confere o lock. Quem confere é o `mvn verify`.

---

## 13. Performance (k6 e build-bench)

### k6: o custo de perguntar "de que você é feito?"

O [`perf/load.js`](perf/load.js) é **idêntico** nos dois repos. Dois cenários, um depois do outro:

- **`app`** (50 VUs por 30s): produto por id, `dependencies?limit=10`, `why` e `lock`. Respostas de tamanho parecido nos dois
  lados: é este que se compara.
- **`sbom`** (20 req/s por 10s): o documento CycloneDX inteiro. O tamanho é **muito** diferente entre as stacks, então não se
  compara em req/s. Aqui o Actuator lê o arquivo de dentro do jar a cada requisição; no .NET, os bytes ficam em cache.

```bash
docker compose down -v && docker compose up --build -d
docker compose --profile perf run --rm k6       # 1ª rodada: JVM fria
docker compose --profile perf run --rm k6       # 2ª rodada: JIT quente
```

NÃO é benchmark definitivo de Java vs .NET. Rode na mesma máquina, um app por vez, com os mesmos limites (`cpus: "2"`,
`mem_limit: 1g`), e compare fria com fria e quente com quente.

**O container usa o G1 explicitamente** (`-XX:+UseG1GC` no [`Dockerfile`](Dockerfile)), a partir deste post: com 2 CPUs e 1 GB,
a JVM escolheria o SerialGC sozinha. A medição que motivou a mudança está em
[`posts/04-mapeamento`](https://github.com/LeaoSomogyi/lkd-java-vs-net-posts/tree/main/posts/04-mapeamento). O app loga a
escolha no startup. No CI: `max heap = 805306368 bytes (768 MiB), GC = [G1 Young Generation, G1 Concurrent GC, G1 Old Generation]`.

### build-bench: quanto tempo leva o build?

[`scripts/build-bench.sh`](scripts/build-bench.sh) também é idêntico nos dois repos (o que muda está no
[`build-bench.env`](scripts/build-bench.env)). Tudo roda dentro do container do SDK, e só precisa de Docker:

```bash
./scripts/build-bench.sh            # 3 rodadas, mediana por fase
RUNS=1 ./scripts/build-bench.sh     # uma passada rápida (é o que o CI faz)
```

| Fase | O que mede |
|---|---|
| `cold` | cache de pacotes vazio: baixar tudo e compilar |
| `clean` | apagar os artefatos e recompilar, com o cache cheio |
| `noop` | rodar de novo sem mudar nada |
| `incremental` | mudar **um** arquivo do `core` e rodar de novo |

**Ressalva para o `cold`:** as duas imagens não partem do mesmo ponto. A do SDK do .NET **já traz o ASP.NET Core** e os
compiladores; a do Maven **não traz nem os plugins do Maven**, que são baixados junto com as dependências. O `cold` mede isso
também, e não só a velocidade de cada ferramenta.

### Resultados

**Tempo de build**

| Fase | Maven |
|---|---|
| `cold` | 17,93 s |
| `clean` | 2,75 s |
| `noop` | 1,84 s |
| `incremental` | 2,19 s |
| Cache de pacotes (`~/.m2`) | 100,0 MB |
| Artefato (`app.jar`) | 34,8 MB |
| Bibliotecas de terceiros no jar | 72 |
| Imagem final | 149 MB |

Mediana de 3 rodadas em 17/12/2026 (Apple M5, Docker 29.9.3, container do SDK com 2 CPUs e 3 GB). O tamanho da imagem final é o do CI.

**Carga (k6)**

| Stack | req/s (mín–máx) | p50 | p95 | p99 (mín–máx) |
|---|---|---|---|---|
| Spring Boot 4 | 24.232 (23.018–26.433) | 0,54 ms | 2,73 ms | 64,83 ms (62,14–67,06) |

Medianas das rodadas 2 a 5 (a 1 é warmup), 5 rodadas por stack alternando a ordem, `down -v` entre rodadas, 17/12/2026, Apple M5, Docker 29.9.3, k6 v2.4.0, 2 CPUs e 1 GB por app, Java 25 (G1) e .NET 10.0.16. Cenário `app` (50 VUs, 30 s).

> **Como o req/s foi calculado:** requisições do cenário `app` ÷ 30 s. O `rate` que o k6 mostra no resumo (15.756) é menor porque
> ele divide pela duração do teste inteiro (46 s), que inclui o cenário `sbom`.

---

## 14. Estrutura de pastas

```text
lkd-build-dependencias-5-java/
├── pom.xml                         # agregador: parent do Boot, versões, enforcer, módulos
├── core/                           # biblioteca pura: DependencyGraph, LockVerifier (zero dependências)
│   ├── pom.xml
│   └── src/{main,test}/java/.../core/
├── api/                            # o app web
│   ├── pom.xml                     # starters, SBOM, build-info, lock embutido
│   ├── dependencies.lock           # peça 5: versão + SHA-256 de cada dependência de runtime
│   └── src/
│       ├── main/java/br/com/leaosomogyi/lkd/builddependencias/
│       │   ├── build/              # Sbom (leitura do CycloneDX), LockFile
│       │   ├── config/             # BuildMetadataConfig, MongoConfig, OpenApiConfig, WebConfig
│       │   ├── controller/         # BuildController, ProductController, HealthController
│       │   ├── domain/ · dto/ · repository/
│       │   ├── service/            # BuildInfoService, DependencyService, ProductService, RuntimeSettingsLogger
│       │   └── web/                # CorrelationIdFilter, ApiKeyInterceptor, GlobalExceptionHandler
│       ├── main/resources/application.yml
│       └── test/java/...
├── demos/conflito/                 # peça 6: projeto isolado + run.sh
├── scripts/
│   ├── smoke.sh                    # contrato HTTP (idêntico ao do repo .NET)
│   ├── build-bench.sh              # tempo de build (idêntico ao do repo .NET)
│   ├── build-bench.env             # o que muda entre as stacks
│   ├── audit.sh                    # peça 7: SBOM → OSV.dev
│   └── reproducible.sh             # peça 8: dois builds, um SHA-256
├── perf/
│   ├── load.js                     # script k6 (idêntico ao do repo .NET)
│   └── results/
├── Dockerfile                      # camada de dependências + extract --layers
├── docker-compose.yml              # mongo:8 + app (8081) + k6 (profile "perf")
└── .github/workflows/ci.yml        # verify + lock + conflito + auditoria + reprodutível; smoke; build-bench
```

---

## 15. Licença

Distribuído sob a licença **MIT**. Veja [`LICENSE`](LICENSE).

Feito por **Leão Somogyi** ([@LeaoSomogyi](https://github.com/LeaoSomogyi)) como parte da série *ASP.NET Core vs Spring Boot*.
