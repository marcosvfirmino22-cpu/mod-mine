package dev.marcos.bot.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.marcos.bot.Celular;
import java.util.*;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Controle de bolso. A tela só envia ações e o servidor confirma cada mudança. */
public final class TelaCelular extends Screen {
    private enum Aba {
        CASA("Ajudante"), CONTROLE("Comandos"), BOLSA("Mochila"), BAU("Armazém"), VISUAL("Aparência"),
        LISTA("Lista de coleta"), CATALOGO("Escolher item"), PROGRESSO("Progresso"),
        MADEIRA("Madeira"), CHUNK("Escavação"), FERRAMENTA("Oficina"), ALCANCE("Alcance"),
        ESTADO("Detalhes"), NOTIFICACOES("Notificações"), NUMERO("Quantidade"), CONFIRMAR("Confirmar");
        final String titulo;
        Aba(String t) { titulo=t; }
    }
    private record Zona(int x,int y,int w,int h,Runnable acao) {
        boolean contem(double a,double b) { return a>=x && b>=y && a<x+w && b<y+h; }
    }
    private static final int L=220,H=234, VERDE=0xffadf080, TEXTO=0xffeefaf7,
        FUNDO=0xff101d23, CARTAO=0xff223740, CINZA=0xffb5cbd0, OURO=0xffffce7d, AZUL=0xff69dedb;
    private final List<Zona> zonas=new ArrayList<>();
    private final LinkedHashMap<String,Integer> lista=new LinkedHashMap<>();
    private final Deque<Aba> historico=new ArrayDeque<>();
    private final Map<Item,ItemStack> icones=new HashMap<>();
    private JsonObject dados;
    private Aba aba=Aba.CASA;
    private GuiGraphicsExtractor g;
    private int x,y,mx,my,pulso,avisoAte,folha,paginaLista,paginaColeta,paginaApps,paginaBaus;
    private String buscaCatalogo="";
    private String madeira="QUALQUER", tipo="PICARETA", material="PEDRA", aviso="", pergunta="", acao="";
    private int quantidade=32,cx,cz,fundo;
    private int min,max;
    private IntConsumer aplicar;
    private String valor,rotulo;
    private boolean substituir;
    private String ultimoRetorno="";

    TelaCelular(JsonObject d) {
        super(Component.literal("Celular do Ajudante"));
        atualizar(d);
        cx=numero("cx"); cz=numero("cz"); fundo=Math.max(numero("min"),numero("y")-1);
    }

    void atualizar(JsonObject d) {
        dados=d;
        if (!texto("mensagem").isEmpty()) {
            ultimoRetorno=texto("mensagem");
            informar(ultimoRetorno);
        }
    }
    private int numero(String k) { return dados.has(k)?dados.get(k).getAsInt():0; }
    private boolean sim(String k) { return dados.has(k) && dados.get(k).getAsBoolean(); }
    private String texto(String k) { return dados.has(k)?dados.get(k).getAsString():""; }
    private void enviar(String s) { ClientPlayNetworking.send(new Celular.Comando(s)); }
    private void informar(String s) { aviso=s; avisoAte=pulso+90; }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void tick() {
        if (minecraft.player==null || (!minecraft.player.getMainHandItem().is(Celular.ITEM)
            && !minecraft.player.getOffhandItem().is(Celular.ITEM))) { onClose(); return; }
        if (++pulso%20==0) enviar("estado");
    }
    private void entrar(Aba nova) { historico.push(aba); aba=nova; }
    private void voltar() { if (historico.isEmpty()) onClose(); else aba=historico.pop(); }
    private void confirmar(String msg,String ordem) { pergunta=msg; acao=ordem; entrar(Aba.CONFIRMAR); }
    private void quantidade(String nome,int inicial,int minimo,int maximo,IntConsumer ok) {
        rotulo=nome; valor=String.valueOf(inicial); min=minimo; max=maximo; aplicar=ok; substituir=true;
        entrar(Aba.NUMERO);
    }
    @Override public boolean keyPressed(KeyEvent tecla) {
        int k=tecla.key();
        if (k==256) { voltar(); return true; }
        if (aba==Aba.CATALOGO) {
            if (k==259) {
                if (!buscaCatalogo.isEmpty()) buscaCatalogo=buscaCatalogo.substring(0,buscaCatalogo.offsetByCodePoints(buscaCatalogo.length(),-1));
                folha=0;
                return true;
            }
            // O caractere real chega em charTyped, inclusive com teclado ABNT2.
            if (k==32 || k>=65 && k<=90) return true;
        }
        if (aba==Aba.NUMERO) {
            if (k>=48 && k<=57) digitar(""+(k-48));
            else if (k>=320 && k<=329) digitar(""+(k-320));
            else if (k==259) digitar("<");
            else if (k==257 || k==335) digitar("OK");
            else if (k==45 || k==333) digitar("+/-");
            else return super.keyPressed(tecla);
            return true;
        }
        return super.keyPressed(tecla);
    }

