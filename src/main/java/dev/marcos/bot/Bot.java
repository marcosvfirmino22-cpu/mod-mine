package dev.marcos.bot;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.ItemStack;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.phys.Vec3;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.List;
import java.util.function.Consumer;

/** O bot: por enquanto usa o corpo de um Invocador, sem os ataques e feitiços dele. */
public final class Bot {
    private static final String MARCA = "botmod:ajudante";
    private static final Map<Mob, WeakReference<Bot>> CONTROLADORES = new WeakHashMap<>();
    static final double PASSO = 1.0;
    private final Mob corpo;
    private final Voo voo;
    final Mochila bolsa;
    private final Ponte retorno;
    private float ultimaVida;
    private int noLiquido;
    private BlockPos ultimoDestino;
    private boolean seguindo = true, entregando, pausado, menu;
    private int espera, viagem, semAvanco;
    private double maisPerto = Double.MAX_VALUE;
    private Runnable aoFecharMochila = () -> {};
    private Trabalho tarefa;
    Pedido pedido;
    final RedeBaus rede = new RedeBaus();
    private String area = "", motivo = "";
    BlockPos selecao;
    private Aparencia visual = Aparencia.STEVE;
    private Aparencia visualAnterior;
    private boolean vooHabilitado=true, vooAtivo, vooAutomatico, modoObra;
    private BlockPos destinoVoo;
    private boolean resgatando;
    private int intervaloVoo, esperaResgate, esperaRota;
    private boolean rotaVooValida;
    private BlockPos blocoObraVoo;
    private boolean pairandoObra, obraInterrompida;
    Aparencia aparencia() { return visual; }
    void aparencia(Aparencia nova) {
        if (vooAtivo || (!corpo.onGround() && visual==Aparencia.PAPAGAIO)) {
            visualAnterior=nova==Aparencia.PAPAGAIO ? null : nova;
            vooAutomatico=visualAnterior!=null;
            return;
        }
        vooAtivo=vooAutomatico=modoObra=false;
        visualAnterior=null;
        destinoVoo=null;
        corpo.setNoGravity(false);
        definirVisual(nova);
    }

    Bot(Mob corpo) {
        this.corpo = corpo;
        voo = new Voo(corpo);
        bolsa = new Mochila(corpo);
        bolsa.bot=this;
        retorno=new Ponte(bolsa);
        ultimaVida=corpo.getHealth();
        CONTROLADORES.put(corpo,new WeakReference<>(this));
    }

    static Bot controlador(Entity entidade) {
        if (!(entidade instanceof Mob mob)) return null;
        var referencia=CONTROLADORES.get(mob);
        return referencia==null ? null : referencia.get();
    }

    static boolean emVoo(Entity entidade) {
        var bot=controlador(entidade);
        return bot!=null && bot.vooAtivo;
    }

    private void definirVisual(Aparencia nova) {
        visual=nova;
        corpo.setCustomName(nova.marca());
    }

    boolean vooHabilitado() { return vooHabilitado; }
    void vooHabilitado(boolean habilitado) {
        vooHabilitado=habilitado;
        if (!habilitado && modoObra) encerrarObra();
    }
    boolean vooAtivo() { return vooAtivo; }

    boolean iniciarVooAutomatico(BlockPos alvo) {
        return iniciarVooAutomatico(alvo,false);
    }

    private boolean iniciarVooAutomatico(BlockPos alvo, boolean emergencia) {
        boolean manual=visual==Aparencia.PAPAGAIO && visualAnterior==null;
        if ((!manual && (!vooHabilitado || (!emergencia && intervaloVoo>0)))
                || (!emergencia && modoObra) || corpo.isInWater() || corpo.isInLava()) return false;
        boolean obra=modoObra;
        if (!iniciarVoo(alvo,!manual)) return false;
        if (emergencia && obra) obraInterrompida=true;
        return true;
    }

    boolean iniciarVooManual(BlockPos alvo) {
        if (visual!=Aparencia.PAPAGAIO || visualAnterior!=null || modoObra
                || corpo.isInWater() || corpo.isInLava()) return false;
        return iniciarVoo(alvo,false);
    }

