package dev.marcos.bot;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** Reservas transitórias do servidor. Não grava /forceload nem altera a distância do cliente. */
final class Regioes {
    private static final TicketType TRABALHO = new TicketType(120,
        TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION);
    private static final TicketType CONSULTA = new TicketType(100, TicketType.FLAG_LOADING);
    private static final Map<Reserva,Integer> USOS = new HashMap<>();
    private Reserva corpo, consulta;

    static void registrar() {
        Registry.register(BuiltInRegistries.TICKET_TYPE, Identifier.fromNamespaceAndPath("botmod","trabalho"), TRABALHO);
        Registry.register(BuiltInRegistries.TICKET_TYPE, Identifier.fromNamespaceAndPath("botmod","consulta"), CONSULTA);
    }
    private record Reserva(ServerLevel mundo, ChunkPos pos, TicketType tipo, int raio) {
        void renovar() { mundo.getChunkSource().addTicketWithRadius(tipo,pos,raio); }
        void retirar() { mundo.getChunkSource().removeTicketWithRadius(tipo,pos,raio); }
    }

    // Reservas na mesma chunk são compartilhadas pelo jogo. Só o último usuário remove.
    private static Reserva trocar(Reserva anterior, Reserva proxima) {
        if (java.util.Objects.equals(anterior,proxima)) {
            if (proxima!=null && proxima.mundo.getGameTime()%30==0) proxima.renovar();
            return anterior;
        }
        if (proxima!=null) {
            USOS.merge(proxima,1,Integer::sum);
            proxima.renovar();
        }
        if (anterior!=null && USOS.computeIfPresent(anterior,(k,n)->n==1?null:n-1)==null)
            anterior.retirar();
        return proxima;
    }
    void acompanhar(ServerLevel mundo,BlockPos pes) {
        corpo=trocar(corpo,new Reserva(mundo,new ChunkPos(pes.getX()>>4,pes.getZ()>>4),TRABALHO,3));
    }
    boolean consultar(ServerLevel mundo,ChunkPos pos) {
        var fonte=mundo.getChunkSource();
        boolean pronto=true;
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++)
            if (fonte.getChunkNow(pos.x()+x,pos.z()+z)==null) pronto=false;
        // Só uma vizinhança de consulta por ajudante. Aguarde a geração assíncrona.
        if (!pronto || (consulta!=null && consulta.pos.equals(pos)))
            consulta=trocar(consulta,new Reserva(mundo,pos,CONSULTA,1));
        else dispensarConsulta();
        return pronto;
    }
    void dispensarConsulta() { consulta=trocar(consulta,null); }
    void liberar() { dispensarConsulta(); corpo=trocar(corpo,null); }
    int ativas() { return (corpo==null?0:1)+(consulta==null?0:1); }
    static void encerrar() {
        for (var r:USOS.keySet()) r.retirar();
        USOS.clear();
    }
}
