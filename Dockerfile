# syntax=docker/dockerfile:1

# ---------- build ----------
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /workspace

# 1) Só os pom.xml: esta camada (com tudo o que o Maven baixa) só é refeita quando as DEPENDÊNCIAS mudam.
#    Um "package" sem fontes é o jeito simples de aquecer o ~/.m2 num projeto com módulos: o dependency:go-offline
#    tentaria baixar o nosso core do Maven Central. O repackage é pulado (ainda não há classe main).
#    No .NET, o equivalente é copiar os .csproj e rodar o dotnet restore --locked-mode.
COPY pom.xml ./
COPY core/pom.xml core/
COPY api/pom.xml api/
RUN mvn -B -ntp -DskipTests -Dspring-boot.repackage.skip=true package \
    && rm -rf core/target api/target

# 2) Os fontes e o lock. Testes não rodam no build da imagem (o DependencyLockTest é do mvn verify).
COPY core ./core
COPY api ./api

# O .git não entra no contexto, então o commit vem de fora. O ARG fica o mais tarde possível: um valor novo
# invalida só daqui para baixo.
ARG SOURCE_COMMIT=unknown
RUN mvn -B -ntp -DskipTests -Dbuild.commit="$SOURCE_COMMIT" package

# 3) Separa o jar em camadas: bibliotecas de terceiros (grandes, mudam pouco) e o nosso código (pequeno, muda sempre).
RUN java -Djarmode=tools -jar api/target/app.jar extract --layers --destination extracted

# ---------- runtime ----------
FROM eclipse-temurin:25-jre
WORKDIR /app

# Usuário sem privilégios
RUN groupadd --system lkd && useradd --system --gid lkd --no-create-home --shell /usr/sbin/nologin lkd

# Um COPY por camada, da que menos muda para a que mais muda. Um deploy que só altera o nosso código reenvia só a última.
COPY --from=build /workspace/extracted/dependencies/ ./
# Vazia neste formato (o app.jar extraído é um jar comum, com Class-Path: lib/...); só teria conteúdo com --launcher.
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
# app.jar (nossas classes + META-INF com o SBOM, o build-info e o lock) e lib/lkd-build-core-*.jar
COPY --from=build /workspace/extracted/application/ ./

USER lkd
EXPOSE 8080

# MaxRAMPercentage: respeita o mem_limit do compose. UseG1GC: com 2 CPUs e 1 GB a JVM escolheria o SerialGC
# (só se considera "servidor" com >= 2 CPUs E >= 1792 MB). Medido no post #4.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC"

ENTRYPOINT ["java", "-jar", "app.jar"]
