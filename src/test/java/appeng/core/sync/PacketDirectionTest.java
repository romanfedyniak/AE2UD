package appeng.core.sync;

import appeng.core.sync.AppEngPacketHandlerBase.PacketTypes;
import appeng.core.sync.packets.PacketNetworkVisualiser;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraftforge.fml.relauncher.Side;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The server refuses a packet only it ever sends, before the packet's constructor reads a byte. */
class PacketDirectionTest {

    private static ByteBuf emptyPicture() {
        final ByteBuf body = Unpooled.buffer();
        body.writeInt(0);
        return body;
    }

    @Test
    void theServerRefusesAClientBoundPacketUnread() {
        final ByteBuf body = emptyPicture();
        assertThrows(IllegalArgumentException.class,
                () -> PacketTypes.PACKET_NETWORK_VISUALISER.parsePacket(body, Side.SERVER));
        assertEquals(4, body.readableBytes());
    }

    @Test
    void theClientReadsIt() throws ReflectiveOperationException {
        assertInstanceOf(PacketNetworkVisualiser.class,
                PacketTypes.PACKET_NETWORK_VISUALISER.parsePacket(emptyPicture(), Side.CLIENT));
    }
}
