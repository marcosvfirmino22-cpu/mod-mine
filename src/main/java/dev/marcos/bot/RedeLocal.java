package dev.marcos.bot;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;

/** Uma rede, um dono, um aparelho por sessão. Não inicia com o jogo. */
final class RedeLocal implements AutoCloseable {
    private final HttpServer http;
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final Inet4Address endereco;
    private final int prefixo;
    private final Function<String,CompletableFuture<String>> atender;
    private final SecureRandom aleatorio = new SecureRandom();
    private final long inicio=System.nanoTime();
    private long ultimo=inicio;
    private int erros;
    private String segredo;
    private InetAddress aparelho;
    final String codigo;
    final String host;
    private final byte[] pagina;

    static List<InterfaceAddress> redes() throws SocketException {
        var redes = new ArrayList<InterfaceAddress>();
        for (var rede:Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!rede.isUp() || rede.isLoopback() || rede.isVirtual() || rede.isPointToPoint()) continue;
            for (var i:rede.getInterfaceAddresses())
                if (i.getAddress() instanceof Inet4Address a && a.isSiteLocalAddress()
                        && i.getNetworkPrefixLength()>=8 && i.getNetworkPrefixLength()<=30) redes.add(i);
        }
        return redes;
    }

    RedeLocal(Inet4Address endereco,int prefixo,int porta,Function<String,CompletableFuture<String>> atender) throws IOException {
        if (!(endereco.isSiteLocalAddress() || endereco.isLoopbackAddress()) || prefixo<8 || prefixo>32)
            throw new IllegalArgumentException("Rede não privada");
        this.endereco=endereco;
        this.prefixo=prefixo;
        this.atender=atender;
        try (var arq=RedeLocal.class.getResourceAsStream("/botmod/painel.html")) {
            if (arq==null) throw new IOException("Página ausente");
            pagina=arq.readAllBytes();
        }
        codigo=String.format(Locale.ROOT,"%08d",aleatorio.nextInt(100000000));
        http=HttpServer.create(new InetSocketAddress(endereco,porta),8);
        host=endereco.getHostAddress()+":"+http.getAddress().getPort();
        http.createContext("/",this::tratar);
        http.setExecutor(executor);
        http.start();
    }

    private static int ip(InetAddress a) { return java.nio.ByteBuffer.wrap(a.getAddress()).getInt(); }
    boolean local(InetAddress a) {
        return a instanceof Inet4Address && (a.isSiteLocalAddress() || a.isLoopbackAddress())
            && ((ip(a)^ip(endereco)) >>> (32-prefixo))==0;
    }

    synchronized boolean expirou() {
        return System.nanoTime()-inicio>TimeUnit.HOURS.toNanos(8)
            || System.nanoTime()-ultimo>TimeUnit.MINUTES.toNanos(segredo==null?3:30) || erros>=5;
    }
    private synchronized String parear(InetAddress origem,String pin) {
        if (expirou() || segredo!=null) return null;
        if (!codigo.equals(pin)) { erros++; return null; }
        byte[] dados=new byte[32];
        aleatorio.nextBytes(dados);
        segredo=Base64.getUrlEncoder().withoutPadding().encodeToString(dados);
        aparelho=origem;
        ultimo=System.nanoTime();
        return segredo;
    }
    private synchronized boolean autorizado(InetAddress origem,String chave) {
        if (expirou() || segredo==null || !origem.equals(aparelho) || !("Bearer "+segredo).equals(chave)) return false;
        ultimo=System.nanoTime();
        return true;
    }
    private static void resposta(HttpExchange e,int status,String tipo,byte[] dados) throws IOException {
        var h=e.getResponseHeaders();
        h.set("Content-Type",tipo+"; charset=utf-8");
        h.set("Cache-Control","no-store");
        h.set("X-Content-Type-Options","nosniff");
        h.set("Referrer-Policy","no-referrer");
        h.set("Content-Security-Policy","default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'");
        e.sendResponseHeaders(status,dados.length);
        e.getResponseBody().write(dados);
    }
    private static void negar(HttpExchange e,int status) throws IOException { e.sendResponseHeaders(status,-1); }

    private void tratar(HttpExchange e) throws IOException {
        try (e) {
            var h=e.getRequestHeaders();
            var ip=e.getRemoteAddress().getAddress();
            var caminho=e.getRequestURI().toString();
            if (!local(ip) || !host.equals(h.getFirst("Host"))) { negar(e,403); return; }
            if (caminho.equals("/") && e.getRequestMethod().equals("GET")) {
                resposta(e,200,"text/html",pagina);
                return;
            }
            if (!e.getRequestMethod().equals("POST") || !("http://"+host).equals(h.getFirst("Origin"))
                    || !"1".equals(h.getFirst("X-Ajudante"))) { negar(e,403); return; }
            if (!caminho.equals("/parear") && !caminho.equals("/bot")) { negar(e,404); return; }
            if (caminho.equals("/bot") && !autorizado(ip,h.getFirst("Authorization"))) { negar(e,401); return; }
            var bytes=e.getRequestBody().readNBytes(513);
            if (bytes.length>512) { negar(e,413); return; }
            String texto=new String(bytes,StandardCharsets.UTF_8);
            if (caminho.equals("/parear")) {
                String chave=parear(ip,texto);
                if (chave==null) { negar(e,401); return; }
                resposta(e,200,"text/plain",chave.getBytes(StandardCharsets.UTF_8));
                return;
            }
            var tarefa=atender.apply(texto);
            String json;
            try { json=tarefa.get(4,TimeUnit.SECONDS); }
            catch (Exception ex) { tarefa.cancel(false); negar(e,503); return; }
            resposta(e,200,"application/json",json.getBytes(StandardCharsets.UTF_8));
        }
    }
    @Override public void close() {
        http.stop(0);
        executor.shutdownNow();
    }
}
