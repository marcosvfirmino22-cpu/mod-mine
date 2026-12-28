# Bot Ajudante 0.19.1

Mod para Minecraft Java 26.4.1 com Fabric. O bot mantém a mesma entidade do projeto, com os ataques desativados e a proteção contra golens de ferro. A aparência é escolhida no cliente. A chamada seguinte lê a mochila, o destino e as tarefas das versões 0.3.1 e 0.4.0.

## Instalar

Feche o jogo, tire o JAR anterior do bot da pasta `mods` e deixe nela `bot-mod-0.19.1.jar` e o Fabric API 0.169.5+26.4.1. Abra o perfil Fabric. Faça uma cópia do mundo antes da primeira escavação. Para usar o JAR pronto, basta instalar o mod.

## Celular dentro do Minecraft

A tela inicial mostra hora, posição e vida. Use as setas abaixo dos nove aplicativos para abrir **Tarefas**, **Avisos** e **GPS**. O GPS mostra a dimensão do ajudante e calcula a distância quando você está na mesma dimensão. A barra inferior abre os detalhes do trabalho.

1. Entre no mundo. O **Celular do Ajudante** é entregue automaticamente uma vez por jogador. Se o inventário estiver cheio ou se perder o item, libere um espaço e use `/bot celular`.
2. Segure o celular na mão principal e clique com o botão direito. Toque em **Chamar ajudante**. O jogo continua rodando com a tela aberta.
3. Abra **Alcance** antes de iniciar o trabalho. O padrão é 96 blocos. Escolha 32, 64, 96 ou 128. A preferência fica salva com o bot. No chat existe também `/bot raio 96`.
4. Em **Pedidos**, toque em **+ Item**, digite o nome com ou sem acentos, selecione o recurso, informe a quantidade no teclado da tela e confirme. Toque na quantidade para editar ou no × para excluir. Depois de enviar, confira **Progresso**. Em **Madeira**, escolha uma espécie ou a árvore mais próxima.
5. Use **Mochila** para conferir os 41 espaços a distância. A até oito blocos, toque em **Abrir inventário** para transferir itens. Em **Oficina**, escolha ferramenta e material. Para dar um machado diretamente, segure-o na outra mão.
6. Mire em um baú ou barril ao abrir o celular e escolha **Armazém** e **Adicionar baú na mira**. Em **Mineração**, escolha as coordenadas e o Y final. Confira os limites antes de confirmar. Em **Aparência**, escolha um visual. Em **Alcance**, ligue ou desligue o voo automático. Em **Comandos**, pause, continue, chame ou pare o ajudante.
7. A barra inferior mostra o andamento. Clique nela para ler a mensagem inteira. Use a seta para voltar ou o × para fechar.

O item usa a conexão do próprio Minecraft. Não precisa de navegador, conta externa, porta HTTP ou celular físico. O painel antigo continua desligado por padrão.

## Abrir caminho (0.10.0)

Quando andar, construir em linha reta e voar não bastam, o ajudante pode cavar uma passagem, fazer degraus ou subir em pilar. Deixe uma picareta e blocos na mochila. A lista de materiais que ele pode quebrar inclui terra, pedra, areia, minérios e folhas naturais. Uma parede feita de pedra comum também pode ser escolhida. Perto da base, desligue **Abrir caminho (cavar)** com o celular ou use `/bot cavar nao`.

## Drenagem na escavação (0.19.1)

Com **Conter líquidos** ligado, o bot pode voltar a abrir uma tampa que ele mesmo colocou, inclusive de pedregulho, para alcançar a água de baixo. Ele confere a saída, as laterais e o piso a cada golpe. Se o material acabar no meio de uma camada, tenta recolher uma barreira seca e reutilizar o bloco. Conserva os degraus e os diques que seguram líquido fora da área escolhida.

Se a tarefa já estava pausada, use `/bot continuar`. O bot verifica as barreiras registradas perto da camada em andamento. Deixe blocos sólidos e uma picareta na mochila.

## Entrada principal e caminho de volta (0.19.0)

O ajudante fixa a entrada principal da escavação quando confirma o acesso a pé. Veja **Entrada principal** e **Saída** em `/bot status`. Se a passagem ficar bloqueada, a saída de emergência pode mudar sem apagar a entrada principal.

Quando a mochila enche, o bot guarda o trajeto entre a frente de trabalho e a entrada. Depois de descarregar, ele procura a entrada e percorre o trecho de volta conferindo piso e espaço livre. A tarefa salva preserva os degraus confirmados e a rota da entrega. Em tarefas anteriores, ele procura o início da escada original pelos lances salvos e pelo terreno.