    private boolean iniciarVoo(BlockPos alvo, boolean automatico) {
        if (vooAtivo || !voo.iniciar(alvo)) return false;
        resgatando=false;
        return decolar(alvo,automatico);
    }

    boolean podeRecuperar(Escavar esc) {
        return tarefa==esc && !entregando && !pausado && !menu && !vooAtivo && !modoObra
            && vooHabilitado && corpo.onGround() && !corpo.isInWater() && !corpo.isInLava()
            && !corpo.isOnFire() && !corpo.isNoGravity();
    }

    boolean aguardandoVoo() { return intervaloVoo>0; }

    boolean recuperar(Escavar esc,BlockPos saida,java.util.Set<BlockPos> pousos) {
        if (!podeRecuperar(esc) || aguardandoVoo() || pousos.isEmpty() || !voo.recuperar(esc,saida,pousos)) return false;
        resgatando=true;
        // Um obstáculo novo ou um recarregamento força um pouso de segurança.
        // Nunca retome uma rota de resgate sem consultar o terreno novamente.
        return decolar(null,visual!=Aparencia.PAPAGAIO);
    }

    private boolean decolar(BlockPos alvo,boolean automatico) {
        if (visual!=Aparencia.PAPAGAIO) {
            visualAnterior=visual;
            definirVisual(Aparencia.PAPAGAIO);
        }
        destinoVoo=alvo==null ? null : alvo.immutable();
        vooAtivo=true;
        rotaVooValida=true;
        esperaRota=esperaResgate=0;
        vooAutomatico=automatico && visualAnterior!=null;
        modoObra=false;
        corpo.getNavigation().stop();
        corpo.setNoGravity(true);
        corpo.setDeltaMovement(Vec3.ZERO);
        corpo.resetFallDistance();
        if (vooAutomatico) intervaloVoo=60;
        return true;
    }

    void iniciarObra() {
        if (!vooHabilitado || intervaloVoo>0 || visualAnterior!=null) return;
        if (visual!=Aparencia.PAPAGAIO) {
            visualAnterior=visual;
            definirVisual(Aparencia.PAPAGAIO);
            intervaloVoo=60;
        }
        modoObra=true;
    }

    void encerrarObra() {
        obraInterrompida=false;
        if (!modoObra) return;
        modoObra=false;
        blocoObraVoo=null;
        pairandoObra=false;
        if (vooAtivo) {
            destinoVoo=null;
            rotaVooValida=voo.iniciar(null);
            esperaRota=20;
            return;
        }
        restaurarVisualSeSeguro();
    }

    boolean obraAerea() { return modoObra && vooHabilitado; }

    void retomarObra() {
        if (!obraInterrompida || vooAtivo || !vooHabilitado || !corpo.onGround()) return;
        obraInterrompida=false;
        if (visual!=Aparencia.PAPAGAIO) {
            visualAnterior=visual;
            definirVisual(Aparencia.PAPAGAIO);
        }
        modoObra=true;
    }

    boolean pairarNaObra(BlockPos base, BlockPos bloco) {
        if (!obraAerea()) return false;
        if (!bloco.equals(blocoObraVoo)) {
            if (!voo.iniciarObra(base,bloco)) return false;
            blocoObraVoo=bloco.immutable();
            pairandoObra=false;
            vooAtivo=rotaVooValida=true;
            vooAutomatico=visualAnterior!=null;
            corpo.getNavigation().stop();
            corpo.setNoGravity(true);
            corpo.setDeltaMovement(Vec3.ZERO);
            corpo.resetFallDistance();
        }
        return true;
    }

    boolean pairandoObra() { return modoObra && pairandoObra; }

    private void restaurarVisualSeSeguro() {
        if (visualAnterior==null || vooAtivo || corpo.isInWater() || corpo.isInLava() || corpo.isOnFire()
                || !corpo.onGround() || !Caminho.seguro((ServerLevel)corpo.level(),corpo.blockPosition())) return;
        definirVisual(visualAnterior);
        visualAnterior=null;
        vooAutomatico=false;
        destinoVoo=null;
        corpo.setNoGravity(false);
        corpo.resetFallDistance();
    }