    @Override public boolean charTyped(CharacterEvent evento) {
        if (aba!=Aba.CATALOGO) return super.charTyped(evento);
        int c=evento.codepoint();
        if (buscaCatalogo.length()<48 && (Character.isLetterOrDigit(c) || c==' ' || c=='-' || c=='_')) {
            buscaCatalogo+=Character.toString(c);
            folha=0;
        }
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent evento,boolean duplo) {
        if (!evento.isLeftMouse()) return super.mouseClicked(evento,duplo);
        for (var z:zonas) if (z.contem(evento.x()-x,evento.y()-y)) {
            z.acao.run();
            zonas.clear();
            return true;
        }
        return false;
    }
    private void ret(int a,int b,int w,int h,int cor) { g.fill(x+a,y+b,x+a+w,y+b+h,cor); }
    private void caixa(int a,int b,int w,int h,int cor) {
        ret(a+2,b,w-4,h,cor);
        ret(a,b+2,w,h-4,cor);
        ret(a+1,b+1,w-2,h-2,cor);
    }
    private String cabe(String s,int largura) {
        return font.width(s)<=largura ? s : font.plainSubstrByWidth(s,largura-8)+"…";
    }
    private void frase(String s,int a,int b,int cor) { g.text(font,s,x+a,y+b,cor,false); }
    private void centro(String s,int a,int b,int cor) { frase(s,a-font.width(s)/2,b,cor); }
    private void paragrafo(String s,int a,int b,int w,int linhas,int cor) {
        var partes=font.split(Component.literal(s),w);
        for (int i=0;i<Math.min(linhas,partes.size());i++) g.text(font,partes.get(i),x+a,y+b+10*i,cor,false);
    }
    private boolean zona(int a,int b,int w,int h,Runnable acao) {
        var z=new Zona(a,b,w,h,acao); zonas.add(z);
        return z.contem(mx,my);
    }
    private static String normalizar(String texto) {
        return java.text.Normalizer.normalize(texto,java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}","").toLowerCase(Locale.ROOT);
    }
    private void botao(int a,int b,int w,int h,String msg,int cor,Runnable acao) {
        boolean sobre=zona(a,b,w,h,acao);
        caixa(a,b,w,h,sobre?0xff3b5661:cor);
        centro(cabe(msg,w-6),a+w/2,b+(h-8)/2,cor==VERDE&&!sobre?FUNDO:TEXTO);
    }
    private void opcao(int i,int topo,int passo,String s,boolean ativa,Runnable acao) {
        botao(10+101*(i%2),topo+passo*(i/2),99,passo-3,s,ativa?VERDE:CARTAO,acao);
    }
    private void largo(int b,String msg,Runnable acao) { botao(10,b,200,20,msg,VERDE,acao); }
    private void item(Item i,int a,int b) { g.item(icones.computeIfAbsent(i,ItemStack::new),x+a,y+b); }
    private void appCelular(int i,Item icone,String titulo,Aba abre) {
        int coluna=i%3, linha=i/3;
        int a=10+coluna*67,b=68+linha*38;
        boolean sobre=zona(a,b,63,34,()->entrar(abre));
        caixa(a,b,63,34,sobre?0xff335562:CARTAO);
        item(icone,a+23,b+3);
        centro(cabe(titulo,58),a+31,b+24,TEXTO);
    }
    private void pagina(int b,int atual,int total,IntConsumer ir) {
        if (total<2) return;
        botao(10,b,46,17,"<",CARTAO,()->ir.accept(Math.floorMod(atual-1,total)));
        centro((atual+1)+" / "+total,110,b+4,CINZA);
        botao(164,b,46,17,">",CARTAO,()->ir.accept((atual+1)%total));
    }