Se um degrau confirmado desaparecer, o bot tenta repor o bloco antes de abrir outra passagem. Deixe pedregulho ou terra na mochila. Para o reparo, ele precisa de material disponível, uma face visível e espaço livre. Se houver um obstáculo, ele procura um desvio seguro. Sem acesso, confira a mensagem e use `/bot continuar` depois de liberar o caminho.

## Caminho até a camada de trabalho (0.18.4)

Ao precisar alcançar uma camada inferior, o ajudante procura a escada existente em toda a área conectada da chunk. Ele pode percorrer a borda em vários trechos para voltar ao último degrau e completar a descida. Pontes continuam disponíveis para atravessar vãos. A construção respeita o espaço de passagem da escada. Se uma ponte anterior do bot bloquear a cabeça, ele pode recolher a peça que impede a passagem após verificar o piso e o retorno. Até a 0.18.2 o registro dessas pontes guarda só a posição, portanto evite substituir uma peça por outro material de construção antes de retomar.

## Terra que vira grama (0.18.3)

Quando a terra que o bot colocou vira bloco de grama, micélio ou podzol, ele continua reconhecendo o apoio no pilar, na passarela e nas barreiras. A verificação usa a posição e o material de origem registrados no mundo salvo. A quebra usa o bloco atual e os itens que ele realmente solta.

Se o bot parou com o aviso de que o apoio mudou, use `/bot continuar`. Caso o bloco tenha sido trocado por outro material ou perdido a sustentação, confira o local indicado antes de continuar.

## Descida e mira no pilar (0.18.2)

O bot pode descer um bloco pela borda e completar a escada por outro lado dentro da chunk. Ele usa pedregulho, terra ou outro material sólido disponível, confirma o apoio e mantém a volta livre. Se faltar material, reponha os blocos e use `/bot continuar`. Em um vão sem face de apoio visível, prepare um apoio lateral.

Se perder a mira no alto, o bot procura uma face visível do alvo e se realinha. Se o obstáculo persistir, ele desmonta o pilar e volta a procurar um caminho.

## Escavação por camadas (0.18.1)

O bot procura os próximos alvos até três camadas abaixo dos próprios pés. Antes de avançar, revisa o que ficou pendente nessa faixa e procura um degrau com caminho de volta. Se faltar uma descida segura, o aviso informa onde o bot está. A profundidade final escolhida continua valendo.

Quando a Dripleaf está ao alcance, o bot pode quebrá-la como planta. Se ela contiver água, mantenha **Conter líquidos** ligado e deixe blocos sólidos disponíveis. O bot tenta vedar a água após o corte. Baús e outros blocos com dados continuam protegidos. A mensagem de bloqueio informa o nome, o identificador e as coordenadas do bloco.

## Trabalhar em altura (0.18.0)

Depois de quebrar um bloco no topo do pilar, o ajudante procura outros alvos da tarefa que consiga ver e alcançar sem sair do lugar. Na escavação, respeita a chunk, a profundidade, os degraus e a saída. Nos pedidos, respeita a quantidade e pode passar ao próximo minério da lista. Para madeira, continua procurando troncos naturais da espécie solicitada.

Se precisar de mais alcance, ele pode elevar a coluna até o limite de 12 blocos ou construir uma passarela reta de até 4 blocos no topo. Ele usa os materiais disponíveis na mochila, caminha sobre os apoios e volta recolhendo a passarela antes de descer. Se o terreno mudar ou faltar espaço para recuperar os blocos, confira o aviso antes de continuar.

## Rede de depósitos (0.17.0)

O baú que você já usava vira o primeiro destino. A rede aceita até **10 baús simples, baús duplos ou barris** na mesma dimensão. As duas metades de um baú duplo contam como um destino. Mantenha todas as caixas e suas duas metades fora da escavação.

1. Mire no primeiro depósito, abra o celular e toque em **Armazém** e **Adicionar baú na mira**. Feche o celular e repita para cada destino, na ordem de uso.
2. Confira as coordenadas na lista. Use as setas para mudar de página. O destino atual aparece em verde. Toque no **×** para desvincular uma caixa ou em **Desvincular todos** para voltar a receber a coleta pessoalmente. Os itens depositados ficam nas caixas.
3. A cada viagem o ajudante começa pelo primeiro destino. Se só couber parte da carga, leva o restante ao próximo. Ele também tenta o próximo se um depósito sumir ou estiver bloqueado. Se a rede não puder receber tudo, ele pausa com a sobra na mochila. Libere espaço ou adicione outro destino e use `/bot continuar`. Riscos no trajeto ainda podem causar uma pausa de segurança.

