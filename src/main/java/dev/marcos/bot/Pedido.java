package dev.marcos.bot;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Pedido sequencial. Contabiliza apenas os drops obtidos após a quebra. */
final class Pedido implements Trabalho {
    enum Recurso {
        CARVALHO("Carvalho", Madeira.CARVALHO), BETULA("Bétula", Madeira.BETULA),
        PINHEIRO("Pinheiro", Madeira.PINHEIRO), SELVA("Selva", Madeira.SELVA),
        ACACIA("Acácia", Madeira.ACACIA), ESCURO("Carvalho escuro", Madeira.ESCURO),
        MANGUE("Mangue", Madeira.MANGUE), CEREJEIRA("Cerejeira", Madeira.CEREJEIRA),
        PALIDO("Carvalho pálido", Madeira.PALIDO),
        TERRA("Terra", Items.DIRT, Blocks.DIRT, Blocks.GRASS_BLOCK),
        AREIA("Areia", Items.SAND, Blocks.SAND),
        AREIA_VERMELHA("Areia vermelha", Items.RED_SAND, Blocks.RED_SAND),
        CASCALHO("Cascalho", Items.GRAVEL, Blocks.GRAVEL),
        PEDREGULHO("Pedregulho", Items.COBBLESTONE, Blocks.STONE),
        ARDOSIA("Pedregulho de ardósia", Items.COBBLED_DEEPSLATE, Blocks.DEEPSLATE),
        GRANITO("Granito", Items.GRANITE, Blocks.GRANITE),
        DIORITO("Diorito", Items.DIORITE, Blocks.DIORITE),
        ANDESITO("Andesito", Items.ANDESITE, Blocks.ANDESITE),
        ARGILA("Bola de argila", Items.CLAY_BALL, Blocks.CLAY),
        CARVAO("Carvão", Items.COAL, Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE),
        FERRO("Ferro bruto", Items.RAW_IRON, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE),
        COBRE("Cobre bruto", Items.RAW_COPPER, Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE),
        OURO("Ouro bruto", Items.RAW_GOLD, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE),
        DIAMANTE("Diamante", Items.DIAMOND, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE);
        final String nome;
        final Madeira madeira;
        final Item produto;
        final List<Block> blocos;
        Recurso(String nome, Madeira madeira) {
            this.nome=nome; this.madeira=madeira; produto=null; blocos=List.of();
        }
        Recurso(String nome, Item produto, Block... blocos) {
            this.nome=nome; this.produto=produto; this.blocos=List.of(blocos); madeira=null;
        }
    }

    static final class Linha {
        final Recurso recurso;
        final int quantidade;
        int coletado;
        int falta() { return Math.max(0,quantidade-coletado); }
        Linha(Recurso recurso, int quantidade) {
            if (quantidade<1 || quantidade>4096) throw new IllegalArgumentException("Use quantidades de 1 a 4096.");
            this.recurso=recurso;
            this.quantidade=quantidade;
        }
    }
    final List<Linha> linhas;
    private final Mochila bolsa;
    private final Quebra quebra;
    private final Vedacao vedacao;
    private boolean semMaterial;
    private final BlockPos origem;
    private final Busca busca;
    private CortarMadeira corte;
    private BlockPos alvo;
    private String motivo="";
    private final Set<BlockPos> ignorados = new HashSet<>();

    Pedido(Mochila bolsa, List<Linha> itens) {
        this(bolsa,itens,bolsa.corpo.blockPosition());
    }

    private Pedido(Mochila bolsa, List<Linha> itens, BlockPos origem) {
        if (itens.isEmpty() || itens.size()>10 || itens.stream().map(l->l.recurso).distinct().count()!=itens.size())
            throw new IllegalArgumentException("Escolha de 1 a 10 itens diferentes.");
        this.bolsa=bolsa;
        this.origem=origem;
        busca=new Busca(bolsa,origem);
        linhas=List.copyOf(itens);
        quebra=new Quebra(bolsa);
        vedacao=new Vedacao(bolsa);
    }

