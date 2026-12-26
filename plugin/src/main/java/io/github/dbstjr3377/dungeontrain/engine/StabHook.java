package io.github.dbstjr3377.dungeontrain.engine;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.entity.Player;

/**
 * 왼클릭 공격 감지. 26.3 클라이언트는 PIERCING_WEAPON을 든 채 왼클릭하면 STAB 패킷만 보내는데 이에 맞는
 * Paper 이벤트가 없어서 채널에 핸들러를 끼운다. paper-api에는 netty가 없으므로 리플렉션과 Proxy로 만든다.
 */
final class StabHook {
    private static final String NAME = "dungeontrain_stab";

    private final Class<?> packetType;
    private final Method getAction;
    private final Object stab;
    private final Class<?> handlerType;
    private final Class<?> pipelineType;
    /** ChannelInboundHandler의 메서드 이름 → 다음 핸들러로 넘기는 ChannelHandlerContext의 fire 메서드. */
    private final Map<String, Method> forward = new HashMap<>();

    StabHook() throws ReflectiveOperationException {
        packetType = Class.forName("net.minecraft.network.protocol.game.ServerboundPlayerActionPacket");
        getAction = packetType.getMethod("getAction");
        Object found = null;
        for (Object a : getAction.getReturnType().getEnumConstants()) if (((Enum<?>) a).name().equals("STAB")) found = a;
        if (found == null) throw new NoSuchFieldException("STAB");
        stab = found;
        handlerType = Class.forName("io.netty.channel.ChannelInboundHandler");
        pipelineType = Class.forName("io.netty.channel.ChannelPipeline");
        Class<?> ctx = Class.forName("io.netty.channel.ChannelHandlerContext");
        for (Method m : handlerType.getMethods()) {
            String n = m.getName();
            if (n.equals("handlerAdded") || n.equals("handlerRemoved")) continue;
            Class<?>[] args = m.getParameterTypes();
            Class<?>[] rest = java.util.Arrays.copyOfRange(args, 1, args.length);
            forward.put(n, ctx.getMethod("fire" + Character.toUpperCase(n.charAt(0)) + n.substring(1), rest));
        }
    }

    /** onStab은 netty 스레드에서 불린다. */
    void inject(Player p, Runnable onStab) throws ReflectiveOperationException {
        Object handle = p.getClass().getMethod("getHandle").invoke(p);
        Object listener = handle.getClass().getField("connection").get(handle);
        Object connection = listener.getClass().getField("connection").get(listener);
        Object channel = connection.getClass().getField("channel").get(connection);
        attach(Class.forName("io.netty.channel.Channel").getMethod("pipeline").invoke(channel), onStab);
    }

    void attach(Object pipeline, Runnable onStab) throws ReflectiveOperationException {
        if (pipelineType.getMethod("get", String.class).invoke(pipeline, NAME) != null)
            pipelineType.getMethod("remove", String.class).invoke(pipeline, NAME);
        pipelineType.getMethod("addBefore", String.class, String.class, Class.forName("io.netty.channel.ChannelHandler"))
                .invoke(pipeline, "packet_handler", NAME, handler(onStab));
    }

    private Object handler(Runnable onStab) {
        return Proxy.newProxyInstance(handlerType.getClassLoader(), new Class<?>[] {handlerType}, (self, m, args) -> {
            switch (m.getName()) {
                case "hashCode": return System.identityHashCode(self);
                case "equals": return self == args[0];
                case "toString": return NAME;
                case "channelRead":
                    if (packetType.isInstance(args[1]) && getAction.invoke(args[1]) == stab) onStab.run();
                    break;
                default:
            }
            Method next = forward.get(m.getName());
            if (next == null) return null; // handlerAdded, handlerRemoved
            try {
                next.invoke(args[0], java.util.Arrays.copyOfRange(args, 1, args.length));
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
            return null;
        });
    }
}