| Comando | Ação |
|---|---|
| `/bot bau` | Adiciona a caixa na mira. |
| `/bot bau listar` | Mostra a dimensão, os números e as coordenadas. |
| `/bot bau remover 2` | Desvincula o segundo destino. Os seguintes mudam de número. |
| `/bot bau remover` | Desvincula o único destino, se houver apenas um. |
| `/bot bau limpar` | Desvincula a rede inteira e volta a entregar ao dono. |

## Reconstrução da saída (0.16.0)

Se uma caverna cortar vários degraus, o bot verifica primeiro se consegue sair andando ou com um reparo direto. Quando isso falha, procura uma ligação até o trecho de escada ainda acessível ou uma saída seca em outra parede da chunk. Pode combinar degraus e pontes com curvas. Só retoma a mineração depois de confirmar a volta a pé.

- Deixe pedregulho ou terra na mochila. O bot também usa sobras da escavação. Uma subida sobre o vazio pode consumir dois blocos por degrau, um de base e um de piso. Antes de iniciar o novo trajeto, ele confere se pode pagar a obra inteira sem gastar a carga reservada para entrega.
- Acompanhe **Reconstruindo saída** em `/bot status`. O bot constrói com os pés apoiados e confere o terreno a cada peça. As bases e os pisos dessa reconstrução ficam protegidos na tarefa salva. Ao voltar com `/bot continuar`, ele calcula o trecho restante com o terreno atual.
- A busca considera trajetos de até 40 passos por reparo, em lotes de até 160 posições por tick e com limite de 8.192 posições avaliadas. Não derruba paredes para abrir uma nova saída. Precisa de espaço para passar e de uma borda seca alcançável.
- Se não conseguir reconstruir, pode virar papagaio para alcançar um pouso seguro com **Voo automático** ligado. Não minera nem monta a escada no ar. Sem alternativa, ele pausa. Confira o estoque, o espaço acima da escada e a existência de um piso na borda.

## Saída dinâmica e escada progressiva (0.15.0)

Use `/bot continuar` para retomar uma tarefa, inclusive de versões anteriores. Se a entrada principal estiver inacessível, o ajudante procura uma saída seca que possa alcançar a pé. O campo **Saída** de `/bot status` mostra onde ele pode sair da escavação. A coordenada pode mudar de altura. Ele não precisa visitar esse ponto a cada corte.

Antes de remover um apoio, o bot verifica se ainda terá como sair. Se o caminho original depender desse bloco, procura outra borda alcançável sem ele. Se precisar descarregar ou concluir a tarefa, caminha até a borda. Uma saída na borda ainda pode ficar longe do baú. A entrega exige chegar ao destino.

A escada conserva os degraus de cada trecho mesmo quando a saída muda. Durante a descida, o ajudante pode completar degraus ausentes dentro da chunk com blocos livres ou sobras da mineração. Precisa de uma face visível ao alcance e espaço para a cabeça. Em um vão sem apoio, pode ser necessário preparar uma base. O voo de recuperação continua opcional. Ele sempre pousa antes de minerar.

## Recuperação automática durante a escavação (0.14.0)

Se a rota de volta se romper, o ajudante procura um desvio a pé ou outra saída acessível na borda, inclusive em outra altura. Ele preserva a posição dos degraus reservados. Sem desvio, compara passagens retas de até oito blocos e reparos do piso. Prefere a ligação seca que consome menos material. Se for preciso, tenta vedar água ou lava dentro da seleção com **Conter líquidos** ativo. Confere o saldo livre da mochila e recalcula a passagem após cada colocação.

O voo de recuperação depende de **Celular → Alcance → Voo automático** ou `/bot voo sim`. Ele só decola com espaço livre e um pouso seco ligado à saída. Pode tentar pousar perto de um alvo quando a aproximação a pé falhar. Ao pousar, restaura a aparência escolhida e reavalia a rota antes de trabalhar. O bot não minera, entrega nem coloca blocos durante esse voo. Use `/bot voo nao` para manter a recuperação em terra.

Um bloco sob um jogador, uma barreira que ainda precisa de apoio ou um minério sem ferramenta adequada pode ficar pendente enquanto ele trabalha em outras colunas. Se a revisão não der resultado, o aviso explica o que falta. Com a saída perdida e sem alternativa segura, ele pausa antes de minerar. Perigo imediato, recipientes e proteções continuam interrompendo o trabalho. Corrija a causa indicada e use `/bot continuar`.

## Barreiras de contenção na escavação (0.13.0)

