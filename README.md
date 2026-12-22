# Bot Ajudante (etapa 2)

## Compilar
1. Instale o JDK 25 e o IntelliJ IDEA.
2. Extraia este zip e abra a pasta que contém o `build.gradle` no IntelliJ.
3. Em Settings > Build Tools > Gradle, escolha o JDK 25 em "Gradle JVM".
4. No painel Gradle, rode Tasks > build > build (a primeira vez demora, pois baixa o Minecraft).
5. O mod fica em `build/libs/bot-mod-0.2.0.jar`.

## Instalar
1. Instale o Fabric Loader para a 26.4.1.
2. Coloque na pasta `mods` o jar do bot e o Fabric API 0.169.5+26.4.1.

## Usar
O bot usa o corpo de um invocador. Os golens de ferro ignoram o ajudante e continuam atacando invocadores comuns, mesmo que sejam chamados de Bot. Ao atualizar, retire o JAR anterior do bot da pasta `mods`.

/bot chamar, /bot parar, /bot seguir, /bot remover

- `/bot madeira 10`: corta árvores próximas e entrega a madeira.
- `/bot machado`: entrega ao bot o machado que você está segurando.

Ele só corta troncos ligados a folhas naturais e ainda não sobe na árvore.