    private boolean controlarVoo() {
        if (!vooAtivo) {
            if (visualAnterior!=null && !modoObra) restaurarVisualSeSeguro();
            return false;
        }
        corpo.setNoGravity(true);
        corpo.resetFallDistance();
        bolsa.regioes.acompanhar((ServerLevel)corpo.level(),corpo.blockPosition());
        if (corpo.isInWater() || corpo.isInLava()) return true;
        if (!rotaVooValida) {
            corpo.setDeltaMovement(Vec3.ZERO);
            if (esperaRota>0) esperaRota--;
            else {
                rotaVooValida=voo.iniciar(null);
                esperaRota=20;
            }
            return true;
        }
        var resultado=voo.tick();
        if (resultado==Voo.Resultado.PAIRANDO) {
            pairandoObra=true;
            return false;
        }
        if (resultado!=Voo.Resultado.VOANDO) {
            if (resultado==Voo.Resultado.POUSOU && voo.destinoSeguro()) {
                vooAtivo=false;
                resgatando=false;
                destinoVoo=null;
                corpo.setNoGravity(false);
                corpo.setDeltaMovement(Vec3.ZERO);
                if (vooAutomatico) restaurarVisualSeSeguro();
                if (pausado || menu || (!ocupado() && !seguindo)) bolsa.regioes.liberar();
            } else {
                corpo.setDeltaMovement(Vec3.ZERO);
                if (modoObra) obraInterrompida=true;
                modoObra=false;
                blocoObraVoo=null;
                pairandoObra=false;
                rotaVooValida=voo.iniciar(destinoVoo) || voo.iniciar(null);
                esperaRota=20;
            }
        }
        return true;
    }

    static Bot criar(ServerPlayer dono) {
        ServerLevel mundo = dono.level();
        Mob mob = EntityTypes.EVOKER.create(mundo, EntitySpawnReason.COMMAND);
        if (mob == null) return null;

        mob.snapTo(dono.getX(), dono.getY(), dono.getZ(), dono.getYRot(), 0.0F);
        prepararCorpo(mob);
        if (!mundo.addFreshEntity(mob)) return null;
        var bot = new Bot(mob);
        bot.bolsa.dono = dono;
        return bot;
    }

    static void prepararCorpo(Mob mob) {
        mob.addTag(MARCA);
        var jogador = DefaultAttributes.getSupplier(EntityTypes.PLAYER);
        for (var atributo : List.of(Attributes.MOVEMENT_SPEED, Attributes.STEP_HEIGHT, Attributes.JUMP_STRENGTH)) {
            mob.getAttribute(atributo).setBaseValue(jogador.getBaseValue(atributo));
        }
        mob.removeAllGoals(goal -> true); // quem decide o que fazer é o nosso código
        mob.setCustomName(Aparencia.STEVE.marca());
        mob.setCustomNameVisible(true);
        mob.setPersistenceRequired();
    }

    /** A marca acompanha o corpo mesmo se o nome mudar ou a região for recarregada. */
    public static boolean ehAjudante(Entity alvo) {
        return alvo != null && alvo.getType() == EntityTypes.EVOKER && alvo.entityTags().contains(MARCA);
    }

    /** Como ao andar agachado na beirada, corte só a componente horizontal
     * que levaria a uma queda maior que um degrau. O salto e a gravidade são do jogo. */
    public static Vec3 evitarQueda(Entity e, Vec3 movimento) {
        if (!(e.level() instanceof ServerLevel n) || !ehAjudante(e) || emVoo(e)
                || e.isInWater() || e.isInLava()) return movimento;
        double x=e.getX(), z=e.getZ();
        double dx=movimento.x, dz=movimento.z;
        if (!apoio(n,x+dx,e.getY(),z) || tocaLiquido(n,e,dx,0)) dx=0;
        if (!apoio(n,x+dx,e.getY(),z+dz) || tocaLiquido(n,e,dx,dz)) dz=0;
        return new Vec3(dx,movimento.y,dz);
    }
    // Cheque também as laterais do corpo, inclusive ao cortar uma curva na margem.
    private static boolean tocaLiquido(ServerLevel n,Entity e,double dx,double dz) {
        var caixa=e.getBoundingBox().move(dx,0,dz).deflate(0.001);
        for (var p:BlockPos.betweenClosed(BlockPos.containing(caixa.minX,caixa.minY,caixa.minZ),
                BlockPos.containing(caixa.maxX,caixa.maxY,caixa.maxZ))) {
            if (!n.isLoaded(p) || !n.getFluidState(p).isEmpty()) return true;
        }
        return false;
    }
    private static boolean apoio(ServerLevel n,double x,double y,double z) {
        var destino=BlockPos.containing(x,y+0.001,z);
        if (!n.isLoaded(destino) || !n.getWorldBorder().isWithinBounds(destino)
                || !n.getFluidState(destino).isEmpty()) return false;
        return Caminho.piso(n,destino) || (Caminho.livre(n,destino) && (Caminho.piso(n,destino.below())
            || (Caminho.livre(n,destino.below()) && Caminho.piso(n,destino.below(2)))));
    }