Com **Conter líquidos** ligado, o bot tenta primeiro vedar o líquido de uma posição seca. Quando a pedra bloqueia a visão, ele procura uma abertura por cima ou remove uma obstrução natural na área selecionada. A mensagem **Abrindo margem** mostra a coordenada do líquido. Antes de cada golpe ele confere o terreno novamente. Depois de abrir, precisa alcançar uma face visível para colocar o bloco da mochila.

Para abrir uma janela lateral, o bot precisa de piso e três paredes firmes. Se faltar algum desses blocos, tenta completar a barreira em espaços vazios com apoio sólido. Antes de construir, verifica se ainda terá saída e reserva material para a vedação. Pode usar pedra ou terra da mochila e o excedente já escavado. Cada peça precisa de uma face ao alcance. A mensagem **Construindo barreira** mostra a posição. Uma passarela pode dar acesso a uma margem distante.

Ele só corta a pedra quando a contenção estiver completa. Depois de vedar as fontes e correntes, recolhe as barreiras provisórias durante a mineração normal, com a ferramenta e o tempo de quebra correspondentes. Preserva a escada, baús e anteparos que ainda seguram líquido na divisa ou no fundo.

**Área adiada** indica que o bot deixou o ponto e as colunas até dois blocos ao redor para outra passagem. Ele pode minerar o restante seco e voltar com mais material. Se a nova passagem não render progresso, confira o aviso, reponha pedra ou terra ou prepare uma margem firme e use `/bot continuar`. Uma saída obstruída continua exigindo atenção imediata.

## Conter água e lava (0.11.1)

1. No **Celular → Alcance**, confira **Conter líquidos** e o número de blocos disponíveis para contenção. O ajuste fica salvo. Vem ligado em um bot novo. Na primeira abertura de um salvamento antigo, herda a preferência de **Abrir caminho**. Depois, os dois controles são independentes.
2. Deixe pedra, terra ou pedregulho nos espaços comuns da mochila. Tábuas e carga reservada para pedidos não entram no saldo de contenção.
3. O bot procura uma rota seca. Para trabalhar ao lado de água ou lava, tenta substituir as fontes e depois as correntes que ainda atrapalham. Ele vai até uma margem com apoio e mira em uma face visível a até 4,5 blocos. Cada colocação bem-sucedida gasta uma unidade. A substituição pode eliminar a fonte de modo permanente.
4. Na escavação, ele trabalha por camada, sem colocar blocos do outro lado da divisa ou abaixo do Y final. Conserva os blocos de contenção necessários na borda e no fundo, além da escada de saída. Na coleta e na abertura de caminho, pode recolher uma barreira própria quando ela já não segura líquido e está ao alcance.
5. Não há drenagem de lagos inteiros à distância. Paredes fechadas, blocos encharcados, falta de apoio, entidades ou falta de material podem impedir a obra. Confira o aviso, reponha os blocos ou abra acesso a uma margem segura e use **Continuar**. Para preservar fontes e canais da base, desligue a contenção antes de trabalhar por perto.

## Alcançar blocos altos ou sobre vãos (0.12.0)

A construção para alcançar um bloco é automática em pedidos, no corte de madeira e na escavação de chunks. Equipe o bot com a ferramenta para o alvo e uma picareta para desmontar suportes de pedra. Deixe blocos na mochila ou aproveite o material já escavado que ele ainda carrega. **Construir ao seguir** só controla o acompanhamento. É possível construir esses apoios com **Abrir caminho (cavar)** desligado.

- Se não houver piso na outra margem, ele pode estender uma ponte ou escada até um ponto de onde consiga ver e quebrar o alvo. O trecho novo tem até 16 colunas e pode subir até 8 níveis. O bot caminha sobre a obra antes de minerar. A estrutura continua no mundo e pode ser usada na volta.
- Para um bloco alto em área seca, ele pode pular e levantar um pilar de até 12 blocos. Usa materiais sólidos da lista de construção, sem tábuas. Depois de esgotar os alvos seguros, desmonta o próprio pilar de cima para baixo, descendo um bloco por vez. O material recuperado depende dos drops e da ferramenta usada. Ao retomar um salvamento no pilar, desce antes de recalcular a aproximação.
- Na escavação, a colocação fica dentro da chunk e respeita o Y final e os degraus da saída. O bot pode retirar os apoios à medida que escava as camadas. Se faltar material, espaço na mochila ou ferramenta, confira o aviso e use **Continuar**. Uma mudança de terreno ou uma entidade no caminho pode exigir intervenção.

## Pontes e escadas com os blocos da mochila