    static Pedido ler(Mochila b,String texto) {
        var itens = new ArrayList<Linha>();
        for (var parte : texto.split(",",-1)) {
            var dados=parte.split(":",-1);
            if (dados.length!=2) throw new IllegalArgumentException("Use ITEM:quantidade.");
            Recurso r;
            try { r=Recurso.valueOf(dados[0]); }
            catch (IllegalArgumentException e) { throw new IllegalArgumentException("Item não coletável. Escolha um recurso do catálogo."); }
            itens.add(new Linha(r,Integer.parseInt(dados[1])));
        }
        return new Pedido(b,itens);
    }

    private Linha atual() { return linhas.stream().filter(l->l.falta()>0).findFirst().orElse(null); }
    public String descricao() {
        var l=atual();
        return l==null ? "Lista coletada"+bolsa.pilar.status() : "Pedido " + (linhas.indexOf(l)+1) + "/" + linhas.size()
            + " • " + l.recurso.nome + " " + l.coletado + "/" + l.quantidade + (corte==null?busca.progresso()+vedacao.status():corte.progresso());
    }
    public String bloqueio() { return motivo; }
    public void cancelar() {
        bolsa.pilar.interromper();
        vedacao.limpar();
        semMaterial=false;
        quebra.limpar();
        busca.reiniciar();
        if (corte!=null) corte.cancelar();
        bolsa.corpo.getNavigation().stop();
    }
    public void retomar() {
        cancelar();
        motivo="";
        corte=null; alvo=null; ignorados.clear();
    }
    private Estado pausa(String texto) {
        motivo=texto;
        cancelar();
        return Estado.PAUSADO;
    }

    private boolean seguro(ServerLevel n, BlockPos p) {
        if (bolsa.ponte(p) || !bolsa.podeQuebrar(n,p) || Caminho.apoia(bolsa.corpo,p) || n.getBlockState(p).hasBlockEntity()) return false;
        if (Caminho.pisoDeJogador(n,p)) return false;
        for (var d:Direction.values()) {
            var v=p.relative(d);
            if (!n.isLoaded(v) || n.getBlockState(v).hasBlockEntity()) return false;
            // Líquido ao lado é aceito quando dá para fazer a barreira antes de quebrar.
            if (!n.getFluidState(v).isEmpty()) {
                if (!Vedacao.tapavel(bolsa,n,v)) return false;
                if (!Vedacao.temBlocos(bolsa)) { semMaterial=true; return false; }
            }
        }
        return n.getFluidState(p).isEmpty();
    }
    private boolean coletavel(ServerLevel n, Recurso r, BlockPos p) {
        return !ignorados.contains(p) && r.blocos.contains(n.getBlockState(p).getBlock())
            && (Caminho.livre(n,p.above()) || Caminho.livre(n,p.north()) || Caminho.livre(n,p.south())
                || Caminho.livre(n,p.east()) || Caminho.livre(n,p.west())) && seguro(n,p);
    }
    private BlockPos buscar(ServerLevel n, Recurso r) {
        return busca.avancar(p->coletavel(n,r,p));
    }