    @Override public void extractRenderState(GuiGraphicsExtractor grafico) {
        super.extractRenderState(grafico);
        g=grafico;
        x=(width-L)/2; y=(height-H)/2; mx=g.mouseX()-x; my=g.mouseY()-y;
        zonas.clear();
        caixa(0,0,L,H,0xff060c11);
        caixa(2,2,L-4,H-4,0xff48737b);
        caixa(3,3,L-6,H-6,FUNDO);
        caixa(91,5,38,3,0xff44616a);
        if (aba!=Aba.CASA) botao(9,10,24,16,"<",CARTAO,this::voltar);
        centro(aba.titulo,110,14,VERDE);
        botao(187,10,24,16,"x",CARTAO,this::onClose);
        ret(10,29,200,1,0xff355058);
        switch (aba) {
            case CASA -> casa();
            case CONTROLE -> comandos();
            case BOLSA -> mochila();
            case BAU -> bau();
            case VISUAL -> visual();
            case LISTA -> pedido();
            case CATALOGO -> catalogo();
            case PROGRESSO -> progresso();
            case MADEIRA -> madeira();
            case CHUNK -> chunk();
            case FERRAMENTA -> oficina();
            case ALCANCE -> alcance();
            case NUMERO -> teclado();
            case CONFIRMAR -> {
                paragrafo(pergunta,14,47,192,9,OURO);
                largo(146,"Confirmar",()->{ voltar(); enviar(acao); });
                botao(10,171,200,20,"Voltar",CARTAO,this::voltar);
            }
            case ESTADO -> {
                paragrafo(texto("status"),12,35,196,8,TEXTO);
                paragrafo(ultimoRetorno,12,119,196,4,AZUL);
                if (sim("ativo")) {
                    frase(cabe("Posição • "+texto("pos"),196),12,161,CINZA);
                    frase(cabe(texto("dimensao"),196),12,173,CINZA);
                    frase(dados.has("distancia") ? "Distância • "+numero("distancia")+" blocos" : "Em outra dimensão",12,185,AZUL);
                }
            }
            case NOTIFICACOES -> notificacoes();
        }
        if (aba!=Aba.ESTADO) {
            botao(9,198,62,26,"Início",CARTAO,()->{while(!historico.isEmpty()) historico.pop();aba=Aba.CASA;});
            boolean sobre=zona(75,198,136,26,()->entrar(Aba.ESTADO));
            caixa(75,198,136,26,sobre?CARTAO:0xff172a32);
            String s=pulso<avisoAte?aviso:texto("status");
            paragrafo(s,79,201,128,2,pulso<avisoAte?OURO:CINZA);
            if (sobre) g.setTooltipForNextFrame(Component.literal("Ver detalhes"),g.mouseX(),g.mouseY());
        } else botao(10,200,200,20,"Atualizar",CARTAO,()->enviar("estado"));
        caixa(91,226,38,2,0xff698991);
        g=null;
    }