1. Abra **Mochila** perto do bot e coloque pedregulho, terra ou outros blocos de construção em um dos 36 espaços comuns. Em **Alcance**, confira **Blocos para obras**.
2. Peça um minério exposto e dê uma picareta adequada. Nos pedidos, na busca de madeira e nas entregas, o bot tenta andar primeiro. Quando o caminho acaba, procura uma margem segura e planeja uma travessia reta.
3. O ajudante constrói pontes e escadas também enquanto acompanha você, usando blocos reais da mochila. Ao entrar pela primeira vez com um salvamento da 0.7.0 ou 0.8.0, essa opção é ativada. A escolha feita na 0.7.1 ou posterior fica salva. Se preferir que ele não gaste blocos ao seguir, desative **Alcance → Construir ao seguir** ou use `/bot obras nao`. Reative com `/bot obras sim`. Com obras ligadas, ele pausa se ficar sem rota segura. Na coleta, ele tenta alcançar o mesmo alvo novamente se o caminho estiver bloqueado por pouco tempo.
4. A barra de status mostra o avanço. Se faltar material para o trecho, reponha na mochila e use **Comandos → Continuar**. Cada bloco colocado consome uma unidade.

O bot aproveita os blocos soltos e as sobras das novas escavações de chunk que ainda carrega. A carga dos pedidos e a carga salva antes da versão 0.7.0 ficam reservadas para entrega. Ele prioriza materiais como pedregulho, pedra, terra, tufo, ardósia, arenito e tijolos. Só usa tábuas longe de lava. Ignora cascalho, areia, minérios, baús e blocos personalizados. A escavação da chunk mantém sua própria rota de saída e suas proteções.

Em travessias entre duas margens, uma ponte reta pode ter até 16 blocos. Quando o líquido está na altura da margem, o bot começa com um degrau em terra. Uma escada pode vencer até seis níveis em oito colunas. São degraus de blocos inteiros, com um nível por passo. Na subida sobre um vão, um degrau pode gastar dois blocos. Para construir para baixo, o bot precisa enxergar um apoio sólido ao alcance. A rota precisa de espaço para a cabeça e de piso firme na chegada. A ponte passa por cima do líquido. A contenção e a abertura de caminho têm controles próprios.

## Aparência, sons e voo de papagaio

O corpo continua sendo um único Evoker modificado. A aparência não troca a entidade, a mochila, o dono nem a tarefa. Os sons de ambiente, dano e morte acompanham a aparência; Steve usa sons de jogador e não tem som ambiente. Os passos de porco, vaca, ovelha, galinha e papagaio usam os respectivos eventos do jogo. O coelho usa o som de salto; aldeão e Steve conservam o som de passo do bloco, pois essas aparências não têm um evento próprio de passo nessa versão.

Escolha **Papagaio** em **Aparência** para voar manualmente; as outras aparências continuam andando como antes. O voo procura um trajeto livre e pousa em chão firme, sem atravessar blocos, água, lava ou fogo. Com a opção automática ligada (padrão), o bot também assume temporariamente a aparência de papagaio para escapar de uma queda perigosa, alcançar um destino sem rota a pé e durante a construção de pontes ou escadas. Na obra ele procura um ponto para pairar com visão e alcance até o apoio, coloca cada bloco e depois pousa; com o voo automático desligado, constrói andando. Ao pousar em chão seguro, volta à aparência anterior. A construção continua consumindo blocos reais da mochila; o voo não cria material.

Desative transformações e voos automáticos com `/bot voo nao` ou em **Celular → Alcance → Voo automático**. Reative com `/bot voo sim`. A escolha manual de papagaio permanece até outra troca de aparência. O estado da opção, a aparência anterior e o destino de um voo em andamento são salvos com o jogador, e há um intervalo mínimo entre transformações automáticas.

O ajudante evita quedas de mais de um degrau, água, lava, magma e outros pisos perigosos. Se perder vida, pegar fogo, cair na lava ou ficar preso na água enquanto trabalha, pausa e avisa o motivo. Em água rasa, sai e continua a tarefa. Sem margem por perto, volta para o lado do dono quando este está em terra. Na navegação entre pontos, evita o último ponto onde tomou dano durante cerca de um minuto após sair dali. Na água ou lava tenta nadar até uma borda livre próxima. Correntes fortes, fogo e quedas ainda podem matá-lo. Confira a segurança antes de continuar.

## Busca e trabalho a distância

O raio horizontal é medido a partir da posição do bot ao receber a tarefa. A busca inclui até 16 blocos acima e abaixo dessa altura, com preferência pelos candidatos próximos. Ela examina até 4096 posições por tick. Cada viagem usa trechos de caminho transitável. O alcance para quebrar um bloco continua em 4,5 blocos, com visão e ferramenta adequadas. O bot não escava túneis por conta própria para alcançar minérios escondidos.