    String dimensao() { return corpo.level().dimension().identifier().toString(); }
    boolean pausado() { return pausado; }
    boolean podePausar() { return seguindo || ocupado(); }
    boolean ocupado() { return tarefa != null || entregando; }
    boolean perto(ServerPlayer jogador) {
        return jogador.level() == corpo.level() && jogador.distanceToSqr(corpo) <= 64 && !jogador.isSpectator();
    }

    boolean abrir(ServerPlayer dono) {
        if (!perto(dono) || menu) return false;
        interromper();
        dono.openMenu(new SimpleMenuProvider((id, inv, p) -> {
            menu = true;
            return new MenuBot(id, inv, dono, bolsa, () -> { menu = false; aoFecharMochila.run(); });
        }, Component.literal("Bot • mochila e equipamento")));
        return menu;
    }

    boolean bauNaArea(BlockPos p) {
        return rede.dimensao().equals(dimensao()) && rede.ocupa((ServerLevel)corpo.level(),p);
    }

    String adicionarBau(BlockPos p) {
        var mundo=(ServerLevel)corpo.level();
        String motivo=rede.impedimento(mundo,dimensao(),p);
        if (motivo!=null) return motivo;
        if ((tarefa instanceof Escavar esc && area.equals(dimensao()) && Deposito.ocupa(mundo,p,esc.canto))
                || (selecao!=null && Deposito.ocupa(mundo,p,selecao)))
            return "Escolha um baú totalmente fora da chunk de escavação.";
        rede.adicionar(dimensao(),p);
        return null;
    }

    boolean marcarBau(BlockPos p) {
        if (p!=null) return adicionarBau(p)==null;
        rede.limpar();
        redefinirEntrega();
        return true;
    }

    String removerBau(int numero, Long esperado) {
        int i=numero-1;
        if (i<0 || i>=rede.total() || (esperado!=null && rede.local(i).asLong()!=esperado))
            return "Confira a lista de depósitos. Esse destino não está nessa posição.";
        rede.remover(i);
        redefinirEntrega();
        return "Destino "+numero+" removido. "+(rede.total()==0 ? "Entrega ao dono." : "Restam "+rede.total()+" depósitos.");
    }

    private void redefinirEntrega() {
        if (!entregando) return;
        interromper();
        viagem=0;
    }

    private void tentarProximo(String causa, boolean cheio, Consumer<String> falar) {
        if (rede.atual()==null || !rede.avancar(cheio)) {
            pausar(rede.bloqueio(causa),falar);
            return;
        }
        retorno.limpar();
        corpo.getNavigation().stop();
        viagem=espera=0;
    }