    private void casa() {
        if (!sim("ativo")) {
            item(Celular.ITEM,102,52);
            centro("Seu ajudante",110,79,TEXTO);
            paragrafo("Chame o bot para começar. Os itens e a tarefa salva serão recuperados.",22,97,176,5,CINZA);
            largo(159,"Chamar ajudante",()->enviar("chamar"));
            return;
        }
        frase(cabe(texto("hora")+" • "+texto("pos"),118),12,34,AZUL);
        frase(cabe(numero("vida")+"/"+numero("vidaMax")+" vida",75),145,34,CINZA);
        botao(10,46,96,18,"Pausar",CARTAO,()->enviar("pausar"));
        botao(114,46,96,18,"Continuar",VERDE,()->enviar("continuar"));
        if (paginaApps<0) paginaApps=0;
        paginaApps=Math.min(paginaApps,1);
        var apps=new ArrayList<Object[]>();
        if (paginaApps==0) {
            apps.add(new Object[]{Items.COMPASS,"Comandos",Aba.CONTROLE});
            apps.add(new Object[]{Items.CHEST,"Mochila",Aba.BOLSA});
            apps.add(new Object[]{Items.WRITABLE_BOOK,"Pedidos",Aba.LISTA});
            apps.add(new Object[]{Items.OAK_LOG,"Madeira",Aba.MADEIRA});
            apps.add(new Object[]{Items.DIAMOND_PICKAXE,"Mineração",Aba.CHUNK});
            apps.add(new Object[]{Items.CRAFTING_TABLE,"Oficina",Aba.FERRAMENTA});
            apps.add(new Object[]{Items.BARREL,"Armazém",Aba.BAU});
            apps.add(new Object[]{Items.LEATHER_HELMET,"Aparência",Aba.VISUAL});
            apps.add(new Object[]{Items.SPYGLASS,"Alcance",Aba.ALCANCE});
        } else {
            apps.add(new Object[]{Items.CLOCK,"Tarefas",Aba.PROGRESSO});
            apps.add(new Object[]{Items.BELL,"Avisos",Aba.NOTIFICACOES});
            apps.add(new Object[]{Items.MAP,"GPS",Aba.ESTADO});
        }
        for (int i=0;i<apps.size();i++) {
            var app=apps.get(i);
            appCelular(i,(Item)app[0],(String)app[1],(Aba)app[2]);
        }
        botao(10,183,46,12,"<",CARTAO,()->paginaApps=paginaApps==0?1:0);
        centro((paginaApps+1)+" / 2",110,185,CINZA);
        botao(164,183,46,12,">",CARTAO,()->paginaApps=paginaApps==0?1:0);
    }
    private void comandos() {
        opcao(0,38,29,"Pausar",false,()->enviar("pausar"));
        opcao(1,38,29,"Continuar",true,()->enviar("continuar"));
        opcao(2,38,29,"Seguir",false,()->confirmar("Seguir você e cancelar a tarefa atual?","seguir"));
        opcao(3,38,29,"Parar",false,()->confirmar("Cancelar a tarefa e manter os itens na mochila?","parar"));
        opcao(4,38,29,"Chamar",false,()->confirmar("Trazer o bot até você e pausar o trabalho?","chamar"));
        opcao(5,38,29,"Remover",false,()->confirmar("Remover o bot e devolver os itens? A rede de depósitos será apagada.","remover"));
        paragrafo(texto("status"),12,130,196,6,CINZA);
    }
    private void visual() {
        int i=0;
        for (var op:dados.getAsJsonObject("visuais").entrySet()) {
            String id=op.getKey();
            opcao(i++,39,29,op.getValue().getAsString(),id.equals(texto("visual")),()->enviar("visual "+id));
        }
        paragrafo("A troca de aparência preserva a tarefa e o equipamento.",12,160,196,3,CINZA);
    }
    private void bau() {
        var baus=dados.getAsJsonArray("baus");
        if (baus==null) { centro("Chame o ajudante.",110,60,CINZA); return; }
        int n=baus.size(), limite=numero("limiteBaus");
        int paginas=Math.max(1,(n+4)/5);
        paginaBaus=Math.min(paginaBaus,paginas-1);
        frase(n+"/"+limite,11,35,AZUL);
        frase(cabe(n==0?"Entrega ao dono":texto("base"),154),53,35,CINZA);
        if (n<limite) largo(47,"+ Adicionar baú na mira",()->{
            paginaBaus=n/5;
            enviar("bau");
        });
        else centro("Rede completa",110,53,OURO);
        if (n==0) {
            paragrafo("Mire em um baú ou barril ao abrir o celular. Repita para adicionar outros depósitos.",12,80,196,5,TEXTO);
            paragrafo("Se um encher, o bot tenta o próximo da lista. Baú duplo conta como um destino.",12,133,196,5,CINZA);
            return;
        }
        for (int i=paginaBaus*5;i<Math.min(n,paginaBaus*5+5);i++) {
            int linha=i+1, b=70+(i%5)*18;
            var destino=baus.get(i).getAsJsonObject();
            String pos=destino.get("pos").getAsString(), id=destino.get("id").getAsString();
            caixa(10,b,178,16,CARTAO);
            frase(cabe(linha+" • "+pos,170),14,b+4,linha==numero("bauAtual")?VERDE:TEXTO);
            botao(190,b,20,16,"×",CARTAO,()->confirmar("Desvincular o depósito "+linha+" em "+pos+
                "? Os itens ficam no lugar.","desvincular "+linha+" "+id));
        }
        pagina(160,paginaBaus,paginas,v->paginaBaus=v);
        botao(10,179,200,16,"Desvincular todos",CARTAO,()->confirmar(
            "Remover todos os vínculos e voltar a entregar a você? Os itens ficam nos depósitos.","limpar_baus"));
    }
    private void notificacoes() {
        frase("Aviso atual",12,36,AZUL);
        paragrafo(texto("notificacao").isEmpty()?texto("status"):texto("notificacao"),12,48,196,5,
            sim("pausado")?OURO:TEXTO);
        ret(12,102,196,1,0xff355058);
        paragrafo(ultimoRetorno.isEmpty()?"Sem novas mensagens do servidor.":ultimoRetorno,12,112,196,5,CINZA);
        largo(174,"Atualizar",()->enviar("estado"));
    }
    private void alcance() {
        centro("Raio de coleta",110,38,AZUL);
        int i=0;
        for (int r:new int[]{32,64,96,128}) opcao(i++,49,22,r+" blocos",numero("raio")==r,()->enviar("raio "+r));
        centro(cabe("Obras "+numero("blocosObra")+" • Contenção "+numero("blocosSecos"),196),110,95,AZUL);
        boolean obras=sim("obras");
        botao(10,108,200,19,"Construir ao seguir • "+(obras?"Sim":"Não"),obras?VERDE:CARTAO,
            ()->enviar(obras?"obras nao":"obras sim"));
        boolean voo=sim("voo");
        botao(10,130,200,19,"Voo automático • "+(voo?"Sim":"Não"),voo?VERDE:CARTAO,
            ()->enviar(voo?"voo nao":"voo sim"));
        boolean cavar=sim("cavar");
        botao(10,152,200,19,"Abrir caminho (cavar) • "+(cavar?"Sim":"Não"),cavar?VERDE:CARTAO,
            ()->enviar(cavar?"cavar nao":"cavar sim"));
        boolean liquidos=sim("liquidos");
        botao(10,174,200,19,"Conter líquidos • "+(liquidos?"Sim":"Não"),liquidos?VERDE:CARTAO,
            ()->enviar(liquidos?"liquidos nao":"liquidos sim"));
    }