    public Estado tick() {
        if (bolsa.pilar.ativo() && (corte==null || corte.concluido())) {
            var estado=bolsa.pilar.tick(alvo);
            if (estado==Estado.PAUSADO) return pausa(bolsa.pilar.erro());
            if (estado!=null) return estado;
        }
        if (corte!=null && corte.concluido()) { corte.cancelar(); corte=null; }
        Linha l=atual();
        if (l==null) return Estado.TERMINOU;
        var r=l.recurso;
        if (r.madeira!=null) {
            if (corte==null) corte=new CortarMadeira(bolsa,l.falta(),r.madeira,origem);
            int antes=corte.juntados();
            var estado=corte.tick();
            l.coletado+=corte.juntados()-antes;
            if (estado==Estado.SEM_ARVORE) return pausa("Sem árvore natural acessível de " + r.nome + ".");
            if (estado==Estado.PAUSADO) return pausa(corte.bloqueio());
            if (l.falta()==0 && !bolsa.pilar.ativo()) { corte.cancelar(); corte=null; return Estado.TRABALHANDO; }
            return estado;
        }
        if (vedacao.esperar() || quebra.esperar()) return Estado.TRABALHANDO;
        var m=bolsa.corpo;
        var n=(ServerLevel)m.level();
        if (alvo==null && Vedacao.recolher(bolsa,quebra)) return Estado.TRABALHANDO;
        if (alvo==null) {
            quebra.limpar();
            alvo=buscar(n,r);
            if (busca.erro()!=null) return pausa(busca.erro());
            if (alvo==null) return !busca.acabou()?Estado.TRABALHANDO:
                pausa(semMaterial ? "Faltam blocos para conter água ou lava. Reponha pedra ou terra e continue." : ignorados.isEmpty() ? "Sem "+r.nome+" exposto e seguro em "+bolsa.raio+" blocos da origem."
                    : "Sem caminho seguro até "+r.nome+".");
            semMaterial=false;
            busca.reiniciar();
        }
        boolean carregado=n.isLoaded(alvo);
        if (carregado && !r.blocos.contains(n.getBlockState(alvo).getBlock())) {
            busca.reiniciar(); quebra.limpar(); alvo=null;
            return Estado.TRABALHANDO;
        }
        var mira=!carregado ? null : bolsa.pilar.ativo()
            ? Quebra.miraDeEscavacao(n,m,alvo,m.getEyePosition()) : Quebra.pontoDeCorte(n,m,alvo);
        if (busca.ponte.ativa() || mira==null || !m.onGround()) {
            quebra.limpar();
            if (!busca.aproximar(alvo)) {
                if (busca.ponte.erro()!=null) return pausa(busca.ponte.erro());
                ignorados.add(alvo);
                alvo=null;
                m.getNavigation().stop();
                if (ignorados.size()>=16) return pausa("Sem caminho seguro até " + r.nome + ".");
            }
            return Estado.TRABALHANDO;
        }
        if (!seguro(n,alvo)) {
            if (semMaterial) return pausa("Faltam blocos para a barreira. Reponha pedra ou terra e continue.");
            quebra.limpar();
            ignorados.add(alvo);
            alvo=null;
            return Estado.TRABALHANDO;
        }
        var liquidos=Vedacao.vizinhos(n,alvo);
        if (!liquidos.isEmpty()) {
            quebra.limpar();
            if (!vedacao.conter(liquidos,null,alvo)) return pausa(vedacao.erro());
            return Estado.TRABALHANDO;
        }
        switch (quebra.cortar(alvo,mira,false)) {
            case LOTADO -> { return bolsa.pilar.ativo()?pausa("Libere espaço na mochila para descer do pilar."):Estado.LOTADO; }
            case FERRAMENTA -> { return pausa("Falta ferramenta adequada ou material para fabricar e coletar " + r.nome + "."); }
            case BLOQUEADO -> { return pausa("Bloco protegido em " + alvo.toShortString()); }
            case QUEBROU -> {
                int obtido=quebra.ultimoDrop(r.produto);
                l.coletado+=obtido;
                alvo=null;
                ignorados.clear();
                if (obtido==0) return pausa("A quebra não produziu " + r.nome + ". Confira a ferramenta e Toque Suave.");
                var seguinte=atual();
                if (seguinte!=null && seguinte.recurso.madeira==null && bolsa.pilar.ativo()) {
                    alvo=bolsa.pilar.proximo(p->busca.dentro(p) && coletavel(n,seguinte.recurso,p),
                        busca::dentro,p->true);
                }
            }
            default -> {}
        }
        return Estado.TRABALHANDO;
    }

    public void salvar(CompoundTag n) {
        n.putInt("linhas",linhas.size());
        n.putLong("pedidoOrigem",origem.asLong());
        for (int i=0;i<linhas.size();i++) {
            var l=linhas.get(i);
            n.putString("recurso"+i,l.recurso.name());
            n.putInt("qtd"+i,l.quantidade);
            n.putInt("obtido"+i,l.coletado);
        }
    }
    static Pedido restaurar(Mochila b,CompoundTag n) {
        var itens=new ArrayList<Linha>();
        for (int i=0;i<Math.min(n.getIntOr("linhas",0),10);i++) {
            var l=new Linha(Recurso.valueOf(n.getStringOr("recurso"+i,"")), n.getIntOr("qtd"+i,1));
            l.coletado=Math.max(0,n.getIntOr("obtido"+i,0));
            itens.add(l);
        }
        return new Pedido(b,itens,BlockPos.of(n.getLongOr("pedidoOrigem",b.corpo.blockPosition().asLong())));
    }
}
