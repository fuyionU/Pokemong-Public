package arena.server;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** 独立 TCP 服务。每条连接读写分离，房间状态只由 game 线程修改。 */
public final class ServerMain implements AutoCloseable {
    private final ServerSocket listener;
    private final Set<Peer> peers = ConcurrentHashMap.newKeySet();
    private final Map<String, Station> stations = new HashMap<>();
    private final Map<String, Room> rooms = new HashMap<>();
    private final ScheduledExecutorService game = Executors.newSingleThreadScheduledExecutor();
    private final Random random = new Random();

    public ServerMain(InetAddress bind, int port) throws IOException {
        listener = new ServerSocket(port, 50, bind);
        game.scheduleAtFixedRate(() -> rooms.values().forEach(r -> r.expire(System.nanoTime())),
                200, 200, TimeUnit.MILLISECONDS);
        game.scheduleAtFixedRate(() -> {
            long now=System.nanoTime();
            for(var station:stations.values()){
                try{station.tick(now);}
                catch(RuntimeException ex){ex.printStackTrace();}
            }
        },50,50,TimeUnit.MILLISECONDS);
        game.scheduleAtFixedRate(() -> peers.forEach(p -> p.send("PING")), 5, 5, TimeUnit.SECONDS);
    }
    public int port() { return listener.getLocalPort(); }
    public void serve() throws IOException {
        while (!listener.isClosed()) {
            try {
                Socket socket = listener.accept();
                if (peers.size() >= 64) { socket.close(); continue; }
                socket.setTcpNoDelay(true);
                socket.setSoTimeout(18_000);
                Peer peer = new Peer(socket);
                peers.add(peer);
                new Thread(peer::writeLoop, "tcp-write").start();
                new Thread(peer::readLoop, "tcp-read").start();
            } catch (SocketException e) {
                if (!listener.isClosed()) throw e;
            }
        }
    }
    @Override public void close() throws IOException {
        listener.close();
        peers.forEach(Peer::stop);
        game.shutdown();
    }

    private String newCode(){
        String code;
        do {code=String.valueOf(10000+random.nextInt(90000));}
        while(rooms.containsKey(code)||stations.containsKey(code));
        return code;
    }

    private final class Peer {
        final Socket socket;
        final BlockingQueue<String> outbox = new ArrayBlockingQueue<>(64);
        final AtomicBoolean closed = new AtomicBoolean();
        Station station;
        Station.Guest guest;
        String stationCode;
        Room room;
        Player player;

        Peer(Socket socket) { this.socket = socket; }
        void send(String frame) {
            if (!closed.get() && !outbox.offer(frame)) stop();
        }
        void readLoop() {
            try (var in = new DataInputStream(new BufferedInputStream(socket.getInputStream()))) {
                while (!closed.get()) {
                    String frame = in.readUTF();
                    // 满队的六组招式、性格和努力值可能超过 256 字符。
                    if (frame.length() > (frame.startsWith("TEAM\t")?768:256)) break;
                    if (!frame.equals("PONG")) {
                        // 每条连接最多等待一条指令。慢读和慢写都不占用游戏线程。
                        game.submit(() -> handle(frame)).get();
                    }
                }
            } catch (IOException | CancellationException | RejectedExecutionException ignored) {
            } catch (InterruptedException e) { Thread.currentThread().interrupt();
            } catch (ExecutionException e) { e.getCause().printStackTrace();
            } finally { stop(); }
        }
        void writeLoop() {
            try (var out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()))) {
                while (!closed.get()) {
                    String frame = outbox.take();
                    if (frame.isEmpty()) break;
                    out.writeUTF(frame);
                    out.flush();
                }
            } catch (IOException ignored) {
            } catch (InterruptedException e) { Thread.currentThread().interrupt();
            } finally { stop(); }
        }
        void handle(String frame) {
            if (closed.get()) return;
            String[] a = frame.split("\t", -1);
            try {
                if(station!=null){station.command(guest,a);return;}
                if(a.length==3&&a[0].equals("STATION")){
                    boolean create=a[2].equals("NEW");
                    stationCode=create?newCode():a[2];
                    Station target=create?new Station(stationCode,System::nanoTime):stations.get(stationCode);
                    if(target==null)throw new IllegalArgumentException("找不到联机大厅，请核对五位房号");
                    guest=target.join(a[1],this::send);
                    station=target;
                    stations.put(stationCode,station);
                    return;
                }
                if (room != null) { room.command(player, a); return; }
                if ((a.length != 3 && !(a.length==4&&a[0].equals("CREATE"))) || !a[1].matches("[\\p{L}\\p{N}_-]{1,8}"))
                    throw new IllegalArgumentException("昵称限 1–8 个汉字、字母、数字、下划线或短横线");
                Room target;
                if (a[0].equals("CREATE")) {
                    String code=newCode();
                    target = new Room(code, Integer.parseInt(a[2]));
                    if(a.length==4){
                        var format=arena.model.Format.parse(a[3]);
                        if(!format.fits(target.trainers.length))throw new IllegalArgumentException("赛制与房间人数不符");
                        target.series.format=format;
                    }
                } else if (a[0].equals("JOIN")) {
                    target = rooms.get(a[2]);
                    if (target == null) throw new IllegalArgumentException("房间不存在，请检查五位房号");
                } else throw new IllegalArgumentException("请先创建或加入房间");
                player = new Player(a[1], this::send);
                target.join(player);
                room = target;
                rooms.put(room.code, room);
                System.out.println("房间 " + room.code + " 加入 " + player.name);
            } catch (NumberFormatException e) { send("ERROR\t数字参数有误");
            } catch (IllegalArgumentException e) { send("ERROR\t" + e.getMessage()); }
        }
        void stop() {
            if (!closed.compareAndSet(false, true)) return;
            try { socket.close(); } catch (IOException ignored) {}
            outbox.clear();
            outbox.offer("");
            peers.remove(this);
            try {
                game.execute(() -> {
                    if(station!=null){
                        station.leave(guest);
                        if(station.empty())stations.remove(stationCode);
                        return;
                    }
                    if (room == null) return;
                    room.leave(player);
                    if (room.empty()) rooms.remove(room.code);
                });
            } catch (RejectedExecutionException ignored) { /* 服务关闭 */ }
        }
    }
    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 24680;
        InetAddress bind = args.length > 1 ? InetAddress.getByName(args[1]) : null;
        try (ServerMain server = new ServerMain(bind, port)) {
            System.out.println(arena.model.State.GAME_NAME+" "+arena.model.State.VERSION+" TCP 服务已启动，端口 " + server.port());
            System.out.println("本机连接 127.0.0.1");
            if (bind == null) {
                for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                    if (!nic.isUp() || nic.isLoopback()) continue;
                    for (InetAddress ip : Collections.list(nic.getInetAddresses()))
                        if (ip instanceof Inet4Address && ip.isSiteLocalAddress())
                            System.out.println("局域网地址 " + nic.getName() + "  " + ip.getHostAddress());
                }
            } else System.out.println("绑定 " + bind.getHostAddress());
            server.serve();
        }
    }
}
