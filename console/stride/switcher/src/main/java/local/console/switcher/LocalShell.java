package local.console.switcher;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import com.tananaev.adblib.AdbConnection;
import com.tananaev.adblib.AdbCrypto;
import com.tananaev.adblib.AdbStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ConnectException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.concurrent.TimeUnit;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Only the local Android daemon is reachable. No network host or command is supplied by an intent. */
final class LocalShell implements Closeable {
    private static final String ALIAS = "session-switcher-key";
    private final Socket socket = new Socket();
    private AdbConnection connection;

    private static AdbCrypto identity(Context context) throws Exception {
        android.content.SharedPreferences prefs = context.getSharedPreferences("identity", Context.MODE_PRIVATE);
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (!store.containsAlias(ALIAS)) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            generator.generateKey();
        }
        SecretKey wrapping = (SecretKey) store.getKey(ALIAS, null);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        KeyPair pair;
        if (prefs.contains("private")) {
            byte[] iv = Base64.decode(prefs.getString("iv", ""), Base64.NO_WRAP);
            cipher.init(Cipher.DECRYPT_MODE, wrapping, new GCMParameterSpec(128, iv));
            byte[] privateBytes = cipher.doFinal(Base64.decode(prefs.getString("private", ""), Base64.NO_WRAP));
            byte[] publicBytes = Base64.decode(prefs.getString("public", ""), Base64.NO_WRAP);
            KeyFactory factory = KeyFactory.getInstance("RSA");
            pair = new KeyPair(factory.generatePublic(new X509EncodedKeySpec(publicBytes)),
                factory.generatePrivate(new PKCS8EncodedKeySpec(privateBytes)));
        } else {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            pair = generator.generateKeyPair();
            cipher.init(Cipher.ENCRYPT_MODE, wrapping);
            byte[] encrypted = cipher.doFinal(pair.getPrivate().getEncoded());
            boolean saved = prefs.edit()
                .putString("iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                .putString("private", Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString("public", Base64.encodeToString(pair.getPublic().getEncoded(), Base64.NO_WRAP))
                .commit();
            if (!saved) throw new IOException("Could not save this switcher’s identity.");
        }
        return AdbCrypto.loadAdbKeyPair(data -> Base64.encodeToString(data, Base64.NO_WRAP), pair);
    }

    void connect(Context context) throws Exception {
        connect(context, 60);
    }

    void connect(Context context, int timeoutSeconds) throws Exception {
        socket.connect(new InetSocketAddress("127.0.0.1", 5555), Math.min(4000, timeoutSeconds * 1000));
        connection = AdbConnection.create(socket, identity(context));
        if (!connection.connect(timeoutSeconds, TimeUnit.SECONDS, false)) {
            throw new IOException("ADB timed out. Disconnect any PC session and retry.");
        }
        socket.setSoTimeout(Math.min(15000, timeoutSeconds * 1000));
        if (!read("id").startsWith("uid=2000(shell)")) {
            throw new IOException("Unexpected Android shell identity.");
        }
    }

    String read(String fixedCommand) throws IOException, InterruptedException {
        try {
            return exchange(fixedCommand);
        } catch (ConnectException rejected) {
            // Retry only observations. A rejected stream can already have run its command.
            if (fixedCommand.startsWith("am ") || fixedCommand.startsWith("input ")) throw rejected;
            Thread.sleep(150);
            return exchange(fixedCommand);
        }
    }

    private String exchange(String fixedCommand) throws IOException, InterruptedException {
        // Empty grep results and silent commands must still produce a reply.
        String marker = "\n__SWITCHER_END__";
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        try (AdbStream stream = connection.open("shell:" + fixedCommand + "; printf '\\n__SWITCHER_END__'")) {
            while (!stream.isClosed()) {
                try {
                    byte[] chunk = stream.read();
                    if (result.size() + chunk.length > 65536) throw new IOException("Reply too large.");
                    result.write(chunk);
                } catch (IOException error) {
                    if (!stream.isClosed()) throw error;
                }
            }
        }
        String reply = new String(result.toByteArray(), StandardCharsets.UTF_8);
        if (!reply.endsWith(marker)) throw new IOException("Incomplete local shell reply. Check the console.");
        return reply.substring(0, reply.length() - marker.length()).trim();
    }

    @Override public void close() throws IOException {
        if (connection != null) connection.close();
        else socket.close();
    }
}
