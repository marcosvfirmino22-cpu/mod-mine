package dev.marcos.bot;

import com.mojang.serialization.Codec;
import java.util.UUID;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** A tela conversa diretamente com o servidor Fabric. Nenhuma conexão HTTP é necessária. */
public final class Celular {
    private static Identifier id(String nome) { return Identifier.fromNamespaceAndPath("botmod",nome); }
    private static final ResourceKey<Item> CHAVE=ResourceKey.create(Registries.ITEM,id("celular"));
    public static final Item ITEM=new Item(new Item.Properties().setId(CHAVE).stacksTo(1));
    private static final AttachmentType<Boolean> RECEBEU=AttachmentRegistry.create(id("recebeu_celular"),
        b->b.persistent(Codec.BOOL).copyOnDeath());
    private static final Map<UUID,Long> ultimo=new HashMap<>();

    public record Comando(String acao) implements CustomPacketPayload {
        public static final Type<Comando> TIPO=new Type<>(Celular.id("acao"));
        @Override public Type<Comando> type() { return TIPO; }
    }
    public record Resposta(boolean abrir,String estado) implements CustomPacketPayload {
        public static final Type<Resposta> TIPO=new Type<>(Celular.id("tela"));
        @Override public Type<Resposta> type() { return TIPO; }
    }

    static void registrar() {
        Registry.register(BuiltInRegistries.ITEM,CHAVE,ITEM);
        PayloadTypeRegistry.serverboundPlay().register(Comando.TIPO,
            StreamCodec.composite(ByteBufCodecs.stringUtf8(512),Comando::acao,Comando::new));
        PayloadTypeRegistry.clientboundPlay().register(Resposta.TIPO,
            StreamCodec.composite(ByteBufCodecs.BOOL,Resposta::abrir,ByteBufCodecs.stringUtf8(65535),Resposta::estado,Resposta::new));
        ServerPlayNetworking.registerGlobalReceiver(Comando.TIPO,(pacote,ctx)-> {
            var p=ctx.player();
            if (!podeUsar(p) || pacote.acao().length()>512) return;
            long agora=p.level().getGameTime();
            if (ultimo.getOrDefault(p.getUUID(),-1L)==agora && pacote.acao().equals("estado")) return;
            ultimo.put(p.getUUID(),agora);
            ServerPlayNetworking.send(p,new Resposta(false,Painel.responder(p,pacote.acao())));
        });
        ServerPlayConnectionEvents.JOIN.register((conexao,envio,server)-> {
            var p=conexao.getPlayer();
            if (!Boolean.TRUE.equals(p.getAttached(RECEBEU)))
                p.sendSystemMessage(Component.literal(entregar(p)));
        });
        ServerPlayConnectionEvents.DISCONNECT.register((conexao,server)->ultimo.remove(conexao.getPlayer().getUUID()));
        UseItemCallback.EVENT.register((p,n,mao)->usar(p,mao));
        UseBlockCallback.EVENT.register((p,n,mao,alvo)->usar(p,mao));
        UseEntityCallback.EVENT.register((p,n,mao,entidade,alvo)->usar(p,mao));
    }

    static String entregar(ServerPlayer p) {
        if (p.getInventory().contains(s->s.is(ITEM))) {
            p.setAttached(RECEBEU,true);
            return "Você já tem o Celular do Ajudante. Segure-o e clique com o botão direito.";
        }
        if (!p.getInventory().add(new ItemStack(ITEM)))
            return "Libere um espaço na mochila e use /bot celular.";
        p.setAttached(RECEBEU,true);
        return "Celular do Ajudante recebido. Segure o celular e clique com o botão direito.";
    }
    static boolean podeUsar(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && p.containerMenu==p.inventoryMenu
            && (p.getMainHandItem().is(ITEM) || p.getOffhandItem().is(ITEM));
    }
    private static InteractionResult usar(Player p,InteractionHand mao) {
        if (!p.getItemInHand(mao).is(ITEM) || p.isSpectator()) return InteractionResult.PASS;
        if (p instanceof ServerPlayer jogador && podeUsar(jogador))
            ServerPlayNetworking.send(jogador,new Resposta(true,Painel.responder(jogador,"estado")));
        return InteractionResult.SUCCESS;
    }
}