Durante a tarefa e a entrega, o servidor mantém uma região de simulação em torno do bot e consulta uma vizinhança distante por vez. A região acompanha o bot sem mudar a distância de renderização do jogador. Buscar em terreno novo pode gerar chunks e aumentar o tamanho do mundo. Reduza o raio se houver lentidão.

Fique no mesmo mundo e dimensão, vivo, fora do modo espectador e com o jogo sem pausa. Você pode se afastar. Ao concluir, pausar, cancelar ou sair, o mod libera as reservas temporárias. Se uma região inativa descarregar, use **Chamar** para recuperar a mochila e **Continuar** para retomar uma tarefa salva. Não há trabalho com o jogo fechado.

## Painel opcional no navegador (0.4.0)

1. No mundo de um jogador, use `/bot painel`. Se o PC tiver mais de uma rede, o chat mostra os IPs. Digite `/bot painel 1` ou o número da rede do celular.
2. Com o celular no mesmo Wi-Fi ou na mesma rede local do PC, abra no navegador o endereço HTTP exibido, incluindo a porta 8787. Digite os oito dígitos do chat em até três minutos. Deixe o mundo aberto e sem pausa.
3. Em **Início**, chame o bot, pause ou retome a tarefa, vincule o baú e fabrique ferramentas. Para vincular, mantenha a mira do jogador no baú. Para dar o machado, segure-o na mão principal.
4. Em **Mochila**, confira os 41 espaços, quantidades e durabilidade. Para transferir itens, chegue a até oito blocos do bot e toque em **Abrir no Minecraft**. Feche outras telas do jogo primeiro.
5. Em **Visual**, escolha Steve pelo modelo padrão do jogo, porco, vaca, ovelha, galinha, coelho, aldeão ou papagaio. A escolha permanece no salvamento do bot. Não há sistema de fome. Comida fica na mochila.
6. Use `/bot painel fechar` para encerrar. Um novo `/bot painel` na rede escolhida invalida a sessão anterior. O painel também fecha ao sair do mundo.

**Privacidade.** O painel fica desligado até o dono do mundo local abri-lo. Usa apenas uma interface IPv4 privada e aceita conexões da mesma sub-rede. Cada código funciona uma vez, com limite de cinco erros. A chave de sessão fica na aba do navegador, vinculada ao IP do aparelho, e vence após 30 minutos sem atividade ou 8 horas de uso. Reabra o painel se esquecer o acesso ou perder a sessão. As ações são predefinidas. O painel não aceita comandos do console.

Use apenas em uma rede confiável. O HTTP local não cifra o tráfego. Não abra o mundo para LAN e não encaminhe portas do roteador para usar o painel. Se o Windows pedir permissão de rede, limite-a à rede privada. Em Wi-Fi de convidados, o isolamento entre aparelhos pode bloquear a comunicação. Um servidor dedicado não abre o painel.

Sem tarefa, o ajudante volta para você: vai a pé e, se ficar a mais de 32 blocos ou parar de avançar, aparece ao seu lado quando você estiver no chão. Com `/bot parar` ou esperando no baú ele fica onde está. Troncos a mais de uns cinco blocos do chão são ignorados.

## Lista de coleta

Em **Coleta**, escolha de um a dez recursos distintos, com 1 a 4096 unidades de cada. Toque em **+ Item** para acrescentar uma linha ou em **×** para excluir. O painel informa o pedido, os itens coletados de fato e o que falta. O status informa separadamente se o bot está entregando ou se o baú está cheio. A contagem é histórica e inclui o que você retirar da mochila. Guarde espaço no baú para eventuais excedentes de minérios.

A lista aceita os nove tipos de troncos e quinze recursos de solo ou minério. Para os materiais de solo, o bot procura blocos expostos no raio configurado. Com a abertura de caminho ligada, ele pode cavar uma passagem até um alvo exposto. Terra, pedra e outros materiais de construções também podem ser escolhidos. Comece em uma área livre. Ferramentas com Toque Suave podem dar um item diferente do pedido. Se faltar recurso ou ferramenta, o bot informa o motivo e guarda o progresso. Corrija a causa e use **Continuar**.

## Primeira coleta