    private void mochila() {
        var slots=dados.getAsJsonArray("slots");
        for (var e:slots) {
            var s=e.getAsJsonObject();
            int i=s.get("slot").getAsInt()-1,n=s.get("qtd").getAsInt();
            int a=11+(i%9)*22,b=36+(i/9)*21+(i>=27?3:0)+(i>=36?3:0);
            boolean sobre=mx>=a && mx<a+21 && my>=b && my<b+20;
            caixa(a,b,21,20,sobre?0xff487381:i==27?0xff467541:CARTAO);
            String nome=i<36?"Espaço "+(i+1):List.of("Cabeça","Peito","Pernas","Pés","Mão secundária").get(i-36);
            if (i==27) nome="Mão principal";
            if (n>0) {
                var id=Identifier.tryParse(s.get("id").getAsString());
                var it=id==null?null:BuiltInRegistries.ITEM.getValue(id);
                if (it!=null) item(it,a+2,b+2);
                if (n>1) g.text(font,""+n,x+a+20-font.width(""+n),y+b+11,TEXTO,true);
                nome+=" • "+s.get("nome").getAsString()+" ×"+n;
                if(s.has("usos")) nome+=" • "+s.get("usos").getAsInt()+" usos";
            }
            if (sobre) g.setTooltipForNextFrame(Component.literal(nome),g.mouseX(),g.mouseY());
        }
        centro("Para trocar itens, fique a até 8 blocos",110,154,CINZA);
        largo(174,"Abrir inventário",()->enviar("inventario"));
    }
    private void pedido() {
        int n=lista.size();
        paginaLista=Math.min(paginaLista,Math.max(0,(n-1)/5));
        frase("Itens "+n+"/10",12,36,AZUL);
        botao(111,32,99,16,"Progresso",CARTAO,()->entrar(Aba.PROGRESSO));
        if(n==0) paragrafo("Adicione um recurso e escolha a quantidade. Você pode combinar até dez itens diferentes.",15,66,186,6,CINZA);
        var ids=List.copyOf(lista.keySet());
        for(int i=paginaLista*5;i<Math.min(n,paginaLista*5+5);i++) {
            String id=ids.get(i), nome=dados.getAsJsonObject("recursos").get(id).getAsString();
            int b=52+(i%5)*20;
            botao(10,b,170,18,nome+"  ×"+lista.get(id),CARTAO,
                ()->quantidade(nome,lista.get(id),1,4096,v->lista.put(id,v)));
            botao(183,b,27,18,"x",0xff673e3c,()->lista.remove(id));
        }
        pagina(153,paginaLista,(n+4)/5,v->paginaLista=v);
        opcao(0,174,23,"+ Item",false,()->{
            if (lista.size()>=10) informar("A lista já tem dez itens.");
            else { folha=0; entrar(Aba.CATALOGO); }
        });
        opcao(1,174,23,"Enviar lista",true,()->{
            if (lista.isEmpty()) { informar("Adicione um item."); return; }
            if (sim("ocupado")) { informar("Já há trabalho em andamento."); return; }
            enviar("lista "+lista.entrySet().stream().map(e->e.getKey()+":"+e.getValue()).collect(Collectors.joining(",")));
            paginaColeta=0;
            entrar(Aba.PROGRESSO);
        });
    }
    private void catalogo() {
        var rec=dados.getAsJsonObject("recursos");
        String filtro=normalizar(buscaCatalogo.strip());
        var filtradas=new ArrayList<String>();
        for (var id:rec.keySet()) {
            var nome=rec.get(id).getAsString();
            if (filtro.isEmpty() || normalizar(nome).contains(filtro)
                || normalizar(id).contains(filtro)) filtradas.add(id);
        }
        caixa(10,33,200,19,CARTAO);
        frase(cabe(buscaCatalogo.isEmpty()?"Pesquisar em português...":buscaCatalogo,158),15,39,CINZA);
        botao(178,35,30,15,"x",CARTAO,()->{buscaCatalogo="";folha=0;});
        folha=Math.min(folha,Math.max(0,(filtradas.size()-1)/8));
        for (int i=folha*8;i<Math.min(filtradas.size(),folha*8+8);i++) {
            String id=filtradas.get(i),nome=rec.get(id).getAsString();
            opcao(i%8,55,22,nome,lista.containsKey(id),()-> {
                voltar();
                quantidade(nome,lista.getOrDefault(id,16),1,4096,v->{
                    lista.put(id,v);
                    paginaLista=List.copyOf(lista.keySet()).indexOf(id)/5;
                });
            });
        }
        if (filtradas.isEmpty()) paragrafo("Nenhum recurso encontrado.",12,114,196,3,OURO);
        pagina(175,folha,(filtradas.size()+7)/8,v->folha=v);
    }
    private void progresso() {
        JsonArray linhas=dados.getAsJsonArray("linhas");
        if (linhas.isEmpty()) {
            paragrafo("Ainda não há uma lista de coleta. Use Pedidos para escolher os recursos.",12,52,196,6,CINZA);
            largo(146,"Montar pedido",()->entrar(Aba.LISTA));
            return;
        }
        centro("Última lista • coletado / pedido",110,36,AZUL);
        int total=(linhas.size()+4)/5;
        paginaColeta=Math.min(paginaColeta,total-1);
        for (int i=paginaColeta*5;i<Math.min(linhas.size(),paginaColeta*5+5);i++) {
            var l=linhas.get(i).getAsJsonObject();
            int b=51+i%5*24, feito=l.get("coletado").getAsInt(), pedido=l.get("pedido").getAsInt();
            int falta=l.get("falta").getAsInt();
            frase(cabe(l.get("nome").getAsString(),88),12,b,TEXTO);
            frase(feito+"/"+pedido,102,b,CINZA);
            frase(falta==0?"OK":"-"+falta,174,b,falta==0?VERDE:OURO);
            ret(12,b+12,196,3,CARTAO);
            ret(12,b+12,Math.min(196,feito*196/pedido),3,VERDE);
        }
        if(total>1) pagina(173,paginaColeta,total,v->paginaColeta=v);
        else centro("Em amarelo, o que falta coletar",110,178,CINZA);
    }
    private void madeira() {
        int i=0;
        for (var op:dados.getAsJsonObject("madeiras").entrySet()) {
            String id=op.getKey();
            opcao(i++,34,23,op.getValue().getAsString(),id.equals(madeira),()->madeira=id);
        }
        botao(10,150,200,20,"Troncos • "+quantidade,CARTAO,()->quantidade("Troncos",quantidade,1,4096,v->quantidade=v));
        largo(174,"Buscar madeira",()->enviar("madeira "+madeira+" "+quantidade));
    }
    private void chunk() {
        centro("Sua chunk  "+numero("cx")+"  "+numero("cz")+"   •   Y "+numero("y"),110,35,CINZA);
        botao(10,48,200,18,"Selecionar onde estou",CARTAO,()->{
            cx=numero("cx");cz=numero("cz");enviar("aqui");
        });
        opcao(0,69,22,"X  "+cx,false,()->quantidade("Chunk X",cx,-1875000,1874999,v->cx=v));
        opcao(1,69,22,"Z  "+cz,false,()->quantidade("Chunk Z",cz,-1875000,1874999,v->cz=v));
        botao(10,91,200,19,"Selecionar por X e Z",CARTAO,()->enviar("selecionar "+cx+" "+cz));
        botao(10,113,200,19,"Y final  "+fundo,CARTAO,()->quantidade("Y final",fundo,numero("min"),numero("max"),v->fundo=v));
        paragrafo(dados.has("selecao")?texto("selecao"):"Selecione uma chunk.",12,136,196,3,AZUL);
        largo(174,"Escavar área selecionada",()->{
            if (!dados.has("selecao")) { informar("Escolha uma chunk antes de escavar."); return; }
            confirmar(texto("selecao")+" até Y "+fundo+". Isso remove construções. Iniciar?",
                "iniciar "+numero("x")+" "+numero("z")+" "+fundo);
        });
    }

