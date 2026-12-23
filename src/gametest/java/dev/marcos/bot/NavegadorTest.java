package dev.marcos.bot;

import java.net.*;
import java.net.http.*;
import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import com.google.gson.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/** Rede real por loopback, Chrome móvel do executor e o menu real de um jogador simulado. */
public class NavegadorTest {
    @GameTest(maxTicks=100000)
    public void painelNoChrome(GameTestHelper t) throws Exception {
        var p=(ServerPlayer)t.makeMockServerPlayer(GameType.SURVIVAL);
        p.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(t.getLevel().getServer(),
            new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),p,
            net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(),false));
        var pos=t.absolutePos(new BlockPos(2,1,2));
        p.snapTo(pos.getX()+0.5,pos.getY(),pos.getZ()+0.5,0,0);
        var fila=new ConcurrentLinkedQueue<Runnable>();
        var aberto=new AtomicBoolean();
        var rede=new RedeLocal((Inet4Address)InetAddress.getByName("127.0.0.1"),32,0,acao->{
            var resposta=new CompletableFuture<String>();
            fila.add(()->{
                try {
                    if (acao.equals("chamar")) {
                        BotMod.executar(p,"chamar");
                        BotMod.atual(p).bolsa.setItem(6,new ItemStack(Items.BREAD,5));
                        resposta.complete(Painel.responder(p,"estado"));
                    } else resposta.complete(Painel.responder(p,acao));
                    if (p.containerMenu instanceof MenuBot) aberto.set(true);
                } catch (Throwable e) { resposta.completeExceptionally(e); }
            });
            return resposta;
        });
        boolean noCi="true".equals(System.getenv("GITHUB_ACTIONS"));
        var fim=new CompletableFuture<String>();
        Thread.ofPlatform().daemon().start(()->{
            try (rede; var cliente=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()) {
                String url="http://"+rede.host;
                checar(cliente,url,"/bot","estado",url,401);
                checar(cliente,url,"/parear",rede.codigo,"https://outro.example",403);
                checar(cliente,url,"/console","teste",url,404);
                checar(cliente,url,"/parear","errado",url,401);
                if (noCi) {
                    testarChrome(cliente,url,rede.codigo);
                    checar(cliente,url,"/parear",rede.codigo,url,401);
                } else checar(cliente,url,"/parear",rede.codigo,url,200);
                fim.complete("");
            } catch (Throwable e) { fim.complete(e.toString()); }
        });
        t.onEachTick(()->{
            while(!fila.isEmpty()) fila.remove().run();
            if (!fim.isDone()) return;
            String erro=fim.join();
            var bot=BotMod.atual(p);
            boolean passou=!noCi || (aberto.get() && bot!=null && bot.aparencia()==Aparencia.VACA
                && bot.pedido!=null && bot.pedido.linhas.size()==10 && bot.pedido.linhas.get(3).quantidade==47);
            if (bot!=null) Painel.responder(p,"remover");
            t.assertTrue(erro.isEmpty(),"Falha no painel • "+erro);
            t.assertTrue(passou,"O navegador não acionou a aparência, as dez linhas ou a mochila no mundo.");
            if (noCi) System.out.println("PAINEL_OK Chrome móvel 360x780, pareamento, chunk, visual, lista e menu");
            t.succeed();
        });
    }

    private static void checar(HttpClient c,String url,String path,String corpo,String origem,int esperado) throws Exception {
        var r=c.send(HttpRequest.newBuilder(URI.create(url+path)).header("Origin",origem).header("X-Ajudante","1")
            .timeout(Duration.ofSeconds(5)).POST(HttpRequest.BodyPublishers.ofString(corpo)).build(),HttpResponse.BodyHandlers.discarding());
        if(r.statusCode()!=esperado) throw new AssertionError(path+" • HTTP "+r.statusCode());
    }

    private static JsonElement post(HttpClient c,String url,String json) throws Exception {
        var r=c.send(HttpRequest.newBuilder(URI.create(url)).header("Content-Type","application/json")
            .timeout(Duration.ofSeconds(10)).POST(HttpRequest.BodyPublishers.ofString(json)).build(),HttpResponse.BodyHandlers.ofString());
        var valor=JsonParser.parseString(r.body()).getAsJsonObject().get("value");
        if (r.statusCode()!=200) throw new IOException("ChromeDriver • "+valor.toString().substring(0,Math.min(280,valor.toString().length())));
        return valor;
    }

    private static void testarChrome(HttpClient c,String url,String codigo) throws Exception {
        int porta;
        try (var s=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))) { porta=s.getLocalPort(); }
        var proc=new ProcessBuilder("chromedriver","--port="+porta).redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        String base="http://127.0.0.1:"+porta+"/session";
        String sessao=null;
        try {
            for (int i=0;i<60;i++) {
                try (var socket=new Socket("127.0.0.1",porta)) { break; }
                catch (IOException e) { Thread.sleep(60); }
            }
            String config="""
                {"capabilities":{"alwaysMatch":{"browserName":"chrome","goog:chromeOptions":{
                  "args":["--headless=new","--disable-dev-shm-usage","--disable-background-networking","--no-first-run"],
                  "mobileEmulation":{"deviceMetrics":{"width":360,"height":780,"pixelRatio":2,"mobile":true,"touch":true}}
                }}}}
                """;
            sessao=base+"/"+post(c,base,config).getAsJsonObject().get("sessionId").getAsString();
            post(c,sessao+"/url","{\"url\":\""+url+"/\"}");
            String script="""
                const done=arguments[arguments.length-1],pin=arguments[0];
                (async()=>{
                    const esperar=async f=>{for(let i=0;i<120;i++){
                        if(f())return;await new Promise(r=>setTimeout(r,30));
                    } throw Error('Tempo esgotado • '+document.getElementById('msg').textContent)};
                    const click=async s=>{await esperar(()=>!busy);document.querySelector(s).click();await esperar(()=>!busy)};
                    const aba=async id=>{await click('[data-tab="'+id+'"]');
                        if(document.documentElement.scrollWidth>360)throw Error('Largura em '+id)};
                    document.getElementById('pin').value=pin;
                    await click('#pair button');
                    await esperar(()=>!document.getElementById('app').hidden);
                    await click('[data-act=chamar]');
                    await aba('dig');await click('[data-act=aqui]');
                    await esperar(()=>!!data.selecao);
                    await aba('look');await click('[data-skin=VACA]');
                    await aba('collect');
                    for(let i=0;i<9;i++)await click('#add');
                    document.querySelectorAll('#rows input')[3].value='47';
                    await click('#order button.primary');
                    await esperar(()=>document.querySelectorAll('#progress tr').length===10);
                    await aba('bag');
                    if(document.querySelectorAll('#slots div').length!==41 || data.slots[6].qtd!==5)throw Error('Slots');
                    await click('#bag button');
                    done('ok');
                })().catch(e=>done(e.toString()));
                """;
            var requisicao=new JsonObject();
            requisicao.addProperty("script",script);
            var argumentos=new JsonArray();
            argumentos.add(codigo);
            requisicao.add("args",argumentos);
            String r=post(c,sessao+"/execute/async",requisicao.toString()).getAsString();
            if(!r.equals("ok")) throw new AssertionError(r);
        } finally {
            try {
                if(sessao!=null)c.send(HttpRequest.newBuilder(URI.create(sessao)).timeout(Duration.ofSeconds(2)).DELETE().build(),HttpResponse.BodyHandlers.discarding());
            } finally { proc.destroy(); }
        }
    }
}