1. Use `/bot chamar`. Clique com o botão direito no ajudante ou use `/bot inventario` a até oito blocos.
2. Deixe seu machado em qualquer um dos 36 espaços das quatro primeiras linhas. O primeiro espaço da quarta linha é a mão principal. Na última linha ficam capacete, peitoral, calça, botas e mão secundária. Os quatro espaços finais são bloqueados. Há transferência com Shift e clique.
3. Aponte para um baú simples, duplo ou barril e use `/bot bau`. Repita para até 10 destinos. Para voltar a receber os itens em mãos, use `/bot bau limpar`.
4. Use `/bot madeira 32 carvalho` para pedir 32 troncos de carvalho. Com `/bot madeira 32`, o bot procura primeiro a árvore mais próxima, de qualquer espécie.
5. O ajudante usa a melhor ferramenta adequada disponível. Ao terminar, caminha até o destino, guarda a coleta e espera perto do baú. Sem um depósito, ele entrega os itens a você e volta a seguir.

O comando aceita de 1 a 4096 troncos. Use Tab para completar a espécie. Os nomes são `carvalho`, `betula`, `pinheiro` (ou `abeto`), `selva`, `acacia`, `carvalho_escuro`, `mangue`, `cerejeira` e `carvalho_palido`. O comando e a lista usam o mesmo raio configurável. O bot procura folhas naturais na coluna do tronco. Construções integradas à copa ainda podem parecer árvores. Ele não sobe na copa.

## Ferramentas

- O comando antigo `/bot machado` ainda entrega o machado da sua mão e devolve o item que o bot segurava.
- Para fabricar sob encomenda, use por exemplo `/bot fabricar picareta ferro`, `/bot fabricar machado pedra` ou `/bot fabricar pa madeira`. Há também `enxada`. Se omitir o material, ele tenta pedra.
- A bancada fica na mochila. Se faltar, o bot tenta fazer uma com quatro tábuas. Também transforma troncos em tábuas e tábuas em gravetos. Sem os materiais ou o espaço necessários, a tentativa não gasta itens.
- A fabricação automática tenta pedra, madeira, cobre e ferro, nessa ordem, desde que a ferramenta sirva para o bloco. Diamantes só são usados com ordem expressa, como `/bot fabricar picareta diamante`. Minérios brutos não substituem barras. A fabricação usa materiais da mochila, sem retirar itens do baú.
- Para começar com uma picareta de pedra, coloque ao menos dois troncos e três pedregulhos na mochila. Leve reservas para uma escavação longa. Se uma ferramenta quebrar, ele procura outra ou tenta fabricar uma nova. A escavação pode usar materiais coletados. Durante um pedido de madeira, os troncos do pedido ficam reservados para entrega.

## Rotas e blocos pendentes (0.12.1)

A coordenada do **bloco pendente** indica o alvo da escavação. A **saída** é o ponto de retorno na borda externa. Por exemplo, na chunk (1, −8), X vai de 16 a 31 e Z de −128 a −113. O bloco (17, 44, −128) está dentro da área.

O ajudante tenta outras faces visíveis, muda de posição no apoio e procura outras rotas a pé. Também pode construir uma ponte com uma curva de 90° de até 16 blocos no total. Se perder a visão durante a obra, ele recalcula antes de quebrar. Os materiais continuam saindo da mochila.

Quando esgota as opções de acesso, ele registra os blocos pendentes e segue para o restante seguro. O contador aparece em `/bot status`. A lista fica salva com a tarefa. Antes de concluir, ele volta às camadas pendentes. Se uma revisão inteira não liberar mais nenhum bloco, pausa com a quantidade restante e uma coordenada. Resolva a causa e use `/bot continuar`.

Se um único degrau ausente puder reconectar a escada à saída, ele tenta repô-lo com um bloco sólido disponível. Quando a passagem não puder ser recuperada com segurança, o bot pausa antes de minerar. Confira a escada, o espaço para a cabeça e a entrada.

## Escavar uma chunk

**A operação remove também blocos de construções. Não há comando para desfazer.** Prefira testar em uma cópia do mundo. Deixe o depósito fora da área.

1. Entre na chunk e use `/bot chunk selecionar`, ou use `/bot chunk selecionar -2 3` com as coordenadas **da chunk** X e Z. Uma chunk mede 16 × 16 blocos. Nesse exemplo, o intervalo é de X −32 a −17 e de Z 48 a 63.
2. Confira os limites na mensagem. Você pode iniciar de dentro da própria chunk pelo chat ou pelo celular do jogo. Só selecionar não altera blocos.
3. Use `/bot chunk iniciar 60` para escavar da superfície até Y 60, inclusive. **Sem o número, `/bot chunk iniciar` vai até o limite inferior do mundo.** A escavação de cada coluna termina no primeiro bloco inquebrável, como a rocha matriz.
4. Confira `/bot status`. O bot mantém a região ativa enquanto trabalha. Ele trabalha uma camada por vez, respeita o alcance de 4,5 blocos e a durabilidade. Na aba **Mineração**, também é possível selecionar a área, limitar o Y e confirmar os limites antes de iniciar.

