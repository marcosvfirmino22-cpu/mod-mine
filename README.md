# Bot Ajudante 0.3.1

Mod para Minecraft Java 26.4.1 com Fabric. O ajudante usa o corpo de um invocador pacífico. Golens de ferro ignoram o ajudante e continuam atacando os invocadores comuns.

## Correções da 0.3.1

- A coleta continua marcada para depósito mesmo se você reorganizar a mochila.
- A seleção da ferramenta considera o encantamento Eficiência e o material necessário para colher o bloco.
- As duas metades do baú duplo devem ficar fora da área de escavação.
- O bot leva em conta a altura da colisão de cercas e muros ao escavar.
- Quando o jogo descarta a entidade ainda viva, a próxima chamada recupera os equipamentos e a mochila. A morte continua separada dessa recuperação.

## Instalar

Feche o jogo, tire o JAR anterior do bot da pasta `mods` e deixe nela `bot-mod-0.3.1.jar` e o Fabric API 0.169.5+26.4.1. Abra o perfil Fabric. Faça uma cópia do mundo antes da primeira escavação. Para usar o JAR pronto, basta instalar o mod.

## Primeira coleta

1. Use `/bot chamar`. Clique com o botão direito no ajudante ou use `/bot inventario` a até oito blocos.
2. Deixe seu machado em qualquer um dos 36 espaços das quatro primeiras linhas. O primeiro espaço da quarta linha é a mão principal. Na última linha ficam capacete, peitoral, calça, botas e mão secundária. Os quatro espaços finais são bloqueados. Há transferência com Shift e clique.
3. Aponte para um baú simples, duplo ou barril e use `/bot bau`. O destino fica associado ao dono. Para voltar a receber os itens em mãos, use `/bot bau remover`.
4. Use `/bot madeira 32 carvalho` para pedir 32 troncos de carvalho. Com `/bot madeira 32`, o bot procura primeiro a árvore mais próxima, de qualquer espécie.
5. O ajudante usa a melhor ferramenta adequada disponível. Ao terminar, caminha até o destino, guarda a coleta e espera perto do baú. Sem um depósito, ele entrega os itens a você e volta a seguir.

O comando aceita de 1 a 4096 troncos. Use Tab para completar a espécie. Os nomes são `carvalho`, `betula`, `pinheiro` (ou `abeto`), `selva`, `acacia`, `carvalho_escuro`, `mangue`, `cerejeira` e `carvalho_palido`. A busca alcança 24 blocos na horizontal. O bot procura folhas naturais na coluna do tronco. Construções integradas à copa ainda podem parecer árvores. Ele não sobe na copa.

## Ferramentas

- O comando antigo `/bot machado` ainda entrega o machado da sua mão e devolve o item que o bot segurava.
- Para fabricar sob encomenda, use por exemplo `/bot fabricar picareta ferro`, `/bot fabricar machado pedra` ou `/bot fabricar pa madeira`. Há também `enxada`. Se omitir o material, ele tenta pedra.
- A bancada fica na mochila. Se faltar, o bot tenta fazer uma com quatro tábuas. Também transforma troncos em tábuas e tábuas em gravetos. Sem os materiais ou o espaço necessários, a tentativa não gasta itens.
- A fabricação automática tenta pedra, madeira, cobre e ferro, nessa ordem, desde que a ferramenta sirva para o bloco. Diamantes só são usados com ordem expressa, como `/bot fabricar picareta diamante`. Minérios brutos não substituem barras. A fabricação usa materiais da mochila, sem retirar itens do baú.
- Para começar com uma picareta de pedra, coloque ao menos dois troncos e três pedregulhos na mochila. Leve reservas para uma escavação longa. Se uma ferramenta quebrar, ele procura outra ou tenta fabricar uma nova. A escavação pode usar materiais coletados. Durante um pedido de madeira, os troncos do pedido ficam reservados para entrega.

## Escavar uma chunk

**A operação remove também blocos de construções. Não há comando para desfazer.** Prefira testar em uma cópia do mundo. Deixe o depósito fora da área.

1. Entre na chunk e use `/bot chunk selecionar`, ou use `/bot chunk selecionar -2 3` com as coordenadas **da chunk** X e Z. Uma chunk mede 16 × 16 blocos. Nesse exemplo, o intervalo é de X −32 a −17 e de Z 48 a 63.
2. Confira os limites na mensagem, saia da área e fique perto. Só selecionar não altera blocos.
3. Use `/bot chunk iniciar 60` para escavar da superfície até Y 60, inclusive. **Sem o número, `/bot chunk iniciar` vai até o limite inferior do mundo.** A escavação de cada coluna termina no primeiro bloco inquebrável, como a rocha matriz.
4. Confira `/bot status`. O bot precisa que a região continue carregada. Ele trabalha uma camada por vez, respeita o alcance de 4,5 blocos e a durabilidade. Dentro do poço o invocador pode se suspender para alcançar a camada seguinte e sair pela borda. Fora da escavação ele caminha no ritmo de Sobrevivência.

O bot interrompe a escavação se encontrar líquidos, recipientes ou outros blocos com dados próprios, bloqueios de acesso, falta de ferramenta obrigatória ou de saída segura. Resolva a causa indicada antes de usar `/bot continuar`. Ele não drena água ou lava. Mantenha jogadores e animais longe da área.

## Controlar o ajudante

| Comando | Efeito |
| --- | --- |
| `/bot status` | Mostra a tarefa, o progresso, o destino, a ocupação da mochila e a causa de uma pausa. |
| `/bot pausar` e `/bot continuar` | Interrompe ou retoma a tarefa. A tela do inventário também suspende o trabalho enquanto estiver aberta. |
| `/bot parar` ou `/bot cancelar` | Cancela a tarefa e conserva os itens na mochila. |
| `/bot seguir` | Cancela o trabalho e volta a acompanhar você. |
| `/bot chamar` | Traz o ajudante para perto e restaura a mochila e o destino. Confira o estado da tarefa e use `/bot continuar` na dimensão de origem. |
| `/bot remover` | Devolve a mochila inteira, desvincula o baú e remove o bot. O que não couber no seu inventário cai aos seus pés. |

Quando a mochila enche, o bot leva a coleta ao destino e retoma o trabalho. Ferramentas e provisões fornecidas ficam com ele. Se o baú encher, o restante da carga é preservado. Libere espaço ou vincule outro baú e use `/bot continuar`. O progresso fica salvo com o jogador. Após sair e entrar, use `/bot chamar`. Na morte do ajudante os itens caem no local, conforme as regras do mundo.

## Compilar e testar

Use JDK 25 e Gradle 9.8.0. No IntelliJ IDEA abra a pasta que contém `build.gradle`, escolha o JDK 25 em Gradle JVM e execute `build`. Na linha de comando execute `gradle build`. Os testes de servidor Fabric estão em `src/gametest`. O JAR de instalação fica em `build/libs`.