    void tick(LivingEntity dono, Consumer<ItemStack> entregar, Consumer<String> falar) {
        if (intervaloVoo>0) intervaloVoo--;
        if (esperaResgate>0) esperaResgate--;
        if (vivo() && corpo.level()==dono.level()) {
            boolean dano=corpo.getHealth()<ultimaVida;
            ultimaVida=corpo.getHealth();
            if (esperaResgate==0 && corpo.fallDistance>2.2
                    && (vooHabilitado || visual==Aparencia.PAPAGAIO)) {
                if (vooAtivo) {
                    if (modoObra) obraInterrompida=true;
                    modoObra=false;
                    blocoObraVoo=null;
                    pairandoObra=false;
                    destinoVoo=null;
                    corpo.getNavigation().stop();
                    corpo.setNoGravity(true);
                    corpo.setDeltaMovement(Vec3.ZERO);
                    corpo.resetFallDistance();
                    rotaVooValida=voo.iniciar(null);
                    esperaRota=20;
                } else if (!iniciarVooAutomatico(null,true)) esperaResgate=10;
            }
            boolean liquido=corpo.isInWater() || corpo.isInLava();
            noLiquido=liquido ? noLiquido+1 : 0;
            if (dano) Caminho.lembrar(corpo);
            // Água rasa não para a tarefa: ele sai dela e continua. Só pausa se ficar preso.
            boolean preso=corpo.isInWater() && noLiquido>100;
            if ((corpo.isInLava() || corpo.isOnFire() || dano || preso) && (ocupado() || retorno.ativa()) && !pausado) {
                String risco=corpo.isInLava() ? "lava" : preso ? "água" :
                    corpo.isOnFire() ? "fogo" : "dano recebido";
                pausar("Perigo • "+risco+". Verifique o caminho.",falar);
            }
            if (liquido && !menu) {
                if (seguindo || ocupado()) bolsa.regioes.acompanhar((ServerLevel)corpo.level(),corpo.blockPosition());
                boolean temMargem=Caminho.sairDaAguaOuLava(corpo);
                // Sem margem por perto, ou demorando demais: volta para o lado do dono em terra.
                if (!(tarefa instanceof Escavar) && (!temMargem || noLiquido>100) && (seguindo || ocupado())
                        && dono.onGround() && !dono.isInWater()) aparecerPerto(dono);
                return;
            }
        }
        if (controlarVoo()) return;
        if (corpo.level()!=dono.level() || pausado || !vivo()) { bolsa.regioes.liberar(); return; }
        // Seguindo, o bot também precisa continuar carregado para conseguir voltar.
        if (ocupado() || seguindo) bolsa.regioes.acompanhar((ServerLevel)corpo.level(),corpo.blockPosition());
        if (menu) return;
        if (dono instanceof ServerPlayer jogador) bolsa.dono = jogador;
        if (tarefa != null && !entregando) {
            if (!area.equals(dimensao())) { pausar("Volte à dimensão da tarefa.", falar); return; }
            var estado = tarefa.tick();
            if (estado == Trabalho.Estado.TRABALHANDO) return;
            if (estado == Trabalho.Estado.PAUSADO) { pausar(tarefa.bloqueio(), falar); return; }
            if (estado == Trabalho.Estado.LOTADO && !bolsa.temCarga()) {
                pausar("Libere espaço na mochila.", falar);
                return;
            }
            tarefa.cancelar();
            bolsa.regioes.dispensarConsulta();
            if (estado != Trabalho.Estado.LOTADO) {
                falar.accept(tarefa.descricao() + (estado == Trabalho.Estado.SEM_ARVORE
                    ? " • Sem mais árvores ao alcance." : " • Coleta encerrada. Vou entregar."));
                tarefa = null;
            }
            rede.reiniciar();
            entregando = true;
            viagem = espera = 0;
        }

        if (entregando) {
            var bau=rede.atual();
            if (bau!=null && !rede.dimensao().equals(dimensao())) {
                pausar("Os depósitos estão em "+rede.dimensao()+".",falar);
                return;
            }
            var mundo=(ServerLevel)corpo.level();
            // Só descarte um destino desaparecido em terreno já carregado.
            if (bau!=null && !retorno.ativa() && mundo.isLoaded(bau) && !Deposito.existe(mundo,bau)) {
                tentarProximo("Baú ausente. Confira o depósito.",false,falar);
                return;
            }
            Vec3 pos = bau != null ? Vec3.atCenterOf(bau) : dono.position();
            // Só consulte a linha de visão no alcance de entrega. Um dono distante
            // pode estar separado do bot por muitas chunks ainda descarregadas.
            boolean perto = corpo.onGround() && corpo.position().distanceToSqr(pos) <= (bau == null ? 16 : 9);
            boolean acessivel = perto && (bau == null ? corpo.hasLineOfSight(dono)
                : Quebra.pontoDeCorte((ServerLevel)corpo.level(), corpo, bau) != null);
            if (!acessivel || retorno.ativa()) {
                if (++viagem > 3600) { tentarProximo("Não alcancei o destino. Confira o caminho e o baú.",false,falar); return; }
                if (retorno.ativa() || --espera <= 0) {
                    if (!retorno.viajar(BlockPos.containing(pos))) {
                        if (iniciarVooAutomatico(BlockPos.containing(pos))) return;
                        if (retorno.abrir(BlockPos.containing(pos))) return;
                        if (retorno.erro()!=null) { pausar(retorno.erro(),falar); return; }
                        if (viagem > 60 && corpo.onGround()) {
                            tentarProximo("Sem caminho seguro ou visão até o destino.",false,falar);
                            return;
                        }
                    }
                    espera = 10;
                }
                return;
            }
            corpo.getNavigation().stop();
            if (bau == null) bolsa.entregar(entregar);
            else {
                if (tarefa instanceof Escavar esc && area.equals(dimensao()) && Deposito.ocupa(mundo,bau,esc.canto)) {
                    pausar("Há um depósito na área de escavação.",falar);
                    return;
                }
                var destino = Deposito.abrir(bolsa, bau);
                if (destino == null) { tentarProximo("Baú ausente, trancado ou bloqueado.",false,falar); return; }
                if (!bolsa.depositar(destino)) { tentarProximo("Baú cheio. Restante na mochila.",true,falar); return; }
            }
            entregando = false;
            espera = viagem = 0;
            if (tarefa != null) {
                tarefa.retomar();
                if (tarefa instanceof Escavar esc) esc.depoisDaEntrega();
                return;
            }
            bolsa.regioes.liberar();
            seguindo = bau == null;
            if (!seguindo) falar.accept("Depósito concluído. Vou esperar perto do baú.");
        }
        // Ao trocar uma coleta por "seguir", desça antes de buscar o dono.
        if (seguindo && bolsa.pilar.ativo()) {
            var descida=bolsa.pilar.tick(null);
            if (descida==Trabalho.Estado.PAUSADO) pausar(bolsa.pilar.erro(),falar);
            if (descida!=null) return;
        }
        if (seguindo) seguir(dono,falar);
    }