O bot só minera com os pés apoiados e o bloco visível. Procura uma entrada na borda, verifica se consegue voltar após a quebra e mantém uma escada ao longo do perímetro interno, aproveitando o terreno e preenchendo lacunas quando possível. Esses blocos permanecem na escavação. Não retire a escada durante a tarefa. Em copas altas, cavernas, desníveis ou bordas sem apoio pode ser preciso abrir passagem ou preparar uma rampa manualmente. A volta para o baú também depende de um caminho transitável e visão do destino.

O bot interrompe a escavação se encontrar líquidos que não possa conter, recipientes ou outros blocos com dados próprios, bloqueios de acesso, falta de ferramenta obrigatória ou de saída segura. Resolva a causa indicada antes de usar `/bot continuar`. O bot adia a quebra do piso ocupado por um jogador. Se ele avisar que o piso está ocupado, vá para outro bloco seguro na mesma chunk e use `/bot continuar` caso tenha pausado. Cuidado com os buracos que podem se abrir ao redor.

## Controlar o ajudante

| Comando | Efeito |
| --- | --- |
| `/bot status` | Mostra a tarefa, o progresso, o destino, a ocupação da mochila e a causa de uma pausa. |
| `/bot visual PAPAGAIO` | Escolhe manualmente a aparência de papagaio. Também estão disponíveis `STEVE`, `PORCO`, `VACA`, `OVELHA`, `GALINHA`, `COELHO` e `ALDEAO`. |
| `/bot liquidos sim` e `/bot liquidos nao` | Ativa ou desativa o uso de blocos para conter água e lava. |
| `/bot cavar sim` e `/bot cavar nao` | Ativa ou desativa abrir passagens. |
| `/bot voo nao` e `/bot voo sim` | Desativa ou reativa a transformação e o voo automáticos. |
| `/bot pausar` e `/bot continuar` | Interrompe ou retoma a tarefa. A tela do inventário também suspende o trabalho enquanto estiver aberta. |
| `/bot parar` ou `/bot cancelar` | Cancela a tarefa e conserva os itens na mochila. |
| `/bot seguir` | Cancela o trabalho e volta a acompanhar você. |
| `/bot chamar` | Traz o ajudante para perto e restaura a mochila e o destino. Confira o estado da tarefa e use `/bot continuar` na dimensão de origem. |
| `/bot remover` | Devolve a mochila inteira, desvincula todos os depósitos e remove o bot. O que não couber no seu inventário cai aos seus pés. |

Quando a mochila enche, o bot leva a coleta ao destino e retoma o trabalho. Ferramentas e provisões restantes ficam com ele. Se todos os depósitos encherem, o restante da carga é preservado. Libere espaço ou vincule outro baú e use `/bot continuar`. O progresso fica salvo com o jogador. Após sair e entrar, use `/bot chamar`. Na morte do ajudante os itens caem no local, conforme as regras do mundo.

## Conferência antes de usar no mundo principal

- Faça a primeira experiência em uma cópia. Escolha terreno plano, seco, com uma borda livre. Vincule um baú do lado de fora. Escolha Y um bloco abaixo dos pés para testar uma camada. Depois, teste três camadas e confira a saída.
- Confira as animações ao trocar o visual e abra a mochila pelo telefone. Faça um pedido de dois recursos, teste um baú cheio, libere espaço e continue. Saia do mundo e use `/bot chamar` para verificar a restauração.
- Teste a viagem em uma área livre com recurso visível e caminho de volta ao baú. Afaste-se na mesma dimensão, confira o progresso pelo item e volte para conferir a entrega.

## Compilar e testar

Use JDK 25 e Gradle 9.8.0. No IntelliJ IDEA abra a pasta que contém `build.gradle`, escolha o JDK 25 em Gradle JVM e execute `build`. Na linha de comando execute `gradle build`. Os testes de servidor Fabric estão em `src/gametest`. O JAR de instalação fica em `build/libs`. Em Actions, o teste de navegador usa o Chrome e o ChromeDriver do executor Ubuntu, com um endereço de loopback temporário. Fora do Actions, o mesmo teste verifica a comunicação HTTP e o pareamento sem iniciar o navegador. O servidor de teste simula o jogador que abre a mochila. Para exercitar a interface do item no cliente, execute `gradle runClientGameTest`.
