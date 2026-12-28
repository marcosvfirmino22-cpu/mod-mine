# Etapas
| Etapa | Objetivo | Responsável | Estado |
|---|---|---|---|
| 1 | Aparecer e seguir | Claude | pronto, testado no jogo |
| 1.1 | Golens de ferro ignoram o bot invocador | ChatGPT | implementado, validar na vila |
| 2 | Pegar madeira | Claude | testado pelo jogador na 0.2.0 |
| 2.1 | Testes de coleta com golem, interrupção e construção vizinha | ChatGPT | testado no servidor, pilar diagonal preservado |
| 2.2 | Ritmo de caminhada, alcance e corte no padrão de Sobrevivência | ChatGPT | implementado, conferir no mundo do jogador |
| 2.3 | Inventário de jogador, coleta por espécie e depósito em baú | ChatGPT | 0.3.0, testado no servidor |
| 3 | Fabricar, equipar e repor ferramentas | ChatGPT | 0.3.0, testado no servidor |
| 3.1 | Escavar uma chunk por camadas, com seleção, pausa e retorno à base | ChatGPT | 0.3.0, validar em cópia do mundo |
| 3.2 | Revisar inventário, devolução, escolha de ferramentas e limites da escavação | ChatGPT | 0.3.1, integrado após 33 testes |
| 3.3 | 0.4.0 • Ajudante a pé, painel local, aparência e lista de coleta | ChatGPT | implementado no PR #8. Validar Wi-Fi e renderização no PC do jogador |
| 3.4 | 0.5.0 • Celular no jogo, coleta distante e carregamento de chunks durante o trabalho | ChatGPT | implementado. Validar no mundo do jogador |
| 3.5 | 0.5.1 • Não ficar para trás, ignorar troncos altos, salvar a mochila e não soltar totem | Claude | testado no servidor, conferir no jogo |
| 3.6 | 0.6.0 • Segurança na travessia e pontes com provisões da mochila | ChatGPT | implementado, conferir no mundo do jogador |
| 3.7 | 0.6.1 • Sair da água, não pausar em água rasa e seguir sem atraso | Claude | testado no servidor, conferir no jogo |
| 3.8 | 0.7.0 • Pontes e escadas com os blocos da mochila e da escavação | ChatGPT | implementado, conferir no mundo do jogador |
| 3.9 | 0.7.1 • Pontes/escadas automáticas ao seguir e nova tentativa de rota | Copilot | integrado no PR #16 |
| 3.10 | 0.8.0 • Celular redesenhado, com status, apps, catálogo pesquisável e notificações | Copilot | incluído na 0.8.1 |
| 3.11 | 0.8.1 • Integração do celular e das rotas, correções de GPS e pesquisa | ChatGPT | conferir no mundo do jogador |
| 3.12 | 0.9.0 • Sons por aparência, papagaio e voo seguro com transformação automática | Copilot | em implementação na branch `copilot/sons-e-voo` |
| 3.13 | 0.10.0 • Abrir caminho cavando, com degraus e pilar | Claude | branch `claude/abrir-caminho`, conferir no jogo |
| 3.14 | 0.11.0 • Barreira contra água e lava | Claude | branch `claude/abrir-caminho`, conferir no jogo |
| 3.15 | 0.11.1 • Conter e substituir líquidos ao alcance, com aproximação a pé | ChatGPT | implementado na branch chatgpt/contencao-liquidos |
| 3.16 | 0.12.0 • Pontes, escadas e pilares para chegar ao ponto de quebra | ChatGPT | implementado na branch chatgpt/alcance-obras |
| 3.17 | 0.12.1 • Recalcular rotas, reparar a saída e revisitar blocos pendentes | ChatGPT | implementado na branch chatgpt/rotas-escavacao |
| 3.18 | 0.12.2 • Abrir acesso seguro antes da contenção de água e lava | ChatGPT | implementado na branch chatgpt/acesso-liquidos |
| 3.19 | 0.13.0 • Barreiras preventivas e retomada de áreas com líquido | ChatGPT | implementado na branch chatgpt/barreiras-automaticas |
| 3.20 | 0.14.0 • Recuperação automática durante a escavação | ChatGPT | implementado na branch chatgpt/recuperacao-escavacao |
| 3.21 | 0.15.0 • Saída dinâmica e construção progressiva da escada | ChatGPT | implementado na branch chatgpt/saida-dinamica |
| 3.22 | 0.16.0 • Reconstrução automática da saída, escadas e pontes com curvas | ChatGPT | implementado na branch chatgpt/reconstrucao-saida |
| 3.23 | 0.16.1 • Iniciar a escavação de dentro da chunk | ChatGPT | implementado na branch chatgpt/iniciar-dentro-da-chunk |
| 3.24 | 0.17.0 • Rede de até dez baús e barris com entrega parcial | ChatGPT | implementado na branch chatgpt/rede-de-baus |
| 3.25 | 0.18.0 • Várias quebras por pilar e passarela temporária no topo | ChatGPT | implementado na branch chatgpt/aproveitar-pilar |
| 3.26 | 0.18.1 • Escavação próxima ao piso e tratamento de Dripleaf | ChatGPT | implementado na branch chatgpt/camadas-dripleaf |
| 3.27 | 0.18.2 • Recuperar a mira e continuar a descida por degraus | ChatGPT | implementado na branch chatgpt/recuperar-mira-descida |
| 3.28 | 0.18.3 • Reconhecer terra transformada em apoios e barreiras | ChatGPT | implementado na branch chatgpt/apoios-transformados |
| 3.29 | 0.18.4 • Usar a escada antes de abrir pontes sobre a lavra | ChatGPT | implementado na branch chatgpt/priorizar-escada |
| 3.30 | 0.19.0 • Entrada principal, memória de rota e reparo da escada | ChatGPT | implementado na branch chatgpt/memoria-rota-lavra |
| 3.31 | 0.19.1 • Drenagem e retirada de barreiras temporárias | ChatGPT | implementado na branch chatgpt/drenagem-da-lavra |
| 4 | Sobreviver e lutar | | |
| 5 | Minerar ferro e diamante | | |
| 6 | Entender frases normais | | |
