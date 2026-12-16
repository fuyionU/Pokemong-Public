package arena.client;

import arena.model.State;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.SwingUtilities;

/** 收发均在后台进行。所有回调都回到 Swing 的事件分派线程。 */
final class Connection {
    interface View {
        void update(Connection source, State state);
        default void station(Connection source,String frame){}
        void error(Connection source, String text, boolean fatal);
    }
    private final View view;
    private final Socket socket = new Socket();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final BlockingQueue<String> queue = new ArrayBlockingQueue<>(32);

    Connection(View view) { this.view = view; }
    void connect(String host, int port, String hello) {
        new Thread(() -> {
            try {
                socket.connect(new InetSocketAddress(host, port), 4000);
                socket.setSoTimeout(18000);
                socket.setTcpNoDelay(true);
                var in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
                send(hello);
                new Thread(this::writeLoop, "server-write").start();
                while (!closed.get()) {
                    String msg = in.readUTF();
                    if (msg.equals("PING")) send("PONG");
                    else if(msg.startsWith("MAP1\t")||msg.startsWith("PAIRED\t")||msg.equals("RETURNED"))
                        SwingUtilities.invokeLater(()->view.station(this,msg));
                    else if (msg.startsWith("ERROR\t"))
                        SwingUtilities.invokeLater(() -> view.error(this, msg.substring(6), false));
                    else {
                        State state;
                        try {
                            state = State.decode(msg);
                        } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
                            fail("对战数据不兼容，请让服务器和所有玩家使用同一版游戏");
                            return;
                        }
                        SwingUtilities.invokeLater(() -> view.update(this, state));
                    }
                }
            } catch (IOException | RuntimeException e) {
                fail("无法连接或连接已断开，请检查服务器地址和端口");
            }
        }, "server-read").start();
    }
    private void writeLoop() {
        try (var out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()))) {
            while (!closed.get()) {
                String line = queue.take();
                if (line.isEmpty()) break;
                out.writeUTF(line);
                out.flush();
            }
        } catch (InterruptedException e) { Thread.currentThread().interrupt();
        } catch (IOException e) { fail("发送失败，请重新连接"); }
    }
    void send(String line) {
        if (!closed.get() && !queue.offer(line)) fail("发送队列已满，请重新连接");
    }
    void close() { fail(null); }
    private void fail(String text) {
        if (!closed.compareAndSet(false, true)) return;
        try { socket.close(); } catch (IOException ignored) {}
        queue.clear();
        queue.offer("");
        if (text != null) SwingUtilities.invokeLater(() -> view.error(this, text, true));
    }
}
