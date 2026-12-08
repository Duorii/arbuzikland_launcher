package fun.arbuzikland.guard;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;

/** Собирает список jar-файлов в mods/ с SHA-256 и id всех загруженных Fabric-модов. */
final class ModScanner {
    private ModScanner() {}

    static JsonArray jars() throws IOException {
        Path mods = FabricLoader.getInstance().getGameDir().resolve("mods");
        JsonArray out = new JsonArray();
        if (!Files.isDirectory(mods)) return out;
        List<Path> files;
        try (Stream<Path> s = Files.list(mods)) {
            files = s.filter(p -> p.getFileName().toString().toLowerCase().endsWith(".jar")).sorted().toList();
        }
        for (Path p : files) {
            JsonObject o = new JsonObject();
            o.addProperty("file", p.getFileName().toString());
            o.addProperty("sha256", sha256(p));
            out.add(o);
        }
        return out;
    }

    static JsonArray modIds() {
        TreeSet<String> ids = new TreeSet<>();
        for (ModContainer c : FabricLoader.getInstance().getAllMods()) {
            ids.add(c.getMetadata().getId());
            ids.addAll(c.getMetadata().getProvides());
        }
        JsonArray out = new JsonArray();
        ids.forEach(out::add);
        return out;
    }

    static String sha256(Path p) throws IOException {
        try (InputStream in = Files.newInputStream(p)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            return HexFormat.of().formatHex(md.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