    private void oficina() {
        String[] ferramentas={"Picareta","Machado","Pá","Enxada"},tipos={"PICARETA","MACHADO","PA","ENXADA"};
        String[] materiais={"Pedra","Madeira","Cobre","Ferro","Diamante"};
        for (int i=0;i<tipos.length;i++) {
            var t=tipos[i];
            opcao(i,34,22,ferramentas[i],tipo.equals(t),()->tipo=t);
        }
        ret(10,80,200,1,0xff355058);
        for (int i=0;i<materiais.length;i++) {
            var m=materiais[i].toUpperCase(Locale.ROOT);
            opcao(i,86,22,materiais[i],material.equals(m),()->material=m);
        }
        botao(111,130,99,19,"Dar machado",CARTAO,()->enviar("machado"));
        centro("Para dar, segure na outra mão",110,157,CINZA);
        largo(174,"Fabricar",()->enviar("fabricar "+tipo+" "+material));
    }

    private void teclado() {
        centro(cabe(rotulo,198),110,36,AZUL);
        caixa(10,49,200,21,CARTAO);
        centro(valor.isEmpty()?"_":valor,110,55,substituir?OURO:TEXTO);
        for (int i=0;i<12;i++) {
            String digito=i<9?""+(i+1):i==9?"+/-":i==10?"0":"<";
            botao(10+i%3*67,74+i/3*21,65,19,digito,CARTAO,()->digitar(digito));
        }
        centro(min+" a "+max,110,160,CINZA);
        largo(174,"OK",()->digitar("OK"));
    }
    private void digitar(String s) {
        if (s.equals("OK")) {
            try {
                int v=Integer.parseInt(valor);
                if (v>=min && v<=max) { aplicar.accept(v); voltar(); return; }
            } catch (NumberFormatException ignorada) {}
            informar("Escolha um número entre "+min+" e "+max+".");
            return;
        }
        if (s.equals("<")) valor=substituir || valor.isEmpty()?"":valor.substring(0,valor.length()-1);
        else if (s.equals("+/-")) {
            if (min<0) valor=valor.startsWith("-")?valor.substring(1):"-"+(substituir?"":valor);
        } else {
            if (substituir || valor.equals("0")) valor="";
            if (valor.length()<8) valor+=s;
        }
        substituir=false;
    }
}
