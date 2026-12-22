# Bot Ajudante (etapa 2)

## Compilar
1. Instale o JDK 25 e o IntelliJ IDEA.
2. Extraia este zip e abra a pasta que contém o `build.gradle` no IntelliJ.
3. Em Settings > Build Tools > Gradle, escolha o JDK 25 em "Gradle JVM".
4. No painel Gradle, rode Tasks > build > build (a primeira vez demora, pois baixa o Minecraft).
5. O mod fica em `build/libs/bot-mod-0.2.1.jar`.

## Instalar
1. Instale o Fabric Loader para a 26.4.1.
2. Coloque na pasta `mods` o jar do bot e o Fabric API 0.169.5+26.4.1.

## Usar
O bot usa o corpo de um invocador. Os golens de ferro ignoram o ajudante e continuam atacando invocadores comuns, mesmo que sejam chamados de Bot. Ao atualizar, retire o JAR anterior do bot da pasta `mods`.

/bot chamar, /bot parar, /bot seguir, /bot remover

- `/bot madeira 10`: corta árvores próximas e entrega a madeira.
- `/bot machado`: entrega ao bot o machado que você está segurando.

## Ritmo do ajudante

O bot caminha sem correr, inclusive quando vai até uma árvore ou retorna para entregar madeira. A referência é um jogador no modo Sobrevivência, sem efeitos. Ele não se teleporta automaticamente para alcançar o dono. Se ficar isolado, use `/bot chamar` para recolher os itens e chamar um novo ajudante.

Para cortar, ele precisa enxergar a face do tronco a até 4,5 blocos. Em chão firme, um tronco leva 3 segundos sem ferramenta ou 0,5 segundo com machado de ferro comum. Há um intervalo de 6 ticks entre quebras consecutivas. O bot ainda não sobe nas árvores.

A busca verifica folhas naturais e segue a coluna de troncos do mesmo tipo. Isso evita unir um pilar vizinho pela diagonal. Blocos colocados junto às folhas ainda podem parecer parte de uma árvore. Evite pedir madeira junto a construções integradas à copa.