    /** Vai a pé. Só se teletransporta se ficar muito longe ou parar de avançar. */
    void obrasAoSeguir(boolean ativar) {
        bolsa.construirAoSeguir=ativar;
        if (seguindo && !ocupado()) { retorno.limpar(); espera=0; }
    }

    private void seguir(LivingEntity dono,Consumer<String> falar) {
        double distancia = corpo.distanceToSqr(dono); // distância ao quadrado
        if (visual==Aparencia.PAPAGAIO && visualAnterior==null && distancia>9 && !vooAtivo
                && espera<=0) {
            if (iniciarVooManual(dono.blockPosition())) return;
            espera=10;
        }
        if (distancia <= 9 && !retorno.ativa()) {
            retorno.limpar();
            corpo.getNavigation().stop();
            espera = semAvanco = 0;
            maisPerto = Double.MAX_VALUE;
            return;
        }
        if (distancia < maisPerto - 1) {
            maisPerto = distancia;
            semAvanco = 0;
        } else semAvanco++;

        // Espera o dono pisar no chão, para não aparecer no ar quando ele voa.
        if (!bolsa.construirAoSeguir && !retorno.ativa() && dono.onGround() && (distancia > 32 * 32 || (semAvanco > 160 && distancia > 6 * 6))
                && aparecerPerto(dono)) return;

        if (retorno.ativa() || --espera <= 0) {
            // Se o dono mudou de lugar, abandona o trecho antigo e recalcula.
            var destino = dono.blockPosition();
            if (ultimoDestino != null && ultimoDestino.distSqr(destino) > 9) {
                retorno.limpar();
                if (corpo.onGround()) corpo.getNavigation().stop();
            }
            if (corpo.getNavigation().isDone()) ultimoDestino = destino.immutable();
            if (bolsa.construirAoSeguir && dono.onGround()) {
                if (!retorno.viajar(destino) && (retorno.erro()!=null || semAvanco>160)) {
                    if (retorno.erro()==null && (iniciarVooAutomatico(destino) || retorno.abrir(destino))) return;
                    pausar(retorno.erro()!=null ? retorno.erro() : "Sem caminho ou margem segura para seguir.",falar);
                    return;
                }
                if (retorno.ativa()) semAvanco=0;
            } else if (!retorno.ativa() && !Caminho.viajar(corpo, destino, 2)) {
                iniciarVooAutomatico(destino);
            }
            espera = 10;
        }
    }

