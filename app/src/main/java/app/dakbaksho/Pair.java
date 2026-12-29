package app.dakbaksho;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.RouteInfo;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Two phones on one Wi-Fi or hotspot. They find each other, agree on a fresh secret and both show
 * the same six digits, as Bluetooth does. Someone in between would make the digits differ: the new
 * phone fixes its key (by its hash) before it sees the old one's, so nobody can steer the number.
 * The letters leave the old phone only after its owner says that the numbers match.
 */
final class Pair {
    /** Always called on the main thread, and never after close(). */
    interface Events {
        void wifi(boolean on);
        void number(String six);
        void moving();
        void moved(Bag bag);
        void lost();
        void failed(int why);
    }

    private static final String TYPE = "_dakbaksho._tcp";
    private static final int PORT = 47325, MAGIC = 0x444B4231, NONCE = 16;
    private static final int NO = 0, YES = 1;

    private final Context c;
    private final Bag bag;   // null on the new phone
    private final Events events;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final NsdManager nsd;
    private final ConnectivityManager net;
    private final List<Peer> peers = new ArrayList<>();
    private WifiManager.MulticastLock multicast;
    private NsdManager.RegistrationListener registered;
    private NsdManager.DiscoveryListener discovering;
    private ConnectivityManager.NetworkCallback watching;
    private volatile Network wifi;
    private volatile ServerSocket door;
    private volatile Socket line;
    private volatile boolean closed;
    private volatile int answer = -1;

    private static final class Peer {
        final String name;
        final InetAddress host;
        final int port;

        Peer(String name, InetAddress host, int port) {
            this.name = name;
            this.host = host;
            this.port = port;
        }
    }

    /** @param bag what the old phone sends, or null on the new phone */
    Pair(Context context, Bag bag, Events events) {
        c = context.getApplicationContext();
        this.bag = bag;
        this.events = events;
        nsd = c.getSystemService(NsdManager.class);
        net = c.getSystemService(ConnectivityManager.class);
        if (bag == null) watch();
        new Thread(bag != null ? this::old : this::fresh, "pair").start();
    }

    void answer(boolean same) {
        answer = same ? YES : NO;
    }

    void close() {
        closed = true;
        main.removeCallbacksAndMessages(null);
        shut(door);
        shut(line);
        // Each of these throws if it never got going.
        try { if (registered != null) nsd.unregisterService(registered); } catch (IllegalArgumentException e) { }
        try { if (discovering != null) nsd.stopServiceDiscovery(discovering); } catch (IllegalArgumentException e) { }
        try { if (watching != null) net.unregisterNetworkCallback(watching); } catch (IllegalArgumentException e) { }
        if (multicast != null && multicast.isHeld()) multicast.release();
    }

    private static void shut(java.io.Closeable s) {
        try {
            if (s != null) s.close();
        } catch (IOException e) {
            // Closed anyway.
        }
    }

    private void tell(Runnable r) {
        main.post(() -> { if (!closed) r.run(); });
    }

    // ---- Old phone: waits at the door ----

    private void old() {
        byte[] load;
        try {
            load = bag.bytes();
            ServerSocket s;
            try {
                s = new ServerSocket(PORT);
            } catch (IOException taken) {
                s = new ServerSocket(0);
            }
            door = s;
        } catch (IOException e) {
            tell(events::lost);
            return;
        }
        if (closed) {
            shut(door);
            return;
        }
        main.post(this::register);
        while (!closed) {
            boolean shown = false;
            try (Socket s = door.accept()) {
                line = s;
                Secret k = new Secret(s, true);
                answer = -1;
                shown = true;
                tell(() -> events.number(k.six));
                // Waits for the tap, and notices if the new phone goes away meanwhile.
                s.setSoTimeout(250);
                while (answer < 0) {
                    try {
                        k.in.read();
                        throw new IOException("gone");
                    } catch (SocketTimeoutException stillThere) {
                        if (closed) return;
                    }
                }
                k.out.writeByte(answer);
                k.out.flush();
                if (answer == NO) continue;
                tell(events::moving);
                s.setSoTimeout(60000);
                k.send("letters", load);
                k.receive("saved", 64);   // only now are they known to be safe over there
                tell(() -> events.moved(bag));
                return;
            } catch (IOException | GeneralSecurityException e) {
                if (shown) tell(events::lost);
            }
        }
    }