    private boolean aparecerPerto(LivingEntity dono) {
        var mundo = (ServerLevel) corpo.level();
        var centro = dono.blockPosition();
        for (int raio = 1; raio <= 3; raio++) {
            for (int dy : new int[]{0, -1, 1, -2, 2}) {
                for (var p : BlockPos.betweenClosed(centro.offset(-raio, dy, -raio), centro.offset(raio, dy, raio))) {
                    if (p.equals(centro) || !Caminho.seguro(mundo, p)) continue;
                    corpo.getNavigation().stop();
                    corpo.teleportTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
                    corpo.resetFallDistance();
                    espera = semAvanco = 0;
                    maisPerto = Double.MAX_VALUE;
                    return true;
                }
            }
        }
        return false;
    }

    void aoFecharMochila(Runnable salvar) { aoFecharMochila = salvar; }

    void iniciar(Trabalho trabalho) {
        setSeguindo(false);
        tarefa = trabalho;
        bolsa.regioes.acompanhar((ServerLevel)corpo.level(),corpo.blockPosition());
        if (trabalho instanceof Pedido p) pedido = p;
        area = dimensao();
    }

    void pegarMadeira(int quantidade) { iniciar(new CortarMadeira(bolsa, quantidade, Madeira.QUALQUER)); }

    void interromper() {
        retorno.limpar();
        if (tarefa != null) tarefa.cancelar();
        corpo.getNavigation().stop();
        if (vooAtivo) {
            destinoVoo=null;
            corpo.setDeltaMovement(Vec3.ZERO);
            rotaVooValida=voo.iniciar(null);
            esperaRota=20;
        }
        espera = 0;
    }

    void pausar(String causa, Consumer<String> falar) {
        interromper();
        bolsa.regioes.liberar();
        pausado = true;
        motivo = causa;
        falar.accept(causa + " Use /bot continuar.");
    }

    boolean preservarNaEntrega(BlockPos p) {
        return entregando && tarefa instanceof Escavar esc && area.equals(dimensao()) && esc.passagemProtegida(p);
    }

    boolean depositoEmRisco() {
        return tarefa instanceof Escavar esc && area.equals(dimensao()) && bauNaArea(esc.canto);
    }

    boolean continuar() {
        if (!pausado || (!area.equals(dimensao()) && tarefa != null)) return false;
        if (depositoEmRisco()) return false;
        semAvanco=0;
        if (entregando) rede.reiniciar();
        pausado = false;
        motivo = "";
        espera = viagem = 0;
        if (tarefa != null && !entregando) tarefa.retomar();
        return true;
    }

    String status() {
        return (vooAtivo && resgatando ? "Voo de recuperação • " : "") + (pausado ? "Pausa • " + motivo + " " : "") + (entregando ? "Entregando. "+retorno.status() : "")
            + (tarefa != null ? tarefa.descricao() : entregando ? "" : seguindo ? "Seguindo"+retorno.status() : "Aguardando")
            + " • Mochila " + bolsa.ocupados() + "/36 • " + (rede.atual()==null ? "Entrega ao dono"
                : "Baú "+rede.numero()+"/"+rede.total()+" • "+rede.atual().toShortString());
    }

    ItemStack receberMachado(ItemStack machado) {
        interromper();
        var antigo = bolsa.removeItemNoUpdate(Mochila.MAO);
        bolsa.setItem(Mochila.MAO, machado.copy());
        return antigo;
    }

    static boolean ehMachado(ItemStack item) { return item.is(ItemTags.AXES); }

    void setSeguindo(boolean valor) {
        interromper();
        tarefa = null;
        bolsa.regioes.liberar();
        if (!vooAtivo) corpo.setNoGravity(false);
        seguindo = valor;
        semAvanco = 0;
        maisPerto = Double.MAX_VALUE;
        pausado = entregando = false;
        motivo = "";
    }

    void devolverTudo(Consumer<ItemStack> destino) {
        setSeguindo(false);
        bolsa.devolver(destino);
    }

    CompoundTag salvar() {
        var n = new CompoundTag();
        bolsa.salvar(n);
        n.putInt("alcance",bolsa.raio);
        n.putString("visual", (visualAnterior!=null && !vooAtivo ? visualAnterior : visual).name());
        n.putBoolean("vooHabilitado",vooHabilitado);
        n.putInt("intervaloVoo",intervaloVoo);
        if (vooAtivo) {
            n.putBoolean("vooEmAndamento",true);
            n.putBoolean("vooAutomatico",vooAutomatico);
            n.putString("dimensaoVoo",dimensao());
            if (visualAnterior!=null) n.putString("visualAnteriorVoo",visualAnterior.name());
            if (destinoVoo!=null) n.putLong("destinoVoo",destinoVoo.asLong());
        } else if (visualAnterior==null && visual==Aparencia.PAPAGAIO) n.putString("visual",visual.name());
        rede.salvar(n);
        n.putString("area", area);
        n.putBoolean("entrega", entregando);
        if (pedido != null) {
            pedido.salvar(n);
            n.putBoolean("listaAtiva",tarefa==pedido);
        }
        if (tarefa != null && tarefa != pedido) tarefa.salvar(n);
        return n;
    }

    void carregar(CompoundTag n) {
        bolsa.carregar(n);
        resgatando=false;
        vooAtivo=vooAutomatico=modoObra=false;
        visualAnterior=null;
        destinoVoo=null;
        corpo.setNoGravity(false);
        int alcance=n.getIntOr("alcance",Busca.PADRAO);
        if (Busca.RAIOS.contains(alcance)) bolsa.raio=alcance;
        for (var a : Aparencia.values()) if (a.name().equals(n.getStringOr("visual", "STEVE"))) definirVisual(a);
        vooHabilitado=n.getBooleanOr("vooHabilitado",true);
        intervaloVoo=Math.max(0,n.getIntOr("intervaloVoo",0));
        if (n.getBooleanOr("vooEmAndamento",false)) {
            visualAnterior=null;
            for (var a:Aparencia.values())
                if (a.name().equals(n.getStringOr("visualAnteriorVoo",""))) visualAnterior=a;
            if (visualAnterior!=null || visual==Aparencia.PAPAGAIO) {
                definirVisual(Aparencia.PAPAGAIO);
                destinoVoo=n.contains("destinoVoo") && dimensao().equals(n.getStringOr("dimensaoVoo",""))
                    ? BlockPos.of(n.getLongOr("destinoVoo",0)) : null;
                vooAutomatico=n.getBooleanOr("vooAutomatico",true);
                vooAtivo=true;
                corpo.setNoGravity(true);
                rotaVooValida=voo.iniciar(destinoVoo) || voo.iniciar(null);
                esperaRota=20;
            }
        } else corpo.setNoGravity(false);
        rede.carregar(n);
        area = n.getStringOr("area", "");
        if (n.contains("linhas")) {
            pedido = Pedido.restaurar(bolsa,n);
            if (n.getBooleanOr("listaAtiva",false)) tarefa=pedido;
        }
        if (n.contains("chunk")) tarefa = Escavar.restaurar(bolsa, n);
        if (n.contains("madeira")) tarefa = CortarMadeira.restaurar(bolsa, n);
        entregando = n.getBooleanOr("entrega", false);
        if (ocupado()) { seguindo = false; pausado = true; motivo = "Tarefa salva."; }
    }

    Mob corpo() {
        return corpo;
    }

    boolean vivo() {
        return corpo.isAlive();
    }

    void remover() {
        bolsa.regioes.liberar();
        CONTROLADORES.remove(corpo);
        corpo.discard();
    }

    static int avisar(CommandContext<CommandSourceStack> c, String texto) {
        c.getSource().sendSuccess(() -> Component.literal(texto), false);
        return 1;
    }
}