    private void register() {
        if (closed) return;
        NsdServiceInfo i = new NsdServiceInfo();
        i.setServiceName("Dakbaksho");
        i.setServiceType(TYPE);
        i.setPort(door.getLocalPort());
        registered = new NsdManager.RegistrationListener() {
            @Override public void onRegistrationFailed(NsdServiceInfo s, int e) { }
            @Override public void onUnregistrationFailed(NsdServiceInfo s, int e) { }
            @Override public void onServiceRegistered(NsdServiceInfo s) { }
            @Override public void onServiceUnregistered(NsdServiceInfo s) { }
        };
        nsd.registerService(i, NsdManager.PROTOCOL_DNS_SD, registered);
    }

    // ---- New phone: looks for the door ----

    private void watch() {
        watching = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onLinkPropertiesChanged(Network n, LinkProperties p) {
                wifi = n;
                tell(() -> events.wifi(true));
                // On a hotspot, the phone that shares it is the gateway. Some don't answer searches there.
                for (RouteInfo r : p.getRoutes())
                    if (r.isDefaultRoute() && r.getGateway() != null && !r.getGateway().isAnyLocalAddress())
                        add(new Peer("gateway " + r.getGateway(), r.getGateway(), PORT));
            }

            @Override
            public void onLost(Network n) {
                if (!n.equals(wifi)) return;
                wifi = null;
                synchronized (peers) {
                    peers.clear();
                }
                tell(() -> events.wifi(false));
            }
        };
        // A hotspot without internet counts too.
        net.registerNetworkCallback(new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), watching);
        main.postDelayed(() -> { if (wifi == null) events.wifi(false); }, 1200);

        multicast = c.getSystemService(WifiManager.class).createMulticastLock("dakbaksho");
        multicast.setReferenceCounted(false);
        multicast.acquire();
        discovering = new NsdManager.DiscoveryListener() {
            @Override public void onServiceFound(NsdServiceInfo s) { resolve(s, 0); }
            @Override public void onServiceLost(NsdServiceInfo s) { drop(s.getServiceName()); }
            @Override public void onDiscoveryStarted(String type) { }
            @Override public void onDiscoveryStopped(String type) { }
            @Override public void onStartDiscoveryFailed(String type, int e) { }
            @Override public void onStopDiscoveryFailed(String type, int e) { }
        };
        nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, discovering);
    }

    @SuppressWarnings("deprecation")   // the replacement needs Android 14
    private void resolve(NsdServiceInfo s, int tries) {
        if (closed) return;
        nsd.resolveService(s, new NsdManager.ResolveListener() {
            @Override
            public void onServiceResolved(NsdServiceInfo r) {
                if (r.getHost() != null) add(new Peer(s.getServiceName(), r.getHost(), r.getPort()));
            }

            @Override
            public void onResolveFailed(NsdServiceInfo r, int e) {   // it does one at a time
                if (tries < 8) main.postDelayed(() -> resolve(s, tries + 1), 700);
            }
        });
    }

    private void add(Peer p) {
        synchronized (peers) {
            drop(p.name);
            peers.add(p);
        }
    }

    private void drop(String name) {
        synchronized (peers) {
            peers.removeIf(p -> p.name.equals(name));
        }
    }

    private void fresh() {
        while (!closed) {
            Peer[] now;
            synchronized (peers) {
                now = peers.toArray(new Peer[0]);
            }
            for (Peer p : now) if (!closed && visit(p)) return;
            pause(800);
        }
    }

    /** @return true when there is nothing more to do */
    private boolean visit(Peer p) {
        boolean shown = false;
        Network n = wifi;
        try (Socket s = n != null ? n.getSocketFactory().createSocket() : new Socket()) {
            line = s;
            if (closed) return true;
            s.connect(new InetSocketAddress(p.host, p.port), 2500);
            Secret k = new Secret(s, false);
            shown = true;
            tell(() -> events.number(k.six));
            s.setSoTimeout(300000);
            if (k.in.readByte() != YES) {
                tell(events::lost);
                synchronized (peers) {   // that was another phone, so try the others first
                    if (peers.remove(p)) peers.add(p);
                }
                pause(2500);
                return false;
            }
            tell(events::moving);
            s.setSoTimeout(60000);
            Bag b = Bag.from(k.receive("letters", Bag.MAX));
            b.unpack(c);
            try {
                k.send("saved", new byte[]{YES});
            } catch (IOException e) {
                // They are here. The old phone just doesn't know, so it keeps its own.
            }
            tell(() -> events.moved(b));
            return true;
        } catch (Bag.Bad e) {
            tell(() -> events.failed(e.why));
            return true;
        } catch (IOException | GeneralSecurityException e) {
            if (shown) {
                tell(events::lost);
                pause(1500);
            }
            return false;
        }
    }

    private static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---- The secret both phones agree on ----

    private static final class Secret {
        final DataInputStream in;
        final DataOutputStream out;
        final String six;
        private final byte[] shared, talk;

        Secret(Socket s, boolean old) throws IOException, GeneralSecurityException {
            s.setSoTimeout(8000);
            s.setTcpNoDelay(true);
            in = new DataInputStream(s.getInputStream());
            out = new DataOutputStream(s.getOutputStream());
            KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
            g.initialize(new ECGenParameterSpec("secp256r1"));
            KeyPair mine = g.generateKeyPair();
            byte[] nonce = new byte[NONCE];
            new SecureRandom().nextBytes(nonce);
            byte[] me = join(mine.getPublic().getEncoded(), nonce), you;
            if (old) {
                if (in.readInt() != MAGIC) throw new IOException("not Dakbaksho");
                byte[] promise = new byte[32];
                in.readFully(promise);
                out.writeInt(MAGIC);
                write(me);
                you = read(512);
                if (!MessageDigest.isEqual(promise, hash(you))) throw new IOException("changed its key");
                talk = hash(join(hash(me), hash(you)));
            } else {
                out.writeInt(MAGIC);
                out.write(hash(me));
                out.flush();
                if (in.readInt() != MAGIC) throw new IOException("not Dakbaksho");
                you = read(512);
                write(me);
                talk = hash(join(hash(you), hash(me)));
            }
            if (you.length <= NONCE) throw new IOException("short key");
            KeyAgreement a = KeyAgreement.getInstance("ECDH");
            a.init(mine.getPrivate());
            a.doPhase(KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(
                    java.util.Arrays.copyOf(you, you.length - NONCE))), true);
            shared = a.generateSecret();
            six = String.format(Locale.ROOT, "%06d", (ByteBuffer.wrap(talk).getLong() & Long.MAX_VALUE) % 1000000);
        }

        private void write(byte[] b) throws IOException {
            out.writeInt(b.length);
            out.write(b);
            out.flush();
        }

        private byte[] read(int max) throws IOException {
            int n = in.readInt();
            if (n < 0 || n > max) throw new IOException("bad size");
            byte[] b = new byte[n];
            in.readFully(b);
            return b;
        }

        /** Every message has its own name and so its own key, used once. That is why the iv can be zero. */
        @SuppressLint("TrulyRandom")
        private Cipher cipher(int mode, String what) throws GeneralSecurityException {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(shared, "HmacSHA256"));
            m.update(talk);
            byte[] key = m.doFinal(what.getBytes(StandardCharsets.UTF_8));
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, new byte[12]));
            return c;
        }

        void send(String what, byte[] plain) throws IOException, GeneralSecurityException {
            write(cipher(Cipher.ENCRYPT_MODE, what).doFinal(plain));
        }

        byte[] receive(String what, int max) throws IOException, GeneralSecurityException {
            return cipher(Cipher.DECRYPT_MODE, what).doFinal(read(max));
        }

        private static byte[] hash(byte[] b) throws GeneralSecurityException {
            return MessageDigest.getInstance("SHA-256").digest(b);
        }

        private static byte[] join(byte[] a, byte[] b) {
            return ByteBuffer.allocate(a.length + b.length).put(a).put(b).array();
        }
    }
}
